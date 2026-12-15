package com.verbum.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.verbum.app.BuildConfig
import com.verbum.core.common.model.ScriptureTargetSegment
import com.verbum.core.common.model.VerseLocation
import com.verbum.core.ui.theme.LocalLiturgicalSeason
import com.verbum.core.ui.theme.VerbumTheme
import com.verbum.feature.ai.ui.AiChatScreen
import com.verbum.feature.auth.ui.AuthScreen
import com.verbum.feature.bible.ui.BibleDiagnosticsScreen
import com.verbum.feature.bible.ui.BibleReaderScreen
import com.verbum.feature.bible.ui.BibleScreen
import com.verbum.feature.calendar.ui.LiturgicalCalendarScreen
import com.verbum.feature.community.ui.CommunityFeedScreen
import com.verbum.feature.community.ui.CreatePostScreen
import com.verbum.feature.home.HomeScreen
import com.verbum.feature.home.HomeViewModel
import com.verbum.feature.missal.ui.MissalScreen
import com.verbum.feature.missal.ui.MissalViewModel
import com.verbum.feature.prayer.ui.PrayerDetailScreen
import com.verbum.feature.prayer.ui.PrayerScreen
import com.verbum.feature.profile.ui.ProfileScreen

private const val NAV_ANIM_DURATION = 300

/**
 * Lightweight in-memory handoff for multi-segment Scripture navigation so Rosary, Novena,
 * Missal, Bible Search, and cross-book Next/Previous stepping never lose segments across route transitions.
 */
private object PassageNavStore {
    var segments: List<ScriptureTargetSegment>? = null
    var startIndex: Int = 0

    fun set(segments: List<ScriptureTargetSegment>, startIndex: Int = 0) {
        this.segments = segments
        this.startIndex = startIndex.coerceIn(0, (segments.size - 1).coerceAtLeast(0))
    }

    fun consume(): Pair<List<ScriptureTargetSegment>, Int>? {
        val segs = segments ?: return null
        val idx = startIndex
        segments = null
        startIndex = 0
        return segs to idx
    }
}

