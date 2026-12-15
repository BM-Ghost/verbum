package com.verbum.feature.prayer.ui

import com.verbum.feature.prayer.data.NovenaProgress
import com.verbum.feature.prayer.domain.PrayerRecommendation
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory

sealed interface PrayerUiState {
    data object Loading : PrayerUiState
    data class Loaded(
        val prayersByCategory: Map<PrayerCategory, List<Prayer>>,
        val selectedCategory: PrayerCategory? = null,
        val searchQuery: String = "",
        val suggestedPrayers: List<PrayerRecommendation> = emptyList(),
        val suggestedNovenas: List<PrayerRecommendation> = emptyList(),
        val readingInsightSummary: String? = null,
        val novenaProgress: Map<String, NovenaProgress> = emptyMap(),
        val isSyncingOpenFeeds: Boolean = false,
    ) : PrayerUiState {
        val categories: List<PrayerCategory>
            get() = PrayerCategory.entries.filter { !prayersByCategory[it].isNullOrEmpty() }

        val activeSuggestions: List<PrayerRecommendation>
            get() = when (selectedCategory) {
                PrayerCategory.NOVENA -> suggestedNovenas
                null -> suggestedPrayers
                else -> emptyList()
            }
    }
    data class Error(val message: String) : PrayerUiState
}

sealed interface PrayerDetailUiState {
    data object Loading : PrayerDetailUiState
    data class Loaded(
        val prayer: Prayer,
        val novenaProgress: NovenaProgress = NovenaProgress(),
        val hasPrayedToday: Boolean = false,
    ) : PrayerDetailUiState
    data class Error(val message: String) : PrayerDetailUiState
}
