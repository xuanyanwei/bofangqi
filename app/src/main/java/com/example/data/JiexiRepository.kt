package com.example.data

import android.util.Base64
import com.example.model.EpisodeItem
import com.example.model.SearchResultItem
import com.example.model.SourceFlag
import com.example.model.VideoMedia
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class JiexiRepository {

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

  suspend fun fetchAutocomplete(query: String): List<String> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.isEmpty() || trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        return@withContext emptyList()
      }
      runCatching {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val request =
          Request.Builder()
            .url("https://jiexi.site/api.php?tp=jsonp&wd=$encoded")
            .header("User-Agent", MOBILE_UA)
            .header("Referer", "https://jiexi.site/so.php")
            .build()
        client.newCall(request).execute().use { response ->
          if (!response.isSuccessful) return@use emptyList()
          val raw = response.body?.string().orEmpty()
          parseSearchApiJson(raw).map { it.title }.distinct().take(8)
        }
      }.getOrDefault(emptyList())
    }

  suspend fun searchVideos(query: String): Result<List<SearchResultItem>> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

      // Support direct stream URLs pasted into search
      if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        return@withContext Result.success(
          listOf(
            SearchResultItem(
              title = if (trimmed.contains(".m3u8", ignoreCase = true)) "自定义 HLS 视频流" else "自定义视频链接",
              pageUrl = trimmed,
              sourceLabel = "直链播放",
              subtitle = trimmed,
            )
          )
        )
      }

      runCatching {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val request =
          Request.Builder()
            .url("https://jiexi.site/api.php?tp=jsonp&wd=$encoded")
            .header("User-Agent", MOBILE_UA)
            .header("Referer", "https://jiexi.site/so.php")
            .build()

        client.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            error("搜索请求失败 (${response.code})")
          }
          val rawBody = response.body?.string().orEmpty()
          val apiResults = parseSearchApiJson(rawBody)
          if (apiResults.isNotEmpty()) return@use apiResults

          // Fallback to out=jsonp if tp=jsonp yielded nothing
          val fallbackReq =
            Request.Builder()
              .url("https://jiexi.site/api.php?out=jsonp&wd=$encoded")
              .header("User-Agent", MOBILE_UA)
              .header("Referer", "https://jiexi.site/so.php")
              .build()
          client.newCall(fallbackReq).execute().use { fbResp ->
            if (fbResp.isSuccessful) {
              parseSearchApiJson(fbResp.body?.string().orEmpty())
            } else {
              emptyList()
            }
          }
        }
      }
    }

  suspend fun loadMediaFromPageUrl(pageUrl: String, fallbackTitle: String): Result<VideoMedia> =
    withContext(Dispatchers.IO) {
      // Direct stream link
      if (pageUrl.contains(".m3u8", ignoreCase = true) ||
          pageUrl.contains(".mp4", ignoreCase = true)
      ) {
        val id = "custom_${pageUrl.hashCode()}"
        val safeStream = encodeNonAsciiUrl(pageUrl)
        return@withContext Result.success(
          VideoMedia(
            id = id,
            title = fallbackTitle.ifBlank { "自定义视频" },
            pageUrl = pageUrl,
            danmakuId = id,
            sources = listOf(SourceFlag("direct", "直连HLS")),
            episodes =
              listOf(
                EpisodeItem(
                  index = 0,
                  title = "正片",
                  streamUrl = safeStream,
                  webPlayUrl = pageUrl,
                )
              ),
            viewerCount = 1,
          )
        )
      }

      runCatching {
        // Check if pageUrl matches jiexi.site ?index<id>-<flag>-<part>.htm
        val indexMatch = Regex("""\?index(\d+)-(\d+)-(\d+)\.htm""").find(pageUrl)
        if (indexMatch != null) {
          val vodId = indexMatch.groupValues[1]
          val flagIdx = indexMatch.groupValues[2]
          val apiMedia = fetchMediaFromApi(vodId, flagIdx, pageUrl, fallbackTitle)
          if (apiMedia != null) return@runCatching apiMedia
        }

        // Fallback to HTML scraping if URL is custom/external
        val request =
          Request.Builder()
            .url(pageUrl)
            .header("User-Agent", MOBILE_UA)
            .build()

        val html =
          client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("加载剧集页面失败 (${response.code})")
            response.body?.string().orEmpty()
          }

        parsePageHtml(pageUrl, html, fallbackTitle)
      }
    }

  private fun fetchMediaFromApi(
    vodId: String,
    flagIdx: String,
    pageUrl: String,
    fallbackTitle: String,
  ): VideoMedia? {
    val apiUrl = "https://jiexi.site/api.php?out=jsonp&id=$vodId&flag=$flagIdx"
    val request =
      Request.Builder()
        .url(apiUrl)
        .header("User-Agent", MOBILE_UA)
        .header("Referer", pageUrl)
        .build()

    val bodyStr =
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return null
        response.body?.string().orEmpty()
      }

    val json = unwrapJsonp(bodyStr) ?: return null
    if (json.optInt("success", 0) != 1) return null

    val title = cleanTitle(json.optString("title")).ifBlank { fallbackTitle.ifBlank { "未知影片" } }
    val infoArray = json.optJSONArray("info") ?: return null
    if (infoArray.length() == 0) return null

    val sources = mutableListOf<SourceFlag>()
    for (sIdx in 0 until infoArray.length()) {
      val sourceObj = infoArray.optJSONObject(sIdx) ?: continue
      val flagId = sourceObj.optString("flag", "src_$sIdx").ifBlank { "src_$sIdx" }
      val flagName = sourceObj.optString("flag_name", flagId).ifBlank { flagId }
      val videoArr = sourceObj.optJSONArray("video")

      val epList = mutableListOf<EpisodeItem>()
      if (videoArr != null) {
        for (eIdx in 0 until videoArr.length()) {
          val rawEntry = videoArr.optString(eIdx).trim()
          if (rawEntry.isBlank()) continue
          val parts = rawEntry.split("$")
          val epTitle =
            parts.getOrNull(0)?.trim()?.ifBlank { "第${(eIdx + 1).toString().padStart(2, '0')}集" }
              ?: "第${(eIdx + 1).toString().padStart(2, '0')}集"
          val rawStream =
            parts.drop(1).firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
              ?: parts.getOrNull(1).orEmpty().trim()
          val safeStream = if (rawStream.isNotBlank()) encodeNonAsciiUrl(rawStream) else ""
          val webEpUrl = "https://jiexi.site/?index${vodId}-${sIdx}-${eIdx + 1}.htm"

          epList.add(
            EpisodeItem(
              index = eIdx,
              title = epTitle,
              streamUrl = safeStream,
              webPlayUrl = webEpUrl,
            )
          )
        }
      }

      if (epList.isNotEmpty()) {
        sources.add(
          SourceFlag(
            id = flagId,
            name = flagName,
            episodes = epList,
          )
        )
      }
    }

    if (sources.isEmpty()) return null
    val initialSourceIdx = flagIdx.toIntOrNull()?.takeIf { it in sources.indices } ?: 0
    val defaultEpisodes = sources[initialSourceIdx].episodes

    return VideoMedia(
      id = "index$vodId",
      title = title,
      pageUrl = pageUrl,
      danmakuId = "vod_$vodId",
      sources = sources,
      selectedSourceIndex = initialSourceIdx,
      episodes = defaultEpisodes,
      viewerCount = 33,
    )
  }

  private fun parseSearchApiJson(raw: String): List<SearchResultItem> {
    val json = unwrapJsonp(raw) ?: return emptyList()
    if (json.optInt("success", 0) != 1) return emptyList()
    val infoArray = json.optJSONArray("info") ?: return emptyList()

    val results = mutableListOf<SearchResultItem>()
    val seenKeys = mutableSetOf<String>()

    for (i in 0 until infoArray.length()) {
      val obj = infoArray.optJSONObject(i) ?: continue
      val vodId = obj.optString("id").trim()
      if (vodId.isBlank()) continue

      val flag = obj.opt("flag")?.toString()?.trim()?.ifBlank { "0" } ?: "0"
      val from = obj.optString("from", "jiexi.site").trim().ifBlank { "解析站" }
      val type = obj.optString("type", "").trim()
      val rawTitle = obj.optString("title", "").trim()
      val cleanedTitle = cleanTitle(rawTitle)
      if (cleanedTitle.isBlank()) continue

      val dedupKey = "${vodId}_${flag}"
      if (!seenKeys.add(dedupKey)) continue

      val pageUrl = "https://jiexi.site/?index${vodId}-${flag}-1.htm"
      val subtitle =
        listOf(type, from).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { pageUrl }

      results.add(
        SearchResultItem(
          title = cleanedTitle,
          pageUrl = pageUrl,
          sourceLabel = from,
          subtitle = subtitle,
          vodId = vodId,
          flagIndex = flag,
        )
      )
    }
    return results
  }

  private fun unwrapJsonp(raw: String): JSONObject? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val start = trimmed.indexOf('{')
    val end = trimmed.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val jsonSlice = trimmed.substring(start, end + 1)
    return runCatching { JSONObject(jsonSlice) }.getOrNull()
  }

  private fun cleanTitle(raw: String): String {
    return raw
      .replace("&quot;", "\"")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace(Regex("<[^>]+>"), "")
      .trim()
  }

  private fun encodeNonAsciiUrl(url: String): String {
    val sb = StringBuilder(url.length + 16)
    for (ch in url) {
      if (ch.code < 128 && ch != ' ') {
        sb.append(ch)
      } else if (ch == ' ') {
        sb.append("%20")
      } else {
        val bytes = ch.toString().toByteArray(Charsets.UTF_8)
        for (b in bytes) {
          sb.append('%')
          sb.append(String.format("%02X", b.toInt() and 0xFF))
        }
      }
    }
    return sb.toString()
  }

  private fun parsePageHtml(pageUrl: String, html: String, fallbackTitle: String): VideoMedia {
    val titleMatch = Regex("""<title>(.*?)</title>""", RegexOption.IGNORE_CASE).find(html)
    val pageTitle =
      titleMatch?.groupValues?.get(1)
        ?.replace("正在播放:", "")
        ?.replace("【", "")
        ?.replace("】", " ")
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: fallbackTitle

    val flagRegex =
      Regex("""<li[^>]*type=["']flag["'][^>]*val=["']([^"']+)["'][^>]*>(.*?)</li>""", RegexOption.IGNORE_CASE)
    val sources =
      flagRegex
        .findAll(html)
        .map {
          SourceFlag(
            id = it.groupValues[1].trim(),
            name = it.groupValues[2].replace(Regex("<[^>]+>"), "").trim(),
          )
        }
        .toList()
        .ifEmpty { listOf(SourceFlag("default", "默认源")) }

    val playlistBlock =
      Regex("""id=["']playlist["'][^>]*>(.*?)</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        .find(html)
        ?.groupValues
        ?.get(1)
        .orEmpty()
    val epRegex = Regex("""<li[^>]*num=["'](\d+)["'][^>]*>(.*?)</li>""", RegexOption.IGNORE_CASE)
    val epTitles =
      epRegex
        .findAll(playlistBlock)
        .map {
          val idx = it.groupValues[1].toIntOrNull() ?: 0
          val name = it.groupValues[2].replace(Regex("<[^>]+>"), "").replace("√", "").trim()
          idx to name
        }
        .toList()

    val iframeUrl =
      Regex("""id=["']lineFrame["'][^>]*src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        .find(html)
        ?.groupValues
        ?.get(1)
        .orEmpty()
    val decodedStream = extractM3u8FromPlayerUrl(iframeUrl)

    val baseIndexMatch = Regex("""\?(index\d+)-(\d+)-(\d+)\.htm""").find(pageUrl)
    val showId = baseIndexMatch?.groupValues?.get(1) ?: "show_${pageUrl.hashCode()}"
    val flagIdx = baseIndexMatch?.groupValues?.get(2) ?: "1"

    val episodes =
      if (epTitles.isNotEmpty()) {
        epTitles.map { (idx, name) ->
          val epNum = idx + 1
          val webEpUrl =
            if (baseIndexMatch != null) "https://jiexi.site/?${showId}-${flagIdx}-${epNum}.htm"
            else pageUrl
          EpisodeItem(
            index = idx,
            title = name.ifBlank { "第${epNum.toString().padStart(2, '0')}集" },
            streamUrl = if (idx == 0 && decodedStream.isNotBlank()) decodedStream else "",
            webPlayUrl = webEpUrl,
          )
        }
      } else {
        listOf(
          EpisodeItem(
            index = 0,
            title = "第01集",
            streamUrl = decodedStream,
            webPlayUrl = pageUrl,
          )
        )
      }

    return VideoMedia(
      id = showId,
      title = pageTitle,
      pageUrl = pageUrl,
      danmakuId = showId,
      sources = sources,
      selectedSourceIndex = 0,
      episodes = episodes,
      viewerCount = 33,
    )
  }

  private fun extractM3u8FromPlayerUrl(url: String): String {
    if (url.isBlank()) return ""
    val directM3u8 = Regex("""https?://[^\s"'&]+\.m3u8""").find(url)?.value
    if (directM3u8 != null) return directM3u8

    val b64Match = Regex("""[?&]url=([^&]+)""").find(url)?.groupValues?.get(1) ?: return ""
    return runCatching {
      val decodedOuter = String(Base64.decode(b64Match, Base64.DEFAULT), Charsets.UTF_8)
      val innerUrl = Regex("""[?&]url=([^&]+)""").find(decodedOuter)?.groupValues?.get(1)
      if (innerUrl != null) URLDecoder.decode(innerUrl, "UTF-8") else ""
    }.getOrDefault("")
  }

  suspend fun probeStreamPlayable(url: String): Boolean =
    withContext(Dispatchers.IO) {
      if (url.isBlank()) return@withContext false
      val probeClient =
        client
          .newBuilder()
          .connectTimeout(5, TimeUnit.SECONDS)
          .readTimeout(5, TimeUnit.SECONDS)
          .build()
      runCatching {
        val request =
          Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_UA)
            .header("Range", "bytes=0-1024")
            .build()
        probeClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) return@use false
          val contentType = response.header("Content-Type").orEmpty().lowercase()
          if (contentType.contains("text/html")) return@use false
          val snippet =
            response.body?.source()?.let { src ->
              src.request(512)
              src.buffer.clone().readUtf8()
            }.orEmpty().trimStart()
          if (snippet.startsWith("<!DOCTYPE", ignoreCase = true) ||
            snippet.startsWith("<html", ignoreCase = true)
          ) {
            return@use false
          }
          if (url.contains(".m3u8", ignoreCase = true)) {
            return@use snippet.contains("#EXTM3U")
          }
          true
        }
      }.getOrDefault(false)
    }

  companion object {
    private const val MOBILE_UA =
      "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
  }
}
