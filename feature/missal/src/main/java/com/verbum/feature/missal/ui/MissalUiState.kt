package com.verbum.feature.missal.ui

import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.feature.missal.domain.model.DailyReadings
import java.time.LocalDate

sealed interface MissalUiState {
    data object Loading : MissalUiState
    data class Loaded(
        val dailyReadings: DailyReadings,
        val selectedDate: LocalDate,
        val selectedSeason: LiturgicalSeason,
        val isTodaySelected: Boolean,
        val weekDays: List<LocalDate>,
        val weekLiturgicalDays: Map<LocalDate, LiturgicalDayInfo>,
        val isCommentaryExpanded: Boolean = false,
        val isRefreshing: Boolean = false,
    ) : MissalUiState
    data class Error(val message: String) : MissalUiState
}
