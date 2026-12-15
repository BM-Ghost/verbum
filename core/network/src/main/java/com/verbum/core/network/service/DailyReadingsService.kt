package com.verbum.core.network.service

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.common.model.DailyCommentary
import com.verbum.core.common.model.MissalReadingItem
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.network.sync.ContentHash
import com.verbum.core.network.sync.ResourceSyncMetadata
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.SAXParserFactory

data class EvangelizoDayPayload(
    val dateKey: String,
    val liturgicalTitle: String?,
    val saint: String?,
    val readings: List<MissalReadingItem>,
    val commentary: DailyCommentary?,
    val contentSha256: String = computeCanonicalHash(
        dateKey = dateKey,
        liturgicalTitle = liturgicalTitle,
        saint = saint,
        readings = readings,
        commentary = commentary,
    ),
) {
    companion object {
        private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        private val adapter = moshi.adapter(EvangelizoDayPayload::class.java)

        fun computeCanonicalHash(
            dateKey: String,
            liturgicalTitle: String?,
            saint: String?,
            readings: List<MissalReadingItem>,
            commentary: DailyCommentary?,
        ): String {
            val sb = StringBuilder()
            sb.append(dateKey).append('|')
                .append(liturgicalTitle.orEmpty()).append('|')
                .append(saint.orEmpty())
            for (r in readings.sortedBy { it.type.sortOrder }) {
                sb.append('|').append(r.type.storageKey)
                    .append('|').append(r.reference)
                    .append('|').append(r.text)
            }
            if (commentary != null) {
                sb.append("|comment|").append(commentary.title)
                    .append('|').append(commentary.author.orEmpty())
                    .append('|').append(commentary.text)
            }
            return ContentHash.sha256Hex(sb.toString())
        }

        fun toJson(payload: EvangelizoDayPayload): String = adapter.toJson(payload)

        fun fromJson(rawJson: String): EvangelizoDayPayload? = runCatching {
            val parsed = adapter.fromJson(rawJson) ?: return null
            if (parsed.contentSha256.isBlank()) {
                parsed.copy(
                    contentSha256 = computeCanonicalHash(
                        dateKey = parsed.dateKey,
                        liturgicalTitle = parsed.liturgicalTitle,
                        saint = parsed.saint,
                        readings = parsed.readings,
                        commentary = parsed.commentary,
                    )
                )
            } else {
                parsed
            }
        }.getOrNull()
    }
}

sealed class DailyReadingsFetchResult {
    data class NotModified(val etag: String?, val lastModified: String?) : DailyReadingsFetchResult()
    data class Updated(
        val payload: EvangelizoDayPayload,
        val etag: String?,
        val lastModified: String?,
    ) : DailyReadingsFetchResult()
}

sealed class DailyReadingsServiceException(message: String) : Exception(message) {
    class DateOutOfRange : DailyReadingsServiceException("Live Mass readings are available within 30 days of today.")
    class NetworkError : DailyReadingsServiceException("Unable to reach the daily readings service. Check your connection and try again.")
    class ParsingFailed : DailyReadingsServiceException("Could not read today's Mass readings format.")
}

/**
 * Fetches real Catholic daily Mass readings (First Reading, Responsorial Psalm,
 * Second Reading on Sundays/Solemnities, Gospel, Saint, and Patristic Reflection)
 * over HTTPS from the Evangelizo Reader v2 XML endpoint with conditional delta checks
 * (`If-None-Match` / `If-Modified-Since` + canonical SHA-256 diff).
 */
