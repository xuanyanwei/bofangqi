package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.MainActivity
import com.example.R
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class OverlayFloatingService : Service() {

  companion object {
    const val ACTION_START = "com.example.action.OVERLAY_START"
    const val ACTION_RESTORE = "com.example.action.OVERLAY_RESTORE"
    const val ACTION_CLOSE = "com.example.action.OVERLAY_CLOSE"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_EPISODE_TITLE = "extra_episode_title"
    const val EXTRA_STREAM_URL = "extra_stream_url"
    const val EXTRA_WEB_PLAY_URL = "extra_web_play_url"
    const val EXTRA_USE_WEB_PARSER = "extra_use_web_parser"
    const val EXTRA_POSITION_MS = "extra_position_ms"
    const val EXTRA_SPEED = "extra_speed"
    const val EXTRA_VOLUME = "extra_volume"
    const val EXTRA_WIDTH_DP = "extra_width_dp"

    private const val NOTIFICATION_CHANNEL_ID = "cinema_overlay_channel"
    private const val NOTIFICATION_ID = 4102

    private const val MIN_WIDTH_DP = 248f
    private const val TOP_BAR_DP = 48f
    private const val MARGIN_DP = 8f
    private const val COLOR_BG = 0xFF0B0E14.toInt()
    private const val COLOR_BAR = 0xF2121824.toInt()
    private const val COLOR_CYAN = 0xFF22D3EE.toInt()
    private const val COLOR_BORDER = 0x9922D3EE.toInt()

    fun start(
      context: Context,
      title: String,
      episodeTitle: String,
      streamUrl: String,
      webPlayUrl: String,
      useWebParser: Boolean,
      positionMs: Long,
      speed: Float,
      volume: Float,
      widthDp: Float,
    ) {
      val intent =
        Intent(context, OverlayFloatingService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_TITLE, title)
          putExtra(EXTRA_EPISODE_TITLE, episodeTitle)
          putExtra(EXTRA_STREAM_URL, streamUrl)
          putExtra(EXTRA_WEB_PLAY_URL, webPlayUrl)
          putExtra(EXTRA_USE_WEB_PARSER, useWebParser)
          putExtra(EXTRA_POSITION_MS, positionMs)
          putExtra(EXTRA_SPEED, speed)
          putExtra(EXTRA_VOLUME, volume)
          putExtra(EXTRA_WIDTH_DP, widthDp)
        }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, OverlayFloatingService::class.java))
    }
  }

  private lateinit var windowManager: WindowManager
  private lateinit var layoutParams: WindowManager.LayoutParams
  private val handler = Handler(Looper.getMainLooper())

  private var rootView: LinearLayout? = null
  private var contentContainer: FrameLayout? = null
  private var titleView: TextView? = null
  private var sizeBadgeView: TextView? = null
  private var pausedBadgeView: ImageView? = null
  private var customFullscreenView: View? = null
  private var customViewCallback: WebChromeClient.CustomViewCallback? = null

  private var exoPlayer: ExoPlayer? = null
  private var playerView: PlayerView? = null
  private var webView: WebView? = null

  private var currentTitle: String = ""
  private var currentEpisodeTitle: String = ""
  private var currentStreamUrl: String = ""
  private var currentWebPlayUrl: String = ""
  private var currentUseWebParser: Boolean = false
  private var currentPositionMs: Long = 0L
  private var currentSpeed: Float = 1.0f
  private var currentVolume: Float = 0.7f
  private var currentWidthDp: Float = 260f
  private var isViewAttached: Boolean = false
  private var isDestroyedFlag: Boolean = false

  private val hideSizeBadgeRunnable = Runnable { sizeBadgeView?.visibility = View.GONE }

  private val syncTickRunnable =
    object : Runnable {
      override fun run() {
        if (isDestroyedFlag) return
        val pos =
          if (!currentUseWebParser) {
            exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: currentPositionMs
          } else {
            currentPositionMs
          }
        currentPositionMs = pos
        val playing = if (currentUseWebParser) true else (exoPlayer?.isPlaying == true)
        OverlayFloatingState.updateProgress(pos, currentWidthDp, playing, currentUseWebParser)
        handler.postDelayed(this, 800L)
      }
    }

  override fun onCreate() {
    super.onCreate()
    windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    createNotificationChannel()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_CLOSE -> {
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_RESTORE -> {
        bringAppToFront()
        stopSelf()
        return START_NOT_STICKY
      }
    }

    if (!Settings.canDrawOverlays(this)) {
      stopSelf()
      return START_NOT_STICKY
    }

    currentTitle = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { getString(R.string.app_name) }
    currentEpisodeTitle = intent?.getStringExtra(EXTRA_EPISODE_TITLE).orEmpty()
    currentStreamUrl = intent?.getStringExtra(EXTRA_STREAM_URL).orEmpty()
    currentWebPlayUrl = intent?.getStringExtra(EXTRA_WEB_PLAY_URL).orEmpty()
    currentUseWebParser =
      (intent?.getBooleanExtra(EXTRA_USE_WEB_PARSER, false) == true) || currentStreamUrl.isBlank()
    currentPositionMs = intent?.getLongExtra(EXTRA_POSITION_MS, 0L) ?: 0L
    currentSpeed = intent?.getFloatExtra(EXTRA_SPEED, 1.0f) ?: 1.0f
    currentVolume = (intent?.getFloatExtra(EXTRA_VOLUME, 0.7f) ?: 0.7f).coerceIn(0f, 1f)
    val maxW = computeMaxWidthDp()
    currentWidthDp = (intent?.getFloatExtra(EXTRA_WIDTH_DP, 260f) ?: 260f).coerceIn(MIN_WIDTH_DP, maxW)

    startOverlayForeground()
    ensureOverlayAttached()
    updateHeaderText()
    bindMediaSurface()
    applyWindowSizeAndClamp(showBadge = false)

    OverlayFloatingState.markStarted(currentWidthDp, currentPositionMs, currentUseWebParser)
    handler.removeCallbacks(syncTickRunnable)
    handler.post(syncTickRunnable)

    return START_NOT_STICKY
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    if (isViewAttached) {
      applyWindowSizeAndClamp(showBadge = false)
    }
  }

  override fun onDestroy() {
    isDestroyedFlag = true
    handler.removeCallbacksAndMessages(null)

    val finalPos =
      if (!currentUseWebParser) {
        exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: currentPositionMs
      } else {
        currentPositionMs
      }
    val wasPlaying = if (currentUseWebParser) true else (exoPlayer?.isPlaying == true)
    OverlayFloatingState.markStopped(finalPos, currentWidthDp, wasPlaying, currentUseWebParser)

    releaseExoPlayer()
    releaseWebView()
    detachOverlay()
    super.onDestroy()
  }

  private fun startOverlayForeground() {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java)
      val channel =
        NotificationChannel(
          NOTIFICATION_CHANNEL_ID,
          getString(R.string.overlay_notification_channel),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          setShowBadge(false)
          setSound(null, null)
        }
      manager.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(): Notification {
    val restoreIntent =
      Intent(this, OverlayFloatingService::class.java).apply { action = ACTION_RESTORE }
    val restorePending =
      PendingIntent.getService(
        this,
        101,
        restoreIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val closeIntent =
      Intent(this, OverlayFloatingService::class.java).apply { action = ACTION_CLOSE }
    val closePending =
      PendingIntent.getService(
        this,
        102,
        closeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val subtitle =
      listOf(currentTitle, currentEpisodeTitle).filter { it.isNotBlank() }.joinToString(" · ")

    return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(getString(R.string.overlay_notification_title))
      .setContentText(subtitle.ifBlank { getString(R.string.app_name) })
      .setContentIntent(restorePending)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .addAction(0, getString(R.string.overlay_notification_return), restorePending)
      .addAction(0, getString(R.string.overlay_notification_close), closePending)
      .build()
  }

  private fun bringAppToFront() {
    val launchIntent =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
      }
    runCatching { startActivity(launchIntent) }
  }

  private fun ensureOverlayAttached() {
    if (isViewAttached && rootView != null) return

    val windowType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
      }

    val widthPx = dpToPx(currentWidthDp)
    val totalHeightPx = dpToPx(TOP_BAR_DP + currentWidthDp * (9f / 16f))
    val screenBounds = getScreenBounds()
    val marginPx = dpToPx(MARGIN_DP)

    layoutParams =
      WindowManager.LayoutParams(
        widthPx,
        totalHeightPx,
        windowType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        PixelFormat.TRANSLUCENT,
      ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = (screenBounds.width() - widthPx - marginPx).coerceAtLeast(marginPx)
        y = (screenBounds.height() / 5).coerceAtLeast(marginPx)
      }

    val root = buildOverlayRootView()
    rootView = root
    runCatching {
      windowManager.addView(root, layoutParams)
      isViewAttached = true
    }.onFailure {
      stopSelf()
    }
  }

  private fun detachOverlay() {
    if (!isViewAttached) return
    rootView?.let { view ->
      runCatching { windowManager.removeViewImmediate(view) }
    }
    rootView = null
    isViewAttached = false
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun buildOverlayRootView(): LinearLayout {
    val cornerRadiusPx = dpToPx(14f).toFloat()
    val outerBg =
      GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(COLOR_BG)
        cornerRadius = cornerRadiusPx
        setStroke(dpToPx(1f), COLOR_BORDER)
      }

    val root =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = outerBg
        clipToOutline = true
        elevation = dpToPx(12f).toFloat()
      }

    // 1. Top drag & action bar (48dp height)
    val topBar =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(COLOR_BAR)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(TOP_BAR_DP))
      }

    val title =
      TextView(this).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dpToPx(10f), 0, dpToPx(2f), 0)
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        gravity = Gravity.CENTER_VERTICAL
      }
    titleView = title
    topBar.addView(title)

    topBar.addView(
      createBarIconButton(
        icon = OverlayGlyphDrawable(OverlayGlyph.MINUS),
        contentDesc = getString(R.string.floating_window_shrink),
        onClick = { resizeOverlayBy(-28f, showBadge = true) },
      )
    )
    topBar.addView(
      createBarIconButton(
        icon = OverlayGlyphDrawable(OverlayGlyph.PLUS),
        contentDesc = getString(R.string.floating_window_expand),
        onClick = { resizeOverlayBy(28f, showBadge = true) },
      )
    )
    topBar.addView(
      createBarIconButton(
        icon = OverlayGlyphDrawable(OverlayGlyph.RESTORE, tint = COLOR_CYAN),
        contentDesc = getString(R.string.overlay_notification_return),
        onClick = {
          bringAppToFront()
          stopSelf()
        },
      )
    )
    topBar.addView(
      createBarIconButton(
        icon = OverlayGlyphDrawable(OverlayGlyph.CLOSE),
        contentDesc = getString(R.string.overlay_notification_close),
        onClick = { stopSelf() },
      )
    )

    // Drag anywhere on the top bar title area to reposition
    attachMoveTouchListener(topBar, allowTapToggle = false)
    attachMoveTouchListener(title, allowTapToggle = false)
    root.addView(topBar)

    // 2. Content area (fills remaining 16:9 space)
    val content =
      FrameLayout(this).apply {
        setBackgroundColor(Color.BLACK)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
      }
    contentContainer = content
    root.addView(content)

    return root
  }

  private fun createBarIconButton(
    icon: Drawable,
    contentDesc: String,
    onClick: () -> Unit,
  ): ImageButton {
    val sizePx = dpToPx(48f)
    return ImageButton(this).apply {
      layoutParams = LinearLayout.LayoutParams(sizePx, dpToPx(TOP_BAR_DP))
      background =
        RippleDrawable(
          ColorStateList.valueOf(0x33FFFFFF),
          null,
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
          },
        )
      scaleType = ImageView.ScaleType.CENTER_INSIDE
      setPadding(dpToPx(12f), dpToPx(14f), dpToPx(12f), dpToPx(14f))
      setImageDrawable(icon)
      contentDescription = contentDesc
      setOnClickListener { onClick() }
    }
  }

  private fun updateHeaderText() {
    val text =
      listOf(currentTitle, currentEpisodeTitle)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    titleView?.text = text.ifBlank { getString(R.string.app_name) }
  }

  private fun bindMediaSurface() {
    val content = contentContainer ?: return
    content.removeAllViews()
    sizeBadgeView = null
    pausedBadgeView = null

    if (currentUseWebParser) {
      releaseExoPlayer()
      attachWebViewSurface(content)
    } else {
      releaseWebView()
      attachExoPlayerSurface(content)
    }

    // Transient resize pill badge
    val badgeBg =
      GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(0xCC0B0E14.toInt())
        cornerRadius = dpToPx(12f).toFloat()
      }
    val badge =
      TextView(this).apply {
        background = badgeBg
        setTextColor(COLOR_CYAN)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setPadding(dpToPx(8f), dpToPx(3f), dpToPx(8f), dpToPx(3f))
        visibility = View.GONE
        layoutParams =
          FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
          ).apply { topMargin = dpToPx(6f) }
      }
    sizeBadgeView = badge
    content.addView(badge)

    // Bottom-right free-resize drag grip handle (always present on top of both ExoPlayer & WebView)
    val handle = buildResizeCornerHandle()
    content.addView(handle)
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun attachExoPlayerSurface(container: FrameLayout) {
    val player =
      exoPlayer
        ?: ExoPlayer.Builder(this).build().also { p ->
          p.addListener(
            object : Player.Listener {
              override fun onIsPlayingChanged(isPlaying: Boolean) {
                pausedBadgeView?.visibility = if (isPlaying) View.GONE else View.VISIBLE
                updateKeepScreenOnFlag(isPlaying || currentUseWebParser)
              }

              override fun onPlayerError(error: PlaybackException) {
                if (currentWebPlayUrl.isNotBlank()) {
                  currentUseWebParser = true
                  bindMediaSurface()
                  updateKeepScreenOnFlag(true)
                }
              }
            }
          )
          exoPlayer = p
        }

    player.volume = currentVolume
    player.setPlaybackSpeed(currentSpeed)
    val itemBuilder = MediaItem.Builder().setUri(Uri.parse(currentStreamUrl))
    if (currentStreamUrl.contains(".m3u8", ignoreCase = true)) {
      itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
    }
    if (currentPositionMs > 0L) {
      player.setMediaItem(itemBuilder.build(), currentPositionMs)
    } else {
      player.setMediaItem(itemBuilder.build())
    }
    player.prepare()
    player.playWhenReady = true

    val pView =
      PlayerView(this).apply {
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        keepScreenOn = true
        this.player = player
        layoutParams =
          FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
      }
    playerView = pView
    container.addView(pView)

    // Touch overlay supporting pinch-to-zoom, drag-to-move, and tap play/pause
    val touchLayer =
      View(this).apply {
        layoutParams =
          FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
      }
    attachMoveTouchListener(touchLayer, allowTapToggle = true)
    container.addView(touchLayer)

    val playBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0x99000000.toInt())
      }
    val pausedIcon =
      ImageView(this).apply {
        background = playBg
        setImageDrawable(OverlayGlyphDrawable(OverlayGlyph.PLAY))
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dpToPx(12f), dpToPx(12f), dpToPx(10f), dpToPx(12f))
        visibility = View.GONE
        contentDescription = "播放"
        layoutParams =
          FrameLayout.LayoutParams(dpToPx(44f), dpToPx(44f), Gravity.CENTER)
      }
    pausedBadgeView = pausedIcon
    container.addView(pausedIcon)
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun attachWebViewSurface(container: FrameLayout) {
    val targetUrl = currentWebPlayUrl.ifBlank { currentStreamUrl }
    val wv =
      WebView(this).apply {
        layoutParams =
          FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        setBackgroundColor(Color.BLACK)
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
              request: WebResourceRequest?,
            ): Boolean {
              val scheme = request?.url?.scheme?.lowercase()
              return scheme != "http" && scheme != "https"
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              super.onPageFinished(view, url)
              view?.let { injectWebOverlayStyle(it) }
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
              container.addView(
                view,
                container.childCount.coerceAtMost(1),
                FrameLayout.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                ),
              )
            }

            override fun onHideCustomView() {
              customFullscreenView?.let { container.removeView(it) }
              customFullscreenView = null
              customViewCallback?.onCustomViewHidden()
              customViewCallback = null
            }
          }
        if (targetUrl.isNotBlank()) {
          loadUrl(targetUrl)
        }
      }
    webView = wv
    container.addView(wv)
    updateKeepScreenOnFlag(true)
  }

  private fun injectWebOverlayStyle(wv: WebView) {
    val js =
      """
      (function() {
        var styleId = 'cinema-overlay-style';
        var s = document.getElementById(styleId);
        if (!s) {
          s = document.createElement('style');
          s.id = styleId;
          (document.head || document.documentElement).appendChild(s);
        }
        s.textContent =
          'html, body { margin:0 !important; padding:0 !important; width:100vw !important; height:100vh !important; overflow:hidden !important; background:#000 !important; }' +
          '#player, .player, #player iframe, .player iframe, video { position:fixed !important; top:0 !important; left:0 !important; right:0 !important; bottom:0 !important; width:100vw !important; height:100vh !important; max-width:none !important; max-height:none !important; margin:0 !important; padding:0 !important; z-index:2147483647 !important; background:#000 !important; object-fit:contain !important; }';
      })();
      """.trimIndent()
    wv.evaluateJavascript(js, null)
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun buildResizeCornerHandle(): View {
    val gripView =
      object : View(this) {
        private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA000000.toInt() }
        private val cyanPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_CYAN
            strokeWidth = dpToPx(2f).toFloat()
            strokeCap = Paint.Cap.ROUND
          }
        private val whitePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6FFFFFF.toInt()
            strokeWidth = dpToPx(2f).toFloat()
            strokeCap = Paint.Cap.ROUND
          }

        override fun onDraw(canvas: Canvas) {
          super.onDraw(canvas)
          val badgeSize = dpToPx(22f).toFloat()
          val pad = dpToPx(4f).toFloat()
          val left = width - badgeSize - pad
          val top = height - badgeSize - pad
          val right = width - pad
          val bottom = height - pad
          canvas.drawRoundRect(
            left,
            top,
            right,
            bottom,
            dpToPx(7f).toFloat(),
            dpToPx(7f).toFloat(),
            badgePaint,
          )
          val innerPad = dpToPx(5f).toFloat()
          val il = left + innerPad
          val it = top + innerPad
          val ir = right - innerPad
          val ib = bottom - innerPad
          val iw = ir - il
          val ih = ib - it
          canvas.drawLine(il + iw * 0.12f, ib, ir, it + ih * 0.12f, cyanPaint)
          canvas.drawLine(il + iw * 0.54f, ib, ir, it + ih * 0.54f, whitePaint)
        }
      }.apply {
        contentDescription = getString(R.string.floating_window_resize_handle)
        layoutParams =
          FrameLayout.LayoutParams(
            dpToPx(48f),
            dpToPx(48f),
            Gravity.BOTTOM or Gravity.END,
          )
      }

    var startRawX = 0f
    var startRawY = 0f
    var startWidthDp = currentWidthDp
    val density = resources.displayMetrics.density

    gripView.setOnTouchListener { _, event ->
      if (!isViewAttached) return@setOnTouchListener false
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          startRawX = event.rawX
          startRawY = event.rawY
          startWidthDp = currentWidthDp
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = event.rawX - startRawX
          val dy = event.rawY - startRawY
          val dominantPx = if (abs(dx) >= abs(dy * (16f / 9f))) dx else dy * (16f / 9f)
          val deltaDp = dominantPx / density
          currentWidthDp = (startWidthDp + deltaDp).coerceIn(MIN_WIDTH_DP, computeMaxWidthDp())
          applyWindowSizeAndClamp(showBadge = true)
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          OverlayFloatingState.updateProgress(
            currentPositionMs,
            currentWidthDp,
            if (currentUseWebParser) true else (exoPlayer?.isPlaying == true),
            currentUseWebParser,
          )
          true
        }
        else -> false
      }
    }

    return gripView
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun attachMoveTouchListener(target: View, allowTapToggle: Boolean) {
    val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
    var startRawX = 0f
    var startRawY = 0f
    var startWindowX = 0
    var startWindowY = 0
    var isDragging = false

    val scaleDetector =
      if (allowTapToggle) {
        ScaleGestureDetector(
          this,
          object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
              val factor = detector.scaleFactor
              if (abs(factor - 1f) > 0.005f) {
                currentWidthDp =
                  (currentWidthDp * factor).coerceIn(MIN_WIDTH_DP, computeMaxWidthDp())
                applyWindowSizeAndClamp(showBadge = true)
                return true
              }
              return false
            }
          },
        )
      } else null

    target.setOnTouchListener { _, event ->
      if (!isViewAttached) return@setOnTouchListener false
      scaleDetector?.onTouchEvent(event)
      if (scaleDetector?.isInProgress == true) {
        isDragging = true
        return@setOnTouchListener true
      }
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          startRawX = event.rawX
          startRawY = event.rawY
          startWindowX = layoutParams.x
          startWindowY = layoutParams.y
          isDragging = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = event.rawX - startRawX
          val dy = event.rawY - startRawY
          if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
            isDragging = true
          }
          if (isDragging) {
            val bounds = getScreenBounds()
            val marginPx = dpToPx(MARGIN_DP)
            val maxX = (bounds.width() - layoutParams.width - marginPx).coerceAtLeast(marginPx)
            val maxY = (bounds.height() - layoutParams.height - marginPx).coerceAtLeast(marginPx)
            layoutParams.x = (startWindowX + dx.roundToInt()).coerceIn(marginPx, maxX)
            layoutParams.y = (startWindowY + dy.roundToInt()).coerceIn(marginPx, maxY)
            rootView?.let { runCatching { windowManager.updateViewLayout(it, layoutParams) } }
          }
          true
        }
        MotionEvent.ACTION_UP -> {
          if (allowTapToggle && !isDragging) {
            exoPlayer?.let { p ->
              if (p.isPlaying) {
                p.pause()
              } else {
                if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
                  p.prepare()
                }
                p.play()
              }
            }
          }
          true
        }
        else -> false
      }
    }
  }

  private fun resizeOverlayBy(deltaDp: Float, showBadge: Boolean) {
    currentWidthDp = (currentWidthDp + deltaDp).coerceIn(MIN_WIDTH_DP, computeMaxWidthDp())
    applyWindowSizeAndClamp(showBadge = showBadge)
    OverlayFloatingState.updateProgress(
      currentPositionMs,
      currentWidthDp,
      if (currentUseWebParser) true else (exoPlayer?.isPlaying == true),
      currentUseWebParser,
    )
  }

  private fun applyWindowSizeAndClamp(showBadge: Boolean) {
    if (!isViewAttached) return
    val maxW = computeMaxWidthDp()
    currentWidthDp = currentWidthDp.coerceIn(MIN_WIDTH_DP, maxW)

    val bounds = getScreenBounds()
    val marginPx = dpToPx(MARGIN_DP)
    val wPx = dpToPx(currentWidthDp)
    val hPx = dpToPx(TOP_BAR_DP + currentWidthDp * (9f / 16f))
    val maxX = (bounds.width() - wPx - marginPx).coerceAtLeast(marginPx)
    val maxY = (bounds.height() - hPx - marginPx).coerceAtLeast(marginPx)

    layoutParams.width = wPx
    layoutParams.height = hPx
    layoutParams.x = layoutParams.x.coerceIn(marginPx, maxX)
    layoutParams.y = layoutParams.y.coerceIn(marginPx, maxY)

    rootView?.let { runCatching { windowManager.updateViewLayout(it, layoutParams) } }

    if (showBadge) {
      sizeBadgeView?.text = "${currentWidthDp.roundToInt()} dp"
      sizeBadgeView?.visibility = View.VISIBLE
      handler.removeCallbacks(hideSizeBadgeRunnable)
      handler.postDelayed(hideSizeBadgeRunnable, 900L)
    }
  }

  private fun updateKeepScreenOnFlag(keepOn: Boolean) {
    if (!isViewAttached) return
    val flags =
      if (keepOn) {
        layoutParams.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
      } else {
        layoutParams.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
      }
    if (flags != layoutParams.flags) {
      layoutParams.flags = flags
      rootView?.let { runCatching { windowManager.updateViewLayout(it, layoutParams) } }
    }
  }

  private fun releaseExoPlayer() {
    playerView?.keepScreenOn = false
    playerView?.player = null
    playerView = null
    exoPlayer?.release()
    exoPlayer = null
  }

  private fun releaseWebView() {
    customViewCallback?.onCustomViewHidden()
    customFullscreenView = null
    customViewCallback = null
    webView?.stopLoading()
    webView?.destroy()
    webView = null
  }

  private fun getScreenBounds(): Rect {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      windowManager.currentWindowMetrics.bounds
    } else {
      val dm = resources.displayMetrics
      Rect(0, 0, dm.widthPixels, dm.heightPixels)
    }
  }

  private fun computeMaxWidthDp(): Float {
    val bounds = getScreenBounds()
    val density = resources.displayMetrics.density.coerceAtLeast(1f)
    val screenW = bounds.width() / density
    val screenH = bounds.height() / density
    return minOf(screenW - 16f, (screenH - 96f) * (16f / 9f)).coerceAtLeast(MIN_WIDTH_DP)
  }

  private fun dpToPx(dp: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).roundToInt()

  private enum class OverlayGlyph {
    MINUS,
    PLUS,
    RESTORE,
    CLOSE,
    PLAY,
  }

  private inner class OverlayGlyphDrawable(
    private val glyph: OverlayGlyph,
    tint: Int = Color.WHITE,
  ) : Drawable() {
    private val strokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(2f).toFloat()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
      }
    private val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.FILL
      }

    override fun draw(canvas: Canvas) {
      val b = bounds
      val w = b.width().toFloat()
      val h = b.height().toFloat()
      val l = b.left.toFloat()
      val t = b.top.toFloat()
      val cx = l + w / 2f
      val cy = t + h / 2f
      val r = minOf(w, h) * 0.42f

      when (glyph) {
        OverlayGlyph.MINUS -> {
          canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
        }
        OverlayGlyph.PLUS -> {
          canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
          canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
        }
        OverlayGlyph.CLOSE -> {
          canvas.drawLine(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f, strokePaint)
          canvas.drawLine(cx + r * 0.8f, cy - r * 0.8f, cx - r * 0.8f, cy + r * 0.8f, strokePaint)
        }
        OverlayGlyph.RESTORE -> {
          val x1 = cx - r * 0.85f
          val y1 = cy + r * 0.85f
          val x2 = cx + r * 0.85f
          val y2 = cy - r * 0.85f
          canvas.drawLine(x1, y1, x2, y2, strokePaint)
          canvas.drawLine(x2 - r * 0.7f, y2, x2, y2, strokePaint)
          canvas.drawLine(x2, y2 + r * 0.7f, x2, y2, strokePaint)
          canvas.drawLine(x1 + r * 0.7f, y1, x1, y1, strokePaint)
          canvas.drawLine(x1, y1 - r * 0.7f, x1, y1, strokePaint)
        }
        OverlayGlyph.PLAY -> {
          val path =
            android.graphics.Path().apply {
              moveTo(cx - r * 0.65f, cy - r * 0.85f)
              lineTo(cx + r * 0.9f, cy)
              lineTo(cx - r * 0.65f, cy + r * 0.85f)
              close()
            }
          canvas.drawPath(path, fillPaint)
        }
      }
    }

    override fun setAlpha(alpha: Int) {
      strokePaint.alpha = alpha
      fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
      strokePaint.colorFilter = colorFilter
      fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
  }
}
