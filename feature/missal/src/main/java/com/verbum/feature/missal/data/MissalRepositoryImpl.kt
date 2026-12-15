package com.verbum.feature.missal.data

import android.content.Context
import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.common.model.DailyCommentary
import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.database.dao.MissalDao
import com.verbum.core.database.entity.MissalReadingEntity
import com.verbum.core.network.service.DailyReadingsFetchResult
import com.verbum.core.network.service.DailyReadingsService
import com.verbum.core.network.service.DailyReadingsServiceException
import com.verbum.core.network.service.EvangelizoDayPayload
import com.verbum.core.network.service.LiturgicalCalendarService
import com.verbum.core.network.sync.OfflineStoragePaths
import com.verbum.core.network.sync.SyncMetadataStore
import com.verbum.feature.missal.domain.model.DailyReadings
import com.verbum.feature.missal.domain.model.MissalReading
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first repository for daily Mass readings and liturgical day metadata.
 *
 * Guarantees 30+ days of offline availability once synced while NEVER overwriting
 * unchanged local data:
 * 1. In-memory cache (instant, shared across Home & Missal tabs)
 * 2. Durable full-day disk cache (`filesDir/verbum_offline_cache/missal_days/<YYYY-MM-DD>.json`)
 *    retaining full readings + Daily Patristic Reflection commentary + canonical SHA-256 hash
 * 3. Room `MissalReadingEntity` mirror (kept in sync ONLY when SHA-256 changes)
 * 4. Conditional HTTPS delta sync (`If-None-Match` / `If-Modified-Since` + SHA-256 diff)
 * 5. Rolling 31-day background offline horizon (`today - 1 ... today + 30`) that skips
 *    already-cached dates and only fetches missing days or genuine liturgical updates.
 */
