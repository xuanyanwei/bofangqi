package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.graphics.toRect
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.OverlayFloatingService
import com.example.service.OverlayFloatingState
import com.example.ui.FloatingPlayerPlaceholderCard
import com.example.ui.FloatingPlayerTopBar
import com.example.ui.FloatingResizeCornerHandle
import com.example.ui.LowerContentTabs
import com.example.ui.ParsingLinesSheet
import com.example.ui.PlayerSettingsSheet
import com.example.ui.PlayerUiState
import com.example.ui.PlayerViewModel
import com.example.ui.VideoHeaderCard
import com.example.ui.VideoInfoDialog
import com.example.ui.VideoPlayerStage
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.CinemaPlayerTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      CinemaPlayerTheme {
        val playerViewModel: PlayerViewModel = viewModel()
        CinemaPlayerApp(
          activity = this,
          viewModel = playerViewModel,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaPlayerApp(
  activity: ComponentActivity,
  viewModel: PlayerViewModel,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val view = LocalView.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var isLandscapeFullscreen by rememberSaveable { mutableStateOf(false) }
  var isPageFullscreen by rememberSaveable { mutableStateOf(false) }
  var isFloatingWindow by rememberSaveable { mutableStateOf(false) }
  var isInPipMode by remember { mutableStateOf(false) }
  var videoBounds by remember { mutableStateOf(Rect()) }

  var floatingWidthDp by remember { mutableFloatStateOf(uiState.settings.floatingWindowWidthDp) }
  var floatingOffsetX by rememberSaveable { mutableFloatStateOf(-1f) }
  var floatingOffsetY by rememberSaveable { mutableFloatStateOf(-1f) }
  var showFloatingSizeBadge by remember { mutableStateOf(false) }
  var resizeBadgeTick by remember { mutableStateOf(0) }

  LaunchedEffect(uiState.settings.floatingWindowWidthDp) {
    if (!showFloatingSizeBadge) {
      floatingWidthDp = uiState.settings.floatingWindowWidthDp
    }
  }

  var showPlayerSettings by remember { mutableStateOf(false) }
  var showParsingLines by remember { mutableStateOf(false) }
  var showVideoInfo by remember { mutableStateOf(false) }
  var showFullscreenEpisodes by remember { mutableStateOf(false) }
  var showOverlayPermissionDialog by remember { mutableStateOf(false) }
  var skipNextAutoPip by remember { mutableStateOf(false) }
  val overlayRunning by OverlayFloatingState.isRunning.collectAsStateWithLifecycle()

  val pipSupported = remember(activity) {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
  }

  val startOverlayServiceAction: () -> Unit = {
    viewModel.saveCurrentProgressNow()
    val state = uiState
    val ep = state.currentEpisode
    val posMs =
      if (!state.settings.useWebParser) {
        viewModel.exoPlayer.currentPosition.coerceAtLeast(state.currentPositionMs)
      } else {
        state.currentPositionMs
      }
    skipNextAutoPip = true
    viewModel.exoPlayer.pause()
    isLandscapeFullscreen = false
    isPageFullscreen = false
    isFloatingWindow = true
    OverlayFloatingService.start(
      context = activity,
      title = state.media.title,
      episodeTitle = ep.title,
      streamUrl = ep.streamUrl,
      webPlayUrl = ep.webPlayUrl.ifBlank { state.media.pageUrl },
      useWebParser = state.settings.useWebParser || ep.streamUrl.isBlank(),
      positionMs = posMs,
      speed = state.settings.speed,
      volume = state.volume,
      widthDp = floatingWidthDp.coerceAtLeast(248f),
    )
    activity.moveTaskToBack(true)
  }

  val overlayPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      if (Settings.canDrawOverlays(activity)) {
        startOverlayServiceAction()
      } else {
        viewModel.showStatus("未开启悬浮窗权限，可继续使用软件内悬浮窗")
      }
    }

  val requestSystemOverlayAction: () -> Unit = {
    if (Settings.canDrawOverlays(activity)) {
      startOverlayServiceAction()
    } else {
      showOverlayPermissionDialog = true
    }
  }

  // Sync playback position, width, and resume state when system overlay closes
  LaunchedEffect(overlayRunning) {
    if (!overlayRunning) {
      val sync = OverlayFloatingState.consumePendingSync()
      if (sync != null) {
        floatingWidthDp = sync.widthDp.coerceIn(248f, 600f)
        viewModel.setFloatingWindowWidthDp(sync.widthDp)
        if (!sync.useWebParser) {
          if (sync.positionMs > 0L) {
            viewModel.exoPlayer.seekTo(sync.positionMs)
          }
          if (sync.wasPlaying && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.exoPlayer.play()
          }
        }
      }
    }
  }

  // Save progress on pause/stop, close overlay when returning, and pause ExoPlayer in background
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          skipNextAutoPip = false
          if (OverlayFloatingState.isRunning.value) {
            OverlayFloatingService.stop(activity)
          } else {
            val sync = OverlayFloatingState.consumePendingSync()
            if (sync != null) {
              floatingWidthDp = sync.widthDp.coerceIn(248f, 600f)
              viewModel.setFloatingWindowWidthDp(sync.widthDp)
              if (!sync.useWebParser) {
                if (sync.positionMs > 0L) {
                  viewModel.exoPlayer.seekTo(sync.positionMs)
                }
                if (sync.wasPlaying) {
                  viewModel.exoPlayer.play()
                }
              }
            }
          }
        }
        Lifecycle.Event.ON_PAUSE -> viewModel.saveCurrentProgressNow()
        Lifecycle.Event.ON_STOP -> {
          viewModel.saveCurrentProgressNow()
          if (!activity.isInPictureInPictureMode && !OverlayFloatingState.isRunning.value) {
            viewModel.exoPlayer.pause()
          }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Track PiP mode changes
  DisposableEffect(activity) {
    val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
      isInPipMode = info.isInPictureInPictureMode
    }
    activity.addOnPictureInPictureModeChangedListener(listener)
    onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
  }

  // Keep PictureInPictureParams synced with player bounds & playback state
  if (pipSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    val autoEnterPip =
      uiState.isPlaying && !uiState.settings.useWebParser && !overlayRunning && !skipNextAutoPip
    val aspect =
      computeSafePipAspectRatio(
        width = uiState.videoWidth,
        height = uiState.videoHeight,
      )

    LaunchedEffect(videoBounds, autoEnterPip, aspect) {
      val builder = PictureInPictureParams.Builder().setAspectRatio(aspect)
      if (!videoBounds.isEmpty) {
        builder.setSourceRectHint(videoBounds)
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnterPip)
        builder.setSeamlessResizeEnabled(true)
      }
      activity.setPictureInPictureParams(builder.build())
    }

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      DisposableEffect(activity, autoEnterPip, videoBounds, aspect) {
        val leaveListener = Runnable {
          if (autoEnterPip) {
            val builder = PictureInPictureParams.Builder().setAspectRatio(aspect)
            if (!videoBounds.isEmpty) builder.setSourceRectHint(videoBounds)
            activity.enterPictureInPictureMode(builder.build())
          }
        }
        activity.addOnUserLeaveHintListener(leaveListener)
        onDispose { activity.removeOnUserLeaveHintListener(leaveListener) }
      }
    }
  }

  // Keep screen awake while video is playing, buffering, or in WebParser playback
  val keepScreenOn = uiState.isPlaying || uiState.isBuffering || uiState.settings.useWebParser
  DisposableEffect(activity, keepScreenOn) {
    if (keepScreenOn) {
      activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  // Handle orientation, display cutout expansion, and immersive system bars for fullscreen
  LaunchedEffect(isLandscapeFullscreen, isPageFullscreen, isInPipMode) {
    activity.requestedOrientation =
      if (isLandscapeFullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    WindowCompat.setDecorFitsSystemWindows(activity.window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val lp = activity.window.attributes
      lp.layoutInDisplayCutoutMode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && (isLandscapeFullscreen || isPageFullscreen)) {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
      activity.window.attributes = lp
    }

    val insetsController = WindowCompat.getInsetsController(activity.window, view)
    insetsController.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (isLandscapeFullscreen || isPageFullscreen || isInPipMode) {
      insetsController.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      insetsController.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  BackHandler(enabled = isLandscapeFullscreen || isPageFullscreen || isFloatingWindow) {
    when {
      isLandscapeFullscreen || isPageFullscreen -> {
        isLandscapeFullscreen = false
        isPageFullscreen = false
      }
      isFloatingWindow -> isFloatingWindow = false
    }
  }

  val enterSystemPipAction: () -> Unit = {
    if (pipSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val aspect = computeSafePipAspectRatio(uiState.videoWidth, uiState.videoHeight)
      val builder = PictureInPictureParams.Builder().setAspectRatio(aspect)
      if (!videoBounds.isEmpty) {
        builder.setSourceRectHint(videoBounds)
      }
      activity.enterPictureInPictureMode(builder.build())
    } else {
      viewModel.showStatus("当前设备不支持系统画中画模式")
    }
  }

  val enterFloatingWindowAction: () -> Unit = {
    isLandscapeFullscreen = false
    isPageFullscreen = false
    isFloatingWindow = true
  }

  val isFullViewport = isInPipMode || isLandscapeFullscreen || isPageFullscreen
  val isFloatingActive = isFloatingWindow && !isFullViewport

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = if (isFullViewport) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(innerPadding)
    ) {
      val density = LocalDensity.current
      val containerW = maxWidth
      val containerH = maxHeight
      val isTabletExpanded = containerW >= 840.dp && !isFullViewport

      // 1. Background page content (always rendered unless fullscreen / system PiP)
      if (!isFullViewport) {
        if (isTabletExpanded) {
          Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Column(
              modifier = Modifier.weight(0.58f).fillMaxHeight(),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                if (isFloatingActive || overlayRunning) {
                  FloatingPlayerPlaceholderCard(
                    title = uiState.media.title,
                    episodeTitle = uiState.currentEpisode.title,
                    isOverlayRunning = overlayRunning,
                    onRestore = {
                      if (overlayRunning) {
                        OverlayFloatingService.stop(activity)
                      }
                      isFloatingWindow = false
                    },
                    onOpenSystemOverlay = requestSystemOverlayAction,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                  )
                }
              }

              VideoHeaderCard(
                uiState = uiState,
                onCantPlaySwitchClick = { showParsingLines = true },
                onOpenVideoInfo = { showVideoInfo = true },
                onRestoreDefault = viewModel::restoreDefaultDiRenJie,
              )
            }

            Surface(
              modifier = Modifier.weight(0.42f).fillMaxHeight(),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
              LowerContentTabs(
                uiState = uiState,
                onSelectEpisode = { viewModel.selectEpisode(it, autoPlay = true) },
                onSelectSource = viewModel::selectSourceFlag,
                onUpdateSearchQuery = viewModel::updateSearchQuery,
                onExecuteSearch = viewModel::executeSearch,
                onOpenSearchResult = viewModel::openSearchResult,
              )
            }
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
              if (isFloatingActive || overlayRunning) {
                FloatingPlayerPlaceholderCard(
                  title = uiState.media.title,
                  episodeTitle = uiState.currentEpisode.title,
                  isOverlayRunning = overlayRunning,
                  onRestore = {
                    if (overlayRunning) {
                      OverlayFloatingService.stop(activity)
                    }
                    isFloatingWindow = false
                  },
                  onOpenSystemOverlay = requestSystemOverlayAction,
                  modifier = Modifier.fillMaxSize(),
                )
              }
            }

            Spacer(Modifier.height(8.dp))

            VideoHeaderCard(
              uiState = uiState,
              onCantPlaySwitchClick = { showParsingLines = true },
              onOpenVideoInfo = { showVideoInfo = true },
              onRestoreDefault = viewModel::restoreDefaultDiRenJie,
              modifier = Modifier.padding(horizontal = 12.dp),
            )

            Spacer(Modifier.height(4.dp))

            LowerContentTabs(
              uiState = uiState,
              onSelectEpisode = { viewModel.selectEpisode(it, autoPlay = true) },
              onSelectSource = viewModel::selectSourceFlag,
              onUpdateSearchQuery = viewModel::updateSearchQuery,
              onExecuteSearch = viewModel::executeSearch,
              onOpenSearchResult = viewModel::openSearchResult,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // 2. Single persistent VideoPlayerStage container (never reloads WebView or resets ExoPlayer)
      val minFloatingWidthDp = 248f
      val maxFloatingWidthDp =
        minOf(
          (containerW.value - 16f),
          (containerH.value - 64f) * (16f / 9f),
        ).coerceAtLeast(minFloatingWidthDp)
      val clampedFloatingWidthDp = floatingWidthDp.coerceIn(minFloatingWidthDp, maxFloatingWidthDp)
      val floatingVideoHeightDp = clampedFloatingWidthDp * (9f / 16f)
      val floatingTopBarDp = 48f
      val floatingTotalHeightDp = floatingTopBarDp + floatingVideoHeightDp

      val containerWPx = with(density) { containerW.toPx() }
      val containerHPx = with(density) { containerH.toPx() }
      val marginPx = with(density) { 8.dp.toPx() }
      val floatingWPx = with(density) { clampedFloatingWidthDp.dp.toPx() }
      val floatingHPx = with(density) { floatingTotalHeightDp.dp.toPx() }
      val maxOffsetX = (containerWPx - floatingWPx - marginPx).coerceAtLeast(marginPx)
      val maxOffsetY = (containerHPx - floatingHPx - marginPx).coerceAtLeast(marginPx)

      LaunchedEffect(isFloatingActive, maxOffsetX, maxOffsetY) {
        if (isFloatingActive) {
          if (floatingOffsetX < 0f || floatingOffsetY < 0f) {
            floatingOffsetX = maxOffsetX
            floatingOffsetY = (maxOffsetY - with(density) { 12.dp.toPx() }).coerceAtLeast(marginPx)
          } else {
            floatingOffsetX = floatingOffsetX.coerceIn(marginPx, maxOffsetX)
            floatingOffsetY = floatingOffsetY.coerceIn(marginPx, maxOffsetY)
          }
        }
      }

      val resolvedFloatX =
        if (floatingOffsetX < 0f) maxOffsetX else floatingOffsetX.coerceIn(marginPx, maxOffsetX)
      val resolvedFloatY =
        if (floatingOffsetY < 0f) maxOffsetY else floatingOffsetY.coerceIn(marginPx, maxOffsetY)

      val inlineX = if (isTabletExpanded) 16.dp else 0.dp
      val inlineY = if (isTabletExpanded) 16.dp else 0.dp
      val inlineW = if (isTabletExpanded) (containerW - 48.dp) * 0.58f else containerW
      val inlineH = inlineW * (9f / 16f)

      val latestMaxFloatingWidthDp by rememberUpdatedState(maxFloatingWidthDp)
      val latestMaxOffsetX by rememberUpdatedState(maxOffsetX)
      val latestMaxOffsetY by rememberUpdatedState(maxOffsetY)

      val applyFloatingResize: (Float) -> Unit = { newWidthDp ->
        val nextW = newWidthDp.coerceIn(minFloatingWidthDp, latestMaxFloatingWidthDp)
        floatingWidthDp = nextW
        resizeBadgeTick++
      }

      val commitFloatingResize: () -> Unit = {
        viewModel.setFloatingWindowWidthDp(floatingWidthDp.coerceIn(minFloatingWidthDp, latestMaxFloatingWidthDp))
      }

      LaunchedEffect(resizeBadgeTick) {
        if (resizeBadgeTick > 0) {
          showFloatingSizeBadge = true
          delay(400L)
          commitFloatingResize()
          delay(700L)
          showFloatingSizeBadge = false
        }
      }

      val playerModifierBase =
        Modifier.onGloballyPositioned { coords ->
          videoBounds = coords.boundsInWindow().toAndroidRectF().toRect()
        }

      val outerPlacementModifier =
        when {
          isFullViewport -> Modifier.fillMaxSize()
          isFloatingActive ->
            Modifier
              .offset { IntOffset(resolvedFloatX.roundToInt(), resolvedFloatY.roundToInt()) }
              .width(clampedFloatingWidthDp.dp)
              .height(floatingTotalHeightDp.dp)
              .testTag("floating_player_window")
          else ->
            Modifier
              .offset(x = inlineX, y = inlineY)
              .width(inlineW)
              .height(inlineH)
        }

      val latestResolvedFloatX by rememberUpdatedState(resolvedFloatX)
      val latestResolvedFloatY by rememberUpdatedState(resolvedFloatY)
      val latestFloatingWidthDp by rememberUpdatedState(clampedFloatingWidthDp)
      val latestApplyResize by rememberUpdatedState(applyFloatingResize)
      val latestCommitResize by rememberUpdatedState(commitFloatingResize)

      if (!overlayRunning) {
        Surface(
          modifier = outerPlacementModifier,
          shape = if (isFloatingActive) RoundedCornerShape(14.dp) else RoundedCornerShape(0.dp),
          color = Color.Black,
          border =
            if (isFloatingActive) BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.55f)) else null,
          shadowElevation = if (isFloatingActive) 14.dp else 0.dp,
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            if (isFloatingActive) {
              FloatingPlayerTopBar(
                canShrink = clampedFloatingWidthDp > minFloatingWidthDp + 1f,
                canExpand = clampedFloatingWidthDp < maxFloatingWidthDp - 1f,
                pipSupported = pipSupported,
                onDragMove = { dx, dy ->
                  floatingOffsetX = (latestResolvedFloatX + dx).coerceIn(marginPx, latestMaxOffsetX)
                  floatingOffsetY = (latestResolvedFloatY + dy).coerceIn(marginPx, latestMaxOffsetY)
                },
                onShrink = {
                  latestApplyResize(latestFloatingWidthDp - 28f)
                  latestCommitResize()
                },
                onExpand = {
                  latestApplyResize(latestFloatingWidthDp + 28f)
                  latestCommitResize()
                },
                onOpenSystemOverlay = requestSystemOverlayAction,
                onEnterSystemPip = enterSystemPipAction,
                onRestore = { isFloatingWindow = false },
              )
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            VideoPlayerStage(
              exoPlayer = viewModel.exoPlayer,
              uiState = uiState,
              isInPipMode = isInPipMode,
              isFullscreen = isLandscapeFullscreen,
              isPageFullscreen = isPageFullscreen,
              isFloatingWindow = isFloatingActive,
              onTogglePlayPause = viewModel::togglePlayPause,
              onNextEpisode = viewModel::playNextEpisode,
              onSeekTo = viewModel::seekTo,
              onSeekBy = viewModel::seekBy,
              onChangeVolume = viewModel::setVolume,
              onSelectSpeed = viewModel::setSpeed,
              onCycleFillMode = viewModel::cycleFullscreenFillMode,
              onResumeMemory = viewModel::resumeFromMemory,
              onDismissMemory = viewModel::dismissMemoryPrompt,
              onToggleWebParser = viewModel::setUseWebParser,
              onOpenSettingsSheet = { showPlayerSettings = true },
              onOpenVideoInfo = { showVideoInfo = true },
              onOpenFullscreenDrawer =
                if (isFullViewport) ({ showFullscreenEpisodes = true }) else null,
              onEnterPip = enterFloatingWindowAction,
              onTogglePageFullscreen = {
                isFloatingWindow = false
                isPageFullscreen = !isPageFullscreen
              },
              onToggleFullscreen = {
                isFloatingWindow = false
                if (isLandscapeFullscreen) {
                  isLandscapeFullscreen = false
                } else {
                  isPageFullscreen = false
                  isLandscapeFullscreen = true
                }
              },
              onBackClick = {
                when {
                  isFloatingActive -> isFloatingWindow = false
                  isFullViewport -> {
                    isLandscapeFullscreen = false
                    isPageFullscreen = false
                  }
                  else -> activity.moveTaskToBack(true)
                }
              },
              onClearStatus = viewModel::clearStatus,
              modifier = playerModifierBase.fillMaxSize(),
            )

            if (isFloatingActive) {
              // Native video gesture layer: pinch-to-zoom, 1-finger drag move, tap play/pause
              if (!uiState.settings.useWebParser) {
                Box(
                  modifier =
                    Modifier.fillMaxSize()
                      .pointerInput(density) {
                        detectTransformGestures { _, pan, zoom, _ ->
                          if (abs(zoom - 1f) > 0.005f) {
                            latestApplyResize(latestFloatingWidthDp * zoom)
                          }
                          floatingOffsetX =
                            (latestResolvedFloatX + pan.x).coerceIn(marginPx, latestMaxOffsetX)
                          floatingOffsetY =
                            (latestResolvedFloatY + pan.y).coerceIn(marginPx, latestMaxOffsetY)
                        }
                      }
                      .pointerInput(Unit) {
                        detectTapGestures(onTap = { viewModel.togglePlayPause() })
                      }
                ) {
                  if (!uiState.isPlaying) {
                    Box(
                      modifier =
                        Modifier.align(Alignment.Center)
                          .size(44.dp)
                          .clip(CircleShape)
                          .background(Color(0x99000000)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "播放",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                      )
                    }
                  }
                }
              }

              // Live floating window size badge while resizing
              if (showFloatingSizeBadge) {
                Surface(
                  modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
                  color = Color(0xCC0B0E14),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Text(
                    text = "${clampedFloatingWidthDp.roundToInt()} dp",
                    color = CinemaCyan,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }

              // Bottom-right free-resize drag handle (works in both ExoPlayer and WebParser modes)
              FloatingResizeCornerHandle(
                onResizeDrag = { dx, dy ->
                  val dominantDeltaPx =
                    if (abs(dx) >= abs(dy * (16f / 9f))) dx else dy * (16f / 9f)
                  val deltaDp = with(density) { dominantDeltaPx.toDp().value }
                  latestApplyResize(latestFloatingWidthDp + deltaDp)
                },
                onResizeEnd = { latestCommitResize() },
                modifier = Modifier.align(Alignment.BottomEnd),
              )
            }
            }
          }
        }
      }
    }
  }

  // Sheets & Dialogs
  if (showPlayerSettings) {
    PlayerSettingsSheet(
      settings = uiState.settings,
      onDismiss = { showPlayerSettings = false },
      onSelectSpeed = viewModel::setSpeed,
      onToggleLoop = viewModel::setLoop,
      onUpdateSkipIntro = viewModel::setSkipIntro,
      onUpdateSkipOutro = viewModel::setSkipOutro,
      onToggleWebParser = viewModel::setUseWebParser,
    )
  }

  if (showParsingLines) {
    ParsingLinesSheet(
      lines = uiState.lines,
      selectedLineId = uiState.settings.selectedLineId,
      useWebParser = uiState.settings.useWebParser,
      onDismiss = { showParsingLines = false },
      onSelectLine = viewModel::selectParsingLine,
      onToggleWebParser = viewModel::setUseWebParser,
    )
  }

  if (showVideoInfo) {
    VideoInfoDialog(
      stats = uiState.technicalStats,
      onDismiss = { showVideoInfo = false },
    )
  }

  if (showFullscreenEpisodes) {
    FullscreenEpisodeSheet(
      uiState = uiState,
      onSelectEpisode = { idx ->
        viewModel.selectEpisode(idx, autoPlay = true)
        showFullscreenEpisodes = false
      },
      onDismiss = { showFullscreenEpisodes = false },
    )
  }

  if (showOverlayPermissionDialog) {
    AlertDialog(
      onDismissRequest = { showOverlayPermissionDialog = false },
      title = { Text(stringResource(R.string.overlay_permission_title)) },
      text = { Text(stringResource(R.string.overlay_permission_message)) },
      confirmButton = {
        Button(
          onClick = {
            showOverlayPermissionDialog = false
            val intent =
              Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${activity.packageName}"),
              )
            overlayPermissionLauncher.launch(intent)
          },
          modifier = Modifier.testTag("btn_overlay_permission_grant"),
        ) {
          Text(stringResource(R.string.overlay_permission_grant))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showOverlayPermissionDialog = false },
          modifier = Modifier.testTag("btn_overlay_permission_cancel"),
        ) {
          Text(stringResource(R.string.overlay_permission_cancel))
        }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullscreenEpisodeSheet(
  uiState: PlayerUiState,
  onSelectEpisode: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        "选集 · ${uiState.media.title} (${uiState.media.episodes.size}集)",
        style = MaterialTheme.typography.titleLarge,
      )
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 100.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
        modifier = Modifier.heightIn(max = 300.dp),
      ) {
        items(uiState.media.episodes, key = { it.index }) { ep ->
          val selected = ep.index == uiState.currentEpisodeIndex
          Surface(
            onClick = { onSelectEpisode(ep.index) },
            color =
              if (selected) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
              if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
              else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("fs_episode_item_${ep.index + 1}"),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
              contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
              Text(
                text = ep.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color =
                  if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun computeSafePipAspectRatio(width: Int, height: Int): Rational {
  if (width <= 0 || height <= 0) return Rational(16, 9)
  val raw = width.toFloat() / height.toFloat()
  // Android PiP requires ratio between 1:2.39 (~0.418) and 2.39:1
  return when {
    raw < 0.45f -> Rational(9, 20)
    raw > 2.35f -> Rational(235, 100)
    else -> Rational(width, height)
  }
}
