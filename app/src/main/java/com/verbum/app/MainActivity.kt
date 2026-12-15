package com.verbum.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.verbum.app.bootstrap.DataBootstrapCoordinator
import com.verbum.app.bootstrap.OfflineSyncCoordinator
import com.verbum.app.icon.SeasonalIconManager
import com.verbum.app.navigation.VerbumApp
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.ui.theme.VerbumTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var seasonalIconManager: SeasonalIconManager
    @Inject lateinit var dataBootstrapCoordinator: DataBootstrapCoordinator
    @Inject lateinit var offlineSyncCoordinator: OfflineSyncCoordinator

    override fun onStart() {
        super.onStart()
        offlineSyncCoordinator.syncIfNeeded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !dataBootstrapCoordinator.criticalDataReady.value }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val season = LiturgicalSeasonProvider.currentSeason.value
        seasonalIconManager.updateIcon(season)

        setContent {
            val currentSeason by LiturgicalSeasonProvider.currentSeason
                .collectAsStateWithLifecycle()

            VerbumTheme(liturgicalSeason = currentSeason) {
                VerbumApp()
            }
        }
    }
}

/**
 * Authoritative current Liturgical Season provider backed by [com.verbum.core.common.model.CoreLiturgicalCalendarEngine].
 */
object LiturgicalSeasonProvider {
    val currentSeason = MutableStateFlow(calculateSeason())

    private fun calculateSeason(): LiturgicalSeason {
        return com.verbum.core.common.model.CoreLiturgicalCalendarEngine.computeSeason(java.time.LocalDate.now())
    }
}
