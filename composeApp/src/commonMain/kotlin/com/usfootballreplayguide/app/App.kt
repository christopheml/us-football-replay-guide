/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.app

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.usfootballreplayguide.app.data.LocalTeamLogoLoader
import com.usfootballreplayguide.app.theme.ReplayGuideTheme
import com.usfootballreplayguide.app.ui.AppIcons
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.app.ui.detail.GameDetailScreen
import com.usfootballreplayguide.app.ui.detail.GameDetailViewModel
import com.usfootballreplayguide.app.ui.mustwatch.MustWatchScreen
import com.usfootballreplayguide.app.ui.mustwatch.MustWatchViewModel
import com.usfootballreplayguide.app.ui.schedule.ScheduleScreen
import com.usfootballreplayguide.app.ui.schedule.ScheduleViewModel
import com.usfootballreplayguide.app.ui.settings.SettingsScreen
import com.usfootballreplayguide.app.ui.settings.SettingsViewModel
import com.usfootballreplayguide.core.model.Game

private object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val GAME_ID_ARG = "gameId"
    const val GAME = "game/{$GAME_ID_ARG}"

    fun game(gameId: String): String = "game/$gameId"
}

private const val TAB_SCHEDULE = 0
private const val TAB_MUST_WATCH = 1

/** Root Compose entry point. */
@Composable
fun App(mustWatchTrigger: Int = 0) {
    val logoLoader = if (AppServices.isInstalled) AppServices.graph.logoLoader else null
    CompositionLocalProvider(LocalTeamLogoLoader provides logoLoader) {
        ReplayGuideTheme {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                val navController = rememberNavController()
                // In-memory fast path for immediate rendering; process death restores from cache
                // via the gameId route argument.
                var selectedGame by remember { mutableStateOf<Game?>(null) }

                LaunchedEffect(mustWatchTrigger) {
                    if (mustWatchTrigger > 0) {
                        navController.popBackStack(Routes.HOME, inclusive = false)
                    }
                }

                NavHost(navController = navController, startDestination = Routes.HOME) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            mustWatchTrigger = mustWatchTrigger,
                            onGameClick = { game ->
                                selectedGame = game
                                navController.navigate(Routes.game(game.id)) {
                                    launchSingleTop = true
                                }
                            },
                            onSettingsClick = {
                                navController.navigate(Routes.SETTINGS) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    }

                    composable(Routes.SETTINGS) {
                        val graph = AppServices.graph
                        SettingsScreen(
                            viewModel = viewModel {
                                SettingsViewModel(graph.preferences, graph.repository)
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(
                        route = Routes.GAME,
                        arguments = listOf(
                            navArgument(Routes.GAME_ID_ARG) { type = NavType.StringType },
                        ),
                    ) { backStackEntry ->
                        val graph = AppServices.graph
                        val gameId = backStackEntry.savedStateHandle.get<String>(Routes.GAME_ID_ARG)
                        if (gameId.isNullOrBlank()) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            val initialGame = selectedGame?.takeIf { it.id == gameId }
                            GameDetailScreen(
                                viewModel = viewModel(key = "detail-$gameId") {
                                    GameDetailViewModel(
                                        repository = graph.repository,
                                        preferences = graph.preferences,
                                        gameId = gameId,
                                        initialGame = initialGame,
                                    )
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    mustWatchTrigger: Int,
    onGameClick: (Game) -> Unit,
    onSettingsClick: () -> Unit,
) {
    val graph = AppServices.graph
    var tab by rememberSaveable {
        mutableStateOf(if (mustWatchTrigger > 0) TAB_MUST_WATCH else TAB_SCHEDULE)
    }
    val scheduleListState = rememberLazyListState()
    val mustWatchListState = rememberLazyListState()

    LaunchedEffect(mustWatchTrigger) {
        if (mustWatchTrigger > 0) {
            tab = TAB_MUST_WATCH
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.appName) },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(AppIcons.Sliders, contentDescription = Strings.settings)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == TAB_SCHEDULE,
                    onClick = { tab = TAB_SCHEDULE },
                    icon = { Icon(AppIcons.Calendar, contentDescription = null) },
                    label = { Text(Strings.tabSchedule) },
                )
                NavigationBarItem(
                    selected = tab == TAB_MUST_WATCH,
                    onClick = { tab = TAB_MUST_WATCH },
                    icon = { Icon(AppIcons.Star, contentDescription = null) },
                    label = { Text(Strings.tabMustWatch) },
                )
            }
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        val screenModifier = Modifier.padding(
            top = padding.calculateTopPadding(),
            start = padding.calculateStartPadding(layoutDirection),
            end = padding.calculateEndPadding(layoutDirection),
        )
        val bottomPadding = PaddingValues(bottom = padding.calculateBottomPadding())
        when (tab) {
            TAB_MUST_WATCH -> {
                val mustWatchViewModel = viewModel {
                    MustWatchViewModel(graph.repository, graph.preferences)
                }
                SyncOnActive(key = mustWatchTrigger, onSync = mustWatchViewModel::sync)
                MustWatchScreen(
                    viewModel = mustWatchViewModel,
                    onGameClick = onGameClick,
                    modifier = screenModifier,
                    contentPadding = bottomPadding,
                    listState = mustWatchListState,
                )
            }

            else -> {
                val scheduleViewModel = viewModel {
                    ScheduleViewModel(graph.repository, graph.preferences)
                }
                SyncOnActive(key = Unit, onSync = scheduleViewModel::sync)
                ScheduleScreen(
                    viewModel = scheduleViewModel,
                    onGameClick = onGameClick,
                    modifier = screenModifier,
                    contentPadding = bottomPadding,
                    listState = scheduleListState,
                )
            }
        }
    }
}

@Composable
private fun SyncOnActive(key: Any?, onSync: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnSync by rememberUpdatedState(onSync)
    LaunchedEffect(key) { currentOnSync() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentOnSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
