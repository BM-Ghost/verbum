package com.verbum.feature.missal.data

import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.feature.missal.domain.model.DailyReadings
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class MissalSyncSummary(
    val fetchedNew: Int,
    val updatedChanged: Int,
    val skippedUnchanged: Int,
    val cachedHorizonDays: Int,
)

interface MissalRepository {
    suspend fun getReading(date: String): DailyReadings
    fun getDailyReadings(date: String): Flow<DailyReadings>
    suspend fun fetchDailyReadings(date: LocalDate, forceRefresh: Boolean = false): DailyReadings
    fun cachedDailyReadings(date: LocalDate): DailyReadings?
    fun cachedLiturgicalDay(date: LocalDate): LiturgicalDayInfo
    suspend fun hydrateYear(year: Int)
    suspend fun syncOfflineHorizon(
        referenceDate: LocalDate = LocalDate.now(),
        daysAhead: Int = 30,
        daysBehind: Int = 1,
    ): MissalSyncSummary
    fun cachedHorizonDayCount(referenceDate: LocalDate = LocalDate.now(), daysAhead: Int = 30): Int
    fun gospelHighlight(readings: DailyReadings): Pair<String, String>?
}
