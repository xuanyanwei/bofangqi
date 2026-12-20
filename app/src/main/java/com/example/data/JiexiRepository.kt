package com.example.data

import com.example.model.EpisodeItem
import com.example.model.SearchResultItem
import com.example.model.SourceFlag
import com.example.model.VideoMedia
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class JiexiRepository {

  private data class MacCmsSource(
    val id: String,
    val label: String,
    val apiBase: String,
    val referer: String,
  )

  private val sources =
    listOf(
      MacCmsSource(
        id = "hongniu",
        label = "红牛资源",
        apiBase = "https://www.hongniuzy2.com/api.php/provide/vod/",
        referer = "https://www.hongniuzy2.com/",
      ),
      MacCmsSource(
        id = "guangsu",
        label = "光速资源",
        apiBase = "https://api.guangsuapi.com/api.php/provide/vod/",
        referer = "https://api.guangsuapi.com/",
      ),
      MacCmsSource(
        id = "ffzy",
        label = "非凡资源",
        apiBase = "https://api.ffzyapi.com/api.php/provide/vod/",
        referer = "https://ffzy5.tv/",
      ),
      MacCmsSource(
        id = "lzi",
        label = "量子资源",
        apiBase = "https://cj.lziapi.com/api.php/provide/vod/",
        referer = "https://lzizy1.com/",
      ),
      MacCmsSource(
        id = "bfzy",
        label = "暴风资源",
        apiBase = "https://bfzyapi.com/api.php/provide/vod/",
        referer = "https://bfzy.tv/",
      ),
      MacCmsSource(
        id = "ruyi",
        label = "如意资源",
        apiBase = "https://cj.rycjapi.com/api.php/provide/vod/",
        referer = "https://cj.rycjapi.com/",
      ),
    )

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .dns(SmartDohDns())
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

  private val mediaCache = ConcurrentHashMap<String, VideoMedia>()

  suspend fun fetchAutocomplete(query: String): List<String> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.isEmpty() || isHttpUrl(trimmed)) {
        return@withContext emptyList()
      }
      val encoded = URLEncoder.encode(trimmed, "UTF-8")
      // Race across multiple sources so domestic DNS/ISP issues on one source don't break autocomplete
      for (src in sources) {
        val found =
          runCatching {
            val request =
              Request.Builder()
                .url("${src.apiBase}?ac=list&wd=$encoded")
                .header("User-Agent", MOBILE_UA)
                .header("Referer", src.referer)
                .build()
            client.newCall(request).execute().use { response ->
              if (!response.isSuccessful) return@use emptyList()
              val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
                ?: return@use emptyList()
              val list = json.optJSONArray("list") ?: return@use emptyList()
              buildList {
                for (i in 0 until list.length()) {
                  val name = cleanTitle(list.optJSONObject(i)?.optString("vod_name").orEmpty())
                  if (name.isNotBlank()) add(name)
                }
              }.distinct().take(8)
            }
          }.getOrDefault(emptyList())
        if (found.isNotEmpty()) return@withContext found
      }
      emptyList()
    }

  suspend fun searchVideos(query: String): Result<List<SearchResultItem>> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

      // Support direct stream URLs or official platform video links (parsed via jx.lxyy.club)
      if (isHttpUrl(trimmed)) {
        if (isDirectStreamUrl(trimmed)) {
          return@withContext Result.success(
            listOf(
              SearchResultItem(
                title =
                  if (trimmed.contains(".m3u8", ignoreCase = true)) "自定义 HLS 视频流"
                  else "自定义视频链接",
                pageUrl = trimmed,
                sourceLabel = "直链播放",
                subtitle = trimmed,
              )
            )
          )
        }
        val lxUrl = buildLxParserUrl(trimmed)
        return@withContext Result.success(
          listOf(
            SearchResultItem(
              title = "LX解析播放",
              pageUrl = lxUrl,
              sourceLabel = "jx.lxyy.club",
              subtitle = trimmed,
            )
          )
        )
      }

      runCatching {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val perSource =
          coroutineScope {
            sources
              .map { src ->
                async {
                  runCatching { searchSingleSource(src, encoded) }
                    .getOrDefault(emptyList())
                }
              }
              .awaitAll()
          }
        val combined = perSource.flatten()
        if (combined.isEmpty()) {
          emptyList()
        } else {
          combined
            .distinctBy { "${it.sourceLabel}#${it.vodId}#${it.title}" }
            .sortedByDescending { matchScore(it.title, trimmed) }
            .take(60)
        }
      }
    }

  private fun searchSingleSource(src: MacCmsSource, encodedQuery: String): List<SearchResultItem> {
    val url = "${src.apiBase}?ac=detail&wd=$encodedQuery"
    val request =
      Request.Builder()
        .url(url)
        .header("User-Agent", MOBILE_UA)
        .header("Referer", src.referer)
        .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) return emptyList()
      val raw = response.body?.string().orEmpty()
      val json = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
      if (json.optInt("code", 0) != 1) return emptyList()
      val list = json.optJSONArray("list") ?: return emptyList()

      val items = mutableListOf<SearchResultItem>()
      for (i in 0 until list.length()) {
        val obj = list.optJSONObject(i) ?: continue
        val media = parseMacCmsVod(src, obj) ?: continue
        val cacheKey = buildCacheKey(src.id, obj.optString("vod_id"))
        mediaCache[cacheKey] = media

        val typeName = cleanTitle(obj.optString("type_name"))
        val year = obj.optString("vod_year").trim()
        val remarks = cleanTitle(obj.optString("vod_remarks"))
        val epInfo = if (media.episodes.size > 1) "${media.episodes.size}集" else ""
        val subtitle =
          listOf(typeName, year, remarks.ifBlank { epInfo }, src.label)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" · ")

        items.add(
          SearchResultItem(
            title = media.title,
            pageUrl = cacheKey,
            sourceLabel = src.label,
            subtitle = subtitle,
            vodId = obj.optString("vod_id"),
            flagIndex = media.selectedSourceIndex.toString(),
          )
        )
      }
      return items
    }
  }

  suspend fun loadMediaFromPageUrl(pageUrl: String, fallbackTitle: String): Result<VideoMedia> =
    withContext(Dispatchers.IO) {
      val trimmed = pageUrl.trim()

      // 1. Cached MacCMS detail from search
      if (trimmed.startsWith("maccms:")) {
        mediaCache[trimmed]?.let { return@withContext Result.success(it) }
        val parts = trimmed.split(":")
        val sourceId = parts.getOrNull(1).orEmpty()
        val vodId = parts.getOrNull(2).orEmpty()
        val src = sources.firstOrNull { it.id == sourceId }
        if (src != null && vodId.isNotBlank()) {
          return@withContext runCatching {
            fetchMacCmsDetailById(src, vodId, fallbackTitle)
              ?: error("未找到该剧集详情")
          }
        }
      }

      // 2. Direct HLS / MP4 stream link
      if (isDirectStreamUrl(trimmed)) {
        val id = "custom_${trimmed.hashCode()}"
        val safeStream = encodeNonAsciiUrl(trimmed)
        return@withContext Result.success(
          VideoMedia(
            id = id,
            title = fallbackTitle.ifBlank { "自定义视频" },
            pageUrl = trimmed,
            danmakuId = id,
            sources = listOf(SourceFlag("direct", "直连HLS")),
            episodes =
              listOf(
                EpisodeItem(
                  index = 0,
                  title = "正片",
                  streamUrl = safeStream,
                  webPlayUrl = "",
                )
              ),
            viewerCount = 1,
          )
        )
      }

      // 3. LX parser URL (already wrapped or official video platform page)
      val webPlayUrl =
        if (trimmed.startsWith(LX_PARSER_PREFIX)) trimmed else buildLxParserUrl(trimmed)
      val id = "lx_${webPlayUrl.hashCode()}"
      Result.success(
        VideoMedia(
          id = id,
          title = fallbackTitle.ifBlank { "LX解析播放" },
          pageUrl = webPlayUrl,
          danmakuId = id,
          sources = listOf(SourceFlag("lx", "LX解析")),
          episodes =
            listOf(
              EpisodeItem(
                index = 0,
                title = "正片",
                streamUrl = "",
                webPlayUrl = webPlayUrl,
              )
            ),
          viewerCount = 1,
        )
      )
    }

  private fun fetchMacCmsDetailById(
    src: MacCmsSource,
    vodId: String,
    fallbackTitle: String,
  ): VideoMedia? {
    val request =
      Request.Builder()
        .url("${src.apiBase}?ac=detail&ids=$vodId")
        .header("User-Agent", MOBILE_UA)
        .header("Referer", src.referer)
        .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) return null
      val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
        ?: return null
      val obj = json.optJSONArray("list")?.optJSONObject(0) ?: return null
      val parsed = parseMacCmsVod(src, obj, fallbackTitle) ?: return null
      mediaCache[buildCacheKey(src.id, vodId)] = parsed
      return parsed
    }
  }

  private fun parseMacCmsVod(
    src: MacCmsSource,
    obj: JSONObject,
    fallbackTitle: String = "",
  ): VideoMedia? {
    val vodId = obj.optString("vod_id").trim()
    if (vodId.isBlank()) return null
    val title = cleanTitle(obj.optString("vod_name")).ifBlank { fallbackTitle }
    if (title.isBlank()) return null

    val playFromRaw = obj.optString("vod_play_from").trim()
    val playUrlRaw = obj.optString("vod_play_url").trim()
    if (playUrlRaw.isBlank()) return null

    val fromGroups = playFromRaw.split("$$$").map { it.trim() }
    val urlGroups = playUrlRaw.split("$$$").map { it.trim() }

    data class RawGroup(
      val flagId: String,
      val flagName: String,
      val entries: List<Pair<String, String>>,
      val isM3u8: Boolean,
    )

    val parsedGroups =
      urlGroups.mapIndexedNotNull { idx, groupStr ->
        if (groupStr.isBlank()) return@mapIndexedNotNull null
        val flagName = fromGroups.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: "${src.id}_$idx"
        val entries =
          groupStr
            .split("#")
            .mapNotNull { entry ->
              val clean = entry.trim()
              if (clean.isBlank()) return@mapNotNull null
              val dollar = clean.indexOf('$')
              if (dollar > 0) {
                val epName = clean.substring(0, dollar).trim()
                val epUrl = clean.substring(dollar + 1).trim()
                if (epUrl.startsWith("http://") || epUrl.startsWith("https://")) {
                  epName to epUrl
                } else {
                  null
                }
              } else if (clean.startsWith("http://") || clean.startsWith("https://")) {
                "正片" to clean
              } else {
                null
              }
            }
        if (entries.isEmpty()) return@mapIndexedNotNull null
        val looksM3u8 =
          flagName.contains("m3u8", ignoreCase = true) ||
            entries.first().second.contains(".m3u8", ignoreCase = true)
        RawGroup(
          flagId = flagName,
          flagName = flagName,
          entries = entries,
          isM3u8 = looksM3u8,
        )
      }

    if (parsedGroups.isEmpty()) return null

    // Find a companion web/share group (e.g. feifan / liangzi) for fallback WebView playback
    val shareGroup = parsedGroups.firstOrNull { !it.isM3u8 }

    val sourceFlags =
      parsedGroups.map { grp ->
        val eps =
          grp.entries.mapIndexed { eIdx, (epTitle, rawUrl) ->
            val safeUrl = encodeNonAsciiUrl(rawUrl)
            val fallbackShareUrl =
              if (grp.isM3u8) shareGroup?.entries?.getOrNull(eIdx)?.second.orEmpty()
              else safeUrl
            EpisodeItem(
              index = eIdx,
              title = epTitle.ifBlank { "第${(eIdx + 1).toString().padStart(2, '0')}集" },
              streamUrl = if (grp.isM3u8) safeUrl else "",
              webPlayUrl = fallbackShareUrl,
            )
          }
        SourceFlag(
          id = "${src.id}_${grp.flagId}",
          name = "${src.label}·${grp.flagName}",
          episodes = eps,
        )
      }

    val preferredIndex =
      parsedGroups.indexOfFirst { it.isM3u8 }.takeIf { it >= 0 } ?: 0

    return VideoMedia(
      id = if (src.id == "bfzy" && vodId == "30639") "index30639" else "${src.id}_$vodId",
      title = title,
      pageUrl = buildCacheKey(src.id, vodId),
      danmakuId = "${src.id}_$vodId",
      sources = sourceFlags,
      selectedSourceIndex = preferredIndex,
      episodes = sourceFlags[preferredIndex].episodes,
      viewerCount = 33,
    )
  }

  private fun buildCacheKey(sourceId: String, vodId: String): String = "maccms:$sourceId:$vodId"

  private fun isHttpUrl(input: String): Boolean =
    input.startsWith("http://", ignoreCase = true) || input.startsWith("https://", ignoreCase = true)

  private fun isDirectStreamUrl(url: String): Boolean =
    url.contains(".m3u8", ignoreCase = true) || url.contains(".mp4", ignoreCase = true)

  private fun buildLxParserUrl(targetUrl: String): String =
    "$LX_PARSER_PREFIX${URLEncoder.encode(targetUrl, "UTF-8")}"

  private fun matchScore(title: String, query: String): Int {
    val t = title.lowercase()
    val q = query.lowercase()
    return when {
      t == q -> 100
      t.startsWith(q) -> 80
      t.contains(q) -> 50
      else -> 10
    }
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

  suspend fun probeStreamPlayable(
    url: String,
    headers: Map<String, String> = emptyMap(),
  ): Boolean =
    withContext(Dispatchers.IO) {
      if (url.isBlank()) return@withContext false
      val probeClient =
        client
          .newBuilder()
          .connectTimeout(5, TimeUnit.SECONDS)
          .readTimeout(5, TimeUnit.SECONDS)
          .build()
      runCatching {
        val reqBuilder =
          Request.Builder()
            .url(url)
            .header("User-Agent", headers["User-Agent"] ?: MOBILE_UA)
            .header("Range", "bytes=0-1024")
        headers.forEach { (k, v) ->
          if (k.isNotBlank() && v.isNotBlank() && !k.equals("User-Agent", ignoreCase = true)) {
            reqBuilder.header(k, v)
          }
        }
        probeClient.newCall(reqBuilder.build()).execute().use { response ->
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

  suspend fun fetchPageTitleFromUrl(targetUrl: String): String? =
    withContext(Dispatchers.IO) {
      val trimmed = targetUrl.trim()
      if (!isHttpUrl(trimmed)) return@withContext null
      // Skip bare homepages / search pages (no drama title on them)
      val lower = trimmed.lowercase()
      val pathOnly = lower.substringAfter("://").substringAfter("/", "").substringBefore('?')
      if (pathOnly.isBlank() || lower.contains("/search") || lower.contains("/so/")) {
        return@withContext null
      }
      val metaClient =
        client
          .newBuilder()
          .connectTimeout(5, TimeUnit.SECONDS)
          .readTimeout(5, TimeUnit.SECONDS)
          .build()
      runCatching {
        val req =
          Request.Builder()
            .url(trimmed)
            .header("User-Agent", MOBILE_UA)
            .build()
        metaClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return@use null
          val html =
            resp.body?.source()?.let { src ->
              src.request(40_960)
              val bytes = src.buffer.size.coerceAtMost(40_960L)
              src.buffer.readUtf8(bytes)
            }.orEmpty()
          val ogMatch =
            Regex(
              "<meta[^>]+(?:property|name)=[\"'](?:og:title|twitter:title)[\"'][^>]+content=[\"']([^\"']+)[\"']",
              RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)
          val ogMatchAlt =
            Regex(
              "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"'](?:og:title|twitter:title)[\"']",
              RegexOption.IGNORE_CASE,
            ).find(html)?.groupValues?.getOrNull(1)
          val titleMatch =
            Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
              .find(html)?.groupValues?.getOrNull(1)
          listOfNotNull(ogMatch, ogMatchAlt, titleMatch)
            .map { cleanTitle(it) }
            .firstOrNull { it.isNotBlank() }
        }
      }.getOrNull()
    }

  companion object {
    const val LX_PARSER_PREFIX = "https://jx.lxyy.club/index.php?url="
    private const val MOBILE_UA =
      "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"
  }
}
