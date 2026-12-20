package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaCatalogDefaults
import com.example.model.EpisodeItem
import com.example.model.SearchResultItem
import com.example.model.VideoPlatform

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoHeaderCard(
  uiState: PlayerUiState,
  onCantPlaySwitchClick: () -> Unit,
  onOpenVideoInfo: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            if (uiState.hasMedia) "【${uiState.media.title}】 ${uiState.currentEpisode.title}"
            else "暂无播放内容",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (uiState.hasMedia) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            val activeSource =
              uiState.media.sources.getOrNull(uiState.media.selectedSourceIndex)?.name ?: "在线"
            Text(
              text = activeSource,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      Text(
        text =
          if (uiState.hasMedia) "当前线路：${uiState.currentLine.name}"
          else "请在下方「搜索」页查找想看的影视",
        style = MaterialTheme.typography.bodyMedium,
        color =
          if (uiState.hasMedia) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (uiState.hasMedia) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilledTonalButton(
            onClick = onCantPlaySwitchClick,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("btn_cant_play_switch"),
          ) {
            Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.cant_play_switch))
          }

          AssistChip(
            onClick = onOpenVideoInfo,
            label = { Text(stringResource(R.string.video_info)) },
            leadingIcon = {
              Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.testTag("btn_card_video_info"),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LowerContentTabs(
  uiState: PlayerUiState,
  onSelectEpisode: (Int) -> Unit,
  onSelectSource: (Int) -> Unit,
  onUpdateSearchQuery: (String) -> Unit,
  onExecuteSearch: (String?) -> Unit,
  onClearSearchHistory: () -> Unit,
  onOpenSearchResult: (SearchResultItem) -> Unit,
  onOpenPlatformSearch: (VideoPlatform, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by rememberSaveable { mutableIntStateOf(if (uiState.hasMedia) 0 else 1) }
  val tabs =
    listOf(
      stringResource(R.string.tab_episodes) to "tab_episodes",
      stringResource(R.string.tab_search) to "tab_search",
    )
  val safeTabIndex = selectedTab.coerceIn(0, tabs.lastIndex)

  Column(modifier = modifier.fillMaxSize()) {
    PrimaryTabRow(selectedTabIndex = safeTabIndex) {
      tabs.forEachIndexed { idx, (label, tag) ->
        Tab(
          selected = safeTabIndex == idx,
          onClick = { selectedTab = idx },
          text = {
            Text(
              text = if (idx == 0) "$label (${uiState.media.episodes.size})" else label,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          modifier = Modifier.testTag(tag),
        )
      }
    }

    if (uiState.isLoadingPage) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (safeTabIndex) {
        0 ->
          EpisodesTabContent(
            uiState = uiState,
            onSelectEpisode = onSelectEpisode,
            onSelectSource = onSelectSource,
          )
        else ->
          SearchTabContent(
            uiState = uiState,
            onUpdateSearchQuery = onUpdateSearchQuery,
            onExecuteSearch = onExecuteSearch,
            onClearSearchHistory = onClearSearchHistory,
            onOpenSearchResult = onOpenSearchResult,
            onOpenPlatformSearch = onOpenPlatformSearch,
          )
      }
    }
  }
}

@Composable
private fun EpisodesTabContent(
  uiState: PlayerUiState,
  onSelectEpisode: (Int) -> Unit,
  onSelectSource: (Int) -> Unit,
) {
  if (uiState.media.episodes.isEmpty()) {
    Box(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "暂无选集，请先在「搜索」页查找并播放影片",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    return
  }

  Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        uiState.media.sources.forEachIndexed { idx, src ->
          FilterChip(
            selected = uiState.media.selectedSourceIndex == idx,
            onClick = { onSelectSource(idx) },
            label = { Text(src.name) },
            modifier = Modifier.testTag("chip_source_${src.id}"),
          )
        }
      }
      Text(
        "共 ${uiState.media.episodes.size} 集",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(Modifier.height(8.dp))

    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 104.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      items(uiState.media.episodes, key = { it.index }) { ep ->
        EpisodeGridCard(
          episode = ep,
          isSelected = ep.index == uiState.currentEpisodeIndex,
          savedProgressMs = uiState.episodeProgressMap[ep.index] ?: 0L,
          onClick = { onSelectEpisode(ep.index) },
        )
      }
    }
  }
}

@Composable
private fun EpisodeGridCard(
  episode: EpisodeItem,
  isSelected: Boolean,
  savedProgressMs: Long,
  onClick: () -> Unit,
) {
  val containerColor =
    if (isSelected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
  val border =
    if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

  Surface(
    onClick = onClick,
    color = containerColor,
    border = border,
    shape = RoundedCornerShape(12.dp),
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .testTag("episode_item_${episode.index + 1}"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (isSelected) {
          Icon(
            Icons.Default.PlayArrow,
            contentDescription = "正在播放",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = episode.title,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
          color =
            if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (savedProgressMs > 10_000L) {
        Text(
          text = "已看 ${formatTimeMs(savedProgressMs)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchTabContent(
  uiState: PlayerUiState,
  onUpdateSearchQuery: (String) -> Unit,
  onExecuteSearch: (String?) -> Unit,
  onClearSearchHistory: () -> Unit,
  onOpenSearchResult: (SearchResultItem) -> Unit,
  onOpenPlatformSearch: (VideoPlatform, String) -> Unit,
) {
  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    item {
      OutlinedCard(shape = RoundedCornerShape(16.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("站内搜片 / 播放直链", style = MaterialTheme.typography.titleMedium)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = uiState.searchQuery,
              onValueChange = onUpdateSearchQuery,
              placeholder = { Text(stringResource(R.string.search_video_hint)) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { onExecuteSearch(null) }),
              modifier = Modifier.weight(1f).testTag("input_video_search"),
            )
            Button(
              onClick = { onExecuteSearch(null) },
              enabled = uiState.searchQuery.isNotBlank() && !uiState.isSearching,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_video_search"),
            ) {
              Text(stringResource(R.string.search_video_action))
            }
          }

          if (uiState.searchQuery.isNotBlank() && uiState.searchSuggestions.isNotEmpty()) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth().testTag("search_autocomplete_list"),
            ) {
              Column {
                uiState.searchSuggestions.forEachIndexed { idx, suggestion ->
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clickable { onExecuteSearch(suggestion) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("search_suggestion_$idx"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      Icons.Default.Search,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                      tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = suggestion,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (idx < uiState.searchSuggestions.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                  }
                }
              }
            }
          }

          if (uiState.searchHistory.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  "搜索记录",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                  onClick = onClearSearchHistory,
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .testTag("btn_clear_search_history"),
                ) {
                  Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "清除搜索记录",
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text("清除记录")
                }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                uiState.searchHistory.forEach { kw ->
                  AssistChip(
                    onClick = { onExecuteSearch(kw) },
                    label = { Text(kw) },
                  )
                }
              }
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              "热门搜索",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              MediaCatalogDefaults.hotSearchSuggestions.forEach { kw ->
                AssistChip(
                  onClick = { onExecuteSearch(kw) },
                  label = { Text(kw) },
                )
              }
            }
          }

          if (uiState.isSearching) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Text("正在检索解析资源...", style = MaterialTheme.typography.bodyMedium)
            }
          }

          uiState.searchError?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
          }

          if (uiState.searchResults.isNotEmpty()) {
            HorizontalDivider()
            Text(
              "搜索结果 (${uiState.searchResults.size})",
              style = MaterialTheme.typography.titleSmall,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              uiState.searchResults.forEachIndexed { idx, res ->
                ListItem(
                  headlineContent = { Text(res.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  supportingContent = { Text(res.subtitle.ifBlank { res.sourceLabel }) },
                  trailingContent = {
                    TextButton(onClick = { onOpenSearchResult(res) }) { Text("播放") }
                  },
                  modifier =
                    Modifier.clip(RoundedCornerShape(12.dp))
                      .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                      .clickable { onOpenSearchResult(res) }
                      .testTag("search_result_$idx"),
                )
              }
            }
          }
        }
      }
    }

    // 6-platform official search -> opens in-app browser -> one-tap LX解析 + native stream sniffer
    item {
      OutlinedCard(shape = RoundedCornerShape(16.dp)) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("选择平台搜索 · LX解析播放", style = MaterialTheme.typography.titleMedium)
            Text(
              "输入片名后点平台，在应用内选剧集并调用 jx.lxyy.club 解析（优先自动提取直链原生播放）",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          val rows = MediaCatalogDefaults.videoPlatforms.chunked(2)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { pair ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                pair.forEach { platform ->
                  Surface(
                    onClick = {
                      val kw =
                        uiState.searchQuery.trim().ifBlank {
                          MediaCatalogDefaults.hotSearchSuggestions.first()
                        }
                      onOpenPlatformSearch(platform, kw)
                    },
                    color = Color(platform.colorArgb),
                    shape = RoundedCornerShape(12.dp),
                    modifier =
                      Modifier.weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("btn_platform_${platform.id}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = platform.name,
                          color = Color.White,
                          style = MaterialTheme.typography.labelLarge,
                          fontWeight = FontWeight.Bold,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = platform.desc,
                          color = Color.White.copy(alpha = 0.85f),
                          style = MaterialTheme.typography.labelSmall,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
                if (pair.size == 1) {
                  Spacer(Modifier.weight(1f))
                }
              }
            }
          }
        }
      }
    }
  }
}
