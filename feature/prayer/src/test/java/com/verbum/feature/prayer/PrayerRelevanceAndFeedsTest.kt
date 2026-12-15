package com.verbum.feature.prayer

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.verbum.core.common.model.DailyReadingsData
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.common.model.MissalReadingItem
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.common.model.ScriptureReferenceResolver
import com.verbum.feature.prayer.data.NovenaProgress
import com.verbum.feature.prayer.data.OpenPrayerFeedService
import com.verbum.feature.prayer.data.OpenPrayerFeedSource
import com.verbum.feature.prayer.data.seed.PrayerSeedDto
import com.verbum.feature.prayer.domain.BookmarkSignal
import com.verbum.feature.prayer.domain.PrayerMatchingContext
import com.verbum.feature.prayer.domain.PrayerRelevanceEngine
import com.verbum.feature.prayer.domain.ReadingHistorySignal
import com.verbum.feature.prayer.domain.model.NovenaDay
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerRelevanceAndFeedsTest {

    private val engine = PrayerRelevanceEngine()

    @Test
    fun seasonalAlignmentOutranksOutOfSeasonPrayer() {
        val regina = Prayer(
            id = "regina_caeli",
            title = "Regina Caeli",
            category = PrayerCategory.DEVOTION,
            text = "Queen of Heaven, rejoice, alleluia. For he whom thou didst merit to bear, alleluia, hath risen.",
            seasonRecommendation = LiturgicalSeason.EASTER,
            themes = listOf("resurrection_easter", "marian"),
        )
        val advent = Prayer(
            id = "advent_prayer",
            title = "O Come, O Come Emmanuel",
            category = PrayerCategory.DEVOTION,
            text = "Come Lord Jesus, Emmanuel, ransom captive Israel.",
            seasonRecommendation = LiturgicalSeason.ADVENT,
            themes = listOf("incarnation_advent"),
        )

        val ranked = engine.recommend(
            prayers = listOf(advent, regina),
            context = PrayerMatchingContext(season = LiturgicalSeason.EASTER),
            limit = 2,
        )
        assertEquals("regina_caeli", ranked.first().prayer.id)
    }

    @Test
    fun dailyReadingsAndUserReadingPatternBoostMatchingPrayer() {
        val psalmsPrayer = Prayer(
            id = "trust_psalm_prayer",
            title = "Prayer of Trust in the Good Shepherd",
            category = PrayerCategory.DEVOTION,
            text = "Lord, my Shepherd, I trust in you; grant me peace and refuge without fear.",
            themes = listOf("trust_surrender", "mercy_forgiveness"),
            scriptureBooks = listOf("Psalms", "Luke"),
        )
        val unrelated = Prayer(
            id = "misc_prayer",
            title = "Short Blessing",
            category = PrayerCategory.DEVOTION,
            text = "Bless us O Lord for these thy gifts.",
            themes = listOf("charity_service"),
            scriptureBooks = listOf("Tobit"),
        )

        val now = System.currentTimeMillis()
        val profile = engine.buildReadingProfile(
            history = listOf(
                ReadingHistorySignal("Psalms", 22, 1, now),
                ReadingHistorySignal("Psalms", 26, 1, now - 86_400_000L),
            ),
            bookmarks = listOf(
                BookmarkSignal("Psalms", 22, 1, "The Lord ruleth me: and I shall want nothing.", now),
            ),
            nowEpochMillis = now,
        )
        assertTrue(profile.hasData)
        assertEquals("Psalms", profile.topBooks.first().bookName)

        val daily = DailyReadingsData(
            dateKey = "2026-07-01",
            date = "Wednesday",
            season = LiturgicalSeason.ORDINARY_TIME,
            feastOrMemorial = "Ordinary Time Weekday",
            readings = listOf(
                MissalReadingItem("g", MissalReadingType.GOSPEL, "Gospel", "Lk 15:1-7", "The good shepherd seeks the lost sheep with mercy and peace."),
            ),
        )

        val top = engine.topHomePrayer(
            prayers = listOf(unrelated, psalmsPrayer),
            context = PrayerMatchingContext(
                season = LiturgicalSeason.ORDINARY_TIME,
                dailyReadings = daily,
                readingProfile = profile,
            ),
        )
        assertEquals("trust_psalm_prayer", top?.prayer?.id)
    }

    @Test
    fun topHomePrayerDoesNotForceNovenaOverStrongerRegularPrayer() {
        val strongRegular = Prayer(
            id = "regina_caeli",
            title = "Regina Caeli",
            category = PrayerCategory.DEVOTION,
            text = "Queen of Heaven, rejoice, alleluia, he is risen!",
            seasonRecommendation = LiturgicalSeason.EASTER,
            themes = listOf("resurrection_easter", "marian"),
        )
        val offSeasonNovena = Prayer(
            id = "novena_seven_sorrows",
            title = "Novena to Our Lady of Sorrows",
            category = PrayerCategory.NOVENA,
            text = "Seven sorrows of Mary.",
            seasonRecommendation = LiturgicalSeason.LENT,
            themes = listOf("suffering_perseverance", "marian"),
            novenaDays = (1..9).map { NovenaDay(it, "Day $it", "Intention", "Prayer text for day $it") },
            feastMonth = 9,
            feastDay = 15,
        )

        val aprilDate = ZonedDateTime.of(2026, 4, 20, 10, 0, 0, 0, ZoneId.of("UTC"))
        val top = engine.topHomePrayer(
            prayers = listOf(offSeasonNovena, strongRegular),
            context = PrayerMatchingContext(season = LiturgicalSeason.EASTER, dateTime = aprilDate),
        )
        assertEquals("regina_caeli", top?.prayer?.id)

        // Near September 15 feast window, Seven Sorrows novena gets novena window boost
        val septDate = ZonedDateTime.of(2026, 9, 10, 10, 0, 0, 0, ZoneId.of("UTC"))
        val septRanked = engine.recommend(
            prayers = listOf(offSeasonNovena, strongRegular),
            context = PrayerMatchingContext(season = LiturgicalSeason.ORDINARY_TIME, dateTime = septDate),
            limit = 2,
        )
        assertEquals("novena_seven_sorrows", septRanked.first().prayer.id)
    }

    @Test
    fun activeNovenaProgressBoostsContinuity() {
        val novena = Prayer(
            id = "novena_holy_spirit",
            title = "Novena to the Holy Spirit",
            category = PrayerCategory.NOVENA,
            text = "Come Holy Spirit.",
            novenaDays = (1..9).map { NovenaDay(it, "Day $it", "", "Come Holy Spirit $it") },
        )
        val plain = Prayer(
            id = "plain",
            title = "Grace Before Meals",
            category = PrayerCategory.DEVOTION,
            text = "Bless us O Lord.",
        )

        val ranked = engine.recommend(
            prayers = listOf(plain, novena),
            context = PrayerMatchingContext(
                season = LiturgicalSeason.ORDINARY_TIME,
                activeNovenaProgress = mapOf("novena_holy_spirit" to NovenaProgress(setOf(1, 2, 3), 1L)),
            ),
            limit = 2,
        )
        assertEquals("novena_holy_spirit", ranked.first().prayer.id)
        assertTrue(ranked.first().badgeLabel.contains("Day 4"))
    }

    @Test
    fun openPrayerFeedParsesAndDeduplicatesCleanly() {
        val codexJson = """
            [
              {
                "metadata": { "id": "pater", "title": "Our Father (Pater Noster)", "primary_category": "devotion" },
                "translations": {
                  "en": { "text": "Our Father, who art in heaven, hallowed be thy name, thy kingdom come." },
                  "la": { "text": "Pater noster, qui es in caelis." }
                }
              },
              {
                "metadata": { "id": "suscipe", "title": "Suscipe of St. Ignatius", "primary_category": "saints" },
                "translations": {
                  "en": { "text": "Take, Lord, and receive all my liberty, my memory, my understanding, and my entire will." }
                }
              }
            ]
        """.trimIndent()
        val source = OpenPrayerFeedSource("codex", "Codex Communion", "https://example.com", OpenPrayerFeedSource.FeedFormat.CODEX_COMMUNION)
        val parsed = OpenPrayerFeedService.parse(codexJson, source)
        assertEquals(2, parsed.size)

        val local = listOf(
            Prayer("our_father", "Our Father", PrayerCategory.DEVOTION, "Our Father who art in heaven...")
        )
        val merged = OpenPrayerFeedService.merge(local, parsed)
        assertEquals(2, merged.size)
        assertFalse(merged.any { it.id == "ext_codex_pater" })
        assertTrue(merged.any { it.id == "ext_codex_suscipe" })
    }

    @Test
    fun bundledV5PrayersAssetHasCompleteNovenasAndScripturalRosaries() {
        val candidatePaths = listOf(
            File("../../app/src/main/assets/prayers/prayers.json"),
            File("../app/src/main/assets/prayers/prayers.json"),
            File("app/src/main/assets/prayers/prayers.json"),
        )
        val assetFile = candidatePaths.firstOrNull { it.exists() }
        assertNotNull("Expected bundled prayers.json asset", assetFile)

        val prayers = com.verbum.feature.prayer.data.seed.PrayerAssetSeeder.parseSeedJson(assetFile!!.readText())
        assertTrue("Expected at least 55 prayers, got ${prayers.size}", prayers.size >= 55)

        val novenas = prayers.filter { it.category == "novena" }
        assertEquals("Expected 9 complete novenas", 9, novenas.size)
        assertTrue(novenas.any { it.id == "novena_seven_sorrows" })
        for (novena in novenas) {
            assertEquals("Novena ${novena.id} must have 9 days", 9, novena.novenaDays?.size)
        }

        val rosaries = prayers.filter { !it.rosaryMysteries.isNullOrEmpty() }
        assertEquals("Expected 4 Scriptural Rosaries", 4, rosaries.size)
        for (rosary in rosaries) {
            val mysteries = rosary.rosaryMysteries.orEmpty()
            assertEquals("Rosary ${rosary.id} must have 5 mysteries", 5, mysteries.size)
            for (mystery in mysteries) {
                assertTrue("Mystery ${mystery.title} needs clausula", !mystery.clausula.isNullOrBlank())
                assertEquals("Mystery ${mystery.title} must have 10 bead verses", 10, mystery.decadeVerses.size)
                val segs = ScriptureReferenceResolver.resolveScriptureSegments(mystery.scriptureRef)
                assertTrue("Mystery ${mystery.title} scriptureRef '${mystery.scriptureRef}' must resolve", segs.isNotEmpty())
            }
        }
    }
}
