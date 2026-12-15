package com.verbum.app.bootstrap

import com.verbum.core.common.dispatcher.Dispatcher
import com.verbum.core.common.dispatcher.VerbumDispatcher
import com.verbum.core.network.sync.SyncMetadataStore
import com.verbum.feature.missal.data.MissalRepository
import com.verbum.feature.prayer.data.PrayerRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates throttled background offline synchronization across LitCal v5,
 * Evangelizo daily Mass readings (rolling 31-day horizon: `today - 1 .. today + 30`),
 * and open-source prayer feeds.
 *
 * - Runs quietly at app launch and when returning to the foreground (`onStart`).
 * - Throttled to at most once every 12 hours unless the cached Missal horizon falls below 25 days.
 * - Never overwrites unchanged local data (ETag / Last-Modified + SHA-256 diff).
 * - Exits silently without disturbing offline storage when there is no internet connection.
 */
@Singleton
class OfflineSyncCoordinator @Inject constructor(
    private val missalRepository: MissalRepository,
    private val prayerRepository: PrayerRepository,
    private val metadataStore: SyncMetadataStore,
    @Dispatcher(VerbumDispatcher.IO) private val ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val syncMutex = Mutex()

    fun syncIfNeeded(force: Boolean = false) {
        scope.launch {
            runSyncIfNeeded(force = force)
        }
    }

    suspend fun runSyncIfNeeded(
        referenceDate: LocalDate = LocalDate.now(),
        force: Boolean = false,
    ) {
        if (!syncMutex.tryLock()) return
        try {
            val existingMeta = metadataStore.metadata(COORDINATOR_META_KEY)
            val cachedAhead = missalRepository.cachedHorizonDayCount(referenceDate, HORIZON_DAYS_AHEAD)
            val intervalElapsed = existingMeta?.needsOnlineCheck(MIN_SYNC_INTERVAL_MILLIS) ?: true
            val horizonLow = cachedAhead < MIN_HEALTHY_HORIZON_DAYS

            if (!force && !intervalElapsed && !horizonLow) {
                return
            }

            coroutineScope {
                val missalJob = async {
                    runCatching {
                        missalRepository.syncOfflineHorizon(
                            referenceDate = referenceDate,
                            daysAhead = HORIZON_DAYS_AHEAD,
                            daysBehind = HORIZON_DAYS_BEHIND,
                        )
                    }.onSuccess { summary ->
                        Timber.i(
                            "OfflineSync Missal horizon: new=%d updated=%d skipped=%d cachedAhead=%d",
                            summary.fetchedNew,
                            summary.updatedChanged,
                            summary.skippedUnchanged,
                            summary.cachedHorizonDays,
                        )
                    }.onFailure { err ->
                        Timber.d(err, "OfflineSync Missal skipped (offline or unavailable)")
                    }
                }

                val prayersJob = async {
                    runCatching {
                        prayerRepository.refreshSupplementaryPrayers(forceRefresh = false)
                    }.onFailure { err ->
                        Timber.d(err, "OfflineSync prayers skipped (offline or unavailable)")
                    }
                }

                missalJob.await()
                prayersJob.await()
            }

            metadataStore.recordUpdated(
                key = COORDINATOR_META_KEY,
                sha256 = "horizon_${missalRepository.cachedHorizonDayCount(referenceDate, HORIZON_DAYS_AHEAD)}",
            )
        } finally {
            syncMutex.unlock()
        }
    }

    private companion object {
        const val COORDINATOR_META_KEY = "offline_sync_coordinator_last_run"
        const val MIN_SYNC_INTERVAL_MILLIS = 12L * 60L * 60L * 1000L
        const val HORIZON_DAYS_AHEAD = 30
        const val HORIZON_DAYS_BEHIND = 1
        const val MIN_HEALTHY_HORIZON_DAYS = 25
    }
}
