package com.verbum.feature.prayer.domain

import com.verbum.core.common.model.DailyReadingsData
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.common.model.ScriptureReferenceResolver
import com.verbum.feature.prayer.data.NovenaProgress
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class PrayerTheme(
    val rawValue: String,
    val displayName: String,
    val keywords: Map<String, Double>,
    val bookAffinities: Set<String>,
) {
    INCARNATION_ADVENT(
        rawValue = "incarnation_advent",
        displayName = "Waiting & Incarnation",
        keywords = mapOf(
            "advent" to 2.0, "emmanuel" to 2.0, "messiah" to 1.8, "prepare the way" to 2.0,
            "prepare" to 1.1, "watch" to 1.0, "awake" to 1.1, "dawn" to 1.3, "wilderness" to 1.3,
            "john the baptist" to 1.8, "virgin" to 1.4, "conceive" to 1.5, "bethlehem" to 1.6,
            "jesse" to 1.7, "coming" to 1.0, "promise" to 1.0, "prophets" to 1.1,
        ),
        bookAffinities = setOf("Isaiah", "Micah", "Baruch", "Malachi", "Luke", "Matthew"),
    ),
    NATIVITY_CHRISTMAS(
        rawValue = "nativity_christmas",
        displayName = "Nativity & Light",
        keywords = mapOf(
            "christmas" to 2.0, "nativity" to 2.0, "manger" to 1.9, "word became flesh" to 2.2,
            "word was made flesh" to 2.2, "bethlehem" to 1.6, "shepherds" to 1.5, "born" to 1.2,
            "star" to 1.2, "incarnation" to 1.7, "glory to god" to 1.6, "prince of peace" to 1.8,
            "light" to 1.0, "epiphany" to 1.8,
        ),
        bookAffinities = setOf("Luke", "John", "Isaiah", "Matthew"),
    ),
    REPENTANCE_LENT(
        rawValue = "repentance_lent",
        displayName = "Repentance & the Cross",
        keywords = mapOf(
            "repent" to 2.0, "repentance" to 2.0, "penance" to 1.9, "contrition" to 1.9,
            "crucified" to 1.8, "cross" to 1.5, "passion" to 1.7, "calvary" to 1.8,
            "fast" to 1.4, "fasting" to 1.6, "ashes" to 1.7, "sin" to 1.1, "sins" to 1.1,
            "sinners" to 1.3, "temptation" to 1.4, "wounds" to 1.6, "thorns" to 1.6,
            "turn back" to 1.5, "conversion" to 1.6,
        ),
        bookAffinities = setOf("Joel", "Jonah", "Lamentations", "Psalms", "Mark", "Matthew"),
    ),
    RESURRECTION_EASTER(
        rawValue = "resurrection_easter",
        displayName = "Resurrection & Joy",
        keywords = mapOf(
            "risen" to 2.0, "resurrection" to 2.0, "alleluia" to 1.9, "easter" to 2.0,
            "empty tomb" to 1.9, "third day" to 1.7, "alive" to 1.1, "victory" to 1.4,
            "emmaus" to 1.8, "ascension" to 1.6, "rejoice" to 1.2, "new life" to 1.5,
            "lamb" to 1.2, "glory" to 1.0,
        ),
        bookAffinities = setOf("Acts", "John", "1 Corinthians", "Revelation", "1 Peter"),
    ),
    HOLY_SPIRIT(
        rawValue = "holy_spirit",
        displayName = "the Holy Spirit",
        keywords = mapOf(
            "holy spirit" to 2.2, "holy ghost" to 2.0, "pentecost" to 2.2, "paraclete" to 2.0,
            "advocate" to 1.7, "counselor" to 1.6, "spirit" to 1.2, "fire" to 1.2,
            "tongues" to 1.5, "anoint" to 1.5, "wind" to 1.1, "enkindle" to 1.8,
            "consolation" to 1.3, "gifts" to 1.1,
        ),
        bookAffinities = setOf("Acts", "John", "Romans", "Galatians", "Wisdom"),
    ),
    MARIAN(
        rawValue = "marian",
        displayName = "Marian Devotion",
        keywords = mapOf(
            "mary" to 2.0, "virgin" to 1.6, "mother of god" to 2.0, "handmaid" to 1.8,
            "magnificat" to 2.0, "annunciation" to 1.9, "immaculate" to 1.8, "rosary" to 1.9,
            "queen of heaven" to 2.0, "elizabeth" to 1.5, "cana" to 1.6, "blessed art thou" to 2.0,
            "fiat" to 1.7,
        ),
        bookAffinities = setOf("Luke", "John", "Revelation", "Song of Songs", "1 Samuel"),
    ),
    MERCY_FORGIVENESS(
        rawValue = "mercy_forgiveness",
        displayName = "Mercy & Forgiveness",
        keywords = mapOf(
            "mercy" to 2.0, "merciful" to 1.9, "forgive" to 1.8, "forgiveness" to 1.9,
            "pardon" to 1.8, "compassion" to 1.7, "prodigal" to 1.8, "grace" to 1.1,
            "reconcile" to 1.6, "healing" to 1.3, "heal" to 1.2, "lost sheep" to 1.8,
            "repent" to 1.2, "trespasses" to 1.6, "cleanse" to 1.3,
        ),
        bookAffinities = setOf("Luke", "Psalms", "Hosea", "Romans", "1 John", "Micah"),
    ),
    TRUST_SURRENDER(
        rawValue = "trust_surrender",
        displayName = "Trust & Peace",
        keywords = mapOf(
            "trust" to 1.8, "peace" to 1.5, "shepherd" to 1.7, "fear not" to 1.9,
            "do not be afraid" to 1.9, "anxious" to 1.7, "worry" to 1.6, "rest" to 1.3,
            "surrender" to 1.8, "thy will" to 1.8, "your will" to 1.5, "refuge" to 1.6,
            "fortress" to 1.5, "rock" to 1.2, "hope" to 1.2, "patience" to 1.3, "quiet" to 1.2,
        ),
        bookAffinities = setOf("Psalms", "Philippians", "Matthew", "Proverbs", "Job"),
    ),
    WISDOM_STUDY(
        rawValue = "wisdom_study",
        displayName = "Wisdom & Discernment",
        keywords = mapOf(
            "wisdom" to 2.0, "understanding" to 1.7, "knowledge" to 1.5, "discern" to 1.7,
            "truth" to 1.3, "teach" to 1.2, "law" to 1.1, "commandments" to 1.3,
            "lamp" to 1.4, "counsel" to 1.6, "study" to 1.7, "prudent" to 1.5,
            "insight" to 1.5, "word of god" to 1.4,
        ),
        bookAffinities = setOf("Proverbs", "Wisdom", "Sirach", "Ecclesiastes", "James"),
    ),
    EUCHARIST_WORSHIP(
        rawValue = "eucharist_worship",
        displayName = "Worship & Eucharist",
        keywords = mapOf(
            "eucharist" to 2.2, "communion" to 1.9, "bread of life" to 2.1, "body and blood" to 2.1,
            "bread" to 1.3, "cup" to 1.3, "chalice" to 1.7, "last supper" to 1.9,
            "altar" to 1.5, "sacrifice" to 1.4, "praise" to 1.3, "thanksgiving" to 1.5,
            "worship" to 1.5, "adore" to 1.6, "tabernacle" to 1.8, "sanctuary" to 1.4,
        ),
        bookAffinities = setOf("John", "Hebrews", "Psalms", "1 Corinthians", "Exodus"),
    ),
    SUFFERING_PERSEVERANCE(
        rawValue = "suffering_perseverance",
        displayName = "Strength in Trial",
        keywords = mapOf(
            "suffer" to 1.7, "suffering" to 1.8, "trial" to 1.7, "trials" to 1.7,
            "tribulation" to 1.8, "endure" to 1.6, "perseverance" to 1.7, "tears" to 1.6,
            "weeping" to 1.6, "sorrow" to 1.5, "valley" to 1.4, "affliction" to 1.7,
            "burden" to 1.5, "grief" to 1.6, "despair" to 1.6, "persecute" to 1.5,
        ),
        bookAffinities = setOf("Job", "Lamentations", "Jeremiah", "2 Corinthians", "1 Peter", "Jude"),
    ),
    CHARITY_SERVICE(
        rawValue = "charity_service",
        displayName = "Charity & Humility",
        keywords = mapOf(
            "charity" to 2.0, "love one another" to 2.0, "neighbor" to 1.7, "poor" to 1.5,
            "humble" to 1.5, "humility" to 1.6, "servant" to 1.4, "meek" to 1.6,
            "kindness" to 1.5, "justice" to 1.3, "hungry" to 1.4, "almsgiving" to 1.7,
            "give" to 1.0, "love" to 1.1, "gentle" to 1.3,
        ),
        bookAffinities = setOf("1 John", "1 Corinthians", "Matthew", "James", "Tobit"),
    ),
    SPIRITUAL_WARFARE(
        rawValue = "spiritual_warfare",
        displayName = "Protection & Vigilance",
        keywords = mapOf(
            "devil" to 2.0, "satan" to 2.0, "demon" to 1.9, "evil" to 1.5,
            "enemy" to 1.5, "battle" to 1.7, "armor" to 1.8, "shield" to 1.5,
            "defend" to 1.5, "protection" to 1.5, "angel" to 1.6, "archangel" to 2.0,
            "snares" to 1.8, "deliver us" to 1.6, "guard" to 1.3, "tempt" to 1.4,
        ),
        bookAffinities = setOf("Ephesians", "Revelation", "Daniel", "Tobit", "Jude"),
    ),
    APOSTOLIC_MISSION(
        rawValue = "apostolic_mission",
        displayName = "Faith & Witness",
        keywords = mapOf(
            "apostle" to 1.9, "apostles" to 1.9, "gospel" to 1.5, "preach" to 1.6,
            "church" to 1.5, "peter" to 1.6, "paul" to 1.6, "witness" to 1.5,
            "nations" to 1.4, "kingdom of heaven" to 1.6, "kingdom of god" to 1.6,
            "disciple" to 1.5, "disciples" to 1.5, "mission" to 1.7, "keys" to 1.5,
        ),
        bookAffinities = setOf("Acts", "Romans", "Galatians", "1 Peter", "2 Timothy", "Matthew"),
    ),
    FAMILY_VOCATION(
        rawValue = "family_vocation",
        displayName = "Family & Vocation",
        keywords = mapOf(
            "joseph" to 1.9, "family" to 1.7, "household" to 1.6, "home" to 1.3,
            "marriage" to 1.7, "spouse" to 1.7, "father" to 1.1, "mother" to 1.1,
            "children" to 1.3, "nazareth" to 1.7, "work" to 1.2, "labor" to 1.4,
            "obedience" to 1.4,
        ),
        bookAffinities = setOf("Ruth", "Tobit", "Sirach", "Ephesians", "Colossians", "Luke"),
    ),
    ETERNAL_LIFE_SOULS(
        rawValue = "eternal_life_souls",
        displayName = "Eternal Hope",
        keywords = mapOf(
            "eternal life" to 1.9, "everlasting" to 1.6, "heaven" to 1.4, "souls" to 1.7,
            "purgatory" to 2.0, "departed" to 1.9, "death" to 1.3, "judgment" to 1.5,
            "saints" to 1.4, "paradise" to 1.7, "immortal" to 1.5,
        ),
        bookAffinities = setOf("2 Maccabees", "Wisdom", "Revelation", "1 Thessalonians", "John"),
    );

    companion object {
        private val byRaw = entries.associateBy { it.rawValue }
        fun fromRaw(raw: String): PrayerTheme? = byRaw[raw]

        fun forSeason(season: LiturgicalSeason): List<PrayerTheme> = when (season) {
            LiturgicalSeason.ADVENT -> listOf(INCARNATION_ADVENT, MARIAN, TRUST_SURRENDER)
            LiturgicalSeason.CHRISTMAS -> listOf(NATIVITY_CHRISTMAS, INCARNATION_ADVENT, EUCHARIST_WORSHIP)
            LiturgicalSeason.LENT -> listOf(REPENTANCE_LENT, MERCY_FORGIVENESS, SUFFERING_PERSEVERANCE)
            LiturgicalSeason.EASTER -> listOf(RESURRECTION_EASTER, MERCY_FORGIVENESS, EUCHARIST_WORSHIP)
            LiturgicalSeason.PENTECOST -> listOf(HOLY_SPIRIT, APOSTOLIC_MISSION, WISDOM_STUDY)
            LiturgicalSeason.ORDINARY_TIME -> listOf(TRUST_SURRENDER, CHARITY_SERVICE, WISDOM_STUDY)
        }
    }
}

