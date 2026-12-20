package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.data.JiexiRepository
import com.example.data.MediaCatalogDefaults
import com.example.data.PreferencesRepository
import com.example.model.DanmakuItem
import com.example.model.DanmakuMode
import com.example.model.DanmakuSize
import com.example.model.EpisodeItem
import com.example.model.ParsingLine
import com.example.model.PlayerSettings
import com.example.model.SearchResultItem
import com.example.model.VideoMedia
import com.example.model.VideoTechnicalStats
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
  val media: VideoMedia = MediaCatalogDefaults.createEmptyMedia(),
  val currentEpisodeIndex: Int = 0,
  val settings: PlayerSettings = PlayerSettings(),
  val lines: List<ParsingLine> = MediaCatalogDefaults.defaultLines,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = true,
  val playerError: String? = null,
  val currentPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val bufferedPositionMs: Long = 0L,
  val volume: Float = 0.7f,
  val videoWidth: Int = 0,
  val videoHeight: Int = 0,
  val detectedFps: Float = 25.0f,
  val danmakuList: List<DanmakuItem> = emptyList(),
  val blockedWords: List<String> = MediaCatalogDefaults.defaultBlockedWords,
  val episodeProgressMap: Map<Int, Long> = emptyMap(),
  val memoryResumePositionMs: Long? = null,
  val searchQuery: String = "",
  val searchSuggestions: List<String> = emptyList(),
  val isSearching: Boolean = false,
  val searchResults: List<SearchResultItem> = emptyList(),
  val searchError: String? = null,
  val searchHistory: List<String> = emptyList(),
  val statusMessage: String? = null,
  val isLoadingPage: Boolean = false,
  val sniffedStreamUrl: String? = null,
  val sniffedStreamHeaders: Map<String, String> = emptyMap(),
  val isMatchingEpisodes: Boolean = false,
) {
  val hasMedia: Boolean
    get() = media.episodes.isNotEmpty()

  val currentEpisode: EpisodeItem
    get() =
      media.episodes.getOrElse(currentEpisodeIndex) {
        media.episodes.firstOrNull() ?: EpisodeItem(0, "", "", "")
      }

  val currentLine: ParsingLine
    get() = lines.firstOrNull { it.id == settings.selectedLineId } ?: lines[1]

  val hasNextEpisode: Boolean
    get() = media.episodes.isNotEmpty() && currentEpisodeIndex < media.episodes.lastIndex

  val technicalStats: VideoTechnicalStats
    get() =
      VideoTechnicalStats(
        playerVersion =
          if (settings.useWebParser) "WebView 线路解析内核" else "Media3 ExoPlayer 1.5.1",
        fps = detectedFps,
        videoType =
          if (currentEpisode.streamUrl.contains(".m3u8", ignoreCase = true)) "HLS (M3U8)"
          else "HTML5 / Stream",
        videoUrl =
          if (settings.useWebParser || currentEpisode.streamUrl.isBlank()) currentEpisode.webPlayUrl
          else currentEpisode.streamUrl,
        resolution =
          if (videoWidth > 0 && videoHeight > 0) "$videoWidth × $videoHeight" else "自动探测中",
        durationMs = durationMs,
      )
}

