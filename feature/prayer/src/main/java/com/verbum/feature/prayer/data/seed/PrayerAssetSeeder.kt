package com.verbum.feature.prayer.data.seed

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.common.preferences.BootstrapPreferences
import com.verbum.core.database.dao.PrayerDao
import com.verbum.core.database.entity.PrayerEntity
import com.verbum.core.network.sync.ContentHash
import com.verbum.core.network.sync.SyncMetadataStore
import com.verbum.feature.prayer.domain.model.NovenaDay
import com.verbum.feature.prayer.domain.model.RosaryMystery
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

internal data class PrayerSeedEnvelopeDto(
    val version: Int = 1,
    val prayers: List<PrayerSeedDto> = emptyList(),
)

internal data class PrayerSeedDto(
    val id: String,
    val title: String,
    val category: String,
    val text: String,
    val latinText: String? = null,
    val seasonRecommendation: String? = null,
    val orderIndex: Int? = null,
    val themes: List<String>? = null,
    val scriptureBooks: List<String>? = null,
    val novenaDays: List<NovenaDay>? = null,
    val rosaryMysteries: List<RosaryMystery>? = null,
    val feastMonth: Int? = null,
    val feastDay: Int? = null,
    val source: String? = null,
)

@Singleton
class PrayerAssetSeeder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prayerDao: PrayerDao,
    private val bootstrapPreferences: BootstrapPreferences,
    private val metadataStore: SyncMetadataStore,
    @Dispatcher(VerbumDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    private val seedMutex = Mutex()
    @Volatile
    private var hasVerifiedInProcess = false

    suspend fun ensureSeeded() = withContext(ioDispatcher) {
        if (hasVerifiedInProcess) return@withContext
        seedMutex.withLock {
            if (hasVerifiedInProcess) return@withLock
            val prayerCount = prayerDao.countPrayers()
            val storedAssetVersion = bootstrapPreferences.getPrayersAssetVersion()

            val rawJson = context.assets.open("prayers/prayers.json").bufferedReader().use { it.readText() }
            val currentSha = ContentHash.sha256Hex(rawJson)
            val storedMeta = metadataStore.metadata(BUNDLED_PRAYERS_META_KEY)

            if (storedAssetVersion >= CURRENT_PRAYERS_ASSET_VERSION && prayerCount > 0) {
                if (storedMeta == null) {
                    // Record baseline SHA-256 without overwriting existing rows
                    metadataStore.recordUpdated(BUNDLED_PRAYERS_META_KEY, sha256 = currentSha)
                    hasVerifiedInProcess = true
                    return@withLock
                }
                if (storedMeta.contentSha256 == currentSha) {
                    hasVerifiedInProcess = true
                    return@withLock
                }
            }

            val items = parseSeedJson(rawJson)
            val entities = items.mapIndexed { index, item ->
                PrayerEntity(
                    id = item.id,
                    title = item.title,
                    category = item.category,
                    text = item.text,
                    latinText = item.latinText?.takeIf { it.isNotBlank() },
                    seasonRecommendation = item.seasonRecommendation?.takeIf { it.isNotBlank() },
                    orderIndex = item.orderIndex ?: index,
                    themesJson = stringListAdapter.toJson(item.themes.orEmpty()),
                    scriptureBooksJson = stringListAdapter.toJson(item.scriptureBooks.orEmpty()),
                    novenaDaysJson = novenaListAdapter.toJson(item.novenaDays.orEmpty()),
                    rosaryMysteriesJson = rosaryListAdapter.toJson(item.rosaryMysteries.orEmpty()),
                    feastMonth = item.feastMonth,
                    feastDay = item.feastDay,
                    source = item.source?.takeIf { it.isNotBlank() } ?: "Traditional",
                )
            }

            if (entities.isNotEmpty()) {
                prayerDao.deletePrayersNotIn(entities.map { it.id })
                prayerDao.insertPrayers(entities)
                bootstrapPreferences.markPrayersPreloaded()
                bootstrapPreferences.setPrayersAssetVersion(CURRENT_PRAYERS_ASSET_VERSION)
                metadataStore.recordUpdated(BUNDLED_PRAYERS_META_KEY, sha256 = currentSha)
            }
            hasVerifiedInProcess = true
        }
    }

    companion object {
        // Increment when bundled prayers.json changes (v5: 60 prayers, 9 novenas, 4 Scriptural Rosaries)
        const val CURRENT_PRAYERS_ASSET_VERSION = 5
        private const val BUNDLED_PRAYERS_META_KEY = "bundled_prayers_json"

        private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        private val envelopeAdapter = moshi.adapter(PrayerSeedEnvelopeDto::class.java)
        private val listAdapter = moshi.adapter<List<PrayerSeedDto>>(
            Types.newParameterizedType(List::class.java, PrayerSeedDto::class.java)
        )
        private val stringListAdapter = moshi.adapter<List<String>>(
            Types.newParameterizedType(List::class.java, String::class.java)
        )
        private val novenaListAdapter = moshi.adapter<List<NovenaDay>>(
            Types.newParameterizedType(List::class.java, NovenaDay::class.java)
        )
        private val rosaryListAdapter = moshi.adapter<List<RosaryMystery>>(
            Types.newParameterizedType(List::class.java, RosaryMystery::class.java)
        )

        internal fun parseSeedJson(rawJson: String): List<PrayerSeedDto> {
            val trimmed = rawJson.trimStart()
            return if (trimmed.startsWith("{")) {
                envelopeAdapter.fromJson(trimmed)?.prayers.orEmpty()
            } else {
                listAdapter.fromJson(trimmed).orEmpty()
            }
        }
    }
}
