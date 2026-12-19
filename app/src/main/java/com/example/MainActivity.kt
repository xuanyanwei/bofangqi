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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.model.VideoPlatform
import com.example.service.OverlayFloatingService
import com.example.service.OverlayFloatingState
import com.example.ui.FloatingPlayerPlaceholderCard
import com.example.ui.LowerContentTabs
import com.example.ui.ParsingLinesSheet
import com.example.ui.PlatformSearchBrowserDialog
import com.example.ui.PlayerSettingsSheet
import com.example.ui.PlayerUiState
import com.example.ui.PlayerViewModel
import com.example.ui.VideoHeaderCard
import com.example.ui.VideoInfoDialog
import com.example.ui.VideoPlayerStage
import com.example.ui.theme.CinemaPlayerTheme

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
  var isInPipMode by remember { mutableStateOf(false) }
  var isAppForeground by remember { mutableStateOf(true) }
  var videoBounds by remember { mutableStateOf(Rect()) }

  var showPlayerSettings by remember { mutableStateOf(false) }
  var showParsingLines by remember { mutableStateOf(false) }
  var showVideoInfo by remember { mutableStateOf(false) }
  var showFullscreenEpisodes by remember { mutableStateOf(false) }
  var showOverlayPermissionDialog by remember { mutableStateOf(false) }
  var activePlatformSearch by remember { mutableStateOf<Pair<VideoPlatform, String>?>(null) }
  var skipNextAutoPip by remember { mutableStateOf(false) }
  val overlayRunning by OverlayFloatingState.isRunning.collectAsStateWithLifecycle()

  val pipSupported = remember(activity) {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
      activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
  }

  val startOverlayServiceAction: () -> Unit = {
    val state = uiState
    val ep = state.currentEpisode
    val posMs =
      if (!state.settings.useWebParser) {
        viewModel.exoPlayer.currentPosition.coerceAtLeast(state.currentPositionMs)
      } else {
        state.currentPositionMs
      }
    val useWeb = state.settings.useWebParser || ep.streamUrl.isBlank()
    val targetWidthDp = state.settings.floatingWindowWidthDp.coerceIn(180f, 600f)

    skipNextAutoPip = true
    isLandscapeFullscreen = false
    isPageFullscreen = false

    // Stop in-app playback and mark overlay active synchronously so app audio/WebView stops immediately
    viewModel.pauseAndStopForOverlay()
    OverlayFloatingState.markLaunching(
      widthDp = targetWidthDp,
      positionMs = posMs,
      useWebParser = useWeb,
    )

    OverlayFloatingService.start(
      context = activity,
      title = state.media.title,
      episodeTitle = ep.title,
      streamUrl = ep.streamUrl,
      webPlayUrl = ep.webPlayUrl.ifBlank { state.media.pageUrl },
      useWebParser = useWeb,
      positionMs = posMs,
      speed = state.settings.speed,
      volume = state.volume,
      widthDp = targetWidthDp,
      streamHeaders = state.sniffedStreamHeaders,
    )
    activity.moveTaskToBack(true)
  }

  val overlayPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      if (Settings.canDrawOverlays(activity)) {
        startOverlayServiceAction()
      } else {
        viewModel.showStatus("未开启悬浮窗权限，无法在其他应用上方播放")
      }
    }

  val requestSystemOverlayAction: () -> Unit = {
    if (Settings.canDrawOverlays(activity)) {
      startOverlayServiceAction()
    } else {
      showOverlayPermissionDialog = true
    }
  }

  // Sync playback position and width only when overlay closes while app is resumed
  LaunchedEffect(overlayRunning, isAppForeground) {
    if (!overlayRunning && isAppForeground) {
      val sync = OverlayFloatingState.consumePendingSync()
      if (sync != null) {
        viewModel.setFloatingWindowWidthDp(sync.widthDp)
        viewModel.resumeFromOverlay(
          positionMs = sync.positionMs,
          wasPlaying =
            sync.wasPlaying &&
              lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
          useWebParser = sync.useWebParser,
        )
      }
    }
  }

  // Lifecycle coordination: never play in-app while overlay is running or app is stopped
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> {
          isAppForeground = true
        }
        Lifecycle.Event.ON_RESUME -> {
          isAppForeground = true
          skipNextAutoPip = false
          if (OverlayFloatingState.isRunning.value) {
            OverlayFloatingService.stop(activity)
          } else {
            val sync = OverlayFloatingState.consumePendingSync()
            if (sync != null) {
              viewModel.setFloatingWindowWidthDp(sync.widthDp)
              viewModel.resumeFromOverlay(
                positionMs = sync.positionMs,
                wasPlaying = sync.wasPlaying,
                useWebParser = sync.useWebParser,
              )
            }
          }
        }
        Lifecycle.Event.ON_PAUSE -> viewModel.saveCurrentProgressNow()
        Lifecycle.Event.ON_STOP -> {
          isAppForeground = false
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

  // Keep PictureInPictureParams synced (disabled whenever overlay is active)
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

  // Keep screen awake while video is playing, buffering, or in WebParser playback inside app
  val keepScreenOn =
    !overlayRunning && (uiState.isPlaying || uiState.isBuffering || uiState.settings.useWebParser)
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

  BackHandler(enabled = isLandscapeFullscreen || isPageFullscreen) {
    isLandscapeFullscreen = false
    isPageFullscreen = false
  }

  val isFullViewport = isInPipMode || isLandscapeFullscreen || isPageFullscreen
  val canMountPlayer = !overlayRunning && (isAppForeground || isInPipMode)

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
      val containerW = maxWidth
      val isTabletExpanded = containerW >= 840.dp && !isFullViewport

      // 1. Background page content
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
                if (overlayRunning) {
                  FloatingPlayerPlaceholderCard(
                    title = uiState.media.title,
                    episodeTitle = uiState.currentEpisode.title,
                    onRestore = { OverlayFloatingService.stop(activity) },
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
                onOpenPlatformSearch = { platform, kw ->
                  activePlatformSearch = platform to kw
                },
              )
            }
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
              if (overlayRunning) {
                FloatingPlayerPlaceholderCard(
                  title = uiState.media.title,
                  episodeTitle = uiState.currentEpisode.title,
                  onRestore = { OverlayFloatingService.stop(activity) },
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
              onOpenPlatformSearch = { platform, kw ->
                activePlatformSearch = platform to kw
              },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // 2. VideoPlayerStage (unmounted immediately when system overlay is active or app is backgrounded)
      if (canMountPlayer) {
        val inlineX = if (isTabletExpanded) 16.dp else 0.dp
        val inlineY = if (isTabletExpanded) 16.dp else 0.dp
        val inlineW = if (isTabletExpanded) (containerW - 48.dp) * 0.58f else containerW
        val inlineH = inlineW * (9f / 16f)

        val playerModifierBase =
          Modifier.onGloballyPositioned { coords ->
            videoBounds = coords.boundsInWindow().toAndroidRectF().toRect()
          }

        val outerPlacementModifier =
          if (isFullViewport) {
            Modifier.fillMaxSize()
          } else {
            Modifier
              .offset(x = inlineX, y = inlineY)
              .width(inlineW)
              .height(inlineH)
          }

        Surface(
          modifier = outerPlacementModifier,
          color = Color.Black,
        ) {
          VideoPlayerStage(
            exoPlayer = viewModel.exoPlayer,
            uiState = uiState,
            isInPipMode = isInPipMode,
            isFullscreen = isLandscapeFullscreen,
            isPageFullscreen = isPageFullscreen,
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
            onStreamSniffed = viewModel::onWebStreamSniffed,
            onOpenSettingsSheet = { showPlayerSettings = true },
            onOpenVideoInfo = { showVideoInfo = true },
            onOpenFullscreenDrawer =
              if (isFullViewport) ({ showFullscreenEpisodes = true }) else null,
            onEnterPip = requestSystemOverlayAction,
            onTogglePageFullscreen = { isPageFullscreen = !isPageFullscreen },
            onToggleFullscreen = {
              if (isLandscapeFullscreen) {
                isLandscapeFullscreen = false
              } else {
                isPageFullscreen = false
                isLandscapeFullscreen = true
              }
            },
            onBackClick = {
              if (isFullViewport) {
                isLandscapeFullscreen = false
                isPageFullscreen = false
              } else {
                activity.moveTaskToBack(true)
              }
            },
            onClearStatus = viewModel::clearStatus,
            modifier = playerModifierBase.fillMaxSize(),
          )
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
      onSelectSource = viewModel::selectSourceFlag,
      onQuickMatchEpisodes = viewModel::quickMatchEpisodes,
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

  activePlatformSearch?.let { (platform, kw) ->
    PlatformSearchBrowserDialog(
      platform = platform,
      query = kw,
      onDismiss = { activePlatformSearch = null },
      onParseAndPlay = { videoUrl, extracted, searchQuery ->
        activePlatformSearch = null
        viewModel.openPlatformVideoWithLx(videoUrl, extracted, searchQuery)
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullscreenEpisodeSheet(
  uiState: PlayerUiState,
  onSelectEpisode: (Int) -> Unit,
  onSelectSource: (Int) -> Unit,
  onQuickMatchEpisodes: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var matchKeyword by remember(uiState.media.id) {
    val validQuery =
      uiState.searchQuery.trim().takeIf {
        it.length >= 2 && !com.example.ui.PlatformEpisodeExtractor.isGenericTitle(it)
      }
    val validTitle =
      uiState.media.title.trim().takeIf {
        it.length >= 2 && !com.example.ui.PlatformEpisodeExtractor.isGenericTitle(it)
      }
    mutableStateOf(validQuery ?: validTitle.orEmpty())
  }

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
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (uiState.media.sources.size > 1) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          uiState.media.sources.forEachIndexed { idx, src ->
            FilterChip(
              selected = uiState.media.selectedSourceIndex == idx,
              onClick = { onSelectSource(idx) },
              label = { Text(src.name) },
              modifier = Modifier.testTag("fs_chip_source_${src.id}"),
            )
          }
        }
      }

      if (uiState.media.episodes.size <= 1) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = matchKeyword,
              onValueChange = { matchKeyword = it },
              label = { Text("输入剧名匹配全集") },
              placeholder = { Text("例如：神探狄仁杰（勿输集数01）") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { onQuickMatchEpisodes(matchKeyword) }),
              modifier = Modifier.weight(1f).testTag("fs_input_match_episodes"),
            )
            Button(
              onClick = { onQuickMatchEpisodes(matchKeyword) },
              enabled =
                matchKeyword.trim().length >= 2 &&
                  !com.example.ui.PlatformEpisodeExtractor.isGenericTitle(matchKeyword) &&
                  !uiState.isMatchingEpisodes,
              modifier = Modifier.testTag("fs_btn_match_episodes"),
            ) {
              if (uiState.isMatchingEpisodes) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Text("匹配")
              }
            }
          }

          val quickHistory =
            uiState.searchHistory
              .filter { !com.example.ui.PlatformEpisodeExtractor.isGenericTitle(it) }
              .take(5)
          if (quickHistory.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              quickHistory.forEach { kw ->
                FilterChip(
                  selected = false,
                  onClick = {
                    matchKeyword = kw
                    onQuickMatchEpisodes(kw)
                  },
                  label = { Text(kw) },
                )
              }
            }
          }
        }
      }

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
              contentAlignment = Alignment.Center,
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
  return when {
    raw < 0.45f -> Rational(9, 20)
    raw > 2.35f -> Rational(235, 100)
    else -> Rational(width, height)
  }
}
