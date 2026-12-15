package com.verbum.core.network.sync

import com.verbum.core.network.service.DailyReadingsFetchResult
import com.verbum.core.network.service.DailyReadingsService
import com.verbum.core.network.service.EvangelizoDayPayload
import com.verbum.core.network.service.LiturgicalCalendarService
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.time.LocalDate

class OfflineSyncStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun contentHashIsDeterministic() {
        val h1 = ContentHash.sha256Hex("hello world")
        val h2 = ContentHash.sha256Hex("hello world")
        assertEquals(h1, h2)
        assertEquals("b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9", h1)
        assertNotEquals(h1, ContentHash.sha256Hex("hello world!"))
    }

    @Test
    fun syncMetadataStorePersistsAcrossInstancesAndRespects30DayInterval() = runTest {
        val dir = tempFolder.newFolder("meta")
        val store1 = SyncMetadataStore(dir)
        val t0 = 1_700_000_000_000L

        store1.recordUpdated(
            key = "litcal_us_2026",
            sha256 = "abc123",
            etag = "\"v1\"",
            lastModified = "Mon, 01 Jan 2026 00:00:00 GMT",
            nowMillis = t0,
        )

        val store2 = SyncMetadataStore(dir)
        val loaded = store2.metadata("litcal_us_2026")!!
        assertEquals("abc123", loaded.contentSha256)
        assertEquals("\"v1\"", loaded.etag)

        val thirtyDays = 30L * 24L * 60L * 60L * 1000L
        assertFalse(loaded.needsOnlineCheck(thirtyDays, nowMillis = t0 + 29L * 86_400_000L))
        assertTrue(loaded.needsOnlineCheck(thirtyDays, nowMillis = t0 + 31L * 86_400_000L))

        val t1 = t0 + 31L * 86_400_000L
        store2.recordCheckedUnchanged("litcal_us_2026", etag = "\"v1\"", nowMillis = t1)
        val updated = store2.metadata("litcal_us_2026")!!
        assertEquals(t0, updated.lastUpdatedAtMillis)
        assertEquals(t1, updated.lastCheckedAtMillis)
        assertFalse(updated.needsOnlineCheck(thirtyDays, nowMillis = t1 + 10L * 86_400_000L))
    }

    @Test
    fun conditionalFetcherHandles304IdenticalChangedAndOffline() {
        val initialBytes = "{\"version\":1}".toByteArray(Charsets.UTF_8)
        val initialSha = ContentHash.sha256Hex(initialBytes)
        val meta = ResourceSyncMetadata(
            etag = "\"etag-1\"",
            lastModified = "Tue, 02 Jan 2026 00:00:00 GMT",
            contentSha256 = initialSha,
            lastCheckedAtMillis = 1000L,
            lastUpdatedAtMillis = 1000L,
        )

        // 1. HTTP 304 -> NotModified
        var capturedIfNoneMatch: String? = null
        var capturedIfModSince: String? = null
        val client304 = stubClient { req ->
            capturedIfNoneMatch = req.header("If-None-Match")
            capturedIfModSince = req.header("If-Modified-Since")
            response(req, 304, "", mapOf("ETag" to "\"etag-1\""))
        }
        val outcome304 = ConditionalHTTPFetcher.fetch(
            url = "https://example.org/resource.json",
            accept = "application/json",
            existingMetadata = meta,
            client = client304,
        )
        assertTrue(outcome304 is ConditionalFetchOutcome.NotModified)
        assertEquals("\"etag-1\"", capturedIfNoneMatch)
        assertEquals("Tue, 02 Jan 2026 00:00:00 GMT", capturedIfModSince)

        // 2. HTTP 200 with identical bytes -> NotModified (no overwrite!)
        val clientSame = stubClient { req ->
            response(req, 200, "{\"version\":1}", mapOf("ETag" to "\"etag-1b\""))
        }
        val outcomeSame = ConditionalHTTPFetcher.fetch(
            url = "https://example.org/resource.json",
            accept = "application/json",
            existingMetadata = meta,
            client = clientSame,
        )
        assertTrue(outcomeSame is ConditionalFetchOutcome.NotModified)
        assertEquals("\"etag-1b\"", (outcomeSame as ConditionalFetchOutcome.NotModified).etag)

        // 3. HTTP 200 with changed bytes -> Updated
        val clientChanged = stubClient { req ->
            response(req, 200, "{\"version\":2}", mapOf("ETag" to "\"etag-2\""))
        }
        val outcomeChanged = ConditionalHTTPFetcher.fetch(
            url = "https://example.org/resource.json",
            accept = "application/json",
            existingMetadata = meta,
            client = clientChanged,
        )
        assertTrue(outcomeChanged is ConditionalFetchOutcome.Updated)
        assertEquals(ContentHash.sha256Hex("{\"version\":2}"), (outcomeChanged as ConditionalFetchOutcome.Updated).sha256)

        // 4. Offline IOException -> Unavailable
        val clientOffline = stubClient { throw IOException("Offline") }
        val outcomeOffline = ConditionalHTTPFetcher.fetch(
            url = "https://example.org/resource.json",
            accept = "application/json",
            existingMetadata = meta,
            client = clientOffline,
        )
        assertTrue(outcomeOffline is ConditionalFetchOutcome.Unavailable)
    }

    @Test
    fun liturgicalCalendarSurvivesOfflineOver30DaysAndSkipsOverwriteOn304() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val calDir = tempFolder.newFolder("litcal")
        val metaStore = SyncMetadataStore(tempFolder.newFolder("cal_meta"))
        val yearJson = """
            {
              "litcal": [
                {
                  "event_key": "StBenedict",
                  "event_idx": 1,
                  "name": "Saint Benedict, Abbot",
                  "color": ["white"],
                  "grade": 3,
                  "type": "fixed",
                  "date": "2026-07-11T00:00:00+00:00",
                  "liturgical_season": "ORDINARY_TIME"
                }
              ]
            }
        """.trimIndent()

        var mode = "online_v1"
        var networkCalls = 0
        val client = stubClient { req ->
            networkCalls++
            when (mode) {
                "online_v1" -> response(req, 200, yearJson, mapOf("ETag" to "\"cal-v1\""))
                "not_modified" -> response(req, 304, "", mapOf("ETag" to "\"cal-v1\""))
                else -> throw IOException("Offline")
            }
        }

        val service = LiturgicalCalendarService(
            storageDirectory = calDir,
            legacyCacheDirectory = null,
            metadataStore = metaStore,
            ioDispatcher = dispatcher,
            client = client,
        )

        // 1. Initial online fetch caches year durably
        val year1 = service.calendarForYear(2026)
        assertEquals("Saint Benedict, Abbot", year1["2026-07-11"]?.celebration)
        assertEquals(1, networkCalls)

        // 2. Backdate metadata to 45 days ago and go offline -> MUST STILL serve cached year!
        val fortyFiveDaysAgo = System.currentTimeMillis() - 45L * 86_400_000L
        metaStore.recordUpdated(
            key = "litcal_us_2026",
            sha256 = ContentHash.sha256Hex(yearJson),
            etag = "\"cal-v1\"",
            nowMillis = fortyFiveDaysAgo,
        )
        mode = "offline"
        val serviceOffline = LiturgicalCalendarService(
            storageDirectory = calDir,
            legacyCacheDirectory = null,
            metadataStore = metaStore,
            ioDispatcher = dispatcher,
            client = client,
        )
        val offlineYear = serviceOffline.calendarForYear(2026)
        assertEquals("Saint Benedict, Abbot", offlineYear["2026-07-11"]?.celebration)

        // 3. Back online with 304 -> keeps existing file intact without rewriting
        val diskFile = java.io.File(calDir, "litcal_us_2026.json")
        val modBefore = diskFile.lastModified()
        mode = "not_modified"
        val after304 = serviceOffline.calendarForYear(2026, forceRefresh = true)
        assertEquals("Saint Benedict, Abbot", after304["2026-07-11"]?.celebration)
        assertEquals(modBefore, diskFile.lastModified())
    }

    @Test
    fun dailyReadingsConditionalDetectsUnchangedAndChangedXmlAndRoundTripsJson() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val xmlV1 = sampleEvangelizoXml("Initial Gospel text.")
        val xmlV2 = sampleEvangelizoXml("Updated Gospel text v2.")

        var currentXml = xmlV1
        val client = stubClient { req ->
            response(req, 200, currentXml, mapOf("ETag" to "\"ev-1\""), "application/xml")
        }
        val service = DailyReadingsService(ioDispatcher = dispatcher, client = client)
        val date = LocalDate.of(2026, 7, 11)

        val first = service.fetchReadingsConditional(date, existingMetadata = null)
        assertTrue(first is DailyReadingsFetchResult.Updated)
        val payload1 = (first as DailyReadingsFetchResult.Updated).payload
        assertEquals(3, payload1.readings.size)
        assertEquals("Saint Augustine", payload1.commentary?.author)

        // JSON roundtrip preserves full readings + commentary + canonical SHA-256
        val roundTripped = EvangelizoDayPayload.fromJson(EvangelizoDayPayload.toJson(payload1))!!
        assertEquals(payload1.contentSha256, roundTripped.contentSha256)
        assertEquals(payload1.commentary?.text, roundTripped.commentary?.text)

        // Identical XML -> NotModified (no overwrite!)
        val meta1 = ResourceSyncMetadata(
            etag = "\"ev-1\"",
            contentSha256 = payload1.contentSha256,
            lastCheckedAtMillis = 1000L,
            lastUpdatedAtMillis = 1000L,
        )
        val unchanged = service.fetchReadingsConditional(date, existingMetadata = meta1)
        assertTrue(unchanged is DailyReadingsFetchResult.NotModified)

        // Changed XML -> Updated with different SHA-256
        currentXml = xmlV2
        val changed = service.fetchReadingsConditional(date, existingMetadata = meta1)
        assertTrue(changed is DailyReadingsFetchResult.Updated)
        val payload2 = (changed as DailyReadingsFetchResult.Updated).payload
        assertNotEquals(payload1.contentSha256, payload2.contentSha256)
        assertTrue(payload2.readings.any { it.text.contains("Updated Gospel text v2.") })
    }

    private fun stubClient(handler: (Request) -> Response): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()
    }

    private fun response(
        request: Request,
        code: Int,
        body: String,
        headers: Map<String, String> = emptyMap(),
        contentType: String = "application/json",
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 304) "Not Modified" else "OK")
            .body(body.toResponseBody(contentType.toMediaType()))
        headers.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    private fun sampleEvangelizoXml(gospelSuffix: String): String = """
        <?xml version="1.0" encoding="UTF-8"?>
        <evangelizo>
          <liturgic_t>Feria</liturgic_t>
          <saint>St. Benedict</saint>
          <reading_text1_st>Genesis 1:1-5</reading_text1_st>
          <reading_text1_lt>Book of Genesis 1:1-5</reading_text1_lt>
          <reading_text1>In the beginning God created heaven and earth, and the earth was void and empty.</reading_text1>
          <reading_text2_st>Psalm 23:1-3</reading_text2_st>
          <reading_text2_lt>Psalms 23:1-3</reading_text2_lt>
          <reading_text2>The Lord is my shepherd; I shall not want. He maketh me to lie down in green pastures.</reading_text2>
          <reading_gospel_st>John 1:1-5</reading_gospel_st>
          <reading_gospel_lt>Holy Gospel according to Saint John 1:1-5</reading_gospel_lt>
          <reading_gospel>In the beginning was the Word, and the Word was with God. $gospelSuffix</reading_gospel>
          <comment_t>On the Eternal Word</comment_t>
          <comment_a>Saint Augustine</comment_a>
          <comment>Lift up your hearts to the eternal Word of God who became flesh for our salvation.</comment>
        </evangelizo>
    """.trimIndent()
}