data class ReadingHistorySignal(
    val bookName: String,
    val chapter: Int,
    val verse: Int,
    val timestampEpochMillis: Long,
)

data class BookmarkSignal(
    val bookName: String,
    val chapter: Int,
    val verse: Int,
    val verseText: String,
    val createdAtEpochMillis: Long,
)

data class WeightedBook(
    val bookName: String,
    val weight: Double,
)

data class UserReadingProfile(
    val topBooks: List<WeightedBook>,
    val themeWeights: Map<PrayerTheme, Double>,
    val totalSignals: Int,
    val summaryLabel: String?,
) {
    val hasData: Boolean get() = totalSignals > 0

    companion object {
        val EMPTY = UserReadingProfile(emptyList(), emptyMap(), 0, null)
    }
}

enum class PrayerMatchSignalKind(val label: String) {
    FEAST_DAY("Feast Day"),
    NOVENA_WINDOW("Novena Window"),
    ACTIVE_NOVENA("Active Novena"),
    SEASON("Season"),
    DAILY_READING("Today's Readings"),
    READING_PATTERN("Your Reading"),
    TIME_OF_DAY("Daily Rhythm"),
    ROSARY_DAY("Today's Mystery"),
}

data class PrayerMatchSignal(
    val kind: PrayerMatchSignalKind,
    val weight: Double,
    val detail: String,
)