@OptIn(UnstableApi::class)
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

  private val prefsRepo = PreferencesRepository(application)
  private val jiexiRepo = JiexiRepository()

  private val _uiState = MutableStateFlow(PlayerUiState())
  val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

  val exoPlayer: ExoPlayer =
    ExoPlayer.Builder(application).build().apply {
      volume = 0.7f
      playWhenReady = true
    }

  private var introSkippedForCurrentEp = false
  private var outroTriggeredForCurrentEp = false
  private var currentPreparedEpisodeIndex = -1
  private var isSwitchingEpisode = false
  private var lastAutoAdvanceAtMs = 0L
  private var lastSavedProgressMs = 0L
  private var autocompleteJob: kotlinx.coroutines.Job? = null
  private var streamPrepareJob: kotlinx.coroutines.Job? = null
  private var sniffProbeJob: kotlinx.coroutines.Job? = null
  private var episodeMatchJob: kotlinx.coroutines.Job? = null
  private var autoFallbackWebActive = false
  private val triedSniffedUrls = mutableSetOf<String>()

  private val playerListener =
    object : Player.Listener {
      override fun onIsPlayingChanged(isPlaying: Boolean) {
        _uiState.update { it.copy(isPlaying = isPlaying) }
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        val buffering = playbackState == Player.STATE_BUFFERING
        _uiState.update { it.copy(isBuffering = buffering) }
        if (playbackState == Player.STATE_READY) {
          val dur = exoPlayer.duration.coerceAtLeast(0L)
          val curIdx = _uiState.value.currentEpisodeIndex
          if (_uiState.value.hasMedia) {
            isSwitchingEpisode = false
            currentPreparedEpisodeIndex = curIdx
          }
          _uiState.update { it.copy(durationMs = dur, playerError = null) }
          maybeSkipIntro()
        } else if (playbackState == Player.STATE_ENDED) {
          val state = _uiState.value
          if (!state.settings.isLoop && state.hasNextEpisode) {
            advanceToNextEpisodeOnce(state.currentEpisodeIndex, "播放完毕，自动播放下一集")
          }
        }
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
          _uiState.update {
            it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
          }
        }
      }

      override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
        for (group in tracks.groups) {
          for (i in 0 until group.length) {
            val format: Format = group.getTrackFormat(i)
            if (format.frameRate > 0f) {
              _uiState.update { it.copy(detectedFps = format.frameRate) }
              return
            }
          }
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        val currentEp = _uiState.value.currentEpisode
        if (currentEp.webPlayUrl.isNotBlank()) {
          autoFallbackWebActive = true
          exoPlayer.stop()
          _uiState.update {
            it.copy(
              isBuffering = false,
              playerError = null,
              settings = it.settings.copy(useWebParser = true),
            )
          }
          showStatus("原生流加载异常，已自动切换至网页解析播放")
        } else {
          _uiState.update {
            it.copy(
              isBuffering = false,
              playerError = "播放加载失败：${error.localizedMessage ?: "请尝试切换解析线路或开启网页解析"}",
            )
          }
        }
      }
    }

  init {
    exoPlayer.addListener(playerListener)
    observePreferences()
    startInitialPlayback()
    startPositionTicker()
  }

  private fun observePreferences() {
    viewModelScope.launch {
      val initialSettings = prefsRepo.settingsFlow.first()
      _uiState.update { it.copy(settings = initialSettings) }
      applySettingsToPlayer(initialSettings)

      prefsRepo.settingsFlow.collect { settings ->
        val effective =
          if (autoFallbackWebActive) settings.copy(useWebParser = true) else settings
        _uiState.update { it.copy(settings = effective) }
        applySettingsToPlayer(effective)
      }
    }
    viewModelScope.launch {
      prefsRepo.blockedWordsFlow.collect { words ->
        _uiState.update { state ->
          state.copy(
            blockedWords = words,
            danmakuList = filterBlockedDanmaku(state.danmakuList, words),
          )
        }
      }
    }
    viewModelScope.launch {
      prefsRepo.searchHistoryFlow.collect { history ->
        _uiState.update { it.copy(searchHistory = history) }
      }
    }
  }

  private fun startInitialPlayback() {
    viewModelScope.launch {
      val lastSession = prefsRepo.loadLastPlaybackSession()
      if (lastSession != null) {
        val rawMedia = lastSession.media
        val sanitizedTitle =
          if (PlatformEpisodeExtractor.isGenericTitle(rawMedia.title)) "LX解析播放"
          else rawMedia.title
        val media =
          if (sanitizedTitle != rawMedia.title) rawMedia.copy(title = sanitizedTitle)
          else rawMedia
        val progressMap = prefsRepo.getAllEpisodeProgress(media.id, media.episodes.size)
        val epIndex = lastSession.episodeIndex.coerceIn(0, media.episodes.lastIndex)
        val savedPos = progressMap[epIndex] ?: 0L
        _uiState.update { it.copy(media = media, episodeProgressMap = progressMap) }
        selectEpisode(
          index = epIndex,
          autoPlay = true,
          initialSeekMs = savedPos.takeIf { it > 3_000L },
        )
        if (savedPos > 3_000L) {
          val epTitle = media.episodes[epIndex].title
          showStatus("已恢复上次播放：《${media.title}》$epTitle (${formatTimeMs(savedPos)})")
        }
        if (PlatformEpisodeExtractor.isGenericTitle(media.title) && media.episodes.size <= 1) {
          resolveTitleAndMatchFromWrappedUrl(
            targetMediaId = media.id,
            webPlayUrl = media.episodes.getOrNull(epIndex)?.webPlayUrl.orEmpty().ifBlank { media.pageUrl },
          )
        }
      } else {
        _uiState.update {
          it.copy(
            media = MediaCatalogDefaults.createEmptyMedia(),
            currentEpisodeIndex = 0,
            isBuffering = false,
            isPlaying = false,
            playerError = null,
            currentPositionMs = 0L,
            durationMs = 0L,
          )
        }
      }
    }
  }

  private fun startPositionTicker() {
    viewModelScope.launch {
      while (isActive) {
        val state = _uiState.value
        if (state.hasMedia && !state.settings.useWebParser && !isSwitchingEpisode &&
          currentPreparedEpisodeIndex == state.currentEpisodeIndex
        ) {
          val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
          val dur = exoPlayer.duration.coerceAtLeast(0L)
          val buf = exoPlayer.bufferedPosition.coerceAtLeast(0L)
          _uiState.update {
            it.copy(
              currentPositionMs = pos,
              durationMs = dur,
              bufferedPositionMs = buf,
            )
          }
          if (exoPlayer.isPlaying) {
            checkOutroSkip(pos, dur)
            if (kotlin.math.abs(pos - lastSavedProgressMs) >= 3_000L) {
              lastSavedProgressMs = pos
              prefsRepo.saveEpisodeProgress(state.media.id, state.currentEpisodeIndex, pos)
              _uiState.update { s ->
                s.copy(episodeProgressMap = s.episodeProgressMap + (s.currentEpisodeIndex to pos))
              }
            }
          }
        }
        delay(250L)
      }
    }
  }

  private fun applySettingsToPlayer(settings: PlayerSettings) {
    exoPlayer.setPlaybackSpeed(settings.speed)
    exoPlayer.repeatMode =
      if (settings.isLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
  }

  private fun maybeSkipIntro() {
    val state = _uiState.value
    if (!introSkippedForCurrentEp && state.settings.skipIntroEnabled) {
      val introMs = state.settings.skipIntroSec * 1000L
      if (introMs > 0L && exoPlayer.duration > introMs + 5_000L && exoPlayer.currentPosition < introMs) {
        introSkippedForCurrentEp = true
        exoPlayer.seekTo(introMs)
        showStatus("已为您自动跳过片头 ${state.settings.skipIntroSec} 秒")
      }
    }
  }

  private fun checkOutroSkip(posMs: Long, durMs: Long) {
    val state = _uiState.value
    if (isSwitchingEpisode || outroTriggeredForCurrentEp) return
    if (currentPreparedEpisodeIndex != state.currentEpisodeIndex) return
    if (!state.settings.skipOutroEnabled || !state.hasNextEpisode) return
    if (posMs <= 10_000L || durMs <= 30_000L) return
    val outroMs = state.settings.skipOutroSec * 1000L
    if (outroMs > 0L && durMs - posMs in 1..outroMs) {
      advanceToNextEpisodeOnce(state.currentEpisodeIndex, "已跳过片尾，自动播放下一集")
    }
  }

  private fun advanceToNextEpisodeOnce(expectedEpisodeIndex: Int, statusText: String) {
    val state = _uiState.value
    val now = System.currentTimeMillis()
    if (isSwitchingEpisode || outroTriggeredForCurrentEp) return
    if (expectedEpisodeIndex != state.currentEpisodeIndex) return
    if (currentPreparedEpisodeIndex != expectedEpisodeIndex) return
    if (now - lastAutoAdvanceAtMs < 2_500L) return
    val nextIdx = expectedEpisodeIndex + 1
    if (nextIdx >= state.media.episodes.size) return

    outroTriggeredForCurrentEp = true
    currentPreparedEpisodeIndex = -1
    isSwitchingEpisode = true
    lastAutoAdvanceAtMs = now
    exoPlayer.pause()
    showStatus(statusText)
    selectEpisode(nextIdx, autoPlay = true)
  }

  fun selectEpisode(index: Int, autoPlay: Boolean = true, initialSeekMs: Long? = null) {
    val state = _uiState.value
    val episode = state.media.episodes.getOrNull(index) ?: return

    streamPrepareJob?.cancel()
    sniffProbeJob?.cancel()
    triedSniffedUrls.clear()
    autoFallbackWebActive = false
    isSwitchingEpisode = true
    currentPreparedEpisodeIndex = -1
    introSkippedForCurrentEp = initialSeekMs != null
    outroTriggeredForCurrentEp = false
    lastSavedProgressMs = initialSeekMs ?: 0L
    exoPlayer.pause()
    exoPlayer.stop()

    _uiState.update {
      it.copy(
        currentEpisodeIndex = index,
        playerError = null,
        currentPositionMs = initialSeekMs ?: 0L,
        durationMs = 0L,
        isBuffering = !it.settings.useWebParser,
        memoryResumePositionMs = null,
        sniffedStreamUrl = null,
        sniffedStreamHeaders = emptyMap(),
      )
    }

    streamPrepareJob =
      viewModelScope.launch {
        prefsRepo.saveLastPlaybackSession(state.media, index)
        loadDanmakuForCurrentEpisode(state.media.danmakuId, index)
        if (initialSeekMs == null) {
          val savedPos = prefsRepo.getEpisodeProgress(state.media.id, index)
          if (savedPos > 10_000L) {
            _uiState.update { it.copy(memoryResumePositionMs = savedPos) }
          }
        }

        if (episode.streamUrl.isBlank()) {
          autoFallbackWebActive = true
          exoPlayer.stop()
          _uiState.update {
            it.copy(
              isBuffering = false,
              settings = it.settings.copy(useWebParser = true),
            )
          }
          return@launch
        }

        if (_uiState.value.settings.useWebParser && episode.webPlayUrl.isNotBlank()) {
          return@launch
        }
        if (_uiState.value.settings.useWebParser && episode.webPlayUrl.isBlank()) {
          _uiState.update { it.copy(settings = it.settings.copy(useWebParser = false)) }
        }

        val playable = jiexiRepo.probeStreamPlayable(episode.streamUrl)
        if (!playable) {
          if (episode.webPlayUrl.isNotBlank()) {
            autoFallbackWebActive = true
            exoPlayer.stop()
            _uiState.update {
              it.copy(
                isBuffering = false,
                playerError = null,
                settings = it.settings.copy(useWebParser = true),
              )
            }
            showStatus("直连HLS暂不可用，已自动切换至网页解析播放")
          } else {
            _uiState.update {
              it.copy(
                isBuffering = false,
                playerError = "当前直连线路暂不可用，请在搜索页切换其他资源站或粘贴腾讯/爱奇艺链接",
              )
            }
          }
          return@launch
        }

        if (com.example.service.OverlayFloatingState.isRunning.value) {
          return@launch
        }
        val itemBuilder = MediaItem.Builder().setUri(Uri.parse(episode.streamUrl))
        if (episode.streamUrl.contains(".m3u8", ignoreCase = true)) {
          itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        if (initialSeekMs != null && initialSeekMs > 0L) {
          exoPlayer.setMediaItem(itemBuilder.build(), initialSeekMs)
        } else {
          exoPlayer.setMediaItem(itemBuilder.build())
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = autoPlay
      }
  }

  private suspend fun loadDanmakuForCurrentEpisode(danmakuId: String, episodeIndex: Int) {
    val seed = MediaCatalogDefaults.initialDanmakuForEpisode(danmakuId, episodeIndex)
    val userItems = prefsRepo.loadUserDanmaku(danmakuId, episodeIndex)
    val blocked = _uiState.value.blockedWords
    val combined =
      filterBlockedDanmaku((seed + userItems).sortedBy { it.timeMs }, blocked)
    _uiState.update { it.copy(danmakuList = combined) }
  }

  private fun filterBlockedDanmaku(
    list: List<DanmakuItem>,
    blockedWords: List<String>,
  ): List<DanmakuItem> {
    if (blockedWords.isEmpty()) return list
    return list.filter { item ->
      blockedWords.none { word -> word.isNotBlank() && item.text.contains(word, ignoreCase = true) }
    }
  }

  fun togglePlayPause() {
    if (exoPlayer.isPlaying) {
      exoPlayer.pause()
      saveCurrentProgressNow()
    } else {
      if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED) {
        exoPlayer.prepare()
      }
      exoPlayer.play()
    }
  }

  fun playNextEpisode() {
    val nextIdx = _uiState.value.currentEpisodeIndex + 1
    if (nextIdx < _uiState.value.media.episodes.size) {
      selectEpisode(nextIdx, autoPlay = true)
      showStatus("正在切换至 ${_uiState.value.media.episodes[nextIdx].title}")
    } else {
      showStatus("已经是最后一集了")
    }
  }

  fun seekTo(positionMs: Long) {
    val dur = _uiState.value.durationMs
    val clamped = if (dur > 0) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
    exoPlayer.seekTo(clamped)
    _uiState.update { it.copy(currentPositionMs = clamped) }
  }

  fun seekBy(deltaMs: Long) {
    seekTo(_uiState.value.currentPositionMs + deltaMs)
  }

  fun resumeFromMemory() {
    val target = _uiState.value.memoryResumePositionMs ?: return
    seekTo(target)
    _uiState.update { it.copy(memoryResumePositionMs = null) }
    showStatus("已跳转至上次观看位置")
  }

  fun dismissMemoryPrompt() {
    _uiState.update { it.copy(memoryResumePositionMs = null) }
  }

  fun setVolume(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    exoPlayer.volume = clamped
    _uiState.update { it.copy(volume = clamped) }
  }

  fun setSpeed(speed: Float) {
    updateSettings { it.copy(speed = speed) }
    showStatus("播放速度已切换为 ${if (speed == 1.0f) "正常" else "${speed}x"}")
  }

  fun cycleFullscreenFillMode() {
    val nextMode = _uiState.value.settings.fullscreenFillMode.next()
    updateSettings { it.copy(fullscreenFillMode = nextMode) }
    showStatus("画面比例：${nextMode.label}")
  }

  fun setFloatingWindowWidthDp(widthDp: Float) {
    val clamped = widthDp.coerceIn(200f, 600f)
    updateSettings { it.copy(floatingWindowWidthDp = clamped) }
  }

  fun toggleDanmakuEnabled() {
    val next = !_uiState.value.settings.danmakuEnabled
    updateSettings { it.copy(danmakuEnabled = next) }
    showStatus(if (next) "已开启弹幕" else "已关闭弹幕")
  }

  fun setDanmakuOpacity(opacity: Float) {
    updateSettings { it.copy(danmakuOpacity = opacity.coerceIn(0.1f, 1.0f)) }
  }

  fun setDanmakuUnlimited(unlimited: Boolean) {
    updateSettings { it.copy(danmakuUnlimited = unlimited) }
  }

  fun setComposeMode(mode: DanmakuMode) {
    updateSettings { it.copy(composeMode = mode) }
  }

  fun setComposeSize(size: DanmakuSize) {
    updateSettings { it.copy(composeSize = size) }
  }

  fun setComposeColor(colorArgb: Long) {
    updateSettings { it.copy(composeColorArgb = colorArgb) }
  }

  fun setLoop(loop: Boolean) {
    updateSettings { it.copy(isLoop = loop) }
  }

  fun setSkipIntro(enabled: Boolean, seconds: Int) {
    updateSettings { it.copy(skipIntroEnabled = enabled, skipIntroSec = seconds.coerceIn(0, 600)) }
  }

  fun setSkipOutro(enabled: Boolean, seconds: Int) {
    updateSettings { it.copy(skipOutroEnabled = enabled, skipOutroSec = seconds.coerceIn(0, 600)) }
  }

  fun setUseWebParser(useWeb: Boolean) {
    val state = _uiState.value
    val currentEp = state.currentEpisode
    if (!useWeb && currentEp.streamUrl.isBlank() && !state.sniffedStreamUrl.isNullOrBlank()) {
      switchToSniffedNativePlayer()
      return
    }
    if (!useWeb && currentEp.streamUrl.isBlank()) {
      showStatus("暂未提取到直连地址，继续使用网页解析播放")
      return
    }
    autoFallbackWebActive = false
    updateSettings { it.copy(useWebParser = useWeb) }
    if (useWeb) {
      exoPlayer.pause()
      showStatus("已切换至网页解析内核 (${_uiState.value.currentLine.name})")
    } else {
      selectEpisode(_uiState.value.currentEpisodeIndex, autoPlay = true)
    }
  }

  fun openPlatformVideoWithLx(
    videoUrl: String,
    extracted: ExtractedPlatformEpisodes,
    searchQuery: String = "",
  ) {
    val cleanUrl = videoUrl.trim()
    if (cleanUrl.isBlank()) return
    val cleanExtractedTitle =
      extracted.cleanShowTitle.takeIf { !PlatformEpisodeExtractor.isGenericTitle(it) }.orEmpty()
    val cleanQueryTitle = PlatformEpisodeExtractor.cleanDramaName(searchQuery)
    val cleanName =
      cleanExtractedTitle.ifBlank { cleanQueryTitle.ifBlank { "LX解析播放" } }
    val lxEpisodes =
      if (extracted.episodes.isNotEmpty()) extracted.episodes
      else {
        val lxUrl =
          if (cleanUrl.startsWith(JiexiRepository.LX_PARSER_PREFIX)) cleanUrl
          else "${JiexiRepository.LX_PARSER_PREFIX}${java.net.URLEncoder.encode(cleanUrl, "UTF-8")}"
        listOf(EpisodeItem(index = 0, title = "第01集", streamUrl = "", webPlayUrl = lxUrl))
      }
    val initialIdx = extracted.currentIndex.coerceIn(0, lxEpisodes.lastIndex)
    val id = "lx_${cleanName.hashCode()}_${cleanUrl.hashCode()}"
    val lxSource =
      com.example.model.SourceFlag(
        id = "lx",
        name = "LX解析(${lxEpisodes.size}集)",
        episodes = lxEpisodes,
      )
    val media =
      VideoMedia(
        id = id,
        title = cleanName,
        pageUrl = lxEpisodes[initialIdx].webPlayUrl,
        danmakuId = id,
        sources = listOf(lxSource),
        selectedSourceIndex = 0,
        episodes = lxEpisodes,
        viewerCount = 1,
      )
    streamPrepareJob?.cancel()
    sniffProbeJob?.cancel()
    episodeMatchJob?.cancel()
    triedSniffedUrls.clear()
    autoFallbackWebActive = true
    exoPlayer.stop()
    _uiState.update {
      it.copy(
        media = media,
        currentEpisodeIndex = initialIdx,
        episodeProgressMap = emptyMap(),
        playerError = null,
        isBuffering = false,
        sniffedStreamUrl = null,
        sniffedStreamHeaders = emptyMap(),
        settings = it.settings.copy(useWebParser = true, selectedLineId = "lx"),
      )
    }
    viewModelScope.launch {
      prefsRepo.saveLastPlaybackSession(media, initialIdx)
    }
    showStatus(
      if (lxEpisodes.size > 1) "已获取 ${lxEpisodes.size} 集选集，正在通过 LX解析播放"
      else "正在通过 LX解析加载，同时自动匹配完整剧集选集..."
    )

    // Layer 2: Automatically match multi-episode sources from MacCMS APIs in the background
    val searchTerms =
      listOf(cleanName, cleanQueryTitle)
        .filter { it.length >= 2 && !PlatformEpisodeExtractor.isGenericTitle(it) }
        .distinct()
    if (searchTerms.isNotEmpty()) {
      matchRemoteEpisodesInBackground(
        targetMediaId = id,
        searchTerms = searchTerms,
        promoteIfSingleEpisode = lxEpisodes.size <= 1,
      )
    } else {
      resolveTitleAndMatchFromWrappedUrl(
        targetMediaId = id,
        webPlayUrl = lxEpisodes[initialIdx].webPlayUrl,
      )
    }
  }

  private fun resolveTitleAndMatchFromWrappedUrl(targetMediaId: String, webPlayUrl: String) {
    val innerUrl = PlatformEpisodeExtractor.extractInnerPlatformUrl(webPlayUrl) ?: return
    viewModelScope.launch {
      val rawTitle = jiexiRepo.fetchPageTitleFromUrl(innerUrl) ?: return@launch
      val cleanTitle = PlatformEpisodeExtractor.cleanDramaName(rawTitle)
      if (cleanTitle.length < 2 || PlatformEpisodeExtractor.isGenericTitle(cleanTitle)) {
        return@launch
      }
      _uiState.update { state ->
        if (state.media.id != targetMediaId) return@update state
        if (!PlatformEpisodeExtractor.isGenericTitle(state.media.title)) return@update state
        state.copy(media = state.media.copy(title = cleanTitle))
      }
      matchRemoteEpisodesInBackground(
        targetMediaId = targetMediaId,
        searchTerms = listOf(cleanTitle),
        promoteIfSingleEpisode = true,
      )
    }
  }

  private fun matchRemoteEpisodesInBackground(
    targetMediaId: String,
    searchTerms: List<String>,
    promoteIfSingleEpisode: Boolean,
  ) {
    episodeMatchJob =
      viewModelScope.launch {
        data class Candidate(
          val item: SearchResultItem,
          val score: Int,
        )

        var chosenTerm = searchTerms.first()
        var bestCandidates = emptyList<SearchResultItem>()
        for (term in searchTerms) {
          val searchResults = jiexiRepo.searchVideos(term).getOrNull().orEmpty()
          if (searchResults.isEmpty()) continue
          val normalizedTarget = term.lowercase().replace(Regex("\\s+"), "")
          val scored =
            searchResults
              .mapNotNull { item ->
                val t = item.title.lowercase().replace(Regex("\\s+"), "")
                val score =
                  when {
                    t == normalizedTarget -> 100
                    t.startsWith(normalizedTarget) -> 80
                    normalizedTarget.startsWith(t) && t.length >= 2 -> 60
                    t.contains(normalizedTarget) -> 40
                    else -> 0
                  }
                if (score > 0) Candidate(item, score) else null
              }
              .sortedByDescending { it.score }
              .map { it.item }
              .take(3)
          if (scored.isNotEmpty()) {
            chosenTerm = term
            bestCandidates = scored
            break
          }
        }
        if (bestCandidates.isEmpty()) return@launch

        var matchedShowTitle: String? = null
        val extraSources = mutableListOf<com.example.model.SourceFlag>()
        for (cand in bestCandidates) {
          val loaded = jiexiRepo.loadMediaFromPageUrl(cand.pageUrl, cand.title).getOrNull() ?: continue
          val bestGroup =
            loaded.sources.maxByOrNull { it.episodes.size } ?: continue
          if (bestGroup.episodes.size > 1) {
            if (matchedShowTitle == null && !PlatformEpisodeExtractor.isGenericTitle(loaded.title)) {
              matchedShowTitle = loaded.title
            }
            val cleanFlag =
              bestGroup.name.substringBefore("·").ifBlank { cand.sourceLabel }
            extraSources.add(
              bestGroup.copy(
                id = "${bestGroup.id}_${cand.vodId}",
                name = "$cleanFlag(${bestGroup.episodes.size}集)",
              )
            )
          }
        }
        if (extraSources.isEmpty()) return@launch

        var updatedMediaSnapshot: VideoMedia? = null
        var promotedEpCount = 0
        _uiState.update { state ->
          if (state.media.id != targetMediaId) return@update state
          val mergedSources =
            (state.media.sources + extraSources).distinctBy { it.name }
          val shouldPromote =
            promoteIfSingleEpisode && state.media.episodes.size <= 1
          val bestSourceIndex =
            if (shouldPromote) {
              mergedSources.indices
                .filter { it > 0 }
                .maxByOrNull { mergedSources[it].episodes.size }
                ?: state.media.selectedSourceIndex
            } else {
              state.media.selectedSourceIndex
            }
          val nextEpisodes =
            if (shouldPromote && bestSourceIndex in mergedSources.indices) {
              mergedSources[bestSourceIndex].episodes
            } else {
              state.media.episodes
            }
          if (shouldPromote) {
            promotedEpCount = nextEpisodes.size
          }
          val nextTitle =
            if (PlatformEpisodeExtractor.isGenericTitle(state.media.title) && !matchedShowTitle.isNullOrBlank()) {
              matchedShowTitle!!
            } else if (state.media.title == "LX解析播放" && !matchedShowTitle.isNullOrBlank()) {
              matchedShowTitle!!
            } else {
              state.media.title
            }
          val nextMedia =
            state.media.copy(
              title = nextTitle,
              sources = mergedSources,
              selectedSourceIndex = bestSourceIndex,
              episodes = nextEpisodes,
            )
          updatedMediaSnapshot = nextMedia
          state.copy(
            media = nextMedia,
            currentEpisodeIndex = state.currentEpisodeIndex.coerceIn(0, (nextEpisodes.size - 1).coerceAtLeast(0)),
          )
        }
        updatedMediaSnapshot?.let { media ->
          prefsRepo.saveLastPlaybackSession(media, _uiState.value.currentEpisodeIndex)
        }
        val firstMatchCount = if (promotedEpCount > 0) promotedEpCount else extraSources.maxOf { it.episodes.size }
        val displayTitle = matchedShowTitle ?: chosenTerm
        showStatus(
          if (promotedEpCount > 1) "已自动匹配《$displayTitle》完整选集（${firstMatchCount}集），点选集即可播放"
          else "已匹配到《$displayTitle》完整选集（最多 ${firstMatchCount} 集），可在「选集」中切换播放源"
        )
      }
  }

  fun onWebStreamSniffed(
    streamUrl: String,
    headers: Map<String, String>,
    detectedTitle: String? = null,
  ) {
    if (!_uiState.value.settings.useWebParser) return
    if (!triedSniffedUrls.add(streamUrl)) return

    val validDetected =
      detectedTitle
        ?.let { PlatformEpisodeExtractor.cleanDramaName(it) }
        ?.takeIf { it.length >= 2 && !PlatformEpisodeExtractor.isGenericTitle(it) }

    _uiState.update { state ->
      val nextMedia =
        if (validDetected != null && PlatformEpisodeExtractor.isGenericTitle(state.media.title)) {
          state.media.copy(title = validDetected)
        } else {
          state.media
        }
      state.copy(
        media = nextMedia,
        sniffedStreamUrl = streamUrl,
        sniffedStreamHeaders = headers,
      )
    }

    // If still on a single episode, automatically try matching full episode list in background
    val snapshot = _uiState.value
    if (snapshot.media.episodes.size <= 1) {
      val terms =
        listOfNotNull(
          validDetected,
          snapshot.media.title.takeIf { !PlatformEpisodeExtractor.isGenericTitle(it) },
          PlatformEpisodeExtractor.cleanDramaName(snapshot.searchQuery).takeIf { it.isNotBlank() },
        ).filter { it.length >= 2 }.distinct()
      if (terms.isNotEmpty() && episodeMatchJob?.isActive != true) {
        matchRemoteEpisodesInBackground(
          targetMediaId = snapshot.media.id,
          searchTerms = terms,
          promoteIfSingleEpisode = true,
        )
      }
    }

    // Automatically probe & hand off to native ExoPlayer when the stream is directly playable
    sniffProbeJob?.cancel()
    sniffProbeJob =
      viewModelScope.launch {
        val ok = jiexiRepo.probeStreamPlayable(streamUrl, headers)
        if (ok &&
          _uiState.value.settings.useWebParser &&
          !com.example.service.OverlayFloatingState.isRunning.value
        ) {
          playNativeStreamWithHeaders(streamUrl, headers)
          showStatus("已提取视频直链，已切换至原生播放器")
        }
      }
  }

  fun quickMatchEpisodes(keyword: String) {
    val raw = keyword.trim()
    if (PlatformEpisodeExtractor.isGenericTitle(raw)) {
      showStatus("请输入真实剧名/片名（如：庆余年、琅琊榜），不要输集数或平台名")
      return
    }
    val clean = PlatformEpisodeExtractor.cleanDramaName(raw).ifBlank { raw }
    if (clean.length < 2 || PlatformEpisodeExtractor.isGenericTitle(clean)) {
      showStatus("请输入真实剧名/片名（如：庆余年、琅琊榜），不要输集数或平台名")
      return
    }
    val currentMediaId = _uiState.value.media.id
    episodeMatchJob?.cancel()
    _uiState.update { it.copy(isMatchingEpisodes = true, searchQuery = clean) }
    episodeMatchJob =
      viewModelScope.launch {
        val searchResults = jiexiRepo.searchVideos(clean).getOrNull().orEmpty()
        if (searchResults.isEmpty()) {
          _uiState.update { it.copy(isMatchingEpisodes = false) }
          showStatus("未找到《$clean》的完整选集，请检查片名")
          return@launch
        }
        val normalizedTarget = clean.lowercase().replace(Regex("\\s+"), "")
        val ranked =
          searchResults
            .sortedByDescending { item ->
              val t = item.title.lowercase().replace(Regex("\\s+"), "")
              when {
                t == normalizedTarget -> 100
                t.startsWith(normalizedTarget) -> 80
                t.contains(normalizedTarget) -> 50
                else -> 10
              }
            }
            .take(3)

        var matchedShowTitle: String? = null
        val extraSources = mutableListOf<com.example.model.SourceFlag>()
        for (cand in ranked) {
          val loaded = jiexiRepo.loadMediaFromPageUrl(cand.pageUrl, cand.title).getOrNull() ?: continue
          val bestGroup = loaded.sources.maxByOrNull { it.episodes.size } ?: continue
          if (bestGroup.episodes.size > 1) {
            if (matchedShowTitle == null && !PlatformEpisodeExtractor.isGenericTitle(loaded.title)) {
              matchedShowTitle = loaded.title
            }
            val cleanFlag = bestGroup.name.substringBefore("·").ifBlank { cand.sourceLabel }
            extraSources.add(
              bestGroup.copy(
                id = "${bestGroup.id}_${cand.vodId}",
                name = "$cleanFlag(${bestGroup.episodes.size}集)",
              )
            )
          }
        }
        if (extraSources.isEmpty()) {
          _uiState.update { it.copy(isMatchingEpisodes = false) }
          showStatus("未找到《$clean》的多集片源")
          return@launch
        }

        val bestNewSource = extraSources.maxBy { it.episodes.size }
        var savedMedia: VideoMedia? = null
        _uiState.update { state ->
          if (state.media.id != currentMediaId) return@update state.copy(isMatchingEpisodes = false)
          val merged = (state.media.sources + extraSources).distinctBy { it.name }
          val bestIdx = merged.indexOfFirst { it.id == bestNewSource.id }.coerceAtLeast(0)
          val nextEpisodes = merged[bestIdx].episodes
          val nextTitle = matchedShowTitle ?: clean
          val nextMedia =
            state.media.copy(
              title = nextTitle,
              sources = merged,
              selectedSourceIndex = bestIdx,
              episodes = nextEpisodes,
            )
          savedMedia = nextMedia
          state.copy(
            media = nextMedia,
            currentEpisodeIndex = state.currentEpisodeIndex.coerceIn(0, (nextEpisodes.size - 1).coerceAtLeast(0)),
            isMatchingEpisodes = false,
          )
        }
        savedMedia?.let { prefsRepo.saveLastPlaybackSession(it, _uiState.value.currentEpisodeIndex) }
        showStatus("已匹配《${matchedShowTitle ?: clean}》（${bestNewSource.episodes.size}集），点选集即可播放")
      }
  }

  fun switchToSniffedNativePlayer() {
    val state = _uiState.value
    val url = state.sniffedStreamUrl ?: return
    playNativeStreamWithHeaders(url, state.sniffedStreamHeaders)
  }

  private fun playNativeStreamWithHeaders(streamUrl: String, headers: Map<String, String>) {
    autoFallbackWebActive = false
    val updatedEp = _uiState.value.currentEpisode.copy(streamUrl = streamUrl)
    val updatedEpisodes =
      _uiState.value.media.episodes.map { ep ->
        if (ep.index == updatedEp.index) updatedEp else ep
      }
    _uiState.update { state ->
      val updatedSources =
        state.media.sources.mapIndexed { idx, src ->
          if (idx == state.media.selectedSourceIndex) src.copy(episodes = updatedEpisodes)
          else src
        }
      state.copy(
        media = state.media.copy(episodes = updatedEpisodes, sources = updatedSources),
        settings = state.settings.copy(useWebParser = false),
        isBuffering = true,
        playerError = null,
      )
    }
    val dataSourceFactory =
      DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setDefaultRequestProperties(headers)
    val itemBuilder = MediaItem.Builder().setUri(Uri.parse(streamUrl))
    if (streamUrl.contains(".m3u8", ignoreCase = true)) {
      itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
      val source = HlsMediaSource.Factory(dataSourceFactory).createMediaSource(itemBuilder.build())
      exoPlayer.setMediaSource(source)
    } else {
      val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(itemBuilder.build())
      exoPlayer.setMediaSource(source)
    }
    exoPlayer.prepare()
    exoPlayer.playWhenReady = true
  }

  fun selectParsingLine(lineId: String) {
    val line = _uiState.value.lines.firstOrNull { it.id == lineId } ?: return
    val preferWeb = lineId != "auto" && lineId != "0" && _uiState.value.currentEpisode.streamUrl.isBlank()
    updateSettings {
      it.copy(
        selectedLineId = lineId,
        useWebParser = if (preferWeb) true else it.useWebParser,
      )
    }
    if (!preferWeb && !_uiState.value.settings.useWebParser) {
      // Re-prepare native stream cleanly
      selectEpisode(_uiState.value.currentEpisodeIndex, autoPlay = true)
    }
    showStatus("已切换至 ${line.name}")
  }

  fun selectSourceFlag(index: Int) {
    val currentMedia = _uiState.value.media
    val targetSource = currentMedia.sources.getOrNull(index) ?: return
    val nextEpisodes =
      if (targetSource.episodes.isNotEmpty()) targetSource.episodes else currentMedia.episodes
    _uiState.update { state ->
      state.copy(
        media =
          state.media.copy(
            selectedSourceIndex = index,
            episodes = nextEpisodes,
          )
      )
    }
    if (targetSource.episodes.isNotEmpty()) {
      selectEpisode(0, autoPlay = true)
      showStatus("已切换播放源：${targetSource.name}")
    }
  }

  fun sendDanmaku(rawText: String) {
    val text = rawText.trim().take(30)
    if (text.isEmpty()) return
    val state = _uiState.value
    val hitBlocked =
      state.blockedWords.firstOrNull { w -> w.isNotBlank() && text.contains(w, ignoreCase = true) }
    if (hitBlocked != null) {
      showStatus("弹幕包含违禁词“$hitBlocked”，发送失败")
      return
    }
    val nowLabel = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
    val newItem =
      DanmakuItem(
        id = "user_${System.currentTimeMillis()}",
        text = text,
        timeMs = state.currentPositionMs.coerceAtLeast(500L),
        colorArgb = state.settings.composeColorArgb,
        mode = state.settings.composeMode,
        size = state.settings.composeSize,
        sentAt = nowLabel,
        isSelf = true,
      )
    val updatedList = (state.danmakuList + newItem).sortedBy { it.timeMs }
    _uiState.update { it.copy(danmakuList = updatedList) }

    viewModelScope.launch {
      val existingUser = prefsRepo.loadUserDanmaku(state.media.danmakuId, state.currentEpisodeIndex)
      prefsRepo.saveUserDanmaku(
        state.media.danmakuId,
        state.currentEpisodeIndex,
        existingUser + newItem,
      )
    }
    showStatus("弹幕已发射")
  }

  fun reportAndHideDanmaku(item: DanmakuItem) {
    _uiState.update { state ->
      state.copy(danmakuList = state.danmakuList.filterNot { it.id == item.id })
    }
    showStatus("已举报并屏蔽该弹幕")
  }

  fun addBlockedWord(word: String) {
    val clean = word.trim()
    if (clean.isEmpty()) return
    val updated = (_uiState.value.blockedWords + clean).distinct()
    _uiState.update { state ->
      state.copy(
        blockedWords = updated,
        danmakuList = filterBlockedDanmaku(state.danmakuList, updated),
      )
    }
    viewModelScope.launch { prefsRepo.saveBlockedWords(updated) }
  }

  fun removeBlockedWord(word: String) {
    val updated = _uiState.value.blockedWords.filterNot { it == word }
    _uiState.update { it.copy(blockedWords = updated) }
    viewModelScope.launch { prefsRepo.saveBlockedWords(updated) }
  }

  fun updateSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    autocompleteJob?.cancel()
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
      _uiState.update { it.copy(searchSuggestions = emptyList()) }
      return
    }
    autocompleteJob =
      viewModelScope.launch {
        delay(280L)
        val suggestions = jiexiRepo.fetchAutocomplete(trimmed)
        if (_uiState.value.searchQuery.trim() == trimmed) {
          _uiState.update { it.copy(searchSuggestions = suggestions) }
        }
      }
  }

  fun executeSearch(queryOverride: String? = null) {
    val query = (queryOverride ?: _uiState.value.searchQuery).trim()
    if (query.isEmpty()) return

    autocompleteJob?.cancel()
    _uiState.update {
      it.copy(
        searchQuery = query,
        searchSuggestions = emptyList(),
        isSearching = true,
        searchError = null,
      )
    }
    viewModelScope.launch {
      prefsRepo.addSearchHistory(query)
      jiexiRepo
        .searchVideos(query)
        .onSuccess { results ->
          _uiState.update {
            it.copy(
              isSearching = false,
              searchResults = results,
              searchError =
                if (results.isEmpty()) "未找到“$query”相关结果，您也可以直接输入 .m3u8 / .mp4 播放链接"
                else null,
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSearching = false,
              searchError = "搜索暂时不可用：${err.localizedMessage ?: "网络请求异常"}",
            )
          }
        }
    }
  }

  fun openSearchResult(item: SearchResultItem) {
    _uiState.update { it.copy(isLoadingPage = true) }
    viewModelScope.launch {
      jiexiRepo
        .loadMediaFromPageUrl(item.pageUrl, item.title)
        .onSuccess { loadedMedia ->
          val progressMap =
            prefsRepo.getAllEpisodeProgress(loadedMedia.id, loadedMedia.episodes.size)
          val hasDirectStream = loadedMedia.episodes.firstOrNull()?.streamUrl?.isNotBlank() == true
          val nextSettings =
            if (hasDirectStream) _uiState.value.settings.copy(useWebParser = false)
            else _uiState.value.settings
          _uiState.update {
            it.copy(
              isLoadingPage = false,
              media = loadedMedia,
              episodeProgressMap = progressMap,
              settings = nextSettings,
            )
          }
          if (hasDirectStream) {
            prefsRepo.saveSettings(nextSettings)
          }
          selectEpisode(0, autoPlay = true)
          showStatus("已加载《${loadedMedia.title}》")
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingPage = false,
              playerError = "打开视频失败：${err.localizedMessage ?: "网络错误"}",
            )
          }
        }
    }
  }

  fun clearSearchHistory() {
    viewModelScope.launch {
      prefsRepo.clearSearchHistory()
      _uiState.update { it.copy(searchHistory = emptyList()) }
      showStatus("已清除搜索记录")
    }
  }

  fun showStatus(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun clearStatus() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  private fun updateSettings(transform: (PlayerSettings) -> PlayerSettings) {
    val updated = transform(_uiState.value.settings)
    _uiState.update { it.copy(settings = updated) }
    applySettingsToPlayer(updated)
    viewModelScope.launch { prefsRepo.saveSettings(updated) }
  }

  fun pauseAndStopForOverlay() {
    saveCurrentProgressNow()
    streamPrepareJob?.cancel()
    streamPrepareJob = null
    exoPlayer.playWhenReady = false
    exoPlayer.pause()
    exoPlayer.stop()
    _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
  }

  fun resumeFromOverlay(positionMs: Long, wasPlaying: Boolean, useWebParser: Boolean) {
    if (useWebParser) return
    val currentEp = _uiState.value.currentEpisode
    if (currentEp.streamUrl.isBlank()) return
    if (exoPlayer.mediaItemCount > 0) {
      if (positionMs > 0L) {
        exoPlayer.seekTo(positionMs)
      }
      exoPlayer.prepare()
      exoPlayer.playWhenReady = wasPlaying
    } else {
      selectEpisode(
        index = _uiState.value.currentEpisodeIndex,
        autoPlay = wasPlaying,
        initialSeekMs = positionMs.takeIf { it > 0L },
      )
    }
  }

  fun saveCurrentProgressNow() {
    val state = _uiState.value
    if (!state.hasMedia) return
    val pos =
      if (!state.settings.useWebParser) exoPlayer.currentPosition.coerceAtLeast(state.currentPositionMs)
      else state.currentPositionMs
    lastSavedProgressMs = pos
    viewModelScope.launch {
      prefsRepo.saveLastPlaybackSession(state.media, state.currentEpisodeIndex)
      if (pos > 0L) {
        prefsRepo.saveEpisodeProgress(state.media.id, state.currentEpisodeIndex, pos)
        _uiState.update { s ->
          s.copy(episodeProgressMap = s.episodeProgressMap + (s.currentEpisodeIndex to pos))
        }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    exoPlayer.removeListener(playerListener)
    exoPlayer.release()
  }
}

fun formatTimeMs(ms: Long): String {
  val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
  val hours = totalSec / 3600
  val mins = (totalSec % 3600) / 60
  val secs = totalSec % 60
  return if (hours > 0) {
    String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
  } else {
    String.format(Locale.US, "%02d:%02d", mins, secs)
  }
}
