package com.verbum.feature.calendar.ui

import com.verbum.feature.calendar.domain.model.LiturgicalDay
import java.time.YearMonth

sealed interface CalendarUiState {
    data object Loading : CalendarUiState
    data class Success(
        val currentMonth: YearMonth,
        val days: List<LiturgicalDay>,
        val selectedDay: LiturgicalDay,
        val today: LiturgicalDay,
        val isLoadingCalendar: Boolean = false,
    ) : CalendarUiState
    data class Error(val message: String) : CalendarUiState
}