data class PrayerRecommendation(
    val prayer: Prayer,
    val score: Double,
    val primaryReason: String,
    val badgeLabel: String,
    val signals: List<PrayerMatchSignal>,
) {
    val id: String get() = prayer.id
}

data class PrayerMatchingContext(
    val season: LiturgicalSeason,
    val dateTime: ZonedDateTime = ZonedDateTime.now(),
    val dailyReadings: DailyReadingsData? = null,
    val readingProfile: UserReadingProfile = UserReadingProfile.EMPTY,
    val activeNovenaProgress: Map<String, NovenaProgress> = emptyMap(),
    val recentlyPrayedToday: Set<String> = emptySet(),
)

/**
 * Pure, on-device relevance aggregator and matcher that ranks prayers and novenas by combining:
 * 1. Current liturgical season, feast/saint of the day, and 9-day novena windows
 * 2. Semantic themes & referenced Bible books extracted from today's Mass readings
 * 3. The user's personal Scripture reading history and bookmarked verses (with time decay)
 * 4. Daily rhythm (morning/evening, Rosary day-of-week, active novena continuity, and variety)
 */
class PrayerRelevanceEngine {

    fun buildReadingProfile(
        history: List<ReadingHistorySignal>,
        bookmarks: List<BookmarkSignal>,
        nowEpochMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): UserReadingProfile {
        if (history.isEmpty() && bookmarks.isEmpty()) return UserReadingProfile.EMPTY

        val bookWeights = mutableMapOf<String, Double>()
        val rawThemes = mutableMapOf<PrayerTheme, Double>()
        val chapterDayCounts = mutableMapOf<String, Int>()

        for (item in history) {
            val date = Instant.ofEpochMilli(item.timestampEpochMillis).atZone(zoneId).toLocalDate()
            val dedupeKey = "${item.bookName}_${item.chapter}_${date.year}_${date.monthValue}_${date.dayOfMonth}"
            val seenCount = chapterDayCounts[dedupeKey] ?: 0
            chapterDayCounts[dedupeKey] = seenCount + 1
            val repetitionFactor = 1.0 / (seenCount + 1).toDouble()

            val decay = timeDecay(item.timestampEpochMillis, nowEpochMillis, halfLifeDays = 10.0)
            val contribution = decay * repetitionFactor
            bookWeights[item.bookName] = (bookWeights[item.bookName] ?: 0.0) + contribution

            for (theme in PrayerTheme.entries) {
                if (item.bookName in theme.bookAffinities) {
                    rawThemes[theme] = (rawThemes[theme] ?: 0.0) + contribution * 0.55
                }
            }
        }

        for (bookmark in bookmarks) {
            val decay = timeDecay(bookmark.createdAtEpochMillis, nowEpochMillis, halfLifeDays = 21.0)
            val weight = 2.4 * decay
            bookWeights[bookmark.bookName] = (bookWeights[bookmark.bookName] ?: 0.0) + weight

            for (theme in PrayerTheme.entries) {
                if (bookmark.bookName in theme.bookAffinities) {
                    rawThemes[theme] = (rawThemes[theme] ?: 0.0) + weight * 0.45
                }
            }

            if (bookmark.verseText.isNotEmpty()) {
                for ((theme, score) in extractThemeScores(bookmark.verseText)) {
                    rawThemes[theme] = (rawThemes[theme] ?: 0.0) + score * decay * 1.4
                }
            }
        }

        val sortedBooks = bookWeights.entries
            .map { WeightedBook(it.key, it.value) }
            .sortedWith(compareByDescending<WeightedBook> { it.weight }.thenBy { it.bookName })

        val normalizedThemes = normalizeVector(rawThemes)
        val topNames = sortedBooks.take(2).map { it.bookName }
        val summary = when (topNames.size) {
            0 -> null
            1 -> "Your reading in ${topNames[0]}"
            else -> "Your reading in ${topNames[0]} & ${topNames[1]}"
        }

        return UserReadingProfile(
            topBooks = sortedBooks.take(6),
            themeWeights = normalizedThemes,
            totalSignals = history.size + bookmarks.size,
            summaryLabel = summary,
        )
    }

