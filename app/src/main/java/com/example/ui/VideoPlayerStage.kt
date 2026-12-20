package com.example.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.model.PlaybackSpeedOptions
import com.example.model.VideoFillMode
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.DanmakuPink
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerStage(
  exoPlayer: ExoPlayer,
  uiState: PlayerUiState,
  isInPipMode: Boolean,
  isFullscreen: Boolean,
  isPageFullscreen: Boolean,
  onTogglePlayPause: () -> Unit,
  onNextEpisode: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onSeekBy: (Long) -> Unit,
  onChangeVolume: (Float) -> Unit,
  onSelectSpeed: (Float) -> Unit,
  onCycleFillMode: () -> Unit,
  onResumeMemory: () -> Unit,
  onDismissMemory: () -> Unit,
  onToggleWebParser: (Boolean) -> Unit,
  onStreamSniffed: (String, Map<String, String>, String?) -> Unit = { _, _, _ -> },
  onOpenSettingsSheet: () -> Unit,
  onOpenVideoInfo: () -> Unit,
  onOpenFullscreenDrawer: (() -> Unit)?,
  onEnterPip: () -> Unit,
  onTogglePageFullscreen: () -> Unit,
  onToggleFullscreen: () -> Unit,
  onBackClick: () -> Unit,
  onClearStatus: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var controlsVisible by remember { mutableStateOf(true) }
  var isSeeking by remember { mutableStateOf(false) }
  var seekFraction by remember { mutableFloatStateOf(0f) }
  var gestureHudText by remember { mutableStateOf<String?>(null) }
  var showSpeedMenu by remember { mutableStateOf(false) }
  var showVolumeSlider by remember { mutableStateOf(false) }
  var clockText by remember { mutableStateOf("00:00:00") }

  val isAnyFullscreen = (isFullscreen || isPageFullscreen) && !isInPipMode
  val hideChrome = isInPipMode
  val fillMode = if (isAnyFullscreen) uiState.settings.fullscreenFillMode else VideoFillMode.FIT

  // Live clock in top bar (#stats equivalent)
  LaunchedEffect(Unit) {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    while (isActive) {
      clockText = formatter.format(Date())
      delay(1_000L)
    }
  }

  // Auto-hide controls while playing
  LaunchedEffect(controlsVisible, uiState.isPlaying, isSeeking, isInPipMode, showSpeedMenu) {
    if (controlsVisible && uiState.isPlaying && !isSeeking && !isInPipMode && !showSpeedMenu &&
      !uiState.settings.useWebParser
    ) {
      delay(4_500L)
      controlsVisible = false
    }
  }

  // Auto-clear transient status pill
  LaunchedEffect(uiState.statusMessage) {
    if (uiState.statusMessage != null) {
      delay(2_400L)
      onClearStatus()
    }
  }

  // Auto-clear gesture HUD
  LaunchedEffect(gestureHudText) {
    if (gestureHudText != null) {
      delay(1_200L)
      gestureHudText = null
    }
  }

  if (!uiState.hasMedia) {
    Box(
      modifier = modifier.background(Color(0xFF0A0D14)),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(24.dp),
      ) {
        Icon(
          Icons.Default.PlayArrow,
          contentDescription = null,
          tint = CinemaCyan.copy(alpha = 0.7f),
          modifier = Modifier.size(40.dp),
        )
        Text(
          text = "暂无播放内容",
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = "请在下方「搜索」页查找影片后开始观看",
          color = Color.White.copy(alpha = 0.65f),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
    return
  }

  if (uiState.settings.useWebParser && !hideChrome) {
    Column(modifier = modifier.background(Color.Black)) {
      // Dedicated non-overlapping top bar for WebParser mode
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(Color(0xFF0A0D14))
            .then(
              if (isAnyFullscreen)
                Modifier.windowInsetsPadding(
                  WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                )
              else Modifier
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_player_back"),
        ) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = if (isFullscreen || isPageFullscreen) "退出全屏" else "返回",
            tint = Color.White,
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "【${uiState.media.title}】 ${uiState.currentEpisode.title}",
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = clockText,
              color = Color.White.copy(alpha = 0.78f),
              style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
            )
            Text(
              text = "网页解析 · ${uiState.currentLine.name}",
              color = CinemaCyan,
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (isAnyFullscreen) {
          Surface(
            onClick = onCycleFillMode,
            color = Color.White.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(end = 4.dp).testTag("btn_video_fill_mode"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Default.AspectRatio, contentDescription = "画面比例", tint = CinemaCyan, modifier = Modifier.size(14.dp))
              Text(fillMode.label, color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        if ((isFullscreen || isPageFullscreen) && onOpenFullscreenDrawer != null) {
          Surface(
            onClick = onOpenFullscreenDrawer,
            color = Color.White.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(end = 4.dp).testTag("btn_fullscreen_episodes"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
              Text("选集", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        IconButton(
          onClick = onOpenVideoInfo,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_video_info"),
        ) {
          Icon(Icons.Outlined.Info, contentDescription = "视频统计信息", tint = Color.White)
        }

        IconButton(
          onClick = onOpenSettingsSheet,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_player_settings"),
        ) {
          Icon(Icons.Outlined.Settings, contentDescription = "播放设置", tint = Color.White)
        }
      }

      // Unobstructed WebView region
      Box(modifier = Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
        WebParserVideoView(
          url = uiState.currentEpisode.webPlayUrl.ifBlank { uiState.media.pageUrl },
          lineId = uiState.settings.selectedLineId,
          isFullViewport = isAnyFullscreen,
          webObjectFit = fillMode.webObjectFit,
          onStreamSniffed = onStreamSniffed,
          modifier = Modifier.fillMaxSize(),
        )

        androidx.compose.animation.AnimatedVisibility(
          visible = uiState.statusMessage != null,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
        ) {
          Surface(
            color = Color(0xDD0F172A),
            shape = RoundedCornerShape(20.dp),
          ) {
            Text(
              text = uiState.statusMessage.orEmpty(),
              color = Color.White,
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
          }
        }
      }

      // Dedicated non-overlapping bottom bar for WebParser mode
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(Color(0xFF0A0D14))
            .then(
              if (isAnyFullscreen)
                Modifier.windowInsetsPadding(
                  WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                )
              else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          val hasNativeStream =
            uiState.currentEpisode.streamUrl.isNotBlank() || !uiState.sniffedStreamUrl.isNullOrBlank()
          if (hasNativeStream) {
            Surface(
              onClick = { onToggleWebParser(false) },
              color = CinemaCyan,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.testTag("btn_back_native_hls"),
            ) {
              Text(
                "切至原生播放器",
                color = Color(0xFF061018),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
          if (uiState.hasNextEpisode) {
            Surface(
              onClick = onNextEpisode,
              color = Color.White.copy(alpha = 0.16f),
              shape = RoundedCornerShape(16.dp),
            ) {
              Text(
                "下一集",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onToggleFullscreen,
            modifier = Modifier.size(48.dp).testTag("btn_web_fullscreen"),
          ) {
            Icon(
              if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
              contentDescription = if (isFullscreen) "退出全屏" else "全屏",
              tint = Color.White,
              modifier = Modifier.size(26.dp),
            )
          }
          IconButton(onClick = onEnterPip, modifier = Modifier.size(48.dp)) {
            Icon(
              Icons.Default.PictureInPictureAlt,
              contentDescription = "画中画",
              tint = Color.White,
              modifier = Modifier.size(21.dp),
            )
          }
          if (!isFullscreen) {
            IconButton(
              onClick = onTogglePageFullscreen,
              modifier = Modifier.size(48.dp).testTag("btn_web_page_fullscreen"),
            ) {
              Icon(
                Icons.Default.CropFree,
                contentDescription = if (isPageFullscreen) "退出页面全屏" else "页面全屏",
                tint = if (isPageFullscreen) CinemaCyan else Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
    return
  }

  Box(modifier = modifier.background(Color.Black)) {
    // 1. Video Rendering Surface (ExoPlayer HLS or WebView Parser fallback)
    if (uiState.settings.useWebParser) {
      WebParserVideoView(
        url = uiState.currentEpisode.webPlayUrl.ifBlank { uiState.media.pageUrl },
        lineId = uiState.settings.selectedLineId,
        isFullViewport = isAnyFullscreen,
        webObjectFit = fillMode.webObjectFit,
        onStreamSniffed = onStreamSniffed,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      ExoPlayerSurfaceView(
        exoPlayer = exoPlayer,
        resizeMode = fillMode.toExoResizeMode(),
        keepScreenOn = uiState.isPlaying || uiState.isBuffering,
        modifier = Modifier.fillMaxSize(),
      )
    }

    // 3. Touch Gesture Catcher (native ExoPlayer mode only so WebView stays interactive)
    if (!hideChrome && !uiState.settings.useWebParser) {
      val latestVolume by rememberUpdatedState(uiState.volume)
      val latestOnChangeVolume by rememberUpdatedState(onChangeVolume)
      Box(
        modifier =
          Modifier.fillMaxSize()
            .pointerInput(uiState.isPlaying, uiState.durationMs) {
              detectTapGestures(
                onTap = { controlsVisible = !controlsVisible },
                onDoubleTap = { offset ->
                  val width = size.width.toFloat()
                  when {
                    offset.x < width * 0.32f -> {
                      onSeekBy(-10_000L)
                      gestureHudText = "快退 10 秒"
                    }
                    offset.x > width * 0.68f -> {
                      onSeekBy(10_000L)
                      gestureHudText = "快进 10 秒"
                    }
                    else -> {
                      onTogglePlayPause()
                      controlsVisible = true
                    }
                  }
                },
              )
            }
            .pointerInput(Unit) {
              var dragVolume = latestVolume
              var lastSentPct = -1
              detectVerticalDragGestures(
                onDragStart = {
                  dragVolume = latestVolume
                  lastSentPct = (dragVolume * 100).roundToInt()
                },
                onVerticalDrag = { change, dragAmount ->
                  change.consume()
                  val travelPx = (size.height.toFloat() * 0.7f).coerceAtLeast(220f)
                  dragVolume = (dragVolume - dragAmount / travelPx).coerceIn(0f, 1f)
                  val pct = (dragVolume * 100).roundToInt()
                  if (pct != lastSentPct) {
                    lastSentPct = pct
                    latestOnChangeVolume(dragVolume)
                  }
                  gestureHudText = "音量 $pct%"
                },
                onDragEnd = {
                  latestOnChangeVolume(dragVolume)
                },
              )
            }
      )
    }

    // 4. Center Buffering / Error Overlays
    if (!hideChrome && uiState.isBuffering && !uiState.settings.useWebParser && uiState.playerError == null) {
      Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(
          color = CinemaCyan,
          strokeWidth = 3.dp,
          modifier = Modifier.size(38.dp),
        )
        Text("正在缓冲高清流...", color = Color.White, style = MaterialTheme.typography.labelMedium)
      }
    }

    if (!hideChrome && uiState.playerError != null && !uiState.settings.useWebParser) {
      Surface(
        modifier =
          Modifier.align(Alignment.Center)
            .padding(20.dp)
            .widthIn(max = 380.dp),
        color = Color(0xE6101520),
        shape = RoundedCornerShape(16.dp),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = DanmakuPink,
            modifier = Modifier.size(34.dp),
          )
          Text(
            text = uiState.playerError,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onToggleWebParser(true) },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCyan),
              modifier = Modifier.testTag("btn_error_switch_web"),
            ) {
              Text("网页解析")
            }
            Button(
              onClick = { onTogglePlayPause() },
              colors = ButtonDefaults.buttonColors(containerColor = CinemaCyan),
              modifier = Modifier.testTag("btn_error_retry"),
            ) {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("重试")
            }
          }
        }
      }
    }

    // 5. Gesture HUD Pill (Volume / Double-tap seek)
    if (!hideChrome && gestureHudText != null) {
      Surface(
        modifier = Modifier.align(Alignment.Center),
        color = Color(0xCC0B0E14),
        shape = RoundedCornerShape(24.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector =
              if (gestureHudText!!.contains("音量 0%")) Icons.AutoMirrored.Filled.VolumeOff
              else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            tint = CinemaCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = gestureHudText!!,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }

    // 6. Status Notice Toast Pill
    AnimatedVisibility(
      visible = !hideChrome && uiState.statusMessage != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
    ) {
      Surface(
        color = Color(0xDD0F172A),
        shape = RoundedCornerShape(20.dp),
      ) {
        Text(
          text = uiState.statusMessage.orEmpty(),
          color = Color.White,
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
      }
    }

    // 7. Memory Play Prompt Pill (记忆播放)
    if (!hideChrome && uiState.memoryResumePositionMs != null && !uiState.settings.useWebParser) {
      val resumeMs = uiState.memoryResumePositionMs
      Surface(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .padding(start = 14.dp, bottom = if (controlsVisible) 88.dp else 18.dp),
        color = Color(0xE6111827),
        shape = RoundedCornerShape(24.dp),
      ) {
        Row(
          modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "上次看到 ${formatTimeMs(resumeMs)} · 点击续播",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier =
              Modifier.clip(RoundedCornerShape(12.dp))
                .clickable { onResumeMemory() }
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("btn_memory_resume"),
          )
          IconButton(
            onClick = onDismissMemory,
            modifier = Modifier.size(30.dp).testTag("btn_memory_dismiss"),
          ) {
            Icon(
              Icons.Default.Close,
              contentDescription = "忽略续播提示",
              tint = Color.White.copy(alpha = 0.7f),
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }

    // 8. Top Overlay Bar (always visible in WebParser mode so user is never trapped; toggles in ExoPlayer)
    AnimatedVisibility(
      visible = !hideChrome && (controlsVisible || uiState.settings.useWebParser),
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.verticalGradient(
                listOf(Color(0xD9000000), Color(0x66000000), Color.Transparent)
              )
            )
            .then(
              if (isAnyFullscreen)
                Modifier.windowInsetsPadding(
                  WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                )
              else Modifier
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_player_back"),
        ) {
          Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = if (isFullscreen || isPageFullscreen) "退出全屏" else "返回",
            tint = Color.White,
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "【${uiState.media.title}】 ${uiState.currentEpisode.title}",
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = clockText,
              color = Color.White.copy(alpha = 0.78f),
              style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
            )
            Text(
              text =
                if (uiState.settings.useWebParser) "网页解析 · ${uiState.currentLine.name}"
                else uiState.currentLine.name,
              color = CinemaCyan,
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (isAnyFullscreen) {
          Surface(
            onClick = onCycleFillMode,
            color = Color.White.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(end = 4.dp).testTag("btn_video_fill_mode"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Default.AspectRatio, contentDescription = "画面比例", tint = CinemaCyan, modifier = Modifier.size(14.dp))
              Text(fillMode.label, color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        if ((isFullscreen || isPageFullscreen) && onOpenFullscreenDrawer != null) {
          Surface(
            onClick = onOpenFullscreenDrawer,
            color = Color.White.copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(end = 4.dp).testTag("btn_fullscreen_episodes"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
              Text("选集", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        IconButton(
          onClick = onOpenVideoInfo,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_video_info"),
        ) {
          Icon(Icons.Outlined.Info, contentDescription = "视频统计信息", tint = Color.White)
        }

        IconButton(
          onClick = onOpenSettingsSheet,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_player_settings"),
        ) {
          Icon(Icons.Outlined.Settings, contentDescription = "播放设置", tint = Color.White)
        }
      }
    }

    // 9. Bottom Control Bar
    AnimatedVisibility(
      visible =
        !hideChrome &&
          ((controlsVisible && !uiState.settings.useWebParser) || uiState.settings.useWebParser),
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      if (uiState.settings.useWebParser) {
        // Slim bottom strip for WebParser mode
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
              .then(
                if (isAnyFullscreen)
                  Modifier.windowInsetsPadding(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                  )
                else Modifier
              )
              .padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val hasNativeStream =
              uiState.currentEpisode.streamUrl.isNotBlank() || !uiState.sniffedStreamUrl.isNullOrBlank()
            if (hasNativeStream) {
              Surface(
                onClick = { onToggleWebParser(false) },
                color = CinemaCyan,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("btn_back_native_hls"),
              ) {
                Text(
                  "切至原生播放器",
                  color = Color(0xFF061018),
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            }
            if (uiState.hasNextEpisode) {
              Surface(
                onClick = onNextEpisode,
                color = Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(16.dp),
              ) {
                Text(
                  "下一集",
                  color = Color.White,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onToggleFullscreen,
              modifier = Modifier.size(48.dp).testTag("btn_web_fullscreen"),
            ) {
              Icon(
                if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                contentDescription = if (isFullscreen) "退出全屏" else "全屏",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
              )
            }
            IconButton(onClick = onEnterPip, modifier = Modifier.size(48.dp)) {
              Icon(
                Icons.Default.PictureInPictureAlt,
                contentDescription = "画中画",
                tint = Color.White,
                modifier = Modifier.size(21.dp),
              )
            }
            if (!isFullscreen) {
              IconButton(
                onClick = onTogglePageFullscreen,
                modifier = Modifier.size(48.dp).testTag("btn_web_page_fullscreen"),
              ) {
                Icon(
                  Icons.Default.CropFree,
                  contentDescription = if (isPageFullscreen) "退出页面全屏" else "页面全屏",
                  tint = if (isPageFullscreen) CinemaCyan else Color.White,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      } else {
        // Full Native Media3 Control Bar
        val dur = uiState.durationMs.coerceAtLeast(1L)
        val displayFraction =
          if (isSeeking) seekFraction
          else (uiState.currentPositionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        val bufferedFraction = (uiState.bufferedPositionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        val displayPosMs = if (isSeeking) (seekFraction * dur).toLong() else uiState.currentPositionMs

        Column(
          modifier =
            Modifier.fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, Color(0x99000000), Color(0xE6000000))
                )
              )
              .then(
                if (isAnyFullscreen)
                  Modifier.windowInsetsPadding(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                  )
                else Modifier
              )
              .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
          // Seek preview bubble while dragging
          if (isSeeking) {
            Surface(
              color = Color(0xDD0B0E14),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
              Text(
                text = "${formatTimeMs(displayPosMs)} / ${formatTimeMs(uiState.durationMs)}",
                color = CinemaCyan,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }

          // SeekBar with buffered progress indicator (flanked by timecode in compact portrait)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (!isFullscreen && !isPageFullscreen) {
              Text(
                text = formatTimeMs(displayPosMs),
                color = Color.White.copy(alpha = 0.9f),
                style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
                maxLines = 1,
              )
            }
            Box(modifier = Modifier.weight(1f).height(28.dp), contentAlignment = Alignment.Center) {
              Canvas(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(3.dp)) {
                drawLine(
                  color = Color.White.copy(alpha = 0.24f),
                  start = Offset(0f, size.height / 2f),
                  end = Offset(size.width, size.height / 2f),
                  strokeWidth = size.height,
                )
                drawLine(
                  color = Color.White.copy(alpha = 0.52f),
                  start = Offset(0f, size.height / 2f),
                  end = Offset(size.width * bufferedFraction, size.height / 2f),
                  strokeWidth = size.height,
                )
              }
              Slider(
                value = displayFraction,
                onValueChange = { frac ->
                  isSeeking = true
                  seekFraction = frac
                },
                onValueChangeFinished = {
                  onSeekTo((seekFraction * dur).toLong())
                  isSeeking = false
                },
                colors =
                  SliderDefaults.colors(
                    thumbColor = CinemaCyan,
                    activeTrackColor = CinemaCyan,
                    inactiveTrackColor = Color.Transparent,
                  ),
                modifier = Modifier.fillMaxWidth().testTag("slider_seekbar"),
              )
            }
            if (!isFullscreen && !isPageFullscreen) {
              Text(
                text = formatTimeMs(uiState.durationMs),
                color = Color.White.copy(alpha = 0.9f),
                style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
                maxLines = 1,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onTogglePlayPause,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_play_pause"),
            ) {
              Icon(
                imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (uiState.isPlaying) "暂停" else "播放",
                tint = Color.White,
              )
            }

            if (uiState.hasNextEpisode) {
              IconButton(
                onClick = onNextEpisode,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_next_episode"),
              ) {
                Icon(Icons.Default.SkipNext, contentDescription = "下一集", tint = Color.White)
              }
            }

            IconButton(
              onClick = {
                if (isFullscreen || isPageFullscreen) {
                  showVolumeSlider = !showVolumeSlider
                } else {
                  onChangeVolume(if (uiState.volume > 0f) 0f else 0.7f)
                }
              },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_volume_toggle"),
            ) {
              Icon(
                imageVector =
                  if (uiState.volume <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff
                  else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "音量控制",
                tint = Color.White,
              )
            }

            if (showVolumeSlider && (isFullscreen || isPageFullscreen)) {
              Slider(
                value = uiState.volume,
                onValueChange = onChangeVolume,
                modifier = Modifier.width(88.dp).testTag("slider_volume"),
                colors =
                  SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = CinemaCyan,
                  ),
              )
            }

            if (isFullscreen || isPageFullscreen) {
              Text(
                text = "${formatTimeMs(displayPosMs)} / ${formatTimeMs(uiState.durationMs)}",
                color = Color.White.copy(alpha = 0.9f),
                style = TextStyle(fontFamily = MonoFontFamily, fontSize = 11.sp),
                maxLines = 1,
              )
            }

            Spacer(Modifier.weight(1f))

            // Speed menu
            Box {
              Surface(
                onClick = { showSpeedMenu = true },
                color = Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.padding(horizontal = 2.dp).testTag("btn_speed_menu"),
              ) {
                Text(
                  text = if (uiState.settings.speed == 1.0f) "倍速" else "${uiState.settings.speed}x",
                  color = if (uiState.settings.speed == 1.0f) Color.White else CinemaCyan,
                  style = MaterialTheme.typography.labelSmall,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
              }
              DropdownMenu(
                expanded = showSpeedMenu,
                onDismissRequest = { showSpeedMenu = false },
              ) {
                PlaybackSpeedOptions.forEach { spd ->
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = if (spd == 1.0f) "正常 (1.0x)" else "${spd}x",
                        fontWeight = if (uiState.settings.speed == spd) FontWeight.Bold else FontWeight.Normal,
                        color = if (uiState.settings.speed == spd) CinemaCyan else MaterialTheme.colorScheme.onSurface,
                      )
                    },
                    onClick = {
                      onSelectSpeed(spd)
                      showSpeedMenu = false
                    },
                  )
                }
              }
            }

            // Landscape Fullscreen
            IconButton(
              onClick = onToggleFullscreen,
              modifier = Modifier.size(48.dp).testTag("btn_landscape_fullscreen"),
            ) {
              Icon(
                imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                contentDescription = if (isFullscreen) "退出全屏" else "全屏",
                tint = Color.White,
                modifier = Modifier.size(26.dp),
              )
            }

            // Picture-in-Picture
            IconButton(
              onClick = onEnterPip,
              modifier = Modifier.size(48.dp).testTag("btn_enter_pip"),
            ) {
              Icon(
                Icons.Default.PictureInPictureAlt,
                contentDescription = "画中画",
                tint = Color.White,
                modifier = Modifier.size(21.dp),
              )
            }

            // Page Fullscreen
            if (!isFullscreen) {
              IconButton(
                onClick = onTogglePageFullscreen,
                modifier = Modifier.size(48.dp).testTag("btn_page_fullscreen"),
              ) {
                Icon(
                  Icons.Default.CropFree,
                  contentDescription = if (isPageFullscreen) "退出页面全屏" else "页面全屏",
                  tint = if (isPageFullscreen) CinemaCyan else Color.White,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(UnstableApi::class)
private fun VideoFillMode.toExoResizeMode(): Int =
  when (this) {
    VideoFillMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    VideoFillMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    VideoFillMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
  }

@OptIn(UnstableApi::class)
@Composable
private fun ExoPlayerSurfaceView(
  exoPlayer: ExoPlayer,
  resizeMode: Int,
  keepScreenOn: Boolean,
  modifier: Modifier = Modifier,
) {
  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      PlayerView(ctx).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        useController = false
        this.resizeMode = resizeMode
        this.keepScreenOn = keepScreenOn
        player = exoPlayer
      }
    },
    update = { view ->
      if (view.player !== exoPlayer) {
        view.player = exoPlayer
      }
      if (view.resizeMode != resizeMode) {
        view.resizeMode = resizeMode
      }
      view.keepScreenOn = keepScreenOn
    },
    onRelease = { view ->
      view.keepScreenOn = false
      view.player = null
    },
  )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebParserVideoView(
  url: String,
  lineId: String,
  isFullViewport: Boolean,
  webObjectFit: String,
  onStreamSniffed: (String, Map<String, String>, String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
  var lastInjectedStyleKey by remember { mutableStateOf<String?>(null) }
  val latestFullViewport by rememberUpdatedState(isFullViewport)
  val latestWebObjectFit by rememberUpdatedState(webObjectFit)
  val latestOnStreamSniffed by rememberUpdatedState(onStreamSniffed)
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val reportedStreams = remember(url, lineId) { mutableSetOf<String>() }

  DisposableEffect(Unit) {
    onDispose {
      customViewCallback?.onCustomViewHidden()
      customFullscreenView = null
      customViewCallback = null
      webViewRef?.let { wv ->
        runCatching {
          wv.evaluateJavascript(
            "document.querySelectorAll('video,audio').forEach(function(m){m.pause();m.muted=true;m.src='';});",
            null,
          )
        }
        wv.stopLoading()
        wv.onPause()
        wv.loadUrl("about:blank")
        wv.removeAllViews()
        wv.destroy()
      }
      webViewRef = null
    }
  }

  Box(modifier = modifier.background(Color.Black)) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { ctx ->
        WebView(ctx).apply {
          layoutParams =
            ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
          setBackgroundColor(android.graphics.Color.BLACK)
          keepScreenOn = true
          settings.javaScriptEnabled = true
          settings.domStorageEnabled = true
          settings.mediaPlaybackRequiresUserGesture = false
          settings.loadWithOverviewMode = true
          settings.useWideViewPort = true
          settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
          webViewClient =
            object : WebViewClient() {
              override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: android.webkit.WebResourceRequest?,
              ): Boolean {
                val scheme = request?.url?.scheme?.lowercase()
                return scheme != "http" && scheme != "https"
              }

              override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
              ): WebResourceResponse? {
                val reqUrl = request?.url?.toString().orEmpty()
                if (looksLikeSniffableStreamUrl(reqUrl)) {
                  val shouldReport = synchronized(reportedStreams) { reportedStreams.add(reqUrl) }
                  if (shouldReport) {
                    val capturedHeaders = buildMap {
                      request?.requestHeaders?.forEach { (k, v) ->
                        if (k.equals("Referer", true) ||
                          k.equals("Origin", true) ||
                          k.equals("User-Agent", true)
                        ) {
                          put(k, v)
                        }
                      }
                      runCatching { CookieManager.getInstance().getCookie(reqUrl) }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { put("Cookie", it) }
                    }
                    mainHandler.post {
                      val wv = webViewRef
                      if (wv != null) {
                        val js =
                          """
                          (function(){
                            var t='';
                            try {
                              var sel=document.querySelector('[class*="selected"] [class*="title"], [class*="active"] [class*="title"], .film-title, h1, h2');
                              if(sel) t=(sel.innerText||sel.textContent||'').trim();
                              if(!t) t=document.title||'';
                            } catch(e){}
                            return t;
                          })();
                          """.trimIndent()
                        wv.evaluateJavascript(js) { raw ->
                          val parsed =
                            runCatching {
                              if (raw.isNullOrBlank() || raw == "null") null
                              else org.json.JSONTokener(raw).nextValue()?.toString()?.trim()
                            }.getOrNull()
                          val cleaned = parsed?.let { PlatformEpisodeExtractor.cleanDramaName(it) }
                          latestOnStreamSniffed(reqUrl, capturedHeaders, cleaned?.takeIf { it.isNotBlank() })
                        }
                      } else {
                        latestOnStreamSniffed(reqUrl, capturedHeaders, null)
                      }
                    }
                  }
                }
                return super.shouldInterceptRequest(view, request)
              }

              override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                super.onPageFinished(view, loadedUrl)
                view?.let {
                  injectWebFullscreenStyle(it, latestFullViewport, latestWebObjectFit)
                  lastInjectedStyleKey = "$latestFullViewport#$latestWebObjectFit"
                }
              }
            }
          webChromeClient =
            object : WebChromeClient() {
              override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                customViewCallback?.onCustomViewHidden()
                view.keepScreenOn = true
                customFullscreenView = view
                customViewCallback = callback
              }

              override fun onHideCustomView() {
                customFullscreenView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
              }
            }
          webViewRef = this
          loadUrl(url)
        }
      },
      update = { view ->
        view.keepScreenOn = true
        val tagKey = "$url#$lineId"
        if (view.tag != tagKey) {
          view.tag = tagKey
          lastInjectedStyleKey = null
          view.loadUrl(url)
        }
        val styleKey = "$isFullViewport#$webObjectFit"
        if (lastInjectedStyleKey != styleKey) {
          lastInjectedStyleKey = styleKey
          injectWebFullscreenStyle(view, isFullViewport, webObjectFit)
        }
      },
    )

    val htmlCustomView = customFullscreenView
    if (htmlCustomView != null) {
      AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
          FrameLayout(ctx).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            keepScreenOn = true
            (htmlCustomView.parent as? ViewGroup)?.removeView(htmlCustomView)
            addView(
              htmlCustomView,
              FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              ),
            )
          }
        },
        update = { container ->
          container.keepScreenOn = true
          if (htmlCustomView.parent !== container) {
            (htmlCustomView.parent as? ViewGroup)?.removeView(htmlCustomView)
            container.removeAllViews()
            container.addView(
              htmlCustomView,
              FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              ),
            )
          }
        },
      )
    }
  }
}

private fun injectWebFullscreenStyle(
  webView: WebView,
  isFullViewport: Boolean,
  webObjectFit: String,
) {
  val js =
    if (isFullViewport) {
      """
      (function() {
        var styleId = 'cinema-fullscreen-style';
        var s = document.getElementById(styleId);
        if (!s) {
          s = document.createElement('style');
          s.id = styleId;
          (document.head || document.documentElement).appendChild(s);
        }
        s.textContent =
          'html, body { margin:0 !important; padding:0 !important; width:100vw !important; height:100vh !important; overflow:hidden !important; background:#000 !important; }' +
          '#player, .player, #player iframe, .player iframe, video { position:fixed !important; top:0 !important; left:0 !important; right:0 !important; bottom:0 !important; width:100vw !important; height:100vh !important; max-width:none !important; max-height:none !important; margin:0 !important; padding:0 !important; z-index:2147483647 !important; background:#000 !important; object-fit:${webObjectFit} !important; }';
        document.querySelectorAll('video').forEach(function(v) {
          v.style.objectFit = '${webObjectFit}';
        });
      })();
      """.trimIndent()
    } else {
      """
      (function() {
        var s = document.getElementById('cinema-fullscreen-style');
        if (s && s.parentNode) s.parentNode.removeChild(s);
      })();
      """.trimIndent()
    }
  webView.evaluateJavascript(js, null)
}

private fun looksLikeSniffableStreamUrl(rawUrl: String): Boolean {
  if (rawUrl.isBlank()) return false
  val lower = rawUrl.lowercase()
  if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
  val path = lower.substringBefore('?').substringBefore('#')
  if (path.endsWith(".ts") ||
    path.endsWith(".m4s") ||
    path.endsWith(".js") ||
    path.endsWith(".css") ||
    path.endsWith(".png") ||
    path.endsWith(".jpg") ||
    path.endsWith(".jpeg") ||
    path.endsWith(".webp") ||
    path.endsWith(".gif") ||
    path.endsWith(".svg") ||
    path.endsWith(".woff") ||
    path.endsWith(".woff2")
  ) {
    return false
  }
  if (lower.contains("favicon") || lower.contains("/ad/") || lower.contains("hm.baidu")) {
    return false
  }
  return path.endsWith(".m3u8") ||
    lower.contains(".m3u8?") ||
    path.endsWith(".mp4") ||
    lower.contains(".mp4?")
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
