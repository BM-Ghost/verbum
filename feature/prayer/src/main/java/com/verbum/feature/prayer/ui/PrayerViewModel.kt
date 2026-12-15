package com.verbum.feature.prayer.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.verbum.core.common.model.CoreLiturgicalCalendarEngine
import com.verbum.core.common.model.DailyReadingsData
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.common.model.MissalReadingItem
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.database.dao.MissalDao
import com.verbum.feature.prayer.data.PrayerProgressStore
import com.verbum.feature.prayer.data.PrayerRepository
import com.verbum.feature.prayer.domain.PrayerMatchingContext
import com.verbum.feature.prayer.domain.PrayerRelevanceEngine
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject

@HiltViewModel
class PrayerViewModel @Inject constructor(
    private val prayerRepository: PrayerRepository,
    private val progressStore: PrayerProgressStore,
    private val missalDao: MissalDao,
) : ViewModel() {

    private val relevanceEngine = PrayerRelevanceEngine()
    private val selectedCategoryFlow = MutableStateFlow<PrayerCategory?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val isSyncingFlow = MutableStateFlow(false)
    private val currentSeasonFlow = MutableStateFlow(CoreLiturgicalCalendarEngine.computeSeason(LocalDate.now()))

    private val _uiState = MutableStateFlow<PrayerUiState>(PrayerUiState.Loading)
    val uiState: StateFlow<PrayerUiState> = _uiState.asStateFlow()

    init {
        observePrayers()
        syncOpenFeeds(forceRefresh = false)
    }

    fun selectCategory(category: PrayerCategory?) {
        selectedCategoryFlow.value = category
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun refreshRecommendations(season: LiturgicalSeason) {
        currentSeasonFlow.value = season
    }

    fun refreshAll(season: LiturgicalSeason) {
        currentSeasonFlow.value = season
        syncOpenFeeds(forceRefresh = true)
    }

    private fun syncOpenFeeds(forceRefresh: Boolean) {
        viewModelScope.launch {
            isSyncingFlow.value = true
            runCatching { prayerRepository.refreshSupplementaryPrayers(forceRefresh = forceRefresh) }
            isSyncingFlow.value = false
        }
    }

    private fun observePrayers() {
        viewModelScope.launch {
            combine(
                prayerRepository.getAllPrayers(),
                progressStore.novenaProgress,
                progressStore.engagementHistory,
                selectedCategoryFlow,
                searchQueryFlow,
                isSyncingFlow,
                currentSeasonFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val prayers = values[0] as List<Prayer>
                @Suppress("UNCHECKED_CAST")
                val novenaProgress = values[1] as Map<String, com.verbum.feature.prayer.data.NovenaProgress>
                val selectedCategory = values[3] as PrayerCategory?
                val searchQuery = values[4] as String
                val isSyncing = values[5] as Boolean
                val season = values[6] as LiturgicalSeason

                val grouped = prayers.groupBy { it.category }
                val readingProfile = runCatching { prayerRepository.buildUserReadingProfile() }
                    .getOrDefault(com.verbum.feature.prayer.domain.UserReadingProfile.EMPTY)
                val cachedDailyReadings = loadCachedDailyReadingsForToday(season)

                val context = PrayerMatchingContext(
                    season = season,
                    dateTime = ZonedDateTime.now(),
                    dailyReadings = cachedDailyReadings,
                    readingProfile = readingProfile,
                    activeNovenaProgress = novenaProgress,
                    recentlyPrayedToday = progressStore.prayedTodayIds(),
                )

                val suggested = relevanceEngine.recommend(prayers, context, limit = 6)
                val novenas = relevanceEngine.recommendedNovenas(prayers, context, limit = 3)
                val insightSummary = buildInsightSummary(season, cachedDailyReadings, readingProfile.summaryLabel)

                PrayerUiState.Loaded(
                    prayersByCategory = grouped,
                    selectedCategory = selectedCategory,
                    searchQuery = searchQuery,
                    suggestedPrayers = suggested,
                    suggestedNovenas = novenas,
                    readingInsightSummary = insightSummary,
                    novenaProgress = novenaProgress,
                    isSyncingOpenFeeds = isSyncing,
                ) as PrayerUiState
            }
                .catch { e ->
                    emit(PrayerUiState.Error(e.message ?: "Failed to load prayers"))
                }
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    private suspend fun loadCachedDailyReadingsForToday(season: LiturgicalSeason): DailyReadingsData? {
        val today = LocalDate.now()
        val key = today.toString()
        val entities = runCatching { missalDao.getReadingsByDateImmediate(key) }.getOrNull().orEmpty()
        if (entities.isEmpty()) return null
        val items = entities.map { entity ->
            MissalReadingItem(
                id = entity.id,
                type = MissalReadingType.fromStorageKey(entity.readingType),
                title = entity.title,
                reference = entity.reference,
                text = entity.text,
            )
        }.sortedBy { it.type.sortOrder }
        return DailyReadingsData(
            dateKey = key,
            date = key,
            season = season,
            feastOrMemorial = entities.firstOrNull()?.feastOrMemorial,
            readings = items,
        )
    }

    private fun buildInsightSummary(
        season: LiturgicalSeason,
        dailyReadings: DailyReadingsData?,
        profileSummary: String?,
    ): String {
        val parts = mutableListOf(season.displayName)
        dailyReadings?.gospel?.reference?.let { parts.add("Today's Gospel ($it)") }
        profileSummary?.let { parts.add(it) }
        return "Matched to ${parts.joinToString(" · ")}"
    }
}
