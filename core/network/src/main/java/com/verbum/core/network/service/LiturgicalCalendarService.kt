package com.verbum.core.network.service

import android.content.Context
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.common.model.CelebrationRank
import com.verbum.core.common.model.CoreLiturgicalCalendarEngine
import com.verbum.core.common.model.LiturgicalColor
import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.network.sync.ConditionalFetchOutcome
import com.verbum.core.network.sync.ConditionalHTTPFetcher
import com.verbum.core.network.sync.ContentHash
import com.verbum.core.network.sync.OfflineStoragePaths
import com.verbum.core.network.sync.SyncMetadataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private data class LitCalEnvelopeDto(
    val litcal: List<LitCalEventDto> = emptyList(),
)

private data class LitCalEventDto(
    @Json(name = "event_key") val eventKey: String? = null,
    @Json(name = "event_idx") val eventIdx: Int? = null,
    val name: String = "",
    val color: List<String> = emptyList(),
    val grade: Int = 0,
    val type: String? = null,
    val date: String = "",
    @Json(name = "is_vigil_mass") val isVigilMass: Boolean? = null,
    @Json(name = "liturgical_year") val liturgicalYear: String? = null,
    @Json(name = "psalter_week") val psalterWeek: Int? = null,
    @Json(name = "liturgical_season") val liturgicalSeason: String? = null,
)

/**
 * Fetches and caches Roman Catholic liturgical calendar data from the
 * Liturgical Calendar API (LitCal v5) with durable offline storage (`filesDir`,
 * never evicted or expired when offline), conditional delta sync
 * (`If-None-Match` / `If-Modified-Since` + SHA-256 diff every 30 days),
 * and seamless offline fallback to [CoreLiturgicalCalendarEngine].
 */
