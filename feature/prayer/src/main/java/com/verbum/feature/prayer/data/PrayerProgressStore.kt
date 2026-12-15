package com.verbum.feature.prayer.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class NovenaProgress(
    val completedDays: Set<Int> = emptySet(),
    val lastUpdatedEpochMillis: Long = 0L,
) {
    val isInProgress: Boolean
        get() = completedDays.isNotEmpty() && completedDays.size < 9

    val isCompleted: Boolean
        get() = completedDays.size >= 9

    val nextDayNumber: Int
        get() = (1..9).firstOrNull { it !in completedDays } ?: 9
}

data class PrayerEngagementEntry(
    val prayerId: String,
    val lastPrayedAtEpochMillis: Long,
    val totalCount: Int,
)

private data class NovenaProgressWire(
    val completedDays: List<Int> = emptyList(),
    val lastUpdatedEpochMillis: Long = 0L,
)

/**
 * Lightweight local store tracking 9-day novena progress and prayer engagement history.
 * Backed by SharedPreferences so UI state updates synchronously and feeds into [PrayerRelevanceEngine].
 */
@Singleton
class PrayerProgressStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    private val novenaMapAdapter = moshi.adapter<Map<String, NovenaProgressWire>>(
        Types.newParameterizedType(Map::class.java, String::class.java, NovenaProgressWire::class.java)
    )
    private val engagementMapAdapter = moshi.adapter<Map<String, PrayerEngagementEntry>>(
        Types.newParameterizedType(Map::class.java, String::class.java, PrayerEngagementEntry::class.java)
    )

    private val _novenaProgress = MutableStateFlow<Map<String, NovenaProgress>>(emptyMap())
    val novenaProgress: StateFlow<Map<String, NovenaProgress>> = _novenaProgress.asStateFlow()

    private val _engagementHistory = MutableStateFlow<Map<String, PrayerEngagementEntry>>(emptyMap())
    val engagementHistory: StateFlow<Map<String, PrayerEngagementEntry>> = _engagementHistory.asStateFlow()

    init {
        load()
    }

    fun progressFor(novenaId: String): NovenaProgress =
        _novenaProgress.value[novenaId] ?: NovenaProgress()

    fun toggleNovenaDay(
        dayNumber: Int,
        novenaId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        if (dayNumber !in 1..9) return
        val currentMap = _novenaProgress.value.toMutableMap()
        val current = currentMap[novenaId] ?: NovenaProgress(emptySet(), nowMillis)
        val updatedDays = current.completedDays.toMutableSet()
        if (dayNumber in updatedDays) {
            updatedDays.remove(dayNumber)
        } else {
            updatedDays.add(dayNumber)
        }
        if (updatedDays.isEmpty()) {
            currentMap.remove(novenaId)
        } else {
            currentMap[novenaId] = NovenaProgress(updatedDays.toSet(), nowMillis)
        }
        _novenaProgress.value = currentMap
        saveNovenaProgress(currentMap)
        recordPrayerOpened(novenaId, nowMillis)
    }

    fun resetNovena(novenaId: String) {
        val currentMap = _novenaProgress.value.toMutableMap()
        currentMap.remove(novenaId)
        _novenaProgress.value = currentMap
        saveNovenaProgress(currentMap)
    }

    fun recordPrayerOpened(
        prayerId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val currentMap = _engagementHistory.value.toMutableMap()
        val existing = currentMap[prayerId]
        currentMap[prayerId] = PrayerEngagementEntry(
            prayerId = prayerId,
            lastPrayedAtEpochMillis = nowMillis,
            totalCount = (existing?.totalCount ?: 0) + 1,
        )
        _engagementHistory.value = currentMap
        saveEngagement(currentMap)
    }

    fun hasPrayedToday(
        prayerId: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val entry = _engagementHistory.value[prayerId] ?: return false
        val prayedDate = Instant.ofEpochMilli(entry.lastPrayedAtEpochMillis).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return prayedDate == today
    }

    fun prayedTodayIds(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Set<String> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return _engagementHistory.value.mapNotNull { (id, entry) ->
            val date = Instant.ofEpochMilli(entry.lastPrayedAtEpochMillis).atZone(zoneId).toLocalDate()
            if (date == today) id else null
        }.toSet()
    }

    private fun load() {
        prefs.getString(KEY_NOVENA_PROGRESS, null)?.let { raw ->
            runCatching { novenaMapAdapter.fromJson(raw) }.getOrNull()?.let { wireMap ->
                _novenaProgress.value = wireMap.mapValues { (_, wire) ->
                    NovenaProgress(wire.completedDays.toSet(), wire.lastUpdatedEpochMillis)
                }
            }
        }
        prefs.getString(KEY_ENGAGEMENT, null)?.let { raw ->
            runCatching { engagementMapAdapter.fromJson(raw) }.getOrNull()?.let { map ->
                _engagementHistory.value = map
            }
        }
    }

    private fun saveNovenaProgress(map: Map<String, NovenaProgress>) {
        val wire = map.mapValues { (_, v) -> NovenaProgressWire(v.completedDays.sorted(), v.lastUpdatedEpochMillis) }
        runCatching { novenaMapAdapter.toJson(wire) }.getOrNull()?.let { json ->
            prefs.edit().putString(KEY_NOVENA_PROGRESS, json).apply()
        }
    }

    private fun saveEngagement(map: Map<String, PrayerEngagementEntry>) {
        runCatching { engagementMapAdapter.toJson(map) }.getOrNull()?.let { json ->
            prefs.edit().putString(KEY_ENGAGEMENT, json).apply()
        }
    }

    private companion object {
        const val PREFS_NAME = "verbum_prayer_progress_prefs"
        const val KEY_NOVENA_PROGRESS = "verbum_novena_progress_v1"
        const val KEY_ENGAGEMENT = "verbum_prayer_engagement_v1"
    }
}