    fun recommend(
        prayers: List<Prayer>,
        context: PrayerMatchingContext,
        limit: Int = 6,
    ): List<PrayerRecommendation> {
        if (prayers.isEmpty()) return emptyList()

        val readingAnalysis = context.dailyReadings?.let { analyzeDailyReadings(it) }
        val scored = prayers
            .map { score(it, context, readingAnalysis) }
            .sortedWith { lhs, rhs ->
                if (abs(lhs.score - rhs.score) > 0.0001) {
                    rhs.score.compareTo(lhs.score)
                } else {
                    lhs.prayer.id.compareTo(rhs.prayer.id)
                }
            }

        if (limit <= 0 || scored.size <= limit) return scored

        val selected = scored.take(limit).toMutableList()
        // For multi-item suggestion carousels (limit >= 3), guarantee at least 1 timely novena appears
        // alongside regular prayers; for single-slot surfaces (like Home), always return the #1 overall match.
        if (limit >= 3 && selected.none { it.prayer.isNovena }) {
            val topNovena = scored.firstOrNull { it.prayer.isNovena }
            if (topNovena != null) {
                selected[limit - 1] = topNovena
            }
        }
        return selected
    }

    fun topHomePrayer(
        prayers: List<Prayer>,
        context: PrayerMatchingContext,
    ): PrayerRecommendation? = recommend(prayers, context, limit = 1).firstOrNull()

