package com.verbum.feature.prayer.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.network.sync.ConditionalFetchOutcome
import com.verbum.core.network.sync.ConditionalHTTPFetcher
import com.verbum.core.network.sync.ContentHash
import com.verbum.core.network.sync.OfflineStoragePaths
import com.verbum.core.network.sync.SyncMetadataStore
import com.verbum.feature.prayer.domain.model.NovenaDay
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class OpenPrayerFeedSource(
    val id: String,
    val displayName: String,
    val url: String,
    val format: FeedFormat,
) {
    enum class FeedFormat {
        OPEN_PRAYERS,
        CODEX_COMMUNION,
        GENERIC_CATALOG,
    }
}

/**
 * Offline-first client that aggregates supplementary Catholic prayers and novenas
 * from open-source JSON feeds (`erickouassi/openPrayers` and `codexcommunion/prayer-collection`),
 * stores them durably in `filesDir/verbum_offline_cache/open_prayer_feeds/` (never evicted or
 * discarded offline), and performs conditional delta sync (`If-None-Match` / `If-Modified-Since`
 * + SHA-256 diff) at most every 30 days so unchanged feeds are never overwritten.
 */
@Singleton
class OpenPrayerFeedService internal constructor(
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
        storageDirectory = OfflineStoragePaths.persistentDirectory(context, "open_prayer_feeds"),
        legacyCacheDirectory = OfflineStoragePaths.legacyCacheDirectory(context, "OpenPrayerFeeds"),
        metadataStore = metadataStore,
        ioDispatcher = ioDispatcher,
        client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build(),
    )

    private val mutex = Mutex()
    @Volatile
    private var memoryCache: List<Prayer>? = null

    /**
     * Loads any already-cached open-source prayers from durable disk storage
     * without touching the network.
     */
    fun loadCachedPrayers(sources: List<OpenPrayerFeedSource> = defaultSources): List<Prayer> {
        memoryCache?.let { return it }
        val aggregated = mutableListOf<Prayer>()
        for (source in sources) {
            loadPersistentText(source.id)?.let { raw ->
                aggregated.addAll(parse(raw, source))
            }
        }
        val deduped = deduplicate(aggregated)
        if (deduped.isNotEmpty()) {
            memoryCache = deduped
        }
        return deduped
    }

    suspend fun fetchSupplementaryPrayers(
        sources: List<OpenPrayerFeedSource> = defaultSources,
        forceRefresh: Boolean = false,
    ): List<Prayer> = withContext(ioDispatcher) {
        val anyDue = if (forceRefresh) {
            true
        } else {
            sources.any { source ->
                val meta = metadataStore.metadata(metadataKey(source.id))
                meta == null || meta.needsOnlineCheck(UPDATE_CHECK_INTERVAL_MILLIS)
            }
        }

        if (!anyDue) {
            memoryCache?.let { return@withContext it }
        }

        mutex.withLock {
            val aggregated = mutableListOf<Prayer>()
            for (source in sources) {
                aggregated.addAll(loadSource(source, forceRefresh))
            }
            val deduped = deduplicate(aggregated)
            if (deduped.isNotEmpty()) {
                memoryCache = deduped
            }
            deduped
        }
    }

    private suspend fun loadSource(source: OpenPrayerFeedSource, forceRefresh: Boolean): List<Prayer> {
        val metaKey = metadataKey(source.id)
        val cachedRaw = loadPersistentText(source.id)
        val cachedPrayers = cachedRaw?.let { parse(it, source) }.orEmpty()

        var meta = metadataStore.metadata(metaKey)
        if (meta == null && cachedRaw != null) {
            val baselineSha = ContentHash.sha256Hex(cachedRaw)
            val fileTime = cacheFile(source.id).takeIf { it.exists() }?.lastModified()
                ?: System.currentTimeMillis()
            metadataStore.recordUpdated(metaKey, sha256 = baselineSha, nowMillis = fileTime)
            meta = metadataStore.metadata(metaKey)
        }

        val checkDue = forceRefresh ||
            cachedPrayers.isEmpty() ||
            (meta?.needsOnlineCheck(UPDATE_CHECK_INTERVAL_MILLIS) ?: true)

        if (!checkDue && cachedPrayers.isNotEmpty()) {
            return cachedPrayers
        }

        return when (
            val outcome = ConditionalHTTPFetcher.fetch(
                url = source.url,
                accept = "application/json",
                existingMetadata = meta,
                client = client,
            )
        ) {
            is ConditionalFetchOutcome.NotModified -> {
                metadataStore.recordCheckedUnchanged(metaKey, outcome.etag, outcome.lastModified)
                cachedPrayers
            }

            is ConditionalFetchOutcome.Updated -> {
                val body = outcome.bytes.toString(Charsets.UTF_8)
                val parsed = parse(body, source)
                if (parsed.isNotEmpty()) {
                    saveToDisk(body, source.id)
                    metadataStore.recordUpdated(
                        key = metaKey,
                        sha256 = outcome.sha256,
                        etag = outcome.etag,
                        lastModified = outcome.lastModified,
                    )
                    parsed
                } else {
                    cachedPrayers
                }
            }

            is ConditionalFetchOutcome.Unavailable -> {
                // Keep cached prayers indefinitely when offline — never discard!
                cachedPrayers
            }
        }
    }

    private fun metadataKey(sourceId: String): String = "prayer_feed_$sourceId"

    private fun cacheFile(sourceId: String): File = File(storageDirectory, "$sourceId.json")

    private fun loadPersistentText(sourceId: String): String? {
        val durable = cacheFile(sourceId)
        if (durable.exists()) {
            return runCatching { durable.readText() }.getOrNull()
        }
        val legacy = legacyCacheDirectory?.let { File(it, "$sourceId.json") }
        if (legacy != null && legacy.exists()) {
            val content = runCatching { legacy.readText() }.getOrNull()
            if (content != null) {
                saveToDisk(content, sourceId)
                return content
            }
        }
        return null
    }

    private fun saveToDisk(data: String, sourceId: String) {
        runCatching {
            OfflineStoragePaths.atomicWriteText(cacheFile(sourceId), data)
        }
    }

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MILLIS = 30L * 24L * 60L * 60L * 1000L
        private val moshi: Moshi = Moshi.Builder().build()
        private val anyAdapter = moshi.adapter(Any::class.java)
        private val parenRegex = Regex("""\([^)]*\)""")
        private val whitespaceRegex = Regex("""\s+""")
        private val underscoreCollapseRegex = Regex("""_+""")

        val defaultSources: List<OpenPrayerFeedSource> = listOf(
            OpenPrayerFeedSource(
                id = "openprayers_basic",
                displayName = "openPrayers",
                url = "https://erickouassi.github.io/openPrayers/basic_prayers.json",
                format = OpenPrayerFeedSource.FeedFormat.OPEN_PRAYERS,
            ),
            OpenPrayerFeedSource(
                id = "openprayers_stations",
                displayName = "openPrayers",
                url = "https://erickouassi.github.io/openPrayers/stations_of_the_cross.json",
                format = OpenPrayerFeedSource.FeedFormat.OPEN_PRAYERS,
            ),
            OpenPrayerFeedSource(
                id = "codex_communion",
                displayName = "Codex Communion",
                url = "https://raw.githubusercontent.com/codexcommunion/prayer-collection/main/lib/prayer-index.json",
                format = OpenPrayerFeedSource.FeedFormat.CODEX_COMMUNION,
            ),
        )

        fun parse(rawJson: String, source: OpenPrayerFeedSource): List<Prayer> {
            val root = runCatching { anyAdapter.fromJson(rawJson) }.getOrNull() ?: return emptyList()
            return when (source.format) {
                OpenPrayerFeedSource.FeedFormat.CODEX_COMMUNION ->
                    parseCodexCommunion(root, source.displayName)
                OpenPrayerFeedSource.FeedFormat.OPEN_PRAYERS ->
                    parseOpenPrayers(root, source.id, source.displayName)
                OpenPrayerFeedSource.FeedFormat.GENERIC_CATALOG ->
                    parseOpenPrayers(root, source.id, source.displayName)
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun parseCodexCommunion(root: Any, sourceName: String): List<Prayer> {
            val items: List<Map<String, Any?>> = when (root) {
                is List<*> -> root.mapNotNull { it as? Map<String, Any?> }
                is Map<*, *> -> {
                    val map = root as Map<String, Any?>
                    val prayers = map["prayers"] as? List<*>
                    if (prayers != null) {
                        prayers.mapNotNull { it as? Map<String, Any?> }
                    } else {
                        map.values.mapNotNull { it as? Map<String, Any?> }
                    }
                }
                else -> return emptyList()
            }

            val result = mutableListOf<Prayer>()
            for (item in items) {
                val metadata = (item["metadata"] as? Map<String, Any?>) ?: item
                val rawTitle = stringValue(metadata["title"] ?: metadata["name"]) ?: continue

                val translations = item["translations"] as? Map<String, Any?>
                val englishText = extractTranslationText(translations?.get("en"))
                    ?: stringValue(item["text"] ?: item["prayer"])
                if (englishText == null || englishText.length < 20) continue

                val latinText = extractTranslationText(translations?.get("la"))
                val idBase = stringValue(metadata["id"]) ?: slugify(rawTitle)
                val primaryCategory = stringValue(metadata["primary_category"] ?: metadata["category"]) ?: "devotion"
                val labels = (metadata["labels"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

                val category = mapCategory(primaryCategory, labels, rawTitle)
                val inferredThemes = inferThemes(rawTitle, englishText, labels)

                result.add(
                    Prayer(
                        id = "ext_codex_$idBase",
                        title = rawTitle,
                        category = category,
                        text = englishText,
                        latinText = latinText,
                        seasonRecommendation = inferSeason(labels, rawTitle, englishText),
                        themes = inferredThemes,
                        scriptureBooks = emptyList(),
                        novenaDays = emptyList(),
                        source = sourceName,
                    )
                )
            }
            return result
        }

        fun parseOpenPrayers(root: Any, sourceId: String, sourceName: String): List<Prayer> {
            if (sourceId.contains("stations")) {
                parseStationsOfTheCross(root, sourceName)?.let { return listOf(it) }
            }

            val entries = extractEntryDictionaries(root)
            val prayers = mutableListOf<Prayer>()

            entries.forEachIndexed { index, entry ->
                val title = stringValue(entry["title"] ?: entry["name"] ?: entry["prayer_name"]) ?: return@forEachIndexed
                val body = extractBodyText(entry) ?: return@forEachIndexed
                if (body.length < 20) return@forEachIndexed

                val latin = stringValue(entry["latin"] ?: entry["latinText"] ?: entry["latin_text"])
                val rawCategory = stringValue(entry["category"] ?: entry["type"]) ?: "devotion"
                val idSlug = stringValue(entry["id"]) ?: slugify(title)
                val novenaDays = parseNovenaDays(entry["novenaDays"] ?: entry["days"])
                val category = if (novenaDays.isEmpty()) {
                    mapCategory(rawCategory, emptyList(), title)
                } else {
                    PrayerCategory.NOVENA
                }

                prayers.add(
                    Prayer(
                        id = "ext_${sourceId}_${idSlug.ifEmpty { "$index" }}",
                        title = title,
                        category = category,
                        text = body,
                        latinText = latin,
                        seasonRecommendation = inferSeason(emptyList(), title, body),
                        themes = inferThemes(title, body, emptyList()),
                        scriptureBooks = emptyList(),
                        novenaDays = novenaDays,
                        source = sourceName,
                    )
                )
            }
            return prayers
        }

        fun merge(local: List<Prayer>, remote: List<Prayer>): List<Prayer> {
            val seenTitles = local.map { normalizedTitleKey(it.title) }.toMutableSet()
            val seenIds = local.map { it.id }.toMutableSet()
            val merged = local.toMutableList()

            for (prayer in remote) {
                val key = normalizedTitleKey(prayer.title)
                if (key.isEmpty() || key in seenTitles || prayer.id in seenIds) continue
                seenTitles.add(key)
                seenIds.add(prayer.id)
                merged.add(prayer)
            }
            return merged
        }

        fun normalizedTitleKey(title: String): String {
            val stripped = title.replace(parenRegex, "").lowercase()
            val filtered = buildString {
                for (ch in stripped) {
                    if (ch.isLetterOrDigit() || ch == ' ') append(ch)
                }
            }
            return filtered.replace(whitespaceRegex, " ").trim()
        }

        private fun deduplicate(prayers: List<Prayer>): List<Prayer> = merge(emptyList(), prayers)

        private fun parseStationsOfTheCross(root: Any, sourceName: String): Prayer? {
            val entries = extractEntryDictionaries(root)
            if (entries.size < 12) return null

            val sections = mutableListOf<String>()
            entries.forEachIndexed { idx, entry ->
                val stationTitle = stringValue(entry["title"] ?: entry["station"] ?: entry["name"]) ?: "Station ${idx + 1}"
                val body = extractBodyText(entry).orEmpty()
                if (body.isNotEmpty()) {
                    sections.add("$stationTitle\n$body")
                }
            }
            if (sections.size < 12) return null

            return Prayer(
                id = "ext_openprayers_stations_of_the_cross",
                title = "Stations of the Cross",
                category = PrayerCategory.DEVOTION,
                text = sections.joinToString("\n\n"),
                latinText = null,
                seasonRecommendation = LiturgicalSeason.LENT,
                themes = listOf("repentance_lent", "suffering_perseverance", "mercy_forgiveness"),
                scriptureBooks = listOf("Matthew", "Mark", "Luke", "John", "Isaiah"),
                novenaDays = emptyList(),
                source = sourceName,
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun extractEntryDictionaries(root: Any): List<Map<String, Any?>> {
            if (root is List<*>) {
                return root.mapNotNull { it as? Map<String, Any?> }
            }
            if (root is Map<*, *>) {
                val map = root as Map<String, Any?>
                for (key in listOf("prayers", "novenas", "stations", "data", "items")) {
                    val list = map[key] as? List<*>
                    if (list != null) return list.mapNotNull { it as? Map<String, Any?> }
                }
                val collected = mutableListOf<Map<String, Any?>>()
                for ((key, value) in map) {
                    when (value) {
                        is Map<*, *> -> {
                            val sub = (value as Map<String, Any?>).toMutableMap()
                            if (sub["title"] == null && sub["name"] == null) {
                                sub["title"] = key.replace("_", " ").split(" ")
                                    .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                            }
                            collected.add(sub)
                        }
                        is String -> if (value.length >= 20) {
                            collected.add(
                                mapOf(
                                    "id" to slugify(key),
                                    "title" to key.replace("_", " ").split(" ")
                                        .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
                                    "text" to value,
                                )
                            )
                        }
                    }
                }
                return collected
            }
            return emptyList()
        }

        private fun extractBodyText(entry: Map<String, Any?>): String? {
            for (key in listOf("text", "prayer", "body", "content", "description", "meditation")) {
                val value = entry[key]
                stringValue(value)?.let { return it }
                if (value is List<*>) {
                    val joined = value.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                        .joinToString("\n\n")
                    if (joined.isNotEmpty()) return joined
                }
            }
            return null
        }

        @Suppress("UNCHECKED_CAST")
        private fun extractTranslationText(raw: Any?): String? {
            val map = raw as? Map<String, Any?> ?: return null
            stringValue(map["text"])?.let { return it }
            val parts = map["content"] as? List<*> ?: return null
            val texts = parts.mapNotNull { part ->
                val partMap = part as? Map<String, Any?> ?: return@mapNotNull null
                stringValue(partMap["text"] ?: partMap["value"])
            }
            val joined = texts.joinToString("\n\n")
            return joined.takeIf { it.isNotEmpty() }
        }

        @Suppress("UNCHECKED_CAST")
        private fun parseNovenaDays(raw: Any?): List<NovenaDay> {
            val list = raw as? List<*> ?: return emptyList()
            val days = mutableListOf<NovenaDay>()
            list.forEachIndexed { idx, item ->
                val map = item as? Map<String, Any?> ?: return@forEachIndexed
                val dayNum = (map["dayNumber"] as? Number)?.toInt()
                    ?: (map["day"] as? Number)?.toInt()
                    ?: (idx + 1)
                val title = stringValue(map["title"]) ?: "Day $dayNum"
                val intention = stringValue(map["intention"]).orEmpty()
                val prayerText = stringValue(map["prayerText"] ?: map["text"] ?: map["prayer"]) ?: return@forEachIndexed
                val ref = stringValue(map["scriptureRef"] ?: map["scripture"])
                days.add(NovenaDay(dayNum, title, intention, prayerText, ref))
            }
            return days.sortedBy { it.dayNumber }
        }

        private fun mapCategory(primary: String, labels: List<String>, title: String): PrayerCategory {
            val combined = (listOf(primary, title) + labels).joinToString(" ").lowercase()
            return when {
                combined.contains("novena") -> PrayerCategory.NOVENA
                combined.contains("rosary") -> PrayerCategory.ROSARY
                combined.contains("morning") || combined.contains("lauds") -> PrayerCategory.MORNING
                combined.contains("evening") || combined.contains("night") ||
                    combined.contains("compline") || combined.contains("vespers") -> PrayerCategory.EVENING
                combined.contains("saint") || combined.contains("st.") ||
                    combined.contains("archangel") -> PrayerCategory.SAINTS
                else -> PrayerCategory.DEVOTION
            }
        }

        private fun inferSeason(labels: List<String>, title: String, text: String): LiturgicalSeason? {
            val combined = (listOf(title, text) + labels).joinToString(" ").lowercase()
            return when {
                combined.contains("advent") || combined.contains("emmanuel") -> LiturgicalSeason.ADVENT
                combined.contains("christmas") || combined.contains("nativity") ||
                    combined.contains("bethlehem") -> LiturgicalSeason.CHRISTMAS
                combined.contains("lent") || combined.contains("stations of the cross") ||
                    combined.contains("passion") -> LiturgicalSeason.LENT
                combined.contains("easter") || combined.contains("resurrection") ||
                    combined.contains("alleluia") -> LiturgicalSeason.EASTER
                combined.contains("pentecost") || combined.contains("veni sancte") -> LiturgicalSeason.PENTECOST
                else -> null
            }
        }

        private fun inferThemes(title: String, text: String, labels: List<String>): List<String> {
            val combined = (listOf(title, text) + labels).joinToString(" ").lowercase()
            val probes = listOf(
                "marian" to listOf("mary", "virgin", "mother of god", "magnificat", "rosary"),
                "mercy_forgiveness" to listOf("mercy", "forgive", "pardon", "sinner", "contrition"),
                "repentance_lent" to listOf("cross", "passion", "crucified", "penance", "repent"),
                "holy_spirit" to listOf("holy spirit", "holy ghost", "pentecost", "paraclete"),
                "eucharist_worship" to listOf("eucharist", "communion", "body and blood", "altar", "praise"),
                "trust_surrender" to listOf("trust", "peace", "shepherd", "thy will", "refuge"),
                "spiritual_warfare" to listOf("devil", "satan", "evil", "angel", "defend", "temptation"),
                "charity_service" to listOf("charity", "neighbor", "love", "poor", "humble"),
            )
            return probes.filter { (_, words) -> words.any { combined.contains(it) } }.map { it.first }
        }

        private fun stringValue(raw: Any?): String? = (raw as? String)?.trim()?.takeIf { it.isNotEmpty() }

        private fun slugify(input: String): String {
            val lowered = input.lowercase()
            val mapped = buildString {
                for (ch in lowered) {
                    append(if (ch.isLetterOrDigit()) ch else '_')
                }
            }
            return mapped.replace(underscoreCollapseRegex, "_").trim('_')
        }
    }
}