@Singleton
class DailyReadingsService internal constructor(
    private val ioDispatcher: CoroutineDispatcher,
    private val client: OkHttpClient,
) {
    @Inject
    constructor(
        @Dispatcher(VerbumDispatcher.IO) ioDispatcher: CoroutineDispatcher,
    ) : this(
        ioDispatcher = ioDispatcher,
        client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build(),
    )

    suspend fun fetchReadings(date: LocalDate): EvangelizoDayPayload {
        return when (val result = fetchReadingsConditional(date, existingMetadata = null)) {
            is DailyReadingsFetchResult.Updated -> result.payload
            is DailyReadingsFetchResult.NotModified -> throw DailyReadingsServiceException.NetworkError()
        }
    }

    suspend fun fetchReadingsConditional(
        date: LocalDate,
        existingMetadata: ResourceSyncMetadata?,
    ): DailyReadingsFetchResult = withContext(ioDispatcher) {
        val dateKey = date.toString()
        val compactDate = dateKey.replace("-", "")
        val url = "https://feed.evangelizo.org/v2/reader.php?date=$compactDate&lang=AM&type=xml"

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/xml, text/xml")
            .get()

        existingMetadata?.etag?.takeIf { it.isNotBlank() }?.let {
            requestBuilder.header("If-None-Match", it)
        }
        existingMetadata?.lastModified?.takeIf { it.isNotBlank() }?.let {
            requestBuilder.header("If-Modified-Since", it)
        }

        val responsePair: Pair<ByteArray?, Pair<String?, String?>> = try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val newEtag = response.header("ETag") ?: existingMetadata?.etag
                val newLastMod = response.header("Last-Modified") ?: existingMetadata?.lastModified
                if (response.code == 304) {
                    return@withContext DailyReadingsFetchResult.NotModified(
                        etag = newEtag,
                        lastModified = newLastMod,
                    )
                }
                if (!response.isSuccessful) throw DailyReadingsServiceException.NetworkError()
                val bodyBytes = response.body?.bytes() ?: throw DailyReadingsServiceException.NetworkError()
                bodyBytes to (newEtag to newLastMod)
            }
        } catch (e: DailyReadingsServiceException) {
            throw e
        } catch (_: Exception) {
            throw DailyReadingsServiceException.NetworkError()
        }

        val bytes = responsePair.first ?: throw DailyReadingsServiceException.NetworkError()
        val (newEtag, newLastMod) = responsePair.second

        val prefix = String(bytes, 0, minOf(bytes.size, 256), Charsets.UTF_8)
        if (prefix.contains("<!DOCTYPE html", ignoreCase = true) || prefix.contains("<html", ignoreCase = true)) {
            throw DailyReadingsServiceException.DateOutOfRange()
        }

        val payload = parseXmlPayload(dateKey, bytes)
        if (existingMetadata != null && existingMetadata.contentSha256 == payload.contentSha256) {
            return@withContext DailyReadingsFetchResult.NotModified(
                etag = newEtag,
                lastModified = newLastMod,
            )
        }

        DailyReadingsFetchResult.Updated(
            payload = payload,
            etag = newEtag,
            lastModified = newLastMod,
        )
    }

    companion object {
        private val altPsalmRegex = Regex("""\(\d+\)""")
        private val chapterCommaVerseRegex = Regex("""(\d+),(\d+)""")
        private val periodBeforeDigitRegex = Regex("""\.(?=\d)""")
        private val brTagRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
        private val htmlTagRegex = Regex("""<[^>]+>""")
        private val multiNewlineRegex = Regex("""\n{3,}""")

        fun parseXmlPayload(dateKey: String, bytes: ByteArray): EvangelizoDayPayload {
            val fields = mutableMapOf<String, String>()
            val factory = SAXParserFactory.newInstance()
            val parser = factory.newSAXParser()

            val handler = object : DefaultHandler() {
                private var currentElement: String? = null
                private val buffer = StringBuilder()

                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    currentElement = qName?.ifBlank { localName } ?: localName
                    buffer.setLength(0)
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (currentElement != null) {
                        buffer.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    val name = qName?.ifBlank { localName } ?: localName
                    if (currentElement == name && name != null) {
                        val trimmed = buffer.toString().trim()
                        if (trimmed.isNotEmpty()) {
                            fields[name] = trimmed
                        }
                        currentElement = null
                        buffer.setLength(0)
                    }
                }
            }

            try {
                parser.parse(ByteArrayInputStream(bytes), handler)
            } catch (_: Exception) {
                throw DailyReadingsServiceException.ParsingFailed()
            }

            if (fields.isEmpty()) throw DailyReadingsServiceException.ParsingFailed()

            val liturgicalTitle = cleanText(fields["litugic_t"] ?: fields["liturgic_t"])
            val saint = cleanText(fields["saint"])
            val readings = mutableListOf<MissalReadingItem>()

            makeReading(
                dateKey = dateKey,
                type = MissalReadingType.FIRST_READING,
                shortRef = fields["reading_text1_st"],
                longRef = fields["reading_text1_lt"],
                body = fields["reading_text1"],
            )?.let { readings.add(it) }

            makeReading(
                dateKey = dateKey,
                type = MissalReadingType.PSALM,
                shortRef = fields["reading_text2_st"],
                longRef = fields["reading_text2_lt"],
                body = fields["reading_text2"],
            )?.let { readings.add(it) }

            makeReading(
                dateKey = dateKey,
                type = MissalReadingType.SECOND_READING,
                shortRef = fields["reading_text3_st"],
                longRef = fields["reading_text3_lt"],
                body = fields["reading_text3"],
            )?.let { readings.add(it) }

            makeReading(
                dateKey = dateKey,
                type = MissalReadingType.GOSPEL,
                shortRef = fields["reading_gospel_st"],
                longRef = fields["reading_gospel_lt"],
                body = fields["reading_gospel"],
            )?.let { readings.add(it) }

            val commentary = cleanBodyText(fields["comment"])?.let { body ->
                DailyCommentary(
                    title = cleanText(fields["comment_t"]) ?: "Daily Reflection",
                    author = cleanText(fields["comment_a"]),
                    source = cleanText(fields["comment_s"]),
                    text = body,
                )
            }

            return EvangelizoDayPayload(
                dateKey = dateKey,
                liturgicalTitle = liturgicalTitle,
                saint = saint,
                readings = readings,
                commentary = commentary,
            )
        }

        private fun makeReading(
            dateKey: String,
            type: MissalReadingType,
            shortRef: String?,
            longRef: String?,
            body: String?,
        ): MissalReadingItem? {
            val cleanedBody = cleanBodyText(body) ?: return null
            val rawRef = cleanText(shortRef) ?: cleanText(longRef) ?: type.displayName
            val formattedRef = formatReference(rawRef)
            val title = cleanText(longRef)?.let { formatReference(it) } ?: type.displayName
            return MissalReadingItem(
                id = "${dateKey}_${type.storageKey}",
                type = type,
                title = title,
                reference = formattedRef,
                text = cleanedBody,
            )
        }

        fun formatReference(raw: String): String {
            var ref = raw.trim()
            while (ref.endsWith(".")) {
                ref = ref.dropLast(1)
            }
            ref = ref.replace(altPsalmRegex, "")
            ref = ref.replace(chapterCommaVerseRegex, "$1:$2")
            ref = ref.replace(periodBeforeDigitRegex, ", ")
            return ref.trim()
        }

        private fun cleanText(raw: String?): String? {
            if (raw == null) return null
            val trimmed = raw
                .replace("\u00A0", " ")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .trim()
            return trimmed.takeIf { it.isNotEmpty() }
        }

        private fun cleanBodyText(raw: String?): String? {
            if (raw == null) return null
            val normalized = raw
                .replace("\u00A0", " ")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replace(brTagRegex, "\n")
                .replace(htmlTagRegex, "")
                .replace(multiNewlineRegex, "\n\n")
                .trim()
            return normalized.takeIf { it.isNotEmpty() }
        }
    }
}
