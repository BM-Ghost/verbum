package com.verbum.feature.prayer.data

import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.feature.prayer.domain.UserReadingProfile
import com.verbum.feature.prayer.domain.model.Prayer
import kotlinx.coroutines.flow.Flow

interface PrayerRepository {
    fun getAll(): Flow<List<Prayer>>
    fun getAllPrayers(): Flow<List<Prayer>>
    fun getPrayersForSeason(season: LiturgicalSeason): Flow<List<Prayer>>
    suspend fun getPrayerById(id: String): Prayer?
    suspend fun getAllPrayersImmediate(includeSupplementary: Boolean = true): List<Prayer>
    suspend fun refreshSupplementaryPrayers(forceRefresh: Boolean = false): List<Prayer>
    suspend fun buildUserReadingProfile(nowEpochMillis: Long = System.currentTimeMillis()): UserReadingProfile
}
