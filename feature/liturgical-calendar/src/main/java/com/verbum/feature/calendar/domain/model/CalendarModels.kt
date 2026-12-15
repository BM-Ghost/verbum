package com.verbum.feature.calendar.domain.model

import com.verbum.core.common.model.LiturgicalSeason

typealias LiturgicalDay = com.verbum.core.common.model.LiturgicalDayInfo
typealias CelebrationRank = com.verbum.core.common.model.CelebrationRank
typealias LiturgicalColor = com.verbum.core.common.model.LiturgicalColor

data class LiturgicalWeek(
    val weekNumber: Int,
    val season: LiturgicalSeason,
    val days: List<LiturgicalDay>,
)