@Singleton
class MissalRepositoryImpl internal constructor(
    private val missalDao: MissalDao,
    private val readingsService: DailyReadingsService,
    private val calendarService: LiturgicalCalendarService,
    private val metadataStore: SyncMetadataStore,
    private val dayStorageDirectory: File,
    private val ioDispatcher: CoroutineDispatcher,
) : MissalRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        missalDao: MissalDao,
        readingsService: DailyReadingsService,
        calendarService: LiturgicalCalendarService,
        metadataStore: SyncMetadataStore,
        @Dispatcher(VerbumDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ) : this(
        missalDao = missalDao,
        readingsService = readingsService,
        calendarService = calendarService,
        metadataStore = metadataStore,
        dayStorageDirectory = OfflineStoragePaths.persistentDirectory(context, "missal_days"),
        ioDispatcher = ioDispatcher,
    )

    private val memoryCache = ConcurrentHashMap<String, DailyReadings>()
    private val backgroundScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val horizonMutex = Mutex()
    private val inFlightNearTermChecks = ConcurrentHashMap.newKeySet<String>()

    private val displayDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault())

    override suspend fun getReading(date: String): DailyReadings {
        val localDate = runCatching { LocalDate.parse(date) }.getOrElse { LocalDate.now() }
        return fetchDailyReadings(localDate, forceRefresh = false)
    }

    override fun getDailyReadings(date: String): Flow<DailyReadings> = flow {
        emit(getReading(date))
    }

    override fun cachedDailyReadings(date: LocalDate): DailyReadings? = memoryCache[date.toString()]

    override fun cachedLiturgicalDay(date: LocalDate): LiturgicalDayInfo =
        calendarService.cachedDayOrFallback(date)

    override suspend fun hydrateYear(year: Int) {
        runCatching { calendarService.calendarForYear(year) }
    }

    override fun cachedHorizonDayCount(referenceDate: LocalDate, daysAhead: Int): Int {
        var count = 0
        for (offset in 0..daysAhead) {
            val key = referenceDate.plusDays(offset.toLong()).toString()
            if (dayFile(key).exists()) {
                count++
            }
        }
        return count
    }

    override suspend fun syncOfflineHorizon(
        referenceDate: LocalDate,
        daysAhead: Int,
        daysBehind: Int,
    ): MissalSyncSummary = withContext(ioDispatcher) {
        horizonMutex.withLock {
            // 1. Ensure current civil year (+ next year near Dec 31) of LitCal v5 is cached durably
            calendarService.syncCalendarWindow(referenceDate)

            // 2. Prune very old past day files (>60 days behind) to keep storage bounded
            pruneExpiredPastDays(referenceDate)

            var fetchedNew = 0
            var updatedChanged = 0
            var skippedUnchanged = 0
            var consecutiveNetworkFailures = 0

            val offsets = (-daysBehind..daysAhead)
            for (offset in offsets) {
                val targetDate = referenceDate.plusDays(offset.toLong())
                val dateKey = targetDate.toString()
                val existingPayload = loadStoredDayPayload(dateKey)
                val metaKey = metadataKey(dateKey)
                val existingMeta = metadataStore.metadata(metaKey)

                if (existingPayload != null && existingPayload.readings.isNotEmpty()) {
                    // Backfill baseline hash metadata if missing
                    val activeMeta = existingMeta ?: run {
                        metadataStore.recordUpdated(metaKey, sha256 = existingPayload.contentSha256)
                        metadataStore.metadata(metaKey)
                    }

                    // Only re-verify near-term days (today..+3) once every 24h for liturgical corrections;
                    // all other already-cached days are skipped with ZERO network calls!
                    val isNearTerm = offset in 0..3
                    val dueForCheck = isNearTerm && (activeMeta?.needsOnlineCheck(NEAR_TERM_CHECK_INTERVAL_MILLIS) ?: true)
                    if (!dueForCheck) {
                        skippedUnchanged++
                        continue
                    }

                    val checkResult = runCatching {
                        readingsService.fetchReadingsConditional(targetDate, activeMeta)
                    }
                    checkResult.fold(
                        onSuccess = { outcome ->
                            consecutiveNetworkFailures = 0
                            when (outcome) {
                                is DailyReadingsFetchResult.NotModified -> {
                                    metadataStore.recordCheckedUnchanged(metaKey, outcome.etag, outcome.lastModified)
                                    skippedUnchanged++
                                }
                                is DailyReadingsFetchResult.Updated -> {
                                    if (outcome.payload.readings.isNotEmpty() &&
                                        outcome.payload.contentSha256 != existingPayload.contentSha256
                                    ) {
                                        val litDay = calendarService.liturgicalDay(targetDate)
                                        saveDayPayload(outcome.payload, litDay, outcome.etag, outcome.lastModified)
                                        memoryCache.remove(dateKey)
                                        updatedChanged++
                                    } else {
                                        metadataStore.recordCheckedUnchanged(metaKey, outcome.etag, outcome.lastModified)
                                        skippedUnchanged++
                                    }
                                }
                            }
                        },
                        onFailure = {
                            consecutiveNetworkFailures++
                            skippedUnchanged++
                        },
                    )
                    if (consecutiveNetworkFailures >= MAX_CONSECUTIVE_FAILURES) break
                    continue
                }

                // Missing from durable cache — fetch once
                val fetchResult = runCatching {
                    readingsService.fetchReadingsConditional(targetDate, existingMeta)
                }
                fetchResult.fold(
                    onSuccess = { outcome ->
                        consecutiveNetworkFailures = 0
                        if (outcome is DailyReadingsFetchResult.Updated && outcome.payload.readings.isNotEmpty()) {
                            val litDay = calendarService.liturgicalDay(targetDate)
                            saveDayPayload(outcome.payload, litDay, outcome.etag, outcome.lastModified)
                            fetchedNew++
                        } else {
                            skippedUnchanged++
                        }
                    },
                    onFailure = { err ->
                        if (err is DailyReadingsServiceException.DateOutOfRange) {
                            // Server only publishes ~30 days ahead; stop advancing further
                            skippedUnchanged++
                        } else {
                            consecutiveNetworkFailures++
                        }
                    },
                )
                if (consecutiveNetworkFailures >= MAX_CONSECUTIVE_FAILURES) break
            }

            MissalSyncSummary(
                fetchedNew = fetchedNew,
                updatedChanged = updatedChanged,
                skippedUnchanged = skippedUnchanged,
                cachedHorizonDays = cachedHorizonDayCount(referenceDate, daysAhead),
            )
        }
    }

    override suspend fun fetchDailyReadings(date: LocalDate, forceRefresh: Boolean): DailyReadings =
        withContext(ioDispatcher) {
            val dateKey = date.toString()
            val displayDate = date.format(displayDateFormatter)

            if (!forceRefresh) {
                memoryCache[dateKey]?.takeIf { it.readings.isNotEmpty() }?.let { cached ->
                    scheduleNearTermUpdateCheckIfDue(date, dateKey)
                    return@withContext cached
                }
            }

            // 1. Check durable full-day disk cache (preserves Patristic Reflection commentary offline!)
            val storedPayload = loadStoredDayPayload(dateKey)
            if (!forceRefresh && storedPayload != null && storedPayload.readings.isNotEmpty()) {
                val litDay = calendarService.liturgicalDay(date)
                val composed = composeDailyReadings(
                    dateKey = dateKey,
                    displayDate = displayDate,
                    liturgicalDay = litDay,
                    readings = storedPayload.readings,
                    evangelizoTitle = storedPayload.liturgicalTitle,
                    saint = storedPayload.saint ?: litDay.saintOfDay,
                    commentary = storedPayload.commentary,
                    notice = null,
                )
                memoryCache[dateKey] = composed
                scheduleNearTermUpdateCheckIfDue(date, dateKey)
                return@withContext composed
            }

            // 2. Fallback to legacy Room cache if durable JSON file not yet written
            if (!forceRefresh) {
                val persisted = loadValidPersistedReadings(dateKey)
                if (persisted.isNotEmpty()) {
                    val litDay = calendarService.liturgicalDay(date)
                    val composed = composeDailyReadings(
                        dateKey = dateKey,
                        displayDate = displayDate,
                        liturgicalDay = litDay,
                        readings = persisted.map { it.first },
                        evangelizoTitle = persisted.firstOrNull()?.second,
                        saint = litDay.saintOfDay,
                        commentary = null,
                        notice = null,
                    )
                    memoryCache[dateKey] = composed
                    scheduleNearTermUpdateCheckIfDue(date, dateKey)
                    return@withContext composed
                }
            }

            // 3. Conditional network fetch (LitCal v5 + Evangelizo v2 XML in parallel)
            val metaKey = metadataKey(dateKey)
            val existingMeta = metadataStore.metadata(metaKey)

            val (litDay, readingsResult) = coroutineScope {
                val litDayDeferred = async { calendarService.liturgicalDay(date, forceRefresh) }
                val readingsDeferred = async {
                    runCatching { readingsService.fetchReadingsConditional(date, existingMeta) }
                }
                litDayDeferred.await() to readingsDeferred.await()
            }

            readingsResult.fold(
                onSuccess = { fetchResult ->
                    when (fetchResult) {
                        is DailyReadingsFetchResult.NotModified -> {
                            metadataStore.recordCheckedUnchanged(metaKey, fetchResult.etag, fetchResult.lastModified)
                            if (storedPayload != null && storedPayload.readings.isNotEmpty()) {
                                val composed = composeDailyReadings(
                                    dateKey = dateKey,
                                    displayDate = displayDate,
                                    liturgicalDay = litDay,
                                    readings = storedPayload.readings,
                                    evangelizoTitle = storedPayload.liturgicalTitle,
                                    saint = storedPayload.saint ?: litDay.saintOfDay,
                                    commentary = storedPayload.commentary,
                                    notice = null,
                                )
                                memoryCache[dateKey] = composed
                                composed
                            } else {
                                fallbackToRoomOrEmpty(dateKey, displayDate, litDay, notice = null)
                            }
                        }

                        is DailyReadingsFetchResult.Updated -> {
                            val payload = fetchResult.payload
                            if (payload.readings.isNotEmpty()) {
                                // Only overwrite disk & Room if content SHA-256 genuinely changed
                                if (storedPayload == null || storedPayload.contentSha256 != payload.contentSha256) {
                                    saveDayPayload(payload, litDay, fetchResult.etag, fetchResult.lastModified)
                                } else {
                                    metadataStore.recordCheckedUnchanged(metaKey, fetchResult.etag, fetchResult.lastModified)
                                }
                                val composed = composeDailyReadings(
                                    dateKey = dateKey,
                                    displayDate = displayDate,
                                    liturgicalDay = litDay,
                                    readings = payload.readings,
                                    evangelizoTitle = payload.liturgicalTitle,
                                    saint = payload.saint ?: litDay.saintOfDay,
                                    commentary = payload.commentary,
                                    notice = null,
                                )
                                memoryCache[dateKey] = composed
                                prefetchAdjacentDays(date)
                                composed
                            } else {
                                composeDailyReadings(
                                    dateKey = dateKey,
                                    displayDate = displayDate,
                                    liturgicalDay = litDay,
                                    readings = emptyList(),
                                    evangelizoTitle = null,
                                    saint = litDay.saintOfDay,
                                    commentary = null,
                                    notice = "Readings for this date are not yet published.",
                                )
                            }
                        }
                    }
                },
                onFailure = { error ->
                    if (storedPayload != null && storedPayload.readings.isNotEmpty()) {
                        composeDailyReadings(
                            dateKey = dateKey,
                            displayDate = displayDate,
                            liturgicalDay = litDay,
                            readings = storedPayload.readings,
                            evangelizoTitle = storedPayload.liturgicalTitle,
                            saint = storedPayload.saint ?: litDay.saintOfDay,
                            commentary = storedPayload.commentary,
                            notice = null,
                        )
                    } else {
                        val notice = when (error) {
                            is DailyReadingsServiceException -> error.message
                            else -> "Connect to the internet to download Mass readings for this date."
                        }
                        fallbackToRoomOrEmpty(dateKey, displayDate, litDay, notice = notice)
                    }
                },
            )
        }

    override fun gospelHighlight(readings: DailyReadings): Pair<String, String>? {
        val gospel = readings.gospel ?: return null
        val clean = gospel.text
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return null

        val sentences = clean.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val excerpt = StringBuilder()
        for (sentence in sentences) {
            if (excerpt.isEmpty()) {
                excerpt.append(sentence)
            } else if (excerpt.length + sentence.length + 1 <= 185) {
                excerpt.append(' ').append(sentence)
            } else {
                break
            }
            if (excerpt.length >= 110) break
        }

        val finalExcerpt = excerpt.toString().ifEmpty { clean.take(170) }
        return finalExcerpt to gospel.reference
    }

    private fun scheduleNearTermUpdateCheckIfDue(date: LocalDate, dateKey: String) {
        val daysDiff = ChronoUnit.DAYS.between(LocalDate.now(), date)
        if (daysDiff !in 0L..3L) return
        if (!inFlightNearTermChecks.add(dateKey)) return

        backgroundScope.launch {
            try {
                val metaKey = metadataKey(dateKey)
                val existingMeta = metadataStore.metadata(metaKey)
                if (existingMeta != null && !existingMeta.needsOnlineCheck(NEAR_TERM_CHECK_INTERVAL_MILLIS)) {
                    return@launch
                }
                val result = runCatching {
                    readingsService.fetchReadingsConditional(date, existingMeta)
                }.getOrNull() ?: return@launch

                when (result) {
                    is DailyReadingsFetchResult.NotModified -> {
                        metadataStore.recordCheckedUnchanged(metaKey, result.etag, result.lastModified)
                    }
                    is DailyReadingsFetchResult.Updated -> {
                        val existing = loadStoredDayPayload(dateKey)
                        if (result.payload.readings.isNotEmpty() &&
                            (existing == null || existing.contentSha256 != result.payload.contentSha256)
                        ) {
                            val litDay = calendarService.liturgicalDay(date)
                            saveDayPayload(result.payload, litDay, result.etag, result.lastModified)
                            memoryCache[dateKey] = composeDailyReadings(
                                dateKey = dateKey,
                                displayDate = date.format(displayDateFormatter),
                                liturgicalDay = litDay,
                                readings = result.payload.readings,
                                evangelizoTitle = result.payload.liturgicalTitle,
                                saint = result.payload.saint ?: litDay.saintOfDay,
                                commentary = result.payload.commentary,
                                notice = null,
                            )
                        } else {
                            metadataStore.recordCheckedUnchanged(metaKey, result.etag, result.lastModified)
                        }
                    }
                }
            } finally {
                inFlightNearTermChecks.remove(dateKey)
            }
        }
    }

    private fun prefetchAdjacentDays(center: LocalDate) {
        for (offset in listOf(1L, -1L)) {
            val target = center.plusDays(offset)
            val key = target.toString()
            if (memoryCache.containsKey(key) || dayFile(key).exists()) continue
            backgroundScope.launch {
                val outcome = runCatching {
                    readingsService.fetchReadingsConditional(target, existingMetadata = null)
                }.getOrNull() ?: return@launch
                if (outcome is DailyReadingsFetchResult.Updated && outcome.payload.readings.isNotEmpty()) {
                    val litDay = calendarService.liturgicalDay(target)
                    saveDayPayload(outcome.payload, litDay, outcome.etag, outcome.lastModified)
                    memoryCache[key] = composeDailyReadings(
                        dateKey = key,
                        displayDate = target.format(displayDateFormatter),
                        liturgicalDay = litDay,
                        readings = outcome.payload.readings,
                        evangelizoTitle = outcome.payload.liturgicalTitle,
                        saint = outcome.payload.saint ?: litDay.saintOfDay,
                        commentary = outcome.payload.commentary,
                        notice = null,
                    )
                }
            }
        }
    }

    private suspend fun fallbackToRoomOrEmpty(
        dateKey: String,
        displayDate: String,
        litDay: LiturgicalDayInfo,
        notice: String?,
    ): DailyReadings {
        val persisted = loadValidPersistedReadings(dateKey)
        return if (persisted.isNotEmpty()) {
            composeDailyReadings(
                dateKey = dateKey,
                displayDate = displayDate,
                liturgicalDay = litDay,
                readings = persisted.map { it.first },
                evangelizoTitle = persisted.firstOrNull()?.second,
                saint = litDay.saintOfDay,
                commentary = null,
                notice = if (notice != null) "Showing saved offline readings." else null,
            )
        } else {
            composeDailyReadings(
                dateKey = dateKey,
                displayDate = displayDate,
                liturgicalDay = litDay,
                readings = emptyList(),
                evangelizoTitle = null,
                saint = litDay.saintOfDay,
                commentary = null,
                notice = notice,
            )
        }
    }

    private fun metadataKey(dateKey: String): String = "missal_day_$dateKey"

    private fun dayFile(dateKey: String): File = File(dayStorageDirectory, "$dateKey.json")

    private fun loadStoredDayPayload(dateKey: String): EvangelizoDayPayload? {
        val file = dayFile(dateKey)
        if (!file.exists()) return null
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        return EvangelizoDayPayload.fromJson(raw)
    }

    private suspend fun saveDayPayload(
        payload: EvangelizoDayPayload,
        litDay: LiturgicalDayInfo,
        etag: String?,
        lastModified: String?,
    ) {
        runCatching {
            val json = EvangelizoDayPayload.toJson(payload)
            OfflineStoragePaths.atomicWriteText(dayFile(payload.dateKey), json)
        }
        persistReadings(payload.readings, payload.dateKey, litDay.season, litDay.celebration)
        metadataStore.recordUpdated(
            key = metadataKey(payload.dateKey),
            sha256 = payload.contentSha256,
            etag = etag,
            lastModified = lastModified,
        )
    }

    private fun pruneExpiredPastDays(referenceDate: LocalDate) {
        val cutoff = referenceDate.minusDays(PAST_RETENTION_DAYS)
        val files = dayStorageDirectory.listFiles() ?: return
        for (file in files) {
            if (!file.name.endsWith(".json")) continue
            val stem = file.name.removeSuffix(".json")
            val fileDate = runCatching { LocalDate.parse(stem) }.getOrNull() ?: continue
            if (fileDate.isBefore(cutoff)) {
                file.delete()
            }
        }
    }

    private suspend fun loadValidPersistedReadings(dateKey: String): List<Pair<MissalReading, String?>> {
        val entities = runCatching { missalDao.getReadingsByDateImmediate(dateKey) }.getOrNull().orEmpty()
        if (entities.isEmpty()) return emptyList()
        val valid = entities.filter { it.text.length > it.reference.length + 12 }
        if (valid.isEmpty()) return emptyList()
        return valid.map { entity ->
            val type = MissalReadingType.fromStorageKey(entity.readingType)
            MissalReading(
                id = entity.id,
                type = type,
                title = entity.title,
                reference = entity.reference,
                text = entity.text,
            ) to entity.feastOrMemorial
        }.sortedBy { it.first.type.sortOrder }
    }

    private suspend fun persistReadings(
        readings: List<MissalReading>,
        dateKey: String,
        season: LiturgicalSeason,
        feast: String?,
    ) {
        val entities = readings.map { reading ->
            MissalReadingEntity(
                id = reading.id,
                date = dateKey,
                readingType = reading.type.storageKey,
                title = reading.title,
                reference = reading.reference,
                text = reading.text,
                liturgicalSeason = season.name,
                feastOrMemorial = feast,
            )
        }
        runCatching { missalDao.insertReadings(entities) }
    }

    private fun composeDailyReadings(
        dateKey: String,
        displayDate: String,
        liturgicalDay: LiturgicalDayInfo,
        readings: List<MissalReading>,
        evangelizoTitle: String?,
        saint: String?,
        commentary: DailyCommentary?,
        notice: String?,
    ): DailyReadings {
        val subtitle = evangelizoTitle?.takeIf {
            it.isNotBlank() && !it.equals(liturgicalDay.celebration, ignoreCase = true)
        }
        return DailyReadings(
            dateKey = dateKey,
            date = displayDate,
            season = liturgicalDay.season,
            feastOrMemorial = liturgicalDay.celebration,
            liturgicalTitle = subtitle,
            liturgicalColor = liturgicalDay.liturgicalColor,
            rank = liturgicalDay.rank,
            saintOfDay = saint,
            liturgicalYear = liturgicalDay.liturgicalYear,
            psalterWeek = liturgicalDay.psalterWeek,
            readings = readings,
            commentary = commentary,
            notice = notice,
        )
    }

    private companion object {
        const val NEAR_TERM_CHECK_INTERVAL_MILLIS = 24L * 60L * 60L * 1000L
        const val PAST_RETENTION_DAYS = 60L
        const val MAX_CONSECUTIVE_FAILURES = 2
    }
}