    fun recommendedNovenas(
        prayers: List<Prayer>,
        context: PrayerMatchingContext,
        limit: Int = 3,
    ): List<PrayerRecommendation> = recommend(prayers.filter { it.isNovena }, context, limit = limit)

    private fun score(
        prayer: Prayer,
        context: PrayerMatchingContext,
        readingAnalysis: DailyReadingsAnalysis?,
    ): PrayerRecommendation {
        val signals = mutableListOf<PrayerMatchSignal>()
        var totalScore = 0.05

        val prayerThemes = buildPrayerThemeVector(prayer)
        val prayerBooksSet = prayer.scriptureBooks.map { it.lowercase() }.toSet()

        // 1. Active Novena continuity
        if (prayer.isNovena) {
            val progress = context.activeNovenaProgress[prayer.id]
            if (progress != null && progress.isInProgress) {
                val weight = 0.24
                totalScore += weight
                signals.add(
                    PrayerMatchSignal(
                        kind = PrayerMatchSignalKind.ACTIVE_NOVENA,
                        weight = weight,
                        detail = "Continue Day ${progress.nextDayNumber} of 9",
                    )
                )
            }
        }

        // 2. Feast / Saint of the day direct match
        matchFeastOrSaint(prayer, context)?.let { feastSignal ->
            totalScore += feastSignal.weight
            signals.add(feastSignal)
        }

        // 3. Novena feast-day 9-day countdown window
        if (prayer.isNovena && prayer.feastMonth != null && prayer.feastDay != null) {
            val daysUntil = daysUntilMonthDay(prayer.feastMonth, prayer.feastDay, context.dateTime.toLocalDate())
            if (daysUntil != null && daysUntil in 0..9) {
                val weight = if (daysUntil == 0) 0.30 else 0.24
                val detail = if (daysUntil == 0) {
                    "Feast day culmination"
                } else {
                    "In 9-day novena window (${daysUntil}d to feast)"
                }
                totalScore += weight
                signals.add(PrayerMatchSignal(PrayerMatchSignalKind.NOVENA_WINDOW, weight, detail))
            }
        }

        // 4. Liturgical Season alignment
        var seasonWeight = 0.0
        val recSeason = prayer.seasonRecommendation
        if (recSeason != null) {
            when {
                recSeason == context.season -> seasonWeight += 0.26
                isCloselyAdjacentSeason(recSeason, context.season) -> seasonWeight += 0.06
                else -> totalScore -= 0.14
            }
        }
        val seasonThemes = PrayerTheme.forSeason(context.season)
        val seasonThemeMatch = seasonThemes.sumOf { prayerThemes[it] ?: 0.0 } / max(1, seasonThemes.size).toDouble()
        seasonWeight += min(0.10, seasonThemeMatch * 0.12)

        if (seasonWeight >= 0.09) {
            totalScore += seasonWeight
            signals.add(
                PrayerMatchSignal(
                    kind = PrayerMatchSignalKind.SEASON,
                    weight = seasonWeight,
                    detail = "For ${context.season.displayName}",
                )
            )
        }

        // 5. Daily Mass Readings semantic & scripture-book alignment
        if (readingAnalysis != null) {
            val themeOverlap = cosineSimilarity(readingAnalysis.themeWeights, prayerThemes)
            val matchedBooks = readingAnalysis.referencedBooks.filter { it.lowercase() in prayerBooksSet }
            val bookBonus = if (matchedBooks.isEmpty()) 0.0 else min(0.12, 0.07 + 0.03 * (matchedBooks.size - 1))
            val readingWeight = min(0.36, themeOverlap * 0.28 + bookBonus)

            if (readingWeight >= 0.08) {
                totalScore += readingWeight
                val topSharedTheme = strongestSharedTheme(readingAnalysis.themeWeights, prayerThemes)
                val gospelRef = readingAnalysis.gospelReference
                val firstBook = matchedBooks.firstOrNull()
                val detail = when {
                    gospelRef != null && firstBook != null && gospelRef.contains(firstBook, ignoreCase = true) -> {
                        if (topSharedTheme != null) {
                            "Echoes today's Gospel ($gospelRef) on ${topSharedTheme.displayName}"
                        } else {
                            "Echoes today's Gospel ($gospelRef)"
                        }
                    }
                    topSharedTheme != null -> "Matches today's readings on ${topSharedTheme.displayName}"
                    firstBook != null -> "Connects with today's reading in $firstBook"
                    else -> "Aligned with today's Mass readings"
                }
                signals.add(PrayerMatchSignal(PrayerMatchSignalKind.DAILY_READING, readingWeight, detail))
            }
        }

        // 6. User Reading Pattern
        if (context.readingProfile.hasData) {
            val patternThemeOverlap = cosineSimilarity(context.readingProfile.themeWeights, prayerThemes)
            val userBookMatch = context.readingProfile.topBooks.firstOrNull { it.bookName.lowercase() in prayerBooksSet }
            val maxWeight = context.readingProfile.topBooks.firstOrNull()?.weight ?: 0.0
            val bookAffinityBonus = if (userBookMatch != null && maxWeight > 0.0) {
                0.14 * min(1.0, userBookMatch.weight / maxWeight)
            } else {
                0.0
            }

            val patternWeight = min(0.30, patternThemeOverlap * 0.20 + bookAffinityBonus)
            if (patternWeight >= 0.07) {
                totalScore += patternWeight
                val sharedTheme = strongestSharedTheme(context.readingProfile.themeWeights, prayerThemes)
                val detail = when {
                    userBookMatch != null -> "Matches your reading in ${userBookMatch.bookName}"
                    sharedTheme != null -> "Reflects your Scripture themes on ${sharedTheme.displayName}"
                    else -> "Tailored to your reading pattern"
                }
                signals.add(PrayerMatchSignal(PrayerMatchSignalKind.READING_PATTERN, patternWeight, detail))
            }
        }

        // 7. Day-of-week Rosary mystery alignment
        if (prayer.category == PrayerCategory.ROSARY) {
            matchRosaryMysteryDay(prayer, context.dateTime.toLocalDate())?.let { rosarySignal ->
                totalScore += rosarySignal.weight
                signals.add(rosarySignal)
            }
        }

        // 8. Time-of-day rhythm
        matchTimeOfDay(prayer, context.dateTime)?.let { timeSignal ->
            totalScore += timeSignal.weight
            signals.add(timeSignal)
        }

        // 9. Gentle recency rotation
        if (prayer.id in context.recentlyPrayedToday && !prayer.isNovena) {
            totalScore *= 0.85
        }

        val clampedScore = min(1.0, max(0.01, totalScore))
        val sortedSignals = signals.sortedByDescending { it.weight }
        val (badge, reason) = composeExplanation(prayer, sortedSignals, context.season)

        return PrayerRecommendation(
            prayer = prayer,
            score = clampedScore,
            primaryReason = reason,
            badgeLabel = badge,
            signals = sortedSignals,
        )
    }

