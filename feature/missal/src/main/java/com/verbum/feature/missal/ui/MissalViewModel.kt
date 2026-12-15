package com.verbum.feature.missal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.verbum.core.common.model.CoreLiturgicalCalendarEngine
import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.feature.missal.data.MissalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

@HiltViewModel
class MissalViewModel @Inject constructor(
    private val repository: MissalRepository,
) : ViewModel() {

    private var selectedDate: LocalDate = LocalDate.now()
    private var loadJob: Job? = null

    private val _selectedSeason = MutableStateFlow(CoreLiturgicalCalendarEngine.computeSeason(selectedDate))
    val selectedSeason: StateFlow<LiturgicalSeason> = _selectedSeason.asStateFlow()

    private val _uiState = MutableStateFlow<MissalUiState>(MissalUiState.Loading)
    val uiState: StateFlow<MissalUiState> = _uiState.asStateFlow()

    init {
        loadReadings(forceRefresh = false)
    }

    fun selectDate(date: LocalDate) {
        if (date == selectedDate && _uiState.value is MissalUiState.Loaded) return
        selectedDate = date
        _selectedSeason.value = repository.cachedLiturgicalDay(date).season
        loadReadings(forceRefresh = false)
    }

    fun stepWeek(deltaWeeks: Long) {
        selectDate(selectedDate.plusWeeks(deltaWeeks))
    }

    fun goToToday() {
        val today = LocalDate.now()
        if (selectedDate == today && _uiState.value is MissalUiState.Loaded) return
        selectedDate = today
        _selectedSeason.value = repository.cachedLiturgicalDay(today).season
        loadReadings(forceRefresh = false)
    }

    fun refresh() {
        loadReadings(forceRefresh = true)
    }

    fun toggleCommentary() {
        val current = _uiState.value as? MissalUiState.Loaded ?: return
        _uiState.value = current.copy(isCommentaryExpanded = !current.isCommentaryExpanded)
    }

    fun expandCommentary() {
        val current = _uiState.value as? MissalUiState.Loaded ?: return
        if (!current.isCommentaryExpanded) {
            _uiState.value = current.copy(isCommentaryExpanded = true)
        }
    }

    fun isTodaySelected(): Boolean = selectedDate == LocalDate.now()

    private fun loadReadings(forceRefresh: Boolean) {
        val date = selectedDate
        val week = computeWeekDays(date)
        val initialWeekMap = week.associateWith { repository.cachedLiturgicalDay(it) }

        if (!forceRefresh) {
            repository.cachedDailyReadings(date)?.let { cached ->
                _selectedSeason.value = cached.season
                _uiState.value = MissalUiState.Loaded(
                    dailyReadings = cached,
                    selectedDate = date,
                    selectedSeason = cached.season,
                    isTodaySelected = date == LocalDate.now(),
                    weekDays = week,
                    weekLiturgicalDays = initialWeekMap,
                )
            } ?: run {
                val prev = _uiState.value as? MissalUiState.Loaded
                if (prev != null) {
                    _uiState.value = prev.copy(
                        selectedDate = date,
                        selectedSeason = repository.cachedLiturgicalDay(date).season,
                        isTodaySelected = date == LocalDate.now(),
                        weekDays = week,
                        weekLiturgicalDays = initialWeekMap,
                        isRefreshing = true,
                    )
                } else {
                    _uiState.value = MissalUiState.Loading
                }
            }
        } else {
            val prev = _uiState.value as? MissalUiState.Loaded
            if (prev != null) {
                _uiState.value = prev.copy(isRefreshing = true)
            }
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            runCatching { repository.hydrateYear(date.year) }
            val result = runCatching { repository.fetchDailyReadings(date, forceRefresh) }
            result.fold(
                onSuccess = { daily ->
                    _selectedSeason.value = daily.season
                    val hydratedWeek = week.associateWith { repository.cachedLiturgicalDay(it) }
                    _uiState.value = MissalUiState.Loaded(
                        dailyReadings = daily,
                        selectedDate = date,
                        selectedSeason = daily.season,
                        isTodaySelected = date == LocalDate.now(),
                        weekDays = week,
                        weekLiturgicalDays = hydratedWeek,
                        isCommentaryExpanded = false,
                        isRefreshing = false,
                    )
                },
                onFailure = { e ->
                    _uiState.value = MissalUiState.Error(e.message ?: "Failed to load Mass readings")
                },
            )
        }
    }

    private fun computeWeekDays(date: LocalDate): List<LocalDate> {
        val sunday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        return (0L..6L).map { sunday.plusDays(it) }
    }
}
