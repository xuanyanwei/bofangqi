package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DanmakuItem
import com.example.model.DanmakuMode
import com.example.model.DanmakuSize
import com.example.model.EpisodeItem
import com.example.model.LastPlaybackSession
import com.example.model.PlayerSettings
import com.example.model.SourceFlag
import com.example.model.VideoFillMode
import com.example.model.VideoMedia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cinemaDataStore: DataStore<Preferences> by preferencesDataStore(name = "cinema_prefs")

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val SPEED = floatPreferencesKey("speed")
    val LOOP = booleanPreferencesKey("is_loop")
    val SKIP_INTRO_ENABLED = booleanPreferencesKey("skip_intro_enabled")
    val SKIP_INTRO_SEC = intPreferencesKey("skip_intro_sec")
    val SKIP_OUTRO_ENABLED = booleanPreferencesKey("skip_outro_enabled")
    val SKIP_OUTRO_SEC = intPreferencesKey("skip_outro_sec")
    val DANMAKU_ENABLED = booleanPreferencesKey("danmaku_enabled")
    val DANMAKU_OPACITY = floatPreferencesKey("danmaku_opacity")
    val DANMAKU_UNLIMITED = booleanPreferencesKey("danmaku_unlimited")
    val COMPOSE_MODE = stringPreferencesKey("compose_mode")
    val COMPOSE_SIZE = stringPreferencesKey("compose_size")
    val COMPOSE_COLOR = longPreferencesKey("compose_color")
    val USE_WEB_PARSER = booleanPreferencesKey("use_web_parser")
    val SELECTED_LINE_ID = stringPreferencesKey("selected_line_id")
    val FULLSCREEN_FILL_MODE = stringPreferencesKey("fullscreen_fill_mode")
    val FLOATING_WINDOW_WIDTH_DP = floatPreferencesKey("floating_window_width_dp")
    val BLOCKED_WORDS = stringSetPreferencesKey("blocked_words")
    val SEARCH_HISTORY = stringPreferencesKey("search_history_json")
    val LAST_SESSION_JSON = stringPreferencesKey("last_session_json")
  }

  val settingsFlow: Flow<PlayerSettings> =
    context.cinemaDataStore.data.map { prefs ->
      PlayerSettings(
        speed = prefs[Keys.SPEED] ?: 1.0f,
        isLoop = prefs[Keys.LOOP] ?: false,
        skipIntroEnabled = prefs[Keys.SKIP_INTRO_ENABLED] ?: false,
        skipIntroSec = prefs[Keys.SKIP_INTRO_SEC] ?: 90,
        skipOutroEnabled = prefs[Keys.SKIP_OUTRO_ENABLED] ?: false,
        skipOutroSec = prefs[Keys.SKIP_OUTRO_SEC] ?: 120,
        danmakuEnabled = prefs[Keys.DANMAKU_ENABLED] ?: false,
        danmakuOpacity = prefs[Keys.DANMAKU_OPACITY] ?: 1.0f,
        danmakuUnlimited = prefs[Keys.DANMAKU_UNLIMITED] ?: false,
        composeMode =
          runCatching { DanmakuMode.valueOf(prefs[Keys.COMPOSE_MODE] ?: "") }
            .getOrDefault(DanmakuMode.SCROLL),
        composeSize =
          runCatching { DanmakuSize.valueOf(prefs[Keys.COMPOSE_SIZE] ?: "") }
            .getOrDefault(DanmakuSize.STANDARD),
        composeColorArgb = prefs[Keys.COMPOSE_COLOR] ?: 0xFFFFFFFF,
        useWebParser = prefs[Keys.USE_WEB_PARSER] ?: false,
        selectedLineId = prefs[Keys.SELECTED_LINE_ID] ?: "0",
        fullscreenFillMode =
          runCatching { VideoFillMode.valueOf(prefs[Keys.FULLSCREEN_FILL_MODE] ?: "") }
            .getOrDefault(VideoFillMode.ZOOM),
        floatingWindowWidthDp = (prefs[Keys.FLOATING_WINDOW_WIDTH_DP] ?: 240f).coerceIn(200f, 600f),
      )
    }

  val blockedWordsFlow: Flow<List<String>> =
    context.cinemaDataStore.data.map { prefs ->
      prefs[Keys.BLOCKED_WORDS]?.toList()?.sorted() ?: MediaCatalogDefaults.defaultBlockedWords
    }

  val searchHistoryFlow: Flow<List<String>> =
    context.cinemaDataStore.data.map { prefs ->
      val raw = prefs[Keys.SEARCH_HISTORY] ?: "[]"
      runCatching {
        val arr = JSONArray(raw)
        buildList {
          for (i in 0 until arr.length()) {
            add(arr.getString(i))
          }
        }
      }.getOrDefault(emptyList())
    }

  suspend fun saveSettings(settings: PlayerSettings) {
    context.cinemaDataStore.edit { prefs ->
      prefs[Keys.SPEED] = settings.speed
      prefs[Keys.LOOP] = settings.isLoop
      prefs[Keys.SKIP_INTRO_ENABLED] = settings.skipIntroEnabled
      prefs[Keys.SKIP_INTRO_SEC] = settings.skipIntroSec
      prefs[Keys.SKIP_OUTRO_ENABLED] = settings.skipOutroEnabled
      prefs[Keys.SKIP_OUTRO_SEC] = settings.skipOutroSec
      prefs[Keys.DANMAKU_ENABLED] = settings.danmakuEnabled
      prefs[Keys.DANMAKU_OPACITY] = settings.danmakuOpacity
      prefs[Keys.DANMAKU_UNLIMITED] = settings.danmakuUnlimited
      prefs[Keys.COMPOSE_MODE] = settings.composeMode.name
      prefs[Keys.COMPOSE_SIZE] = settings.composeSize.name
      prefs[Keys.COMPOSE_COLOR] = settings.composeColorArgb
      prefs[Keys.USE_WEB_PARSER] = settings.useWebParser
      prefs[Keys.SELECTED_LINE_ID] = settings.selectedLineId
      prefs[Keys.FULLSCREEN_FILL_MODE] = settings.fullscreenFillMode.name
      prefs[Keys.FLOATING_WINDOW_WIDTH_DP] = settings.floatingWindowWidthDp.coerceIn(200f, 600f)
    }
  }

  suspend fun saveEpisodeProgress(videoId: String, episodeIndex: Int, positionMs: Long) {
    val key = longPreferencesKey("mem_${videoId}_$episodeIndex")
    context.cinemaDataStore.edit { prefs -> prefs[key] = positionMs }
  }

  suspend fun getEpisodeProgress(videoId: String, episodeIndex: Int): Long {
    val key = longPreferencesKey("mem_${videoId}_$episodeIndex")
    val prefs = context.cinemaDataStore.data.first()
    return prefs[key] ?: 0L
  }

  suspend fun getAllEpisodeProgress(videoId: String, episodeCount: Int): Map<Int, Long> {
    val prefs = context.cinemaDataStore.data.first()
    return buildMap {
      for (i in 0 until episodeCount) {
        val value = prefs[longPreferencesKey("mem_${videoId}_$i")] ?: 0L
        if (value > 0L) put(i, value)
      }
    }
  }

  suspend fun saveUserDanmaku(danmakuId: String, episodeIndex: Int, items: List<DanmakuItem>) {
    val key = stringPreferencesKey("dm_${danmakuId}_$episodeIndex")
    val arr = JSONArray()
    items.forEach { item ->
      val obj =
        JSONObject().apply {
          put("id", item.id)
          put("text", item.text)
          put("timeMs", item.timeMs)
          put("colorArgb", item.colorArgb)
          put("mode", item.mode.name)
          put("size", item.size.name)
          put("sentAt", item.sentAt)
          put("isSelf", item.isSelf)
        }
      arr.put(obj)
    }
    context.cinemaDataStore.edit { prefs -> prefs[key] = arr.toString() }
  }

  suspend fun loadUserDanmaku(danmakuId: String, episodeIndex: Int): List<DanmakuItem> {
    val key = stringPreferencesKey("dm_${danmakuId}_$episodeIndex")
    val raw = context.cinemaDataStore.data.first()[key] ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          add(
            DanmakuItem(
              id = obj.getString("id"),
              text = obj.getString("text"),
              timeMs = obj.getLong("timeMs"),
              colorArgb = obj.getLong("colorArgb"),
              mode =
                runCatching { DanmakuMode.valueOf(obj.getString("mode")) }
                  .getOrDefault(DanmakuMode.SCROLL),
              size =
                runCatching { DanmakuSize.valueOf(obj.getString("size")) }
                  .getOrDefault(DanmakuSize.STANDARD),
              sentAt = obj.optString("sentAt", "刚刚"),
              isSelf = obj.optBoolean("isSelf", false),
            )
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  suspend fun saveBlockedWords(words: List<String>) {
    context.cinemaDataStore.edit { prefs -> prefs[Keys.BLOCKED_WORDS] = words.toSet() }
  }

  suspend fun addSearchHistory(query: String) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return
    context.cinemaDataStore.edit { prefs ->
      val current =
        runCatching {
          val arr = JSONArray(prefs[Keys.SEARCH_HISTORY] ?: "[]")
          buildList {
            for (i in 0 until arr.length()) add(arr.getString(i))
          }
        }.getOrDefault(emptyList())
      val updated = (listOf(trimmed) + current.filter { it != trimmed }).take(10)
      prefs[Keys.SEARCH_HISTORY] = JSONArray(updated).toString()
    }
  }

  suspend fun clearSearchHistory() {
    context.cinemaDataStore.edit { prefs -> prefs.remove(Keys.SEARCH_HISTORY) }
  }

  suspend fun saveLastPlaybackSession(media: VideoMedia, episodeIndex: Int) {
    if (media.id.isBlank() || media.episodes.isEmpty()) return
    val root =
      JSONObject().apply {
        put("episodeIndex", episodeIndex)
        put("id", media.id)
        put("title", media.title)
        put("pageUrl", media.pageUrl)
        put("danmakuId", media.danmakuId)
        put("selectedSourceIndex", media.selectedSourceIndex)
        put("viewerCount", media.viewerCount)
        put(
          "sources",
          JSONArray().apply {
            media.sources.forEach { src ->
              put(
                JSONObject().apply {
                  put("id", src.id)
                  put("name", src.name)
                  put("episodes", episodesToJson(src.episodes))
                }
              )
            }
          },
        )
        put("episodes", episodesToJson(media.episodes))
      }
    context.cinemaDataStore.edit { prefs -> prefs[Keys.LAST_SESSION_JSON] = root.toString() }
  }

  suspend fun loadLastPlaybackSession(): LastPlaybackSession? {
    val raw = context.cinemaDataStore.data.first()[Keys.LAST_SESSION_JSON] ?: return null
    return runCatching {
      val root = JSONObject(raw)
      if (root.optString("id") == "index30639") return null
      val episodes = jsonToEpisodes(root.getJSONArray("episodes"))
      if (episodes.isEmpty()) return null
      val sourcesArr = root.optJSONArray("sources")
      val sources =
        if (sourcesArr != null && sourcesArr.length() > 0) {
          buildList {
            for (i in 0 until sourcesArr.length()) {
              val sObj = sourcesArr.getJSONObject(i)
              val srcEps =
                sObj.optJSONArray("episodes")?.let { jsonToEpisodes(it) } ?: emptyList()
              add(
                SourceFlag(
                  id = sObj.getString("id"),
                  name = sObj.getString("name"),
                  episodes = srcEps,
                )
              )
            }
          }
        } else {
          listOf(SourceFlag("default", "默认源"))
        }
      val epIndex = root.optInt("episodeIndex", 0).coerceIn(0, episodes.lastIndex)
      val selSourceIdx =
        root.optInt("selectedSourceIndex", 0).coerceIn(0, sources.lastIndex)
      val media =
        VideoMedia(
          id = root.getString("id"),
          title = root.getString("title"),
          pageUrl = root.optString("pageUrl", ""),
          danmakuId = root.optString("danmakuId", root.getString("id")),
          sources = sources,
          selectedSourceIndex = selSourceIdx,
          episodes = episodes,
          viewerCount = root.optInt("viewerCount", 33),
        )
      LastPlaybackSession(media = media, episodeIndex = epIndex)
    }.getOrNull()
  }

  private fun episodesToJson(episodes: List<EpisodeItem>): JSONArray {
    return JSONArray().apply {
      episodes.forEach { ep ->
        put(
          JSONObject().apply {
            put("index", ep.index)
            put("title", ep.title)
            put("streamUrl", ep.streamUrl)
            put("webPlayUrl", ep.webPlayUrl)
          }
        )
      }
    }
  }

  private fun jsonToEpisodes(arr: JSONArray): List<EpisodeItem> {
    return buildList {
      for (i in 0 until arr.length()) {
        val obj = arr.getJSONObject(i)
        val rawWeb = obj.optString("webPlayUrl", "")
        val cleanedWeb = if (rawWeb.contains("jiexi.site", ignoreCase = true)) "" else rawWeb
        add(
          EpisodeItem(
            index = obj.optInt("index", i),
            title = obj.optString("title", "第${(i + 1).toString().padStart(2, '0')}集"),
            streamUrl = obj.optString("streamUrl", ""),
            webPlayUrl = cleanedWeb,
          )
        )
      }
    }
  }
}