    private data class DailyReadingsAnalysis(
        val themeWeights: Map<PrayerTheme, Double>,
        val referencedBooks: List<String>,
        val gospelReference: String?,
    )

    private fun analyzeDailyReadings(daily: DailyReadingsData): DailyReadingsAnalysis {
        val rawThemes = mutableMapOf<PrayerTheme, Double>()
        val books = mutableListOf<String>()
        val seenBooks = mutableSetOf<String>()

        fun addBook(name: String) {
            val key = name.lowercase()
            if (seenBooks.add(key)) books.add(name)
        }

        for (reading in daily.readings) {
            val typeWeight = when (reading.type) {
                MissalReadingType.GOSPEL -> 1.4
                MissalReadingType.FIRST_READING -> 1.15
                MissalReadingType.PSALM -> 1.0
                MissalReadingType.SECOND_READING -> 1.0
            }

            for ((theme, score) in extractThemeScores(reading.text)) {
                rawThemes[theme] = (rawThemes[theme] ?: 0.0) + score * typeWeight
            }

            ScriptureReferenceResolver.resolveBookName(reading.reference)?.let { book ->
                addBook(book)
                for (theme in PrayerTheme.entries) {
                    if (book in theme.bookAffinities) {
                        rawThemes[theme] = (rawThemes[theme] ?: 0.0) + 0.45 * typeWeight
                    }
                }
            }
        }

        daily.commentary?.let { commentary ->
            for ((theme, score) in extractThemeScores("${commentary.title} ${commentary.text}")) {
                rawThemes[theme] = (rawThemes[theme] ?: 0.0) + score * 0.65
            }
        }

        daily.feastOrMemorial?.let { feast ->
            for ((theme, score) in extractThemeScores(feast)) {
                rawThemes[theme] = (rawThemes[theme] ?: 0.0) + score * 1.3
            }
        }

        return DailyReadingsAnalysis(
            themeWeights = normalizeVector(rawThemes),
            referencedBooks = books,
            gospelReference = daily.gospel?.reference,
        )
    }

