package com.verbum.feature.prayer.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.verbum.feature.prayer.data.PrayerProgressStore
import com.verbum.feature.prayer.domain.GetPrayerByIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class PrayerDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getPrayerById: GetPrayerByIdUseCase,
    private val progressStore: PrayerProgressStore,
) : ViewModel() {

    private val prayerId: String = savedStateHandle.get<String>("prayerId").orEmpty().also {
        Timber.d("PrayerDetailViewModel initialized with prayerId='$it'")
    }

    private val _uiState = MutableStateFlow<PrayerDetailUiState>(PrayerDetailUiState.Loading)
    val uiState: StateFlow<PrayerDetailUiState> = _uiState.asStateFlow()

    init {
        loadPrayer()
        observeProgress()
    }

    fun retry() {
        loadPrayer()
    }

    fun toggleNovenaDay(dayNumber: Int) {
        if (prayerId.isBlank()) return
        progressStore.toggleNovenaDay(dayNumber, prayerId)
    }

    fun resetNovena() {
        if (prayerId.isBlank()) return
        progressStore.resetNovena(prayerId)
    }

    fun markPrayedToday() {
        if (prayerId.isBlank()) return
        progressStore.recordPrayerOpened(prayerId)
    }

    private fun loadPrayer() {
        viewModelScope.launch {
            _uiState.value = PrayerDetailUiState.Loading
            if (prayerId.isBlank()) {
                _uiState.value = PrayerDetailUiState.Error("Prayer not found")
                return@launch
            }

            val prayer = getPrayerById(prayerId)
            _uiState.value = if (prayer != null) {
                PrayerDetailUiState.Loaded(
                    prayer = prayer,
                    novenaProgress = progressStore.progressFor(prayer.id),
                    hasPrayedToday = progressStore.hasPrayedToday(prayer.id),
                )
            } else {
                Timber.e("Prayer not found for ID: $prayerId")
                PrayerDetailUiState.Error("Prayer not found")
            }
        }
    }

    private fun observeProgress() {
        viewModelScope.launch {
            combine(
                progressStore.novenaProgress,
                progressStore.engagementHistory,
            ) { novenaMap, _ ->
                novenaMap[prayerId] to progressStore.hasPrayedToday(prayerId)
            }.collect { (progress, prayedToday) ->
                val current = _uiState.value as? PrayerDetailUiState.Loaded ?: return@collect
                _uiState.value = current.copy(
                    novenaProgress = progress ?: com.verbum.feature.prayer.data.NovenaProgress(),
                    hasPrayedToday = prayedToday,
                )
            }
        }
    }
}
