package com.usfootballreplayguide.app.ui.mustwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.app.ui.components.GameCard
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.actionGameComparator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MustWatchScreen(
    viewModel: MustWatchViewModel,
    onGameClick: (Game) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    listState: LazyListState = rememberLazyListState(),
) {
    val state by viewModel.state.collectAsState()
    val ranked = remember(state.games) {
        state.games
            .filter { it.actionScore?.verdict?.isWatchable == true }
            .sortedWith(actionGameComparator())
    }
    val bottomInset = contentPadding.calculateBottomPadding()

    PullToRefreshBox(
        isRefreshing = state.loading && ranked.isNotEmpty(),
        onRefresh = viewModel::refresh,
        modifier = modifier.fillMaxSize(),
    ) {
        when {
            state.loading && ranked.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(bottom = bottomInset),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            state.failed && ranked.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(bottom = bottomInset).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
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

            ranked.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomInset)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = Strings.emptyMustWatch,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 24.dp + bottomInset,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(ranked, key = { it.id }, contentType = { "game-card" }) { game ->
                    GameCard(
                        game = game,
                        revealed = state.settings.isRevealed(game, state.currentWeek),
                        ratingInProgress = state.loading,
                        onClick = { onGameClick(game) },
                    )
                }
            }
        }
    }
}
