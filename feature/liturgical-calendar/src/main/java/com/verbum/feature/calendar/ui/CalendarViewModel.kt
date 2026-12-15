package com.verbum.feature.calendar.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.verbum.core.network.service.LiturgicalCalendarService
import com.verbum.feature.calendar.domain.GetLiturgicalDayUseCase
import com.verbum.feature.calendar.domain.GetMonthCalendarUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val getLiturgicalDay: GetLiturgicalDayUseCase,
    private val getMonthCalendar: GetMonthCalendarUseCase,
    private val calendarService: LiturgicalCalendarService,
) : ViewModel() {

    private val _uiState = MutableStateFlow<CalendarUiState>(CalendarUiState.Loading)
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    init {
        loadMonth(YearMonth.now(), selectDate = LocalDate.now())
    }

    fun loadMonth(yearMonth: YearMonth, selectDate: LocalDate? = null) {
        val targetDate = selectDate ?: yearMonth.atDay(1)
        val initialDays = (1..yearMonth.lengthOfMonth()).map { day ->
            calendarService.cachedDayOrFallback(yearMonth.atDay(day))
        }
        val today = calendarService.cachedDayOrFallback(LocalDate.now())
        val selectedDay = initialDays.firstOrNull { it.date == targetDate }
            ?: calendarService.cachedDayOrFallback(targetDate)

        _uiState.value = CalendarUiState.Success(
            currentMonth = yearMonth,
            days = initialDays,
            selectedDay = selectedDay,
            today = today,
            isLoadingCalendar = true,
        )

        hydrateYear(yearMonth, targetDate)
    }

    private fun hydrateYear(yearMonth: YearMonth, selectedDate: LocalDate) {
        viewModelScope.launch {
            runCatching { calendarService.calendarForYear(yearMonth.year) }
            val current = _uiState.value as? CalendarUiState.Success ?: return@launch
            if (current.currentMonth != yearMonth) return@launch

            val refreshedDays = (1..yearMonth.lengthOfMonth()).map { day ->
                calendarService.cachedDayOrFallback(yearMonth.atDay(day))
            }
            val refreshedToday = calendarService.cachedDayOrFallback(LocalDate.now())
            val refreshedSelected = refreshedDays.firstOrNull { it.date == current.selectedDay.date }
                ?: calendarService.cachedDayOrFallback(selectedDate)

            _uiState.value = current.copy(
                days = refreshedDays,
                selectedDay = refreshedSelected,
                today = refreshedToday,
                isLoadingCalendar = false,
            )
        }
    }

    fun selectDay(date: LocalDate) {
        val current = _uiState.value
        if (current is CalendarUiState.Success) {
            val day = current.days.find { it.date == date } ?: calendarService.cachedDayOrFallback(date)
            _uiState.value = current.copy(selectedDay = day)
        }
    }

    fun goToToday() {
        val today = LocalDate.now()
        loadMonth(YearMonth.from(today), selectDate = today)
    }

    fun nextMonth() {
        val current = _uiState.value
        if (current is CalendarUiState.Success) {
            val next = current.currentMonth.plusMonths(1)
            loadMonth(next, selectDate = next.atDay(1))
        }
    }

    fun previousMonth() {
        val current = _uiState.value
        if (current is CalendarUiState.Success) {
            val prev = current.currentMonth.minusMonths(1)
            loadMonth(prev, selectDate = prev.atDay(1))
        }
    }
}
