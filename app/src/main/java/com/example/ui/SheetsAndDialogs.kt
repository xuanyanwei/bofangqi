package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ParsingLine
import com.example.model.PlaybackSpeedOptions
import com.example.model.PlayerSettings
import com.example.model.VideoTechnicalStats
import kotlin.math.roundToInt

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

@Composable
fun VideoInfoDialog(
  stats: VideoTechnicalStats,
  onDismiss: () -> Unit,
) {
  val clipboard = LocalClipboardManager.current

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
    title = { Text("视频统计信息") },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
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
