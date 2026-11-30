package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.model.DanmakuItem
import com.example.model.EpisodeItem
import com.example.model.ParsingLine
import com.example.model.SearchResultItem
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.DanmakuPink

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoHeaderCard(
  uiState: PlayerUiState,
  onCantPlaySwitchClick: () -> Unit,
  onOpenVideoInfo: () -> Unit,
  onRestoreDefault: () -> Unit,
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
          text = "【${uiState.media.title}】 ${uiState.currentEpisode.title}",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(8.dp),
        ) {
          val activeSource =
            uiState.media.sources.getOrNull(uiState.media.selectedSourceIndex)?.name ?: "BFZY"
          Text(
            text = activeSource,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Icon(
            Icons.Outlined.Group,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            "${uiState.media.viewerCount} 人正在观看",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          Icon(
            Icons.Outlined.Subtitles,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = DanmakuPink,
          )
          Text(
            "${uiState.danmakuList.size} 条弹幕",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = "线路：${uiState.currentLine.name}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }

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

        if (uiState.media.id != "index30639") {
          AssistChip(
            onClick = onRestoreDefault,
            label = { Text("恢复《神探狄仁杰1》") },
            leadingIcon = {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.testTag("btn_restore_default"),
          )
        }
      }
    }
  }
}

@Composable
fun DanmakuSendBar(
  danmakuEnabled: Boolean,
  composeColorArgb: Long,
  onSendDanmaku: (String) -> Unit,
  onOpenDanmakuSettings: () -> Unit,
  onOpenDanmakuRules: () -> Unit,
  onToggleDanmaku: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var draft by remember { mutableStateOf("") }

  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      IconButton(
        onClick = onOpenDanmakuSettings,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_danmaku_settings"),
      ) {
        Box(contentAlignment = Alignment.BottomEnd) {
          Icon(
            Icons.Outlined.Tune,
            contentDescription = stringResource(R.string.danmaku_settings),
            tint = MaterialTheme.colorScheme.onSurface,
          )
          Box(
            modifier =
              Modifier.size(8.dp)
                .clip(CircleShape)
                .background(Color(composeColorArgb))
          )
        }
      }

      OutlinedTextField(
        value = draft,
        onValueChange = { if (it.length <= 30) draft = it },
        placeholder = {
          Text(
            stringResource(R.string.danmaku_input_hint),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        singleLine = true,
        trailingIcon = {
          Text(
            "${draft.length}/30",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 6.dp),
          )
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions =
          KeyboardActions(
            onSend = {
              if (draft.isNotBlank()) {
                onSendDanmaku(draft)
                draft = ""
              }
            }
          ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.weight(1f).testTag("input_danmaku"),
      )

      IconButton(
        onClick = onOpenDanmakuRules,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_danmaku_rules"),
      ) {
        Icon(
          Icons.AutoMirrored.Outlined.HelpOutline,
          contentDescription = stringResource(R.string.danmaku_rules_title),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Button(
        onClick = {
          onSendDanmaku(draft)
          draft = ""
        },
        enabled = draft.isNotBlank(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (danmakuEnabled) CinemaCyan else MaterialTheme.colorScheme.secondary
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_send_danmaku"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.danmaku_send))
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
  onSeekTo: (Long) -> Unit,
  onReportDanmaku: (DanmakuItem) -> Unit,
  onSelectLine: (String) -> Unit,
  onToggleWebParser: (Boolean) -> Unit,
  onUpdateSearchQuery: (String) -> Unit,
  onExecuteSearch: (String?) -> Unit,
  onOpenSearchResult: (SearchResultItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  val tabs =
    listOf(
      stringResource(R.string.tab_episodes) to "tab_episodes",
      stringResource(R.string.tab_danmaku) to "tab_danmaku_list",
      stringResource(R.string.tab_lines_search) to "tab_lines_search",
    )

  Column(modifier = modifier.fillMaxSize()) {
    PrimaryTabRow(selectedTabIndex = selectedTab) {
      tabs.forEachIndexed { idx, (label, tag) ->
        Tab(
          selected = selectedTab == idx,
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
      when (selectedTab) {
        0 ->
          EpisodesTabContent(
            uiState = uiState,
            onSelectEpisode = onSelectEpisode,
            onSelectSource = onSelectSource,
          )
        1 ->
          DanmakuListTabContent(
            danmakuList = uiState.danmakuList,
            viewerCount = uiState.media.viewerCount,
            onSeekTo = onSeekTo,
            onReportDanmaku = onReportDanmaku,
          )
        else ->
          LinesAndSearchTabContent(
            uiState = uiState,
            onSelectLine = onSelectLine,
            onToggleWebParser = onToggleWebParser,
            onUpdateSearchQuery = onUpdateSearchQuery,
            onExecuteSearch = onExecuteSearch,
            onOpenSearchResult = onOpenSearchResult,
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
  Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        uiState.media.sources.forEachIndexed { idx, src ->
          FilterChip(
            selected = uiState.media.selectedSourceIndex == idx,
            onClick = { onSelectSource(idx) },
            label = { Text("播放源：${src.name}") },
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
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("episode_item_${episode.index + 1}"),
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

@Composable
private fun DanmakuListTabContent(
  danmakuList: List<DanmakuItem>,
  viewerCount: Int,
  onSeekTo: (Long) -> Unit,
  onReportDanmaku: (DanmakuItem) -> Unit,
) {
  var filterText by remember { mutableStateOf("") }
  val filtered =
    remember(danmakuList, filterText) {
      if (filterText.isBlank()) danmakuList
      else danmakuList.filter { it.text.contains(filterText.trim(), ignoreCase = true) }
    }

  Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "${viewerCount}人正在观看 · ${danmakuList.size}条弹幕",
        style = MaterialTheme.typography.titleSmall,
      )
      Text(
        text = "点击时间空降",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
      value = filterText,
      onValueChange = { filterText = it },
      placeholder = { Text("筛选当前剧集弹幕内容") },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("input_filter_danmaku"),
    )

    Spacer(Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("时间", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(58.dp))
      Text("弹幕内容", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
      Text("发送时间", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(78.dp))
      Spacer(Modifier.width(36.dp))
    }
    HorizontalDivider()

    LazyColumn(
      contentPadding = PaddingValues(bottom = 24.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      items(filtered, key = { it.id }) { item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable { onSeekTo(item.timeMs) }
              .padding(horizontal = 8.dp, vertical = 8.dp)
              .testTag("danmaku_row_${item.id}"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = formatTimeMs(item.timeMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(58.dp),
          )
          Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(item.colorArgb))
            )
            Text(
              text = item.text,
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = item.sentAt,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(78.dp),
          )
          IconButton(
            onClick = { onReportDanmaku(item) },
            modifier = Modifier.size(36.dp),
          ) {
            Icon(
              Icons.Outlined.Report,
              contentDescription = "举报并屏蔽",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinesAndSearchTabContent(
  uiState: PlayerUiState,
  onSelectLine: (String) -> Unit,
  onToggleWebParser: (Boolean) -> Unit,
  onUpdateSearchQuery: (String) -> Unit,
  onExecuteSearch: (String?) -> Unit,
  onOpenSearchResult: (SearchResultItem) -> Unit,
) {
  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    // Search Card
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

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val suggestions =
              (uiState.searchHistory + MediaCatalogDefaults.hotSearchSuggestions).distinct().take(8)
            suggestions.forEach { kw ->
              AssistChip(
                onClick = { onExecuteSearch(kw) },
                label = { Text(kw) },
              )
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

    // Kernel Mode Toggle Card
    item {
      OutlinedCard(shape = RoundedCornerShape(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("网页线路解析内核", style = MaterialTheme.typography.titleSmall)
            Text(
              "开启后直接加载解析网页播放器，适合备用线路切换",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = uiState.settings.useWebParser,
            onCheckedChange = onToggleWebParser,
            modifier = Modifier.testTag("switch_tab_web_parser"),
          )
        }
      }
    }

    // Parsing Lines List Header
    item {
      Text("解析线路列表 (${uiState.lines.size})", style = MaterialTheme.typography.titleMedium)
    }

    items(uiState.lines, key = { it.id }) { line: ParsingLine ->
      val selected = line.id == uiState.settings.selectedLineId
      Surface(
        onClick = { onSelectLine(line.id) },
        color =
          if (selected) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border =
          if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
          else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("tab_line_item_${line.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              line.name,
              style = MaterialTheme.typography.titleSmall,
              color =
                if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
            )
            Text(
              line.description,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (selected) {
            Icon(Icons.Default.Check, contentDescription = "已选线路", tint = MaterialTheme.colorScheme.primary)
          } else {
            Text(
              line.badge,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
