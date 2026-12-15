package com.verbum.core.common.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

enum class CelebrationRank(val displayName: String) {
    SOLEMNITY("Solemnity"),
    FEAST("Feast"),
    MEMORIAL("Memorial"),
    OPTIONAL_MEMORIAL("Optional Memorial"),
    WEEKDAY("Weekday"),
    SUNDAY("Sunday"),
}

enum class LiturgicalColor(val displayName: String) {
    GREEN("Green"),
    VIOLET("Violet"),
    WHITE("White"),
    RED("Red"),
    ROSE("Rose"),
    BLACK("Black"),
    GOLD("Gold"),
}

data class LiturgicalDayInfo(
    val date: LocalDate,
    val season: LiturgicalSeason,
    val celebration: String,
    val rank: CelebrationRank,
    val liturgicalColor: LiturgicalColor,
    val saintOfDay: String? = null,
    val optionalMemorials: List<String> = emptyList(),
    val liturgicalYear: String? = null,
    val psalterWeek: Int? = null,
)

enum class MissalReadingType(
    val displayName: String,
    val shortLabel: String,
    val storageKey: String,
    val sortOrder: Int,
) {
    FIRST_READING("First Reading", "1st Reading", "first_reading", 0),
    PSALM("Responsorial Psalm", "Psalm", "psalm", 1),
    SECOND_READING("Second Reading", "2nd Reading", "second_reading", 2),
    GOSPEL("Gospel", "Gospel", "gospel", 3);

    companion object {
        fun fromStorageKey(key: String): MissalReadingType = when (key.lowercase()) {
            "first_reading", "first reading" -> FIRST_READING
            "psalm", "responsorial psalm" -> PSALM
            "second_reading", "second reading" -> SECOND_READING
            "gospel" -> GOSPEL
            else -> FIRST_READING
        }
    }
}

data class DailyCommentary(
    val title: String,
    val author: String? = null,
    val source: String? = null,
    val text: String,
)

data class MissalReadingItem(
    val id: String,
    val type: MissalReadingType,
    val title: String,
    val reference: String,
    val text: String,
)

data class DailyReadingsData(
    val dateKey: String,
    val date: String,
    val season: LiturgicalSeason,
    val feastOrMemorial: String?,
    val liturgicalTitle: String? = null,
    val liturgicalColor: LiturgicalColor = LiturgicalColor.GREEN,
    val rank: CelebrationRank = CelebrationRank.WEEKDAY,
    val saintOfDay: String? = null,
    val liturgicalYear: String? = null,
    val psalterWeek: Int? = null,
    val readings: List<MissalReadingItem> = emptyList(),
    val commentary: DailyCommentary? = null,
    val notice: String? = null,
) {
    val primaryTitle: String
        get() = feastOrMemorial?.takeIf { it.isNotBlank() }
            ?: liturgicalTitle?.takeIf { it.isNotBlank() }
            ?: season.displayName

    val firstReading: MissalReadingItem?
        get() = readings.firstOrNull { it.type == MissalReadingType.FIRST_READING }

    val gospel: MissalReadingItem?
        get() = readings.firstOrNull { it.type == MissalReadingType.GOSPEL }
}

/**
 * Pure local Roman Catholic liturgical calendar fallback engine (Anonymous Gregorian Computus).
 * Used as synchronous first-frame fallback and offline fallback for LitCal v5.
 */
object CoreLiturgicalCalendarEngine {

    fun getLiturgicalDay(date: LocalDate): LiturgicalDayInfo {
        val season = computeSeason(date)
        return LiturgicalDayInfo(
            date = date,
            season = season,
            celebration = getCelebration(date, season),
            rank = getRank(date),
            liturgicalColor = getColor(date, season),
            saintOfDay = getSaint(date),
        )
    }

    fun computeSeason(date: LocalDate): LiturgicalSeason {
        val year = date.year
        val easter = computeEaster(year)
        val adventStart = computeAdventStart(year)
        val christmasStart = LocalDate.of(year, Month.DECEMBER, 25)
        val ashWednesday = easter.minusDays(46)
        val pentecost = easter.plusDays(49)
        val pentecostEnd = easter.plusDays(56)
        val prevEpiphany = computeEpiphany(year)

        return when {
            date.isBefore(prevEpiphany) -> LiturgicalSeason.CHRISTMAS
            !date.isBefore(ashWednesday) && date.isBefore(easter) -> LiturgicalSeason.LENT
            !date.isBefore(easter) && date.isBefore(pentecost) -> LiturgicalSeason.EASTER
            !date.isBefore(pentecost) && !date.isAfter(pentecostEnd) -> LiturgicalSeason.PENTECOST
            !date.isBefore(adventStart) && date.isBefore(christmasStart) -> LiturgicalSeason.ADVENT
            !date.isBefore(christmasStart) -> LiturgicalSeason.CHRISTMAS
            else -> LiturgicalSeason.ORDINARY_TIME
        }
    }

    fun computeEaster(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 100 % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }

    private fun computeAdventStart(year: Int): LocalDate {
        val christmas = LocalDate.of(year, Month.DECEMBER, 25)
        val sundayBeforeChristmas = christmas.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        return sundayBeforeChristmas.minusWeeks(3)
    }

