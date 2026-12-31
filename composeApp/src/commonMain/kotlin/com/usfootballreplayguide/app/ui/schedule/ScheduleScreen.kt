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

package com.usfootballreplayguide.app.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usfootballreplayguide.app.ui.AppIcons
import com.usfootballreplayguide.app.ui.Formatting
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.app.ui.components.GameCard
import com.usfootballreplayguide.core.data.settings.UserSettings
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.SeasonWeek

/** Season view: pick a week, see every game of that week with its rating. */
@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel,
    onGameClick: (Game) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    listState: LazyListState = rememberLazyListState(),
) {
    val state by viewModel.state.collectAsState()
    val bottomInset = contentPadding.calculateBottomPadding()

    Column(modifier = modifier.fillMaxSize()) {
        WeekSelector(
            weeks = state.weeks,
            selected = state.selectedWeek,
            onSelect = viewModel::selectWeek,
            onRefresh = viewModel::refresh,
        )

        if (state.ratingInProgress) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // The list owns the remaining height; the week selector stays pinned above it.
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading && state.games.isEmpty() -> CenteredBox(bottomInset) {
                    CircularProgressIndicator()
                }

                state.failed && state.games.isEmpty() -> CenteredBox(bottomInset) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = Strings.loadError,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = viewModel::refresh) { Text(Strings.retry) }
                    }
                }

                state.games.isEmpty() -> CenteredBox(bottomInset) {
                    Text(Strings.emptyWeek, style = MaterialTheme.typography.bodyLarge)
                }

                else -> GameList(
                    games = state.games,
                    currentWeek = state.currentWeek,
                    settings = state.settings,
                    ratingInProgress = state.ratingInProgress,
                    onGameClick = onGameClick,
                    contentPadding = contentPadding,
                    listState = listState,
                )
            }
        }
    }
}

@Composable
private fun GameList(
    games: List<Game>,
    currentWeek: SeasonWeek?,
    settings: UserSettings,
    ratingInProgress: Boolean,
    onGameClick: (Game) -> Unit,
    contentPadding: PaddingValues,
    listState: LazyListState,
) {
    // Games are grouped by day, the way a fan thinks about a week.
    val byDay = remember(games) { games.groupBy { Formatting.date(it.kickoff) } }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 24.dp + contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        byDay.forEach { (day, dayGames) ->
            item(key = "day-$day", contentType = "day-header") {
                Text(
                    text = Formatting.dayHeader(day),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            items(dayGames, key = { it.id }, contentType = { "game-card" }) { game ->
                GameCard(
                    game = game,
                    revealed = settings.isRevealed(game, currentWeek),
                    ratingInProgress = ratingInProgress,
                    onClick = { onGameClick(game) },
                )
            }
        }
    }
}

@Composable
private fun WeekSelector(
    weeks: List<SeasonWeek>,
    selected: SeasonWeek?,
    onSelect: (SeasonWeek) -> Unit,
    onRefresh: () -> Unit,
) {
    if (weeks.isEmpty()) return
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = weekSelectorScrollIndex(weeks, selected) ?: 0,
    )

    // Keep the previous week first so the selected week sits second and recent weeks need no scroll.
    LaunchedEffect(weeks, selected) {
        val targetIndex = weekSelectorScrollIndex(weeks, selected)
        if (targetIndex != null) listState.animateScrollToItem(targetIndex)
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(weeks, key = { "${it.phase}-${it.number}" }) { week ->
                FilterChip(
                    selected = week == selected,
                    onClick = { onSelect(week) },
                    label = { Text(Strings.weekShort(week)) },
                )
            }
        }
        IconButton(onClick = onRefresh, modifier = Modifier.padding(end = 4.dp)) {
            Icon(AppIcons.Refresh, contentDescription = Strings.refresh)
        }
    }
}

/**
 * Computes the first visible item index so the selected week appears as the second visible chip,
 * keeping the previous week immediately accessible on the left without horizontal scrolling.
 */
internal fun weekSelectorScrollIndex(weeks: List<SeasonWeek>, selected: SeasonWeek?): Int? {
    val index = weeks.indexOf(selected)
    return if (index >= 0) (index - 1).coerceAtLeast(0) else null
}

@Composable
private fun CenteredBox(bottomPadding: Dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = bottomPadding)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}
