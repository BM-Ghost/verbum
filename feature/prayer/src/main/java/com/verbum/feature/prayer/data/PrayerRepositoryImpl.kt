package com.verbum.feature.prayer.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.common.model.ScriptureReferenceResolver
import com.verbum.core.database.dao.BibleDao
import com.verbum.core.database.dao.BookmarkDao
import com.verbum.core.database.dao.PrayerDao
import com.verbum.core.database.dao.ReadingHistoryDao
import com.verbum.core.database.entity.PrayerEntity
import com.verbum.feature.prayer.data.seed.PrayerAssetSeeder
import com.verbum.feature.prayer.domain.BookmarkSignal
import com.verbum.feature.prayer.domain.PrayerRelevanceEngine
import com.verbum.feature.prayer.domain.ReadingHistorySignal
import com.verbum.feature.prayer.domain.UserReadingProfile
import com.verbum.feature.prayer.domain.model.NovenaDay
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory
import com.verbum.feature.prayer.domain.model.RosaryMystery
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrayerRepositoryImpl @Inject constructor(
    private val prayerDao: PrayerDao,
    private val prayerAssetSeeder: PrayerAssetSeeder,
    private val openPrayerFeedService: OpenPrayerFeedService,
    private val readingHistoryDao: ReadingHistoryDao,
    private val bookmarkDao: BookmarkDao,
    private val bibleDao: BibleDao,
    @Dispatcher(VerbumDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
) : PrayerRepository {

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )
    private val novenaListAdapter = moshi.adapter<List<NovenaDay>>(
        Types.newParameterizedType(List::class.java, NovenaDay::class.java)
    )
    private val rosaryListAdapter = moshi.adapter<List<RosaryMystery>>(
        Types.newParameterizedType(List::class.java, RosaryMystery::class.java)
    )

    private val supplementaryPrayers = MutableStateFlow<List<Prayer>>(emptyList())
    private val relevanceEngine = PrayerRelevanceEngine()

    private fun hydrateCachedSupplementaryIfEmpty() {
        if (supplementaryPrayers.value.isEmpty()) {
            val cached = openPrayerFeedService.loadCachedPrayers()
            if (cached.isNotEmpty()) {
                supplementaryPrayers.value = cached
            }
        }
    }

    override fun getAll(): Flow<List<Prayer>> = getAllPrayers()

    override fun getAllPrayers(): Flow<List<Prayer>> {
        return flow {
            prayerAssetSeeder.ensureSeeded()
            hydrateCachedSupplementaryIfEmpty()
            emitAll(
                combine(
                    prayerDao.getAllPrayers().map { entities -> entities.map { it.toDomain() } },
                    supplementaryPrayers,
                ) { local, remote ->
                    OpenPrayerFeedService.merge(local, remote)
                }
            )
        }
    }

    override fun getPrayersForSeason(season: LiturgicalSeason): Flow<List<Prayer>> {
        return flow {
            prayerAssetSeeder.ensureSeeded()
            emitAll(
                prayerDao.getPrayersForSeason(season.name).map { entities ->
                    entities.map { it.toDomain() }
                }
            )
        }
    }

    override suspend fun getPrayerById(id: String): Prayer? = withContext(ioDispatcher) {
        prayerAssetSeeder.ensureSeeded()
        hydrateCachedSupplementaryIfEmpty()
        val local = prayerDao.getPrayerById(id)?.toDomain()
        if (local != null) return@withContext local

        supplementaryPrayers.value.firstOrNull { it.id == id }?.let { return@withContext it }

        val fetched = openPrayerFeedService.fetchSupplementaryPrayers(forceRefresh = false)
        if (fetched.isNotEmpty()) {
            supplementaryPrayers.value = fetched
        }
        val match = fetched.firstOrNull { it.id == id }
        Timber.d("PrayerRepositoryImpl.getPrayerById('$id'): match=${match?.title ?: "null"}")
        match
    }

    override suspend fun getAllPrayersImmediate(includeSupplementary: Boolean): List<Prayer> = withContext(ioDispatcher) {
        prayerAssetSeeder.ensureSeeded()
        val local = prayerDao.getAllPrayers().first().map { it.toDomain() }
        if (!includeSupplementary) return@withContext local
        hydrateCachedSupplementaryIfEmpty()
        OpenPrayerFeedService.merge(local, supplementaryPrayers.value)
    }

    override suspend fun refreshSupplementaryPrayers(forceRefresh: Boolean): List<Prayer> = withContext(ioDispatcher) {
        prayerAssetSeeder.ensureSeeded()
        val fetched = openPrayerFeedService.fetchSupplementaryPrayers(forceRefresh = forceRefresh)
        supplementaryPrayers.value = fetched
        val local = prayerDao.getAllPrayers().first().map { it.toDomain() }
        OpenPrayerFeedService.merge(local, fetched)
    }

    override suspend fun buildUserReadingProfile(nowEpochMillis: Long): UserReadingProfile = withContext(ioDispatcher) {
        val booksById = ScriptureReferenceResolver.booksById

        val historySignals = readingHistoryDao.getRecentHistoryImmediate(limit = 60).mapNotNull { entry ->
            val bookName = booksById[entry.bookId]?.name ?: return@mapNotNull null
            ReadingHistorySignal(
                bookName = bookName,
                chapter = entry.chapter,
                verse = entry.lastVerse,
                timestampEpochMillis = entry.timestamp,
            )
        }

        val bookmarkSignals = bookmarkDao.getRecentBookmarksImmediate(limit = 25).mapNotNull { entry ->
            val bookName = booksById[entry.bookId]?.name ?: return@mapNotNull null
            val verseText = bibleDao.getExactVerse(entry.bookId, entry.chapter, entry.verse, "en")?.text
                ?: bibleDao.getExactVerse(entry.bookId, entry.chapter, entry.verse, "la")?.text
                ?: ""
            BookmarkSignal(
                bookName = bookName,
                chapter = entry.chapter,
                verse = entry.verse,
                verseText = verseText,
                createdAtEpochMillis = entry.createdAt,
            )
        }

        relevanceEngine.buildReadingProfile(
            history = historySignals,
            bookmarks = bookmarkSignals,
            nowEpochMillis = nowEpochMillis,
        )
    }

    private fun PrayerEntity.toDomain(): Prayer {
        val parsedSeason = seasonRecommendation?.takeIf { it.isNotBlank() }?.let { raw ->
            LiturgicalSeason.entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.displayName.equals(raw, ignoreCase = true)
            }
        }
        val themes = runCatching { stringListAdapter.fromJson(themesJson) }.getOrNull().orEmpty()
        val scriptureBooks = runCatching { stringListAdapter.fromJson(scriptureBooksJson) }.getOrNull().orEmpty()
        val novenaDays = runCatching { novenaListAdapter.fromJson(novenaDaysJson) }.getOrNull().orEmpty()
        val rosaryMysteries = runCatching { rosaryListAdapter.fromJson(rosaryMysteriesJson) }.getOrNull().orEmpty()

        return Prayer(
            id = id,
            title = title,
            category = PrayerCategory.fromSlug(category),
            text = text,
            latinText = latinText,
            seasonRecommendation = parsedSeason,
            themes = themes,
            scriptureBooks = scriptureBooks,
            novenaDays = novenaDays,
            rosaryMysteries = rosaryMysteries,
            feastMonth = feastMonth,
            feastDay = feastDay,
            source = source,
        )
    }
}
