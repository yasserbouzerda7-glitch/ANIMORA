package com.example.ui.screens.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.i18n.LocalAnimoraStrings
import com.example.data.model.AnimeSort
import com.example.data.model.EpisodeLengthFilter
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.ShimmerBox

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  initialPreset: String? = null,
  initialGenre: String? = null,
  onOpenAnimeDetail: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAnimoraStrings.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
  var showFilters by remember { mutableStateOf(false) }
  val gridState = rememberLazyGridState()

  LaunchedEffect(initialPreset, initialGenre) {
    viewModel.applyPresetIfNeeded(initialPreset, initialGenre)
  }

  val shouldLoadMore by remember {
    derivedStateOf {
      val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      val total = gridState.layoutInfo.totalItemsCount
      total > 0 && lastVisible >= total - 6
    }
  }

  LaunchedEffect(shouldLoadMore) {
    if (shouldLoadMore) viewModel.loadNextPage()
  }

  val hasActiveFilter =
    state.filter.genre != null ||
      state.filter.format != null ||
      state.filter.season != null ||
      state.filter.year != null ||
      state.filter.status != null ||
      state.filter.minScore != null ||
      state.filter.episodeLength != EpisodeLengthFilter.ANY

  Column(modifier = modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
    Spacer(modifier = Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = state.filter.query,
        onValueChange = viewModel::updateQuery,
        modifier = Modifier.weight(1f).testTag("search_query_input"),
        placeholder = { Text(strings.quickSearchHint, maxLines = 1) },
        leadingIcon = {
          Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        trailingIcon = {
          if (state.filter.query.isNotEmpty()) {
            IconButton(onClick = { viewModel.updateQuery("") }) {
              Icon(Icons.Rounded.Clear, contentDescription = null)
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
      )
      IconButton(
        onClick = { showFilters = !showFilters },
        modifier = Modifier.size(52.dp).testTag("toggle_filters_button"),
      ) {
        Icon(
          Icons.Rounded.FilterList,
          contentDescription = strings.filterTitle,
          tint =
            if (showFilters || hasActiveFilter) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onBackground,
        )
      }
    }

    // Search History Quick Suggestions when query is empty
    if (state.filter.query.isBlank() && searchHistory.isNotEmpty()) {
      Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.searchHistoryTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          TextButton(onClick = viewModel::clearSearchHistory) {
            Text(strings.clearSearchHistoryAction, style = MaterialTheme.typography.labelMedium)
          }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(searchHistory, key = { it }) { query ->
            InputChip(
              selected = false,
              onClick = { viewModel.selectHistoryQuery(query) },
              label = { Text(query) },
              leadingIcon = {
                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              trailingIcon = {
                IconButton(
                  onClick = { viewModel.deleteHistoryQuery(query) },
                  modifier = Modifier.size(18.dp),
                ) {
                  Icon(Icons.Rounded.Close, contentDescription = "Delete", modifier = Modifier.size(14.dp))
                }
              },
            )
          }
        }
      }
    }

    // Quick Sort Chips + Active Filter Clear
    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LazyRow(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(AnimeSort.entries) { sort ->
          FilterChip(
            selected = state.filter.sort == sort,
            onClick = { viewModel.updateFilter(state.filter.copy(sort = sort)) },
            label = { Text(sort.name.lowercase().replaceFirstChar { it.uppercase() }) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.secondary,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
          )
        }
      }
      if (hasActiveFilter) {
        TextButton(onClick = viewModel::resetFilters) {
          Text(strings.resetFilters, color = MaterialTheme.colorScheme.primary)
        }
      }
    }

    AnimatedVisibility(visible = showFilters) {
      Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(strings.genreLabel, style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(viewModel.genres) { genre ->
              val selected = state.filter.genre == genre
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(state.filter.copy(genre = if (selected) null else genre))
                },
                label = { Text(genre) },
              )
            }
          }

          Text(strings.formatLabel, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            viewModel.formats.forEach { fmt ->
              val selected = state.filter.format == fmt
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(state.filter.copy(format = if (selected) null else fmt))
                },
                label = { Text(fmt) },
              )
            }
          }

          Text(strings.seasonLabel, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            viewModel.seasons.forEach { season ->
              val selected = state.filter.season == season
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(state.filter.copy(season = if (selected) null else season))
                },
                label = { Text(season) },
              )
            }
          }

          Text(strings.yearLabel, style = MaterialTheme.typography.labelLarge)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(viewModel.years) { yr ->
              val selected = state.filter.year == yr
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(state.filter.copy(year = if (selected) null else yr))
                },
                label = { Text(yr.toString()) },
              )
            }
          }

          Text(strings.statusLabel, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            viewModel.statuses.forEach { st ->
              val selected = state.filter.status == st
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(state.filter.copy(status = if (selected) null else st))
                },
                label = { Text(st.replace("_", " ")) },
              )
            }
          }

          Text(strings.minScoreLabel, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(60, 70, 80, 90).forEach { score ->
              val selected = state.filter.minScore == score
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(
                    state.filter.copy(minScore = if (selected) null else score)
                  )
                },
                label = { Text("${score / 10}+") },
              )
            }
          }

          Text(strings.episodeLengthLabel, style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
              EpisodeLengthFilter.SHORT_1_12 to "1–12",
              EpisodeLengthFilter.MEDIUM_13_26 to "13–26",
              EpisodeLengthFilter.LONG_27_PLUS to "27+",
            ).forEach { (len, label) ->
              val selected = state.filter.episodeLength == len
              FilterChip(
                selected = selected,
                onClick = {
                  viewModel.updateFilter(
                    state.filter.copy(
                      episodeLength = if (selected) EpisodeLengthFilter.ANY else len
                    )
                  )
                },
                label = { Text(label) },
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = viewModel::resetFilters, modifier = Modifier.weight(1f)) {
              Text(strings.resetFilters)
            }
            Button(
              onClick = { showFilters = false },
              modifier = Modifier.weight(1f),
            ) {
              Text(strings.applyFilters)
            }
          }
        }
      }
    }

    when {
      state.isLoading -> {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(116.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(9) { ShimmerBox(modifier = Modifier.fillMaxWidth().height(190.dp)) }
        }
      }
      state.errorMessage != null && state.results.isEmpty() -> {
        ErrorRetryCard(
          message = state.errorMessage ?: strings.errorGeneric,
          onRetry = { viewModel.executeSearch(reset = true) },
        )
      }
      state.results.isEmpty() -> {
        EmptyStateCard(message = strings.emptyListMessage)
      }
      else -> {
        LazyVerticalGrid(
          state = gridState,
          columns = GridCells.Adaptive(114.dp),
          contentPadding = PaddingValues(bottom = 104.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(state.results, key = { it.id }) { anime ->
            AnimePosterCard(
              anime = anime,
              onClick = { onOpenAnimeDetail(anime.id) },
              widthDp = 120,
            )
          }
          if (state.isLoadingMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center,
              ) {
                CircularProgressIndicator(
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(28.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
