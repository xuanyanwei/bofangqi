package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.VideoPlatform
import com.example.ui.theme.CinemaCyan

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlatformSearchBrowserDialog(
  platform: VideoPlatform,
  query: String,
  onDismiss: () -> Unit,
  onParseAndPlay: (videoUrl: String, extracted: ExtractedPlatformEpisodes, searchQuery: String) -> Unit,
) {
  val context = LocalContext.current
  val initialUrl = remember(platform, query) {
    platform.urlPrefix + Uri.encode(query.trim())
  }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var currentUrl by remember { mutableStateOf(initialUrl) }
  var pageTitle by remember { mutableStateOf("${platform.name} · $query") }
  var progress by remember { mutableIntStateOf(0) }
  var canGoBack by remember { mutableStateOf(false) }

  val isVideoPage = remember(currentUrl) { looksLikePlayableVideoUrl(currentUrl) }

  BackHandler {
    val wv = webViewRef
    if (wv != null && wv.canGoBack()) {
      wv.goBack()
    } else {
      onDismiss()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.let { wv ->
        wv.stopLoading()
        wv.onPause()
        wv.loadUrl("about:blank")
        wv.removeAllViews()
        wv.destroy()
      }
      webViewRef = null
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Top navigation bar
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(Color(platform.colorArgb).copy(alpha = 0.92f))
              .padding(horizontal = 4.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = {
              val wv = webViewRef
              if (wv != null && wv.canGoBack()) wv.goBack() else onDismiss()
            },
            modifier = Modifier.size(48.dp).testTag("btn_platform_browser_back"),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = if (canGoBack) "上一页" else "关闭",
              tint = Color.White,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = pageTitle.ifBlank { platform.name },
              color = Color.White,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = currentUrl,
              color = Color.White.copy(alpha = 0.78f),
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = { webViewRef?.reload() },
            modifier = Modifier.size(48.dp).testTag("btn_platform_browser_reload"),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = Color.White)
          }
          IconButton(
            onClick = {
              runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
              }
            },
            modifier = Modifier.size(48.dp).testTag("btn_platform_browser_external"),
          ) {
            Icon(
              Icons.Default.OpenInBrowser,
              contentDescription = "在外部浏览器打开",
              tint = Color.White,
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("btn_platform_browser_close"),
          ) {
            Icon(Icons.Default.Close, contentDescription = "关闭搜索页", tint = Color.White)
          }
        }

        if (progress in 1..99) {
          LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = CinemaCyan,
          )
        }

        // In-app platform search WebView
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              WebView(ctx).apply {
                layoutParams =
                  ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.userAgentString =
                  "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
                webViewClient =
                  object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): Boolean {
                      val scheme = request?.url?.scheme?.lowercase()
                      // Block app-jump schemes (tenvideo://, iqiyi://, bilibili://, intent://)
                      return scheme != "http" && scheme != "https"
                    }

                    override fun onPageStarted(
                      view: WebView?,
                      url: String?,
                      favicon: android.graphics.Bitmap?,
                    ) {
                      super.onPageStarted(view, url, favicon)
                      if (!url.isNullOrBlank()) currentUrl = url
                      canGoBack = view?.canGoBack() == true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                      super.onPageFinished(view, url)
                      if (!url.isNullOrBlank()) currentUrl = url
                      pageTitle = view?.title?.takeIf { it.isNotBlank() } ?: platform.name
                      canGoBack = view?.canGoBack() == true
                    }

                    override fun doUpdateVisitedHistory(
                      view: WebView?,
                      url: String?,
                      isReload: Boolean,
                    ) {
                      super.doUpdateVisitedHistory(view, url, isReload)
                      if (!url.isNullOrBlank()) currentUrl = url
                      view?.title?.takeIf { it.isNotBlank() }?.let { pageTitle = it }
                      canGoBack = view?.canGoBack() == true
                    }
                  }
                webChromeClient =
                  object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                      progress = newProgress
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                      if (!title.isNullOrBlank()) pageTitle = title
                    }
                  }
                webViewRef = this
                loadUrl(initialUrl)
              }
            },
          )
        }

        // Bottom parse-and-play action bar
        Surface(
          color = Color(0xFF0F172A),
          tonalElevation = 6.dp,
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (isVideoPage) "已打开视频播放页"
                  else "点开要看的视频或具体集数",
                color = if (isVideoPage) CinemaCyan else Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (isVideoPage) "点击右侧按钮使用 LX解析 + 原生播放器尝试播放"
                  else "选好剧集后点「LX解析播放」，优先嗅探直链原生播放",
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Button(
              onClick = {
                val fallbackTitle =
                  PlatformEpisodeExtractor.cleanDramaName(pageTitle)
                    .ifBlank { PlatformEpisodeExtractor.cleanDramaName(query) }
                val wv = webViewRef
                if (wv != null) {
                  wv.evaluateJavascript(PlatformEpisodeExtractor.buildExtractJs()) { raw ->
                    val extracted =
                      PlatformEpisodeExtractor.parseEvaluateResult(
                        rawEvalResult = raw,
                        fallbackUrl = currentUrl,
                        fallbackTitle = fallbackTitle,
                        searchQuery = query,
                      )
                    onParseAndPlay(currentUrl, extracted, query)
                  }
                } else {
                  val extracted =
                    PlatformEpisodeExtractor.parseEvaluateResult(
                      rawEvalResult = null,
                      fallbackUrl = currentUrl,
                      fallbackTitle = fallbackTitle,
                      searchQuery = query,
                    )
                  onParseAndPlay(currentUrl, extracted, query)
                }
              },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (isVideoPage) CinemaCyan else Color(0xFF334155),
                  contentColor = if (isVideoPage) Color(0xFF061018) else Color.White,
                ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("btn_platform_lx_play"),
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (isVideoPage) "LX解析播放" else "解析当前页")
            }
          }
        }
      }
    }
  }
}

private fun looksLikePlayableVideoUrl(url: String): Boolean {
  val lower = url.lowercase()
  if (lower.contains("/search") || lower.contains("/so/q_") || lower.contains("/so/k-")) {
    return false
  }
  return lower.contains("v.qq.com/x/cover/") ||
    lower.contains("v.qq.com/x/page/") ||
    lower.contains("m.v.qq.com/x/m/play") ||
    lower.contains("m.v.qq.com/play.html") ||
    lower.contains("iqiyi.com/v_") ||
    lower.contains("iqiyi.com/w_") ||
    lower.contains("youku.com/v_show/") ||
    lower.contains("m.youku.com/video/") ||
    lower.contains("bilibili.com/video/") ||
    lower.contains("bilibili.com/bangumi/play/") ||
    lower.contains("mgtv.com/b/") ||
    lower.contains("tv.cctv.com/")
}
