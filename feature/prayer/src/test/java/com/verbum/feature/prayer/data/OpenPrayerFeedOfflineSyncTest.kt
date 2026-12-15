package com.verbum.feature.prayer.data

import com.verbum.core.network.sync.ContentHash
import com.verbum.core.network.sync.SyncMetadataStore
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class OpenPrayerFeedOfflineSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun openPrayerFeedSurvivesOfflineOver30DaysAndOnlyWritesOnDelta() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val feedDir = tempFolder.newFolder("feeds")
        val metaStore = SyncMetadataStore(tempFolder.newFolder("meta"))
        val source = OpenPrayerFeedSource(
            id = "test_feed",
            displayName = "Test Feed",
            url = "https://example.org/prayers.json",
            format = OpenPrayerFeedSource.FeedFormat.OPEN_PRAYERS,
        )
        val v1Json = """
            [
              { "title": "Anima Christi", "text": "Soul of Christ, sanctify me.", "category": "Devotions" }
            ]
        """.trimIndent()
        val v2Json = """
            [
              { "title": "Anima Christi", "text": "Soul of Christ, sanctify me. Body of Christ, save me.", "category": "Devotions" }
            ]
        """.trimIndent()

        var mode = "v1"
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                when (mode) {
                    "v1" -> buildResponse(req, 200, v1Json, "\"p-v1\"")
                    "304" -> buildResponse(req, 304, "", "\"p-v1\"")
                    "v2" -> buildResponse(req, 200, v2Json, "\"p-v2\"")
                    else -> throw IOException("Offline")
                }
            })
            .build()

        val service1 = OpenPrayerFeedService(
            storageDirectory = feedDir,
            legacyCacheDirectory = null,
            metadataStore = metaStore,
            ioDispatcher = dispatcher,
            client = client,
        )

        // 1. Online fetch populates durable disk cache
        val synced1 = service1.fetchSupplementaryPrayers(sources = listOf(source), forceRefresh = false)
        assertEquals(1, synced1.size)
        assertEquals("Anima Christi", synced1.first().title)

        // 2. Backdate metadata to 45 days ago and go offline -> MUST STILL serve cached prayers!
        metaStore.recordUpdated(
            key = "prayer_feed_test_feed",
            sha256 = ContentHash.sha256Hex(v1Json),
            etag = "\"p-v1\"",
            nowMillis = System.currentTimeMillis() - 45L * 86_400_000L,
        )
        mode = "offline"
        val serviceOffline = OpenPrayerFeedService(
            storageDirectory = feedDir,
            legacyCacheDirectory = null,
            metadataStore = metaStore,
            ioDispatcher = dispatcher,
            client = client,
        )
        assertEquals(1, serviceOffline.loadCachedPrayers(sources = listOf(source)).size)
        val offlineResult = serviceOffline.fetchSupplementaryPrayers(sources = listOf(source), forceRefresh = false)
        assertEquals("Soul of Christ, sanctify me.", offlineResult.first().text)

        // 3. Back online with HTTP 304 -> disk file is NOT overwritten
        val diskFile = File(feedDir, "test_feed.json")
        val modBefore = diskFile.lastModified()
        mode = "304"
        val after304 = serviceOffline.fetchSupplementaryPrayers(sources = listOf(source), forceRefresh = true)
        assertEquals(1, after304.size)
        assertEquals(modBefore, diskFile.lastModified())

        // 4. Upstream genuinely changes -> disk & memory update to v2
        mode = "v2"
        val updated = serviceOffline.fetchSupplementaryPrayers(sources = listOf(source), forceRefresh = true)
        assertEquals("Soul of Christ, sanctify me. Body of Christ, save me.", updated.first().text)
    }

    private fun buildResponse(request: Request, code: Int, body: String, etag: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 304) "Not Modified" else "OK")
            .header("ETag", etag)
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }
}