    private fun buildPrayerThemeVector(prayer: Prayer): Map<PrayerTheme, Double> {
        val weights = mutableMapOf<PrayerTheme, Double>()
        for (rawTag in prayer.themes) {
            PrayerTheme.fromRaw(rawTag)?.let { theme ->
                weights[theme] = (weights[theme] ?: 0.0) + 1.0
            }
        }
        for ((theme, score) in extractThemeScores("${prayer.title} ${prayer.text}")) {
            weights[theme] = (weights[theme] ?: 0.0) + score * 0.45
        }
        return normalizeVector(weights)
    }

    fun extractThemeScores(text: String): Map<PrayerTheme, Double> {
        val lowered = text.lowercase()
        if (lowered.isEmpty()) return emptyMap()
        val scores = mutableMapOf<PrayerTheme, Double>()
        for (theme in PrayerTheme.entries) {
            var total = 0.0
            for ((keyword, weight) in theme.keywords) {
                if (lowered.contains(keyword)) total += weight
            }
            if (total > 0.0) scores[theme] = total
        }
        return scores
    }

    private fun normalizeVector(vector: Map<PrayerTheme, Double>): Map<PrayerTheme, Double> {
        val sumSquares = vector.values.sumOf { it * it }
        if (sumSquares <= 0.0) return emptyMap()
        val norm = sqrt(sumSquares)
        return vector.mapValues { (_, v) -> v / norm }
    }

    private fun cosineSimilarity(
        lhs: Map<PrayerTheme, Double>,
        rhs: Map<PrayerTheme, Double>,
    ): Double {
        if (lhs.isEmpty() || rhs.isEmpty()) return 0.0
        var dot = 0.0
        for ((theme, lVal) in lhs) {
            rhs[theme]?.let { rVal -> dot += lVal * rVal }
        }
        return min(1.0, max(0.0, dot))
    }

    private fun strongestSharedTheme(
        lhs: Map<PrayerTheme, Double>,
        rhs: Map<PrayerTheme, Double>,
    ): PrayerTheme? {
        var bestTheme: PrayerTheme? = null
        var bestProduct = 0.0
        for ((theme, lVal) in lhs) {
            rhs[theme]?.let { rVal ->
                val product = lVal * rVal
                if (product > bestProduct) {
                    bestProduct = product
                    bestTheme = theme
                }
            }
        }
        return if (bestProduct > 0.04) bestTheme else null
    }

    private fun timeDecay(pastEpochMillis: Long, nowEpochMillis: Long, halfLifeDays: Double): Double {
        val ageSeconds = max(0L, (nowEpochMillis - pastEpochMillis) / 1000L).toDouble()
        val ageDays = ageSeconds / 86_400.0
        return max(0.15, exp(-ageDays * ln(2.0) / halfLifeDays))
    }

    private fun matchFeastOrSaint(prayer: Prayer, context: PrayerMatchingContext): PrayerMatchSignal? {
        val feastCandidates = listOfNotNull(
            context.dailyReadings?.feastOrMemorial?.trim()?.takeIf { it.isNotEmpty() },
            context.dailyReadings?.saintOfDay?.trim()?.takeIf { it.isNotEmpty() },
        )
        if (feastCandidates.isEmpty()) return null
        val combinedFeast = feastCandidates.joinToString(" ").lowercase()
        val titleLower = prayer.title.lowercase()

        val saintMarkers = listOf(
            listOf("joseph") to "Saint Joseph",
            listOf("michael") to "Saint Michael",
            listOf("francis") to "Saint Francis",
            listOf("thomas aquinas", "aquinas") to "Saint Thomas Aquinas",
            listOf("teresa of ávila", "teresa of avila") to "Saint Teresa of Ávila",
            listOf("thérèse", "therese") to "Saint Thérèse",
            listOf("ignatius") to "Saint Ignatius",
            listOf("mary magdalene", "magdalene") to "Saint Mary Magdalene",
            listOf("peter") to "Saint Peter",
            listOf("paul") to "Saint Paul",
            listOf("anne", "joachim") to "Saint Anne",
            listOf("jude") to "Saint Jude",
            listOf("gertrude", "all souls") to "All Souls",
            listOf("fatima") to "Our Lady of Fatima",
            listOf("sacred heart") to "Sacred Heart",
            listOf("sorrows", "our lady of sorrows", "dolors") to "Our Lady of Sorrows",
            listOf("annunciation") to "the Annunciation",
            listOf("assumption", "immaculate conception", "guadalupe", "mother of god") to "Marian Solemnity",
        )

        for ((tokens, label) in saintMarkers) {
            val feastMatches = tokens.any { combinedFeast.contains(it) }
            val prayerMatches = tokens.any { titleLower.contains(it) } ||
                (label == "Marian Solemnity" && PrayerTheme.MARIAN.rawValue in prayer.themes)
            if (feastMatches && prayerMatches) {
                return PrayerMatchSignal(PrayerMatchSignalKind.FEAST_DAY, 0.36, "Feast of $label")
            }
        }
        return null
    }