    private fun computeEpiphany(year: Int): LocalDate {
        val jan2 = LocalDate.of(year, Month.JANUARY, 2)
        return jan2.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    }

    private fun getCelebration(date: LocalDate, season: LiturgicalSeason): String = when {
        date.month == Month.DECEMBER && date.dayOfMonth == 25 -> "The Nativity of the Lord (Christmas)"
        date.month == Month.JANUARY && date.dayOfMonth == 1 -> "Solemnity of Mary, Mother of God"
        date.month == Month.MARCH && date.dayOfMonth == 19 -> "Solemnity of St. Joseph"
        date.month == Month.MARCH && date.dayOfMonth == 25 -> "Annunciation of the Lord"
        date.month == Month.JUNE && date.dayOfMonth == 24 -> "Nativity of St. John the Baptist"
        date.month == Month.JUNE && date.dayOfMonth == 29 -> "Solemnity of Sts. Peter and Paul"
        date.month == Month.AUGUST && date.dayOfMonth == 15 -> "Assumption of the Blessed Virgin Mary"
        date.month == Month.NOVEMBER && date.dayOfMonth == 1 -> "All Saints' Day"
        date.month == Month.NOVEMBER && date.dayOfMonth == 2 -> "All Souls' Day"
        date.month == Month.DECEMBER && date.dayOfMonth == 8 -> "Immaculate Conception"
        date.dayOfWeek == DayOfWeek.SUNDAY -> "Sunday of ${season.displayName}"
        else -> "${season.displayName} Weekday"
    }

    private fun getRank(date: LocalDate): CelebrationRank = when {
        date.month == Month.DECEMBER && date.dayOfMonth == 25 -> CelebrationRank.SOLEMNITY
        date.month == Month.JANUARY && date.dayOfMonth == 1 -> CelebrationRank.SOLEMNITY
        date.month == Month.AUGUST && date.dayOfMonth == 15 -> CelebrationRank.SOLEMNITY
        date.month == Month.NOVEMBER && date.dayOfMonth == 1 -> CelebrationRank.SOLEMNITY
        date.month == Month.DECEMBER && date.dayOfMonth == 8 -> CelebrationRank.SOLEMNITY
        date.dayOfWeek == DayOfWeek.SUNDAY -> CelebrationRank.SUNDAY
        else -> CelebrationRank.WEEKDAY
    }

    private fun getColor(date: LocalDate, season: LiturgicalSeason): LiturgicalColor = when {
        date.month == Month.DECEMBER && date.dayOfMonth == 25 -> LiturgicalColor.WHITE
        date.month == Month.NOVEMBER && date.dayOfMonth == 2 -> LiturgicalColor.VIOLET
        season == LiturgicalSeason.ADVENT -> LiturgicalColor.VIOLET
        season == LiturgicalSeason.CHRISTMAS -> LiturgicalColor.WHITE
        season == LiturgicalSeason.LENT -> LiturgicalColor.VIOLET
        season == LiturgicalSeason.EASTER -> LiturgicalColor.WHITE
        season == LiturgicalSeason.PENTECOST -> LiturgicalColor.RED
        season == LiturgicalSeason.ORDINARY_TIME -> LiturgicalColor.GREEN
        else -> LiturgicalColor.GREEN
    }

    private fun getSaint(date: LocalDate): String? = when {
        date.month == Month.JANUARY && date.dayOfMonth == 28 -> "St. Thomas Aquinas"
        date.month == Month.FEBRUARY && date.dayOfMonth == 14 -> "Sts. Cyril and Methodius"
        date.month == Month.MARCH && date.dayOfMonth == 17 -> "St. Patrick"
        date.month == Month.APRIL && date.dayOfMonth == 29 -> "St. Catherine of Siena"
        date.month == Month.MAY && date.dayOfMonth == 13 -> "Our Lady of Fatima"
        date.month == Month.JUNE && date.dayOfMonth == 13 -> "St. Anthony of Padua"
        date.month == Month.JULY && date.dayOfMonth == 11 -> "St. Benedict"
        date.month == Month.AUGUST && date.dayOfMonth == 28 -> "St. Augustine"
        date.month == Month.SEPTEMBER && date.dayOfMonth == 15 -> "Our Lady of Sorrows"
        date.month == Month.SEPTEMBER && date.dayOfMonth == 23 -> "St. Padre Pio"
        date.month == Month.OCTOBER && date.dayOfMonth == 1 -> "St. Thérèse of Lisieux"
        date.month == Month.OCTOBER && date.dayOfMonth == 4 -> "St. Francis of Assisi"
        date.month == Month.OCTOBER && date.dayOfMonth == 7 -> "Our Lady of the Rosary"
        date.month == Month.NOVEMBER && date.dayOfMonth == 3 -> "St. Martin de Porres"
        date.month == Month.DECEMBER && date.dayOfMonth == 6 -> "St. Nicholas"
        date.month == Month.DECEMBER && date.dayOfMonth == 12 -> "Our Lady of Guadalupe"
        else -> null
    }
}
