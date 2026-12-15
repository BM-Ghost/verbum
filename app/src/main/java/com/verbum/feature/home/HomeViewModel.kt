package com.verbum.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.verbum.core.common.model.CelebrationRank
import com.verbum.core.common.model.CoreLiturgicalCalendarEngine
import com.verbum.core.common.model.DailyReadingsData
import com.verbum.core.common.model.LiturgicalColor
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.feature.bible.domain.GetContinueReadingUseCase
import com.verbum.feature.missal.data.MissalRepository
import com.verbum.feature.prayer.data.PrayerProgressStore
import com.verbum.feature.prayer.data.PrayerRepository
import com.verbum.feature.prayer.domain.PrayerMatchingContext
import com.verbum.feature.prayer.domain.PrayerRecommendation
import com.verbum.feature.prayer.domain.PrayerRelevanceEngine
import com.verbum.feature.prayer.domain.UserReadingProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getContinueReading: GetContinueReadingUseCase,
    private val missalRepository: MissalRepository,
    private val prayerRepository: PrayerRepository,
    private val progressStore: PrayerProgressStore,
) : ViewModel() {

    private val relevanceEngine = PrayerRelevanceEngine()
    private var latestDailyReadings: DailyReadingsData? = null
    private var currentSeason: LiturgicalSeason = CoreLiturgicalCalendarEngine.computeSeason(LocalDate.now())
    private var massJob: Job? = null
    private var prayerJob: Job? = null

    val continueReading = getContinueReading()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    data class VerseOfDay(
        val text: String,
        val reference: String,
    )

    data class TodaysMass(
        val title: String,
        val subtitle: String? = null,
        val firstReading: String,
        val gospel: String,
        val color: LiturgicalColor = LiturgicalColor.GREEN,
        val rank: CelebrationRank = CelebrationRank.WEEKDAY,
    )

    private val _verseOfDay = MutableStateFlow(
        VerseOfDay(
            text = "In the beginning was the Word, and the Word was with God, and the Word was God.",
            reference = "John 1:1",
        )
    )
    val verseOfDay: StateFlow<VerseOfDay> = _verseOfDay.asStateFlow()

    private val _todaysMass = MutableStateFlow(initialTodaysMass())
    val todaysMass: StateFlow<TodaysMass> = _todaysMass.asStateFlow()

    private val _suggestedPrayer = MutableStateFlow<PrayerRecommendation?>(null)
    val suggestedPrayer: StateFlow<PrayerRecommendation?> = _suggestedPrayer.asStateFlow()

    init {
        refresh(currentSeason)
    }

    fun refresh(season: LiturgicalSeason) {
        currentSeason = season
        refreshSuggestedPrayer(season)
        loadTodaysMass()
    }

    fun refreshSuggestedPrayer(season: LiturgicalSeason) {
        currentSeason = season
        prayerJob?.cancel()
        prayerJob = viewModelScope.launch {
            val prayers = runCatching { prayerRepository.getAllPrayersImmediate(includeSupplementary = true) }
                .getOrDefault(emptyList())
            if (prayers.isEmpty()) return@launch

            val readingProfile = runCatching { prayerRepository.buildUserReadingProfile() }
                .getOrDefault(UserReadingProfile.EMPTY)
            val context = PrayerMatchingContext(
                season = currentSeason,
                dateTime = ZonedDateTime.now(),
                dailyReadings = latestDailyReadings ?: missalRepository.cachedDailyReadings(LocalDate.now()),
                readingProfile = readingProfile,
                activeNovenaProgress = progressStore.novenaProgress.value,
                recentlyPrayedToday = progressStore.prayedTodayIds(),
            )
            _suggestedPrayer.value = relevanceEngine.topHomePrayer(prayers, context)
        }
    }

    fun loadTodaysMass() {
        massJob?.cancel()
        massJob = viewModelScope.launch {
            val daily = runCatching { missalRepository.fetchDailyReadings(LocalDate.now()) }.getOrNull() ?: return@launch
            latestDailyReadings = daily
            currentSeason = daily.season

            val first = daily.firstReading?.let { "First Reading: ${it.reference}" }
                ?: "Tap to view today's readings"
            val gospel = daily.gospel?.let { "Gospel: ${it.reference}" } ?: daily.date

            _todaysMass.value = TodaysMass(
                title = daily.primaryTitle,
                subtitle = daily.liturgicalTitle,
                firstReading = first,
                gospel = gospel,
                color = daily.liturgicalColor,
                rank = daily.rank,
            )

            missalRepository.gospelHighlight(daily)?.let { (text, ref) ->
                _verseOfDay.value = VerseOfDay(text = text, reference = ref)
            }

            refreshSuggestedPrayer(daily.season)
        }
    }

    private fun initialTodaysMass(): TodaysMass {
        val today = LocalDate.now()
        val localDay = missalRepository.cachedLiturgicalDay(today)
        latestDailyReadings = missalRepository.cachedDailyReadings(today)
        return TodaysMass(
            title = localDay.celebration,
            subtitle = null,
            firstReading = "Loading today's First Reading\u2026",
            gospel = "Loading today's Gospel\u2026",
            color = localDay.liturgicalColor,
            rank = localDay.rank,
        )
    }

    fun seasonEmoji(season: LiturgicalSeason): String = when (season) {
        LiturgicalSeason.ADVENT -> "\uD83D\uDD6F\uFE0F"
        LiturgicalSeason.CHRISTMAS -> "\u2B50"
        LiturgicalSeason.LENT -> "\u271D\uFE0F"
        LiturgicalSeason.EASTER -> "\uD83C\uDF1E"
        LiturgicalSeason.PENTECOST -> "\uD83D\uDD25"
        LiturgicalSeason.ORDINARY_TIME -> "\uD83C\uDF3F"
    }

    fun seasonGreeting(season: LiturgicalSeason): String = when (season) {
        LiturgicalSeason.ADVENT -> "Prepare the way of the Lord"
        LiturgicalSeason.CHRISTMAS -> "The Word became flesh and dwelt among us"
        LiturgicalSeason.LENT -> "Return to the Lord with all your heart"
        LiturgicalSeason.EASTER -> "He is risen! Alleluia!"
        LiturgicalSeason.PENTECOST -> "Come, Holy Spirit, fill the hearts of your faithful"
        LiturgicalSeason.ORDINARY_TIME -> "Grow in the grace and knowledge of our Lord"
    }

    fun seasonPrayer(season: LiturgicalSeason): String = when (season) {
        LiturgicalSeason.ADVENT -> "Come, Lord Jesus. Fill our hearts with hope as we await your coming."
        LiturgicalSeason.CHRISTMAS -> "O God, who wonderfully created human dignity and still more wonderfully restored it, grant that we may share in the divinity of Christ."
        LiturgicalSeason.LENT -> "Lord, grant us the grace of true repentance. Help us turn our hearts back to You."
        LiturgicalSeason.EASTER -> "God of life, through the resurrection of your Son, you have filled us with joy. Help us be witnesses of your love."
        LiturgicalSeason.PENTECOST -> "Come, Holy Spirit, enkindle in us the fire of your love. Send forth your Spirit and renew the face of the earth."
        LiturgicalSeason.ORDINARY_TIME -> "Lord, guide our steps today. May we grow closer to You in all that we do."
    }
}