@Singleton
class LiturgicalCalendarService internal constructor(
    private val storageDirectory: File,
    private val legacyCacheDirectory: File?,
    private val metadataStore: SyncMetadataStore,
    private val ioDispatcher: CoroutineDispatcher,
    private val client: OkHttpClient,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        metadataStore: SyncMetadataStore,
        @Dispatcher(VerbumDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ) : this(
        storageDirectory = OfflineStoragePaths.persistentDirectory(context, "litcal"),
        legacyCacheDirectory = OfflineStoragePaths.legacyCacheDirectory(context, "LitCal"),
        metadataStore = metadataStore,
        ioDispatcher = ioDispatcher,
        client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build(),
    )

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val envelopeAdapter = moshi.adapter(LitCalEnvelopeDto::class.java)

    private val memoryCache = ConcurrentHashMap<Int, Map<String, LiturgicalDayInfo>>()
    private val yearMutexes = ConcurrentHashMap<Int, Mutex>()

    suspend fun liturgicalDay(date: LocalDate, forceRefresh: Boolean = false): LiturgicalDayInfo {
        val year = date.year
        val key = date.toString()
        val yearMap = runCatching { calendarForYear(year, forceRefresh) }.getOrNull()
        return yearMap?.get(key) ?: CoreLiturgicalCalendarEngine.getLiturgicalDay(date)
    }

    /**
     * Ensures the civil year containing [around] (and next year when within 45 days of Dec 31)
     * is cached durably on disk and delta-checked only when due.
     */
    suspend fun syncCalendarWindow(around: LocalDate = LocalDate.now()) {
        runCatching { calendarForYear(around.year, forceRefresh = false) }
        val daysLeftInYear = around.lengthOfYear() - around.dayOfYear
        if (daysLeftInYear <= 45) {
            runCatching { calendarForYear(around.year + 1, forceRefresh = false) }
        }
    }

    suspend fun calendarForYear(year: Int, forceRefresh: Boolean = false): Map<String, LiturgicalDayInfo> =
        withContext(ioDispatcher) {
            val metaKey = metadataKey(year)
            val existingMeta = metadataStore.metadata(metaKey)
            val checkDue = existingMeta?.needsOnlineCheck(UPDATE_CHECK_INTERVAL_MILLIS) ?: true

            if (!forceRefresh && !checkDue) {
                memoryCache[year]?.let { return@withContext it }
            }

            val mutex = yearMutexes.computeIfAbsent(year) { Mutex() }
            mutex.withLock {
                val cachedDiskJson = loadFromDisk(year)
                val cachedParsed = memoryCache[year] ?: cachedDiskJson?.let { parseYearResponse(it) }?.also {
                    memoryCache[year] = it
                }

                // Backfill baseline hash metadata if legacy file exists without sync metadata
                var meta = metadataStore.metadata(metaKey)
                if (meta == null && cachedDiskJson != null) {
                    val baselineSha = ContentHash.sha256Hex(cachedDiskJson)
                    val fileTime = cacheFile(year).takeIf { it.exists() }?.lastModified()
                        ?: System.currentTimeMillis()
                    metadataStore.recordUpdated(metaKey, sha256 = baselineSha, nowMillis = fileTime)
                    meta = metadataStore.metadata(metaKey)
                }

                val needsOnlineCheck = forceRefresh ||
                    cachedParsed == null ||
                    (meta?.needsOnlineCheck(UPDATE_CHECK_INTERVAL_MILLIS) ?: true)

                if (!needsOnlineCheck && cachedParsed != null) {
                    return@withLock cachedParsed
                }

                val url = "https://litcal.johnromanodorazio.com/api/v5/calendar/nation/US/$year?year_type=CIVIL"
                when (
                    val outcome = ConditionalHTTPFetcher.fetch(
                        url = url,
                        accept = "application/json",
                        extraHeaders = mapOf("Accept-Language" to "en"),
                        existingMetadata = meta,
                        client = client,
                    )
                ) {
                    is ConditionalFetchOutcome.NotModified -> {
                        metadataStore.recordCheckedUnchanged(
                            key = metaKey,
                            etag = outcome.etag,
                            lastModified = outcome.lastModified,
                        )
                        cachedParsed ?: throw IllegalStateException("LitCal 304 without local cache for $year")
                    }

                    is ConditionalFetchOutcome.Updated -> {
                        val json = outcome.bytes.toString(Charsets.UTF_8)
                        val parsed = parseYearResponse(json)
                        if (parsed != null) {
                            saveToDisk(json, year)
                            metadataStore.recordUpdated(
                                key = metaKey,
                                sha256 = outcome.sha256,
                                etag = outcome.etag,
                                lastModified = outcome.lastModified,
                            )
                            memoryCache[year] = parsed
                            parsed
                        } else {
                            // Keep existing offline cache intact if remote response fails to parse
                            cachedParsed ?: throw IllegalStateException("Failed to parse LitCal response for $year")
                        }
                    }

                    is ConditionalFetchOutcome.Unavailable -> {
                        // Never discard cached disk data when offline — even if >30 days old!
                        cachedParsed ?: throw IllegalStateException("LitCal unavailable offline for $year")
                    }
                }
            }
        }

    fun cachedDayOrFallback(date: LocalDate): LiturgicalDayInfo {
        val key = date.toString()
        memoryCache[date.year]?.get(key)?.let { return it }
        loadFromDisk(date.year)?.let { diskJson ->
            parseYearResponse(diskJson)?.let { parsed ->
                memoryCache[date.year] = parsed
                parsed[key]?.let { return it }
            }
        }
        return CoreLiturgicalCalendarEngine.getLiturgicalDay(date)
    }

    private fun metadataKey(year: Int): String = "litcal_us_$year"

    private fun cacheFile(year: Int): File = File(storageDirectory, "litcal_us_$year.json")

    private fun loadFromDisk(year: Int): String? {
        val durable = cacheFile(year)
        if (durable.exists()) {
            return runCatching { durable.readText() }.getOrNull()
        }
        // Migrate transparently from legacy cacheDir if present
        val legacy = legacyCacheDirectory?.let { File(it, "litcal_us_$year.json") }
        if (legacy != null && legacy.exists()) {
            val content = runCatching { legacy.readText() }.getOrNull()
            if (content != null) {
                saveToDisk(content, year)
                return content
            }
        }
        return null
    }

    private fun saveToDisk(data: String, year: Int) {
        runCatching {
            OfflineStoragePaths.atomicWriteText(cacheFile(year), data)
        }
    }

    internal fun parseYearResponse(rawJson: String): Map<String, LiturgicalDayInfo>? {
        val envelope = runCatching { envelopeAdapter.fromJson(rawJson) }.getOrNull() ?: return null
        val eventsByDay = mutableMapOf<String, MutableList<LitCalEventDto>>()

        for (event in envelope.litcal) {
            if (event.isVigilMass == true) continue
            if (event.date.length < 10) continue
            val key = event.date.substring(0, 10)
            eventsByDay.getOrPut(key) { mutableListOf() }.add(event)
        }

        val result = HashMap<String, LiturgicalDayInfo>(eventsByDay.size)
        for ((key, events) in eventsByDay) {
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: continue
            resolveDay(date, events)?.let { result[key] = it }
        }
        return result
    }

    private fun resolveDay(date: LocalDate, events: List<LitCalEventDto>): LiturgicalDayInfo? {
        if (events.isEmpty()) return null
        val sorted = events.sortedWith(
            compareByDescending<LitCalEventDto> { it.grade }
                .thenBy { it.eventIdx ?: Int.MAX_VALUE }
        )

        val primary = sorted.first()
        val cleanedPrimaryName = cleanEventName(primary.name)
        val season = mapSeason(primary.liturgicalSeason, primary.eventKey, date)
        val rank = mapRank(primary.grade, date, season)
        val color = mapColor(primary.color.firstOrNull(), season)

        val secondaryEvents = sorted.drop(1)
            .map { cleanEventName(it.name) }
            .filter { it.isNotEmpty() && !it.equals(cleanedPrimaryName, ignoreCase = true) }

        val saintOfDay: String? = when {
            primary.type == "fixed" && primary.grade in 1..4 -> cleanedPrimaryName
            else -> sorted.drop(1).firstOrNull { it.type == "fixed" }?.let { cleanEventName(it.name) }
                ?: CoreLiturgicalCalendarEngine.getLiturgicalDay(date).saintOfDay
        }

        val liturgicalYear = sorted.firstNotNullOfOrNull { it.liturgicalYear }
        val psalterWeek = sorted.firstNotNullOfOrNull { it.psalterWeek }

        return LiturgicalDayInfo(
            date = date,
            season = season,
            celebration = cleanedPrimaryName,
            rank = rank,
            liturgicalColor = color,
            saintOfDay = saintOfDay,
            optionalMemorials = secondaryEvents,
            liturgicalYear = liturgicalYear,
            psalterWeek = psalterWeek,
        )
    }

    private fun cleanEventName(raw: String): String {
        var name = raw.trim()
        if (name.startsWith("[")) {
            val close = name.indexOf(']')
            if (close > 0 && close + 1 < name.length) {
                name = name.substring(close + 1).trim()
            }
        }
        return name
    }

    private fun mapSeason(raw: String?, eventKey: String?, date: LocalDate): LiturgicalSeason {
        if (eventKey?.lowercase()?.contains("pentecost") == true) return LiturgicalSeason.PENTECOST
        return when (raw?.uppercase()) {
            "ADVENT" -> LiturgicalSeason.ADVENT
            "CHRISTMAS" -> LiturgicalSeason.CHRISTMAS
            "LENT", "EASTER_TRIDUUM" -> LiturgicalSeason.LENT
            "EASTER" -> {
                val local = CoreLiturgicalCalendarEngine.computeSeason(date)
                if (local == LiturgicalSeason.PENTECOST) LiturgicalSeason.PENTECOST else LiturgicalSeason.EASTER
            }
            "ORDINARY_TIME" -> LiturgicalSeason.ORDINARY_TIME
            else -> CoreLiturgicalCalendarEngine.computeSeason(date)
        }
    }

    private fun mapRank(grade: Int, date: LocalDate, season: LiturgicalSeason): CelebrationRank {
        val isSunday = date.dayOfWeek == DayOfWeek.SUNDAY
        return when (grade) {
            6, 7 -> if (isSunday && season in setOf(LiturgicalSeason.ADVENT, LiturgicalSeason.LENT, LiturgicalSeason.EASTER)) {
                CelebrationRank.SUNDAY
            } else {
                CelebrationRank.SOLEMNITY
            }
            5 -> CelebrationRank.SOLEMNITY
            4 -> CelebrationRank.FEAST
            3 -> CelebrationRank.MEMORIAL
            1, 2 -> CelebrationRank.OPTIONAL_MEMORIAL
            else -> if (isSunday) CelebrationRank.SUNDAY else CelebrationRank.WEEKDAY
        }
    }

    private fun mapColor(raw: String?, fallbackSeason: LiturgicalSeason): LiturgicalColor {
        return when (raw?.lowercase()) {
            "rose", "pink" -> LiturgicalColor.ROSE
            "purple", "violet" -> LiturgicalColor.VIOLET
            "white" -> LiturgicalColor.WHITE
            "red" -> LiturgicalColor.RED
            "green" -> LiturgicalColor.GREEN
            "gold" -> LiturgicalColor.GOLD
            "black" -> LiturgicalColor.BLACK
            else -> when (fallbackSeason) {
                LiturgicalSeason.ADVENT, LiturgicalSeason.LENT -> LiturgicalColor.VIOLET
                LiturgicalSeason.CHRISTMAS, LiturgicalSeason.EASTER -> LiturgicalColor.WHITE
                LiturgicalSeason.PENTECOST -> LiturgicalColor.RED
                LiturgicalSeason.ORDINARY_TIME -> LiturgicalColor.GREEN
            }
        }
    }

    private companion object {
        const val UPDATE_CHECK_INTERVAL_MILLIS = 30L * 24L * 60L * 60L * 1000L
    }
}
