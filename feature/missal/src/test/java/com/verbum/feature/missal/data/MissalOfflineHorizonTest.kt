package com.verbum.feature.missal.data

import com.verbum.core.common.model.DailyCommentary
import com.verbum.core.common.model.LiturgicalColor
import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.common.model.CelebrationRank
import com.verbum.core.common.model.MissalReadingItem
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.database.dao.MissalDao
import com.verbum.core.network.service.DailyReadingsFetchResult
import com.verbum.core.network.service.DailyReadingsService
import com.verbum.core.network.service.DailyReadingsServiceException
import com.verbum.core.network.service.EvangelizoDayPayload
import com.verbum.core.network.service.LiturgicalCalendarService
import com.verbum.core.network.sync.ResourceSyncMetadata
import com.verbum.core.network.sync.SyncMetadataStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class MissalOfflineHorizonTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun syncOfflineHorizonFills31DaysSkipsUnchangedAndUpdatesOnlyOnDelta() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val dayDir = tempFolder.newFolder("missal_days")
        val metaStore = SyncMetadataStore(tempFolder.newFolder("meta"))

        val missalDao = mockk<MissalDao>(relaxed = true)
        coEvery { missalDao.getReadingsByDateImmediate(any()) } returns emptyList()

        val calendarService = mockk<LiturgicalCalendarService>(relaxed = true)
        coEvery { calendarService.liturgicalDay(any(), any()) } answers {
            val d = firstArg<LocalDate>()
            LiturgicalDayInfo(
                date = d,
                season = LiturgicalSeason.ORDINARY_TIME,
                celebration = "Feria",
                rank = CelebrationRank.WEEKDAY,
                liturgicalColor = LiturgicalColor.GREEN,
                saintOfDay = "St. Benedict",
            )
        }

        var version = 1
        var isOffline = false
        var fetchCalls = 0
        val readingsService = mockk<DailyReadingsService>()
        coEvery { readingsService.fetchReadingsConditional(any(), any()) } answers {
            fetchCalls++
            if (isOffline) throw DailyReadingsServiceException.NetworkError()
            val d = firstArg<LocalDate>()
            val existingMeta = secondArg<ResourceSyncMetadata?>()
            val payload = samplePayload(
                dateKey = d.toString(),
                gospelSuffix = if (version == 1) "Initial Gospel text." else "Updated Gospel text v2.",
            )
            if (existingMeta != null && existingMeta.contentSha256 == payload.contentSha256) {
                DailyReadingsFetchResult.NotModified(etag = "\"v$version\"", lastModified = null)
            } else {
                DailyReadingsFetchResult.Updated(payload = payload, etag = "\"v$version\"", lastModified = null)
            }
        }

        val repo = MissalRepositoryImpl(
            missalDao = missalDao,
            readingsService = readingsService,
            calendarService = calendarService,
            metadataStore = metaStore,
            dayStorageDirectory = dayDir,
            ioDispatcher = dispatcher,
        )

        val today = LocalDate.now()

        // 1. Initial sync downloads 32 days (today - 1 through today + 30)
        val summary1 = repo.syncOfflineHorizon(referenceDate = today, daysAhead = 30, daysBehind = 1)
        assertEquals(32, summary1.fetchedNew)
        assertEquals(0, summary1.updatedChanged)
        assertTrue(summary1.cachedHorizonDays >= 31)

        // 2. Second sync immediately after skips ALL 32 cached dates with ZERO network requests!
        val callsBeforeSecond = fetchCalls
        val summary2 = repo.syncOfflineHorizon(referenceDate = today, daysAhead = 30, daysBehind = 1)
        assertEquals(0, summary2.fetchedNew)
        assertEquals(0, summary2.updatedChanged)
        assertEquals(32, summary2.skippedUnchanged)
        assertEquals(callsBeforeSecond, fetchCalls)

        // 3. Offline read of today + 25 days serves full readings AND Patristic Reflection commentary!
        isOffline = true
        val offlineDay = repo.fetchDailyReadings(today.plusDays(25), forceRefresh = false)
        assertTrue(offlineDay.readings.isNotEmpty())
        assertEquals("Saint Augustine", offlineDay.commentary?.author)
        assertNull(offlineDay.notice)

        // 4. Force refresh online with identical content -> does NOT overwrite disk file or Room
        isOffline = false
        val todayFile = File(dayDir, "$today.json")
        val modBefore = todayFile.lastModified()
        val unchanged = repo.fetchDailyReadings(today, forceRefresh = true)
        assertTrue(unchanged.readings.any { it.text.contains("Initial Gospel text.") })
        assertEquals(modBefore, todayFile.lastModified())

        // 5. Upstream genuinely updates Gospel text -> delta sync updates disk, Room, and memory
        version = 2
        val updated = repo.fetchDailyReadings(today, forceRefresh = true)
        assertTrue(updated.readings.any { it.text.contains("Updated Gospel text v2.") })
        coVerify(atLeast = 33) { missalDao.insertReadings(any()) }
    }

    private fun samplePayload(dateKey: String, gospelSuffix: String): EvangelizoDayPayload {
        return EvangelizoDayPayload(
            dateKey = dateKey,
            liturgicalTitle = "Feria",
            saint = "St. Benedict",
            readings = listOf(
                MissalReadingItem(
                    id = "${dateKey}_first_reading",
                    type = MissalReadingType.FIRST_READING,
                    title = "Genesis 1:1-5",
                    reference = "Genesis 1:1-5",
                    text = "In the beginning God created heaven and earth, and the earth was void and empty.",
                ),
                MissalReadingItem(
                    id = "${dateKey}_gospel",
                    type = MissalReadingType.GOSPEL,
                    title = "John 1:1-5",
                    reference = "John 1:1-5",
                    text = "In the beginning was the Word, and the Word was with God. $gospelSuffix",
                ),
            ),
            commentary = DailyCommentary(
                title = "On the Eternal Word",
                author = "Saint Augustine",
                source = "Tractates on John",
                text = "Lift up your hearts to the eternal Word of God.",
            ),
        )
    }
}
