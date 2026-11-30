package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DanmakuMode
import com.example.model.DanmakuPresetColors
import com.example.model.DanmakuSize
import com.example.model.ParsingLine
import com.example.model.PlaybackSpeedOptions
import com.example.model.PlayerSettings
import com.example.model.VideoTechnicalStats
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DanmakuSettingsSheet(
  settings: PlayerSettings,
  onDismiss: () -> Unit,
  onToggleUnlimited: (Boolean) -> Unit,
  onChangeOpacity: (Float) -> Unit,
  onSelectMode: (DanmakuMode) -> Unit,
  onSelectSize: (DanmakuSize) -> Unit,
  onSelectColor: (Long) -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp)
          .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("弹幕设置", style = MaterialTheme.typography.titleLarge)

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("海量弹幕", style = MaterialTheme.typography.titleSmall)
          Text(
            "开启后允许弹幕高密度多层叠加显示",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = settings.danmakuUnlimited,
          onCheckedChange = onToggleUnlimited,
          modifier = Modifier.testTag("switch_danmaku_unlimited"),
        )
      }

      Column {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("弹幕透明度", style = MaterialTheme.typography.titleSmall)
          Text(
            "${(settings.danmakuOpacity * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = settings.danmakuOpacity,
          onValueChange = onChangeOpacity,
          valueRange = 0.1f..1.0f,
          modifier = Modifier.testTag("slider_danmaku_opacity"),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("弹幕模式", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DanmakuMode.entries.forEach { mode ->
            FilterChip(
              selected = settings.composeMode == mode,
              onClick = { onSelectMode(mode) },
              label = { Text(mode.label) },
              modifier = Modifier.testTag("chip_dm_mode_${mode.value}"),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("弹幕大小", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DanmakuSize.entries.forEach { size ->
            FilterChip(
              selected = settings.composeSize == size,
              onClick = { onSelectSize(size) },
              label = { Text(size.label) },
              modifier = Modifier.testTag("chip_dm_size_${size.name}"),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("弹幕颜色", style = MaterialTheme.typography.titleSmall)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          DanmakuPresetColors.forEach { colorHex ->
            val selected = settings.composeColorArgb == colorHex
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(CircleShape)
                  .background(Color(colorHex))
                  .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                  )
                  .clickable { onSelectColor(colorHex) }
                  .testTag("color_swatch_${colorHex.toString(16)}"),
              contentAlignment = Alignment.Center,
            ) {
              if (selected) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "已选颜色",
                  tint = if (colorHex == 0xFFFFFFFF || colorHex == 0xFFFFFF00) Color.Black else Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsSheet(
  settings: PlayerSettings,
  onDismiss: () -> Unit,
  onSelectSpeed: (Float) -> Unit,
  onToggleLoop: (Boolean) -> Unit,
  onUpdateSkipIntro: (Boolean, Int) -> Unit,
  onUpdateSkipOutro: (Boolean, Int) -> Unit,
  onToggleWebParser: (Boolean) -> Unit,
) {
  var introText by remember(settings.skipIntroSec) { mutableStateOf(settings.skipIntroSec.toString()) }
  var outroText by remember(settings.skipOutroSec) { mutableStateOf(settings.skipOutroSec.toString()) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp)
          .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("播放设置", style = MaterialTheme.typography.titleLarge)
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("播放速度", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PlaybackSpeedOptions.forEach { spd ->
            FilterChip(
              selected = settings.speed == spd,
              onClick = { onSelectSpeed(spd) },
              label = { Text(if (spd == 1.0f) "正常" else "${spd}x") },
              modifier = Modifier.testTag("speed_chip_$spd"),
            )
          }
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("洗脑循环", style = MaterialTheme.typography.titleSmall)
          Text(
            "单集播完后自动重新开始播放",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = settings.isLoop,
          onCheckedChange = onToggleLoop,
          modifier = Modifier.testTag("switch_loop"),
        )
      }

      HorizontalDivider()

      // Skip Intro
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("跳过片头（秒）", style = MaterialTheme.typography.titleSmall)
          Switch(
            checked = settings.skipIntroEnabled,
            onCheckedChange = { enabled ->
              onUpdateSkipIntro(enabled, introText.toIntOrNull() ?: settings.skipIntroSec)
            },
            modifier = Modifier.testTag("switch_skip_intro"),
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = introText,
            onValueChange = { v ->
              introText = v.filter { it.isDigit() }.take(3)
              val sec = introText.toIntOrNull()
              if (sec != null) onUpdateSkipIntro(settings.skipIntroEnabled, sec)
            },
            label = { Text("片头时长(秒)") },
            singleLine = true,
            modifier = Modifier.width(140.dp).testTag("input_skip_intro_sec"),
          )
          listOf(60, 90, 120).forEach { preset ->
            FilterChip(
              selected = settings.skipIntroSec == preset,
              onClick = {
                introText = preset.toString()
                onUpdateSkipIntro(true, preset)
              },
              label = { Text("${preset}s") },
            )
          }
        }
      }

      // Skip Outro
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("跳过片尾（秒）", style = MaterialTheme.typography.titleSmall)
          Switch(
            checked = settings.skipOutroEnabled,
            onCheckedChange = { enabled ->
              onUpdateSkipOutro(enabled, outroText.toIntOrNull() ?: settings.skipOutroSec)
            },
            modifier = Modifier.testTag("switch_skip_outro"),
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = outroText,
            onValueChange = { v ->
              outroText = v.filter { it.isDigit() }.take(3)
              val sec = outroText.toIntOrNull()
              if (sec != null) onUpdateSkipOutro(settings.skipOutroEnabled, sec)
            },
            label = { Text("片尾时长(秒)") },
            singleLine = true,
            modifier = Modifier.width(140.dp).testTag("input_skip_outro_sec"),
          )
          listOf(60, 120, 150).forEach { preset ->
            FilterChip(
              selected = settings.skipOutroSec == preset,
              onClick = {
                outroText = preset.toString()
                onUpdateSkipOutro(true, preset)
              },
              label = { Text("${preset}s") },
            )
          }
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("网页线路解析内核", style = MaterialTheme.typography.titleSmall)
          Text(
            "当原生HLS流无法播放时，切换至网页解析页面播放",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = settings.useWebParser,
          onCheckedChange = onToggleWebParser,
          modifier = Modifier.testTag("switch_web_parser"),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParsingLinesSheet(
  lines: List<ParsingLine>,
  selectedLineId: String,
  useWebParser: Boolean,
  onDismiss: () -> Unit,
  onSelectLine: (String) -> Unit,
  onToggleWebParser: (Boolean) -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(8.dp))
          Text("解析线路切换", style = MaterialTheme.typography.titleLarge)
        }
        FilterChip(
          selected = useWebParser,
          onClick = { onToggleWebParser(!useWebParser) },
          label = { Text(if (useWebParser) "网页解析中" else "原生HLS") },
          modifier = Modifier.testTag("chip_toggle_web_mode"),
        )
      }

      Text(
        "若当前线路卡顿或无法播放，可点击下方任意备用解析线路，或开启网页解析模式。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
        items(lines, key = { it.id }) { line ->
          val isSelected = line.id == selectedLineId
          ListItem(
            headlineContent = {
              Text(
                line.name,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color =
                  if (isSelected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurface,
              )
            },
            supportingContent = { Text(line.description) },
            trailingContent = {
              if (isSelected) {
                Icon(
                  Icons.Default.Check,
                  contentDescription = "当前线路",
                  tint = MaterialTheme.colorScheme.primary,
                )
              } else {
                Text(
                  line.badge,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            },
            modifier =
              Modifier.clip(RoundedCornerShape(12.dp))
                .clickable {
                  onSelectLine(line.id)
                  onDismiss()
                }
                .testTag("line_item_${line.id}"),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoInfoDialog(
  stats: VideoTechnicalStats,
  blockedWords: List<String>,
  onAddBlockedWord: (String) -> Unit,
  onRemoveBlockedWord: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val clipboard = LocalClipboardManager.current
  var newWord by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
    title = { Text("视频统计信息与违禁词") },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        StatRow("播放器版本", stats.playerVersion)
        StatRow("播放器帧率", "${stats.fps.roundToInt()} fps")
        StatRow("视频类型", stats.videoType)
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("视频地址", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stats.videoUrl, style = MaterialTheme.typography.bodySmall, maxLines = 2)
          }
          IconButton(onClick = { clipboard.setText(AnnotatedString(stats.videoUrl)) }) {
            Icon(Icons.Default.ContentCopy, contentDescription = "复制地址", modifier = Modifier.size(18.dp))
          }
        }
        StatRow("视频分辨率", stats.resolution)
        StatRow("视频时长", formatTimeMs(stats.durationMs))
        StatRow("弹幕 ID", stats.danmakuId)
        StatRow("弹幕数量", "${stats.danmakuCount} 条")

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("违禁词过滤 (${blockedWords.size})", style = MaterialTheme.typography.titleSmall)
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = newWord,
            onValueChange = { newWord = it },
            placeholder = { Text("添加违禁词") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("input_blocked_word"),
          )
          Button(
            onClick = {
              onAddBlockedWord(newWord)
              newWord = ""
            },
            modifier = Modifier.testTag("btn_add_blocked_word"),
          ) {
            Icon(Icons.Default.Add, contentDescription = "添加")
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          blockedWords.forEach { word ->
            InputChip(
              selected = false,
              onClick = { onRemoveBlockedWord(word) },
              label = { Text(word) },
              trailingIcon = {
                Icon(Icons.Default.Close, contentDescription = "移除 $word", modifier = Modifier.size(14.dp))
              },
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
    },
  )
}

@Composable
private fun StatRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.labelMedium)
  }
}

@Composable
fun DanmakuRulesDialog(onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.danmaku_rules_title)) },
    text = { Text(stringResource(R.string.danmaku_rules_body), style = MaterialTheme.typography.bodyMedium) },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.confirm)) }
    },
  )
}