    private fun matchRosaryMysteryDay(prayer: Prayer, date: LocalDate): PrayerMatchSignal? {
        val id = prayer.id.lowercase()
        val title = prayer.title.lowercase()
        val isJoyful = id.contains("joyful") || title.contains("joyful")
        val isSorrowful = id.contains("sorrowful") || title.contains("sorrowful")
        val isGlorious = id.contains("glorious") || title.contains("glorious")
        val isLuminous = id.contains("luminous") || title.contains("luminous")

        return when (date.dayOfWeek) {
            DayOfWeek.MONDAY, DayOfWeek.SATURDAY -> if (isJoyful) {
                PrayerMatchSignal(PrayerMatchSignalKind.ROSARY_DAY, 0.14, "Today's Rosary mystery (Joyful)")
            } else null
            DayOfWeek.TUESDAY, DayOfWeek.FRIDAY -> if (isSorrowful) {
                PrayerMatchSignal(PrayerMatchSignalKind.ROSARY_DAY, 0.14, "Today's Rosary mystery (Sorrowful)")
            } else null
            DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY -> if (isGlorious) {
                PrayerMatchSignal(PrayerMatchSignalKind.ROSARY_DAY, 0.14, "Today's Rosary mystery (Glorious)")
            } else null
            DayOfWeek.THURSDAY -> if (isLuminous) {
                PrayerMatchSignal(PrayerMatchSignalKind.ROSARY_DAY, 0.14, "Today's Rosary mystery (Luminous)")
            } else null
        }
    }

    private fun matchTimeOfDay(prayer: Prayer, dateTime: ZonedDateTime): PrayerMatchSignal? {
        return when (dateTime.hour) {
            in 5..11 -> if (prayer.category == PrayerCategory.MORNING) {
                PrayerMatchSignal(PrayerMatchSignalKind.TIME_OF_DAY, 0.11, "Morning prayer rhythm")
            } else null
            in 12..13 -> if (prayer.id == "angelus" || prayer.id == "regina_caeli") {
                PrayerMatchSignal(PrayerMatchSignalKind.TIME_OF_DAY, 0.10, "Traditional midday prayer")
            } else null
            in 19..23, in 0..4 -> if (prayer.category == PrayerCategory.EVENING) {
                PrayerMatchSignal(PrayerMatchSignalKind.TIME_OF_DAY, 0.11, "Evening prayer rhythm")
            } else null
            else -> null
        }
    }

    private fun isCloselyAdjacentSeason(prayerSeason: LiturgicalSeason, current: LiturgicalSeason): Boolean =
        (current == LiturgicalSeason.ADVENT && prayerSeason == LiturgicalSeason.CHRISTMAS) ||
            (current == LiturgicalSeason.CHRISTMAS && prayerSeason == LiturgicalSeason.ADVENT) ||
            (current == LiturgicalSeason.EASTER && prayerSeason == LiturgicalSeason.PENTECOST) ||
            (current == LiturgicalSeason.PENTECOST && prayerSeason == LiturgicalSeason.EASTER)

    private fun daysUntilMonthDay(month: Int, day: Int, today: LocalDate): Int? {
        val thisYearTarget = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
        val target = if (!thisYearTarget.isBefore(today)) {
            thisYearTarget
        } else {
            runCatching { LocalDate.of(today.year + 1, month, day) }.getOrNull() ?: return null
        }
        return ChronoUnit.DAYS.between(today, target).toInt()
    }

    private fun composeExplanation(
        prayer: Prayer,
        signals: List<PrayerMatchSignal>,
        season: LiturgicalSeason,
    ): Pair<String, String> {
        val top = signals.firstOrNull()
            ?: return season.displayName to "Suggested for ${season.displayName}"

        val badge = when (top.kind) {
            PrayerMatchSignalKind.ACTIVE_NOVENA -> top.detail
            PrayerMatchSignalKind.FEAST_DAY -> "Feast Day"
            PrayerMatchSignalKind.NOVENA_WINDOW -> "Timely Novena"
            PrayerMatchSignalKind.DAILY_READING -> "Today's Readings"
            PrayerMatchSignalKind.READING_PATTERN -> "Your Reading"
            PrayerMatchSignalKind.SEASON -> season.displayName
            PrayerMatchSignalKind.ROSARY_DAY -> "Today's Mystery"
            PrayerMatchSignalKind.TIME_OF_DAY -> when (prayer.category) {
                PrayerCategory.MORNING -> "Morning"
                PrayerCategory.EVENING -> "Evening"
                else -> "Midday"
            }
        }

        val second = signals.drop(1).firstOrNull { it.kind != top.kind && it.weight >= 0.08 }
        val reason = if (second != null) "${top.detail} · ${second.detail}" else top.detail
        return badge to reason
    }
}