@Composable
fun VerbumApp() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val haptic = LocalHapticFeedback.current

    // Shared MissalViewModel so browsing another liturgical season in Missal adapts the
    // app chrome (bottom bar & FAB) and automatically resets when leaving the Missal tab.
    val missalViewModel: MissalViewModel = hiltViewModel()
    val missalSeason by missalViewModel.selectedSeason.collectAsStateWithLifecycle()
    val defaultSeason = LocalLiturgicalSeason.current

    val isOnMissalTab = currentDestination?.hierarchy?.any {
        it.route == VerbumDestination.Missal.route
    } == true

    // Reset Missal back to today's default season whenever the user navigates away from the Missal tab.
    var wasOnMissal by remember { mutableStateOf(false) }
    LaunchedEffect(currentDestination?.route) {
        val nowMissal = currentDestination?.route == VerbumDestination.Missal.route
        val nowBibleFromMissal = currentDestination?.route == VerbumDestination.BibleReader.route
        if (wasOnMissal && !nowMissal && !nowBibleFromMissal && !missalViewModel.isTodaySelected()) {
            missalViewModel.goToToday()
        }
        wasOnMissal = nowMissal
    }

    val activeSeason = if (isOnMissalTab) missalSeason else defaultSeason

    val showBottomBar = VerbumDestination.bottomNavItems.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    fun openPassages(
        segments: List<ScriptureTargetSegment>,
        startIndex: Int = 0,
        replaceTopReader: Boolean = false,
    ) {
        val target = segments.getOrNull(startIndex) ?: segments.firstOrNull() ?: return
        PassageNavStore.set(segments, startIndex)
        val route = VerbumDestination.BibleReader.createRoute(
            bookId = target.bookId,
            chapter = target.chapter,
            verse = target.firstVerse,
        )
        navController.navigate(route) {
            if (replaceTopReader) {
                // Replace the top BibleReader so exiting still pops straight back to Rosary / Missal / Home / Profile / Bible Search!
                popUpTo(VerbumDestination.BibleReader.route) { inclusive = true }
            }
        }
    }

    VerbumTheme(liturgicalSeason = activeSeason) {
        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        tonalElevation = 0.dp,
                        modifier = Modifier.shadow(
                            elevation = 8.dp,
                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        ),
                    ) {
                        VerbumDestination.bottomNavItems.forEach { destination ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == destination.route
                            } == true

                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) {
                                            destination.selectedIcon ?: return@NavigationBarItem
                                        } else {
                                            destination.unselectedIcon ?: return@NavigationBarItem
                                        },
                                        contentDescription = destination.title,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = destination.title,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                ),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (showBottomBar) {
                    FloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            navController.navigate(VerbumDestination.AiChat.route)
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 6.dp,
                            pressedElevation = 12.dp,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "Verbum AI",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = VerbumDestination.Home.route,
                modifier = Modifier.padding(innerPadding),
                enterTransition = {
                    fadeIn(animationSpec = tween(NAV_ANIM_DURATION)) +
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            initialOffset = { it / 4 },
                        )
                },
                exitTransition = {
                    fadeOut(animationSpec = tween(200))
                },
                popEnterTransition = {
                    fadeIn(animationSpec = tween(NAV_ANIM_DURATION)) +
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            initialOffset = { it / 4 },
                        )
                },
                popExitTransition = {
                    fadeOut(animationSpec = tween(200))
                },
            ) {
                // ── Home ──
                composable(VerbumDestination.Home.route) {
                    val homeViewModel: HomeViewModel = hiltViewModel()
                    val continueReading by homeViewModel.continueReading.collectAsStateWithLifecycle()
                    HomeScreen(
                        onNavigateToBible = {
                            navController.navigate(VerbumDestination.Bible.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToMissal = {
                            navController.navigate(VerbumDestination.Missal.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToAiChat = { navController.navigate(VerbumDestination.AiChat.route) },
                        onNavigateToPrayer = {
                            navController.navigate(VerbumDestination.Prayer.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenPrayer = { prayerId ->
                            navController.navigate(VerbumDestination.PrayerDetail.createRoute(prayerId))
                        },
                        onNavigateToProfile = { navController.navigate(VerbumDestination.MyProfile.route) },
                        onNavigateToCommunity = {
                            navController.navigate(VerbumDestination.Community.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToCalendar = { navController.navigate(VerbumDestination.LiturgicalCalendar.route) },
                        onNavigateToReader = { bookId, chapter, verse ->
                            navController.navigate(
                                VerbumDestination.BibleReader.createRoute(bookId, chapter, verse),
                            )
                        },
                        continueReadingState = continueReading,
                        viewModel = homeViewModel,
                    )
                }

                // ── Bible ──
                composable(VerbumDestination.Bible.route) {
                    BibleScreen(
                        onBookChapterSelected = { bookId, chapter, verse, verses ->
                            if (!verses.isNullOrEmpty()) {
                                val segments = ScriptureTargetSegment.fromOrderedLocations(
                                    verses.map { VerseLocation(it.bookId, it.bookName, it.chapter, it.verseNumber) }
                                )
                                val startIdx = segments.indexOfFirst {
                                    it.bookId == bookId &&
                                        it.chapter == chapter &&
                                        (verse == null || verse in it.verses)
                                }.coerceAtLeast(0)
                                openPassages(segments, startIdx, replaceTopReader = false)
                            } else {
                                navController.navigate(
                                    VerbumDestination.BibleReader.createRoute(bookId, chapter, verse)
                                )
                            }
                        },
                        onOpenDiagnostics = if (BuildConfig.DEBUG) {
                            { navController.navigate(VerbumDestination.BibleDiagnostics.route) }
                        } else null,
                        showDiagnosticsButton = BuildConfig.DEBUG,
                    )
                }

                if (BuildConfig.DEBUG) {
                    composable(VerbumDestination.BibleDiagnostics.route) {
                        BibleDiagnosticsScreen(
                            onNavigateBack = { navController.popBackStack() },
                        )
                    }
                }

                // ── Bible Reader ──
                composable(
                    route = VerbumDestination.BibleReader.route,
                    arguments = listOf(
                        navArgument("bookId") { type = NavType.IntType },
                        navArgument("chapter") { type = NavType.IntType },
                        navArgument("verse") { type = NavType.IntType; defaultValue = -1 },
                    ),
                ) { backStackEntry ->
                    val pending = remember(backStackEntry.id) { PassageNavStore.consume() }
                    BibleReaderScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onAskAi = { navController.navigate(VerbumDestination.AiChat.route) },
                        onPassageSwitchNeeded = { segments, nextIndex ->
                            openPassages(segments, nextIndex, replaceTopReader = true)
                        },
                        initialSegments = pending?.first,
                        initialSegmentIndex = pending?.second ?: 0,
                    )
                }

                // ── Missal ──
                composable(VerbumDestination.Missal.route) {
                    MissalScreen(
                        onOpenInBible = { segments ->
                            openPassages(segments, startIndex = 0, replaceTopReader = false)
                        },
                        onReflectWithAi = {
                            navController.navigate(VerbumDestination.AiChat.route)
                        },
                        viewModel = missalViewModel,
                    )
                }

                // ── Community (Coming Soon) ──
                composable(VerbumDestination.Community.route) {
                    CommunityFeedScreen()
                }

                composable(VerbumDestination.CreatePost.route) {
                    CreatePostScreen(
                        onNavigateBack = { navController.popBackStack() },
                    )
                }

                // ── Prayer ──
                composable(VerbumDestination.Prayer.route) {
                    PrayerScreen(
                        onPrayerSelected = { prayerId ->
                            navController.navigate(VerbumDestination.PrayerDetail.createRoute(prayerId))
                        },
                    )
                }

                composable(
                    route = VerbumDestination.PrayerDetail.route,
                    arguments = listOf(navArgument("prayerId") { type = NavType.StringType }),
                ) {
                    PrayerDetailScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onOpenPassages = { segments ->
                            openPassages(segments, startIndex = 0, replaceTopReader = false)
                        },
                    )
                }

                // ── AI (Coming Soon) ──
                composable(
                    VerbumDestination.AiChat.route,
                    enterTransition = {
                        scaleIn(initialScale = 0.92f, animationSpec = tween(NAV_ANIM_DURATION)) +
                            fadeIn(animationSpec = tween(NAV_ANIM_DURATION))
                    },
                    exitTransition = {
                        scaleOut(targetScale = 0.92f, animationSpec = tween(200)) +
                            fadeOut(animationSpec = tween(200))
                    },
                ) {
                    AiChatScreen(
                        onNavigateBack = { navController.popBackStack() },
                    )
                }

                // ── Profile ──
                composable(
                    route = VerbumDestination.Profile.route,
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) {
                    ProfileScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onOpenBookmark = { bookId, chapter, verse ->
                            navController.navigate(VerbumDestination.BibleReader.createRoute(bookId, chapter, verse))
                        },
                    )
                }

                composable(VerbumDestination.MyProfile.route) {
                    ProfileScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onOpenBookmark = { bookId, chapter, verse ->
                            navController.navigate(VerbumDestination.BibleReader.createRoute(bookId, chapter, verse))
                        },
                    )
                }

                // ── Auth ──
                composable(VerbumDestination.Auth.route) {
                    AuthScreen(
                        onAuthSuccess = {
                            navController.navigate(VerbumDestination.Home.route) {
                                popUpTo(VerbumDestination.Auth.route) { inclusive = true }
                            }
                        },
                    )
                }

                // ── Liturgical Calendar ──
                composable(VerbumDestination.LiturgicalCalendar.route) {
                    LiturgicalCalendarScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onOpenMissalForDate = { selectedDate ->
                            missalViewModel.selectDate(selectedDate)
                            navController.popBackStack()
                            navController.navigate(VerbumDestination.Missal.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }
        }
    }
}
