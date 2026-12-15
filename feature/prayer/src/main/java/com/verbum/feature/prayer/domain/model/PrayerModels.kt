package com.verbum.feature.prayer.domain.model

import com.verbum.core.common.model.LiturgicalSeason

data class NovenaDay(
    val dayNumber: Int,
    val title: String,
    val intention: String,
    val prayerText: String,
    val scriptureRef: String? = null,
)

data class RosaryMystery(
    val number: Int,
    val title: String,
    val fruit: String,
    val clausula: String? = null,
    val scriptureRef: String,
    val scripturePassage: String,
    val meditation: String,
    val decadeVerses: List<String> = emptyList(),
    val closingPetition: String,
)

data class Prayer(
    val id: String,
    val title: String,
    val category: PrayerCategory,
    val text: String,
    val latinText: String? = null,
    val seasonRecommendation: LiturgicalSeason? = null,
    val themes: List<String> = emptyList(),
    val scriptureBooks: List<String> = emptyList(),
    val novenaDays: List<NovenaDay> = emptyList(),
    val rosaryMysteries: List<RosaryMystery> = emptyList(),
    val feastMonth: Int? = null,
    val feastDay: Int? = null,
    val source: String? = null,
) {
    val isNovena: Boolean
        get() = category == PrayerCategory.NOVENA || novenaDays.isNotEmpty()

    val isScripturalRosary: Boolean
        get() = rosaryMysteries.isNotEmpty()
}

enum class PrayerCategory(
    val displayName: String,
    val emoji: String,
    val slug: String,
) {
    NOVENA("Novenas", "\uD83D\uDD4A\uFE0F", "novena"),
    ROSARY("Rosary", "\uD83D\uDCFF", "rosary"),
    DEVOTION("Devotions", "\uD83D\uDD6F\uFE0F", "devotion"),
    MORNING("Morning Prayers", "\uD83C\uDF05", "morning"),
    EVENING("Evening Prayers", "\uD83C\uDF19", "evening"),
    SAINTS("Prayers to Saints", "\u2B50", "saints");

    companion object {
        fun fromSlug(slug: String): PrayerCategory = when (slug.trim().lowercase()) {
            "novena", "novenas" -> NOVENA
            "rosary" -> ROSARY
            "morning", "morning prayers" -> MORNING
            "evening", "evening prayers", "night" -> EVENING
            "saints", "prayers to saints", "saint" -> SAINTS
            else -> DEVOTION
        }
    }
}
