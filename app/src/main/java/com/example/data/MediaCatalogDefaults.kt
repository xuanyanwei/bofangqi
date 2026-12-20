package com.example.data

import com.example.model.DanmakuItem
import com.example.model.DanmakuMode
import com.example.model.DanmakuSize
import com.example.model.EpisodeItem
import com.example.model.ParsingLine
import com.example.model.SourceFlag
import com.example.model.VideoMedia
import java.net.URLEncoder

object MediaCatalogDefaults {

  val defaultLines: List<ParsingLine> =
    listOf(
      ParsingLine("auto", "自动", "智能", "自动匹配最快可用线路与原生HLS直连"),
      ParsingLine("lx", "LX解析", "新", "使用 jx.lxyy.club 多线路解析播放器（支持腾讯/爱奇艺/优酷等链接）"),
      ParsingLine("0", "全能合线路", "推荐", "默认综合解析线路，优先HLS高清直连"),
      ParsingLine("1", "1毛驴线路", "线路1", "备用解析线路 1"),
      ParsingLine("2", "2HLS线路", "线路2", "HLS 专用分片加速线路"),
      ParsingLine("3", "3飞速线路", "线路3", "飞速资源高速通道"),
      ParsingLine("4", "4playerjy线路", "线路4", "PlayerJY 兼容解析通道"),
      ParsingLine("5", "5一品线路", "线路5", "一品多节点线路"),
      ParsingLine("6", "6M1907线路", "线路6", "M1907 影视解析线路"),
      ParsingLine("7", "7七哥九线路", "线路7", "七哥九高清备用线路"),
      ParsingLine("8", "8九一八线路", "线路8", "九一八多源解析线路"),
      ParsingLine("9", "9红玫瑰线路", "线路9", "红玫瑰稳定线路"),
      ParsingLine("10", "10小鱼线路", "线路10", "小鱼轻量化解析线路"),
    )

  val defaultBlockedWords: List<String> =
    listOf("色", "操", "妈", "逼", "滚", "网址", "AV", "黄片", "网站", "广告", "会", "关注", "wx", "微信", "qq", "QQ")

  fun createEmptyMedia(): VideoMedia =
    VideoMedia(
      id = "",
      title = "暂无播放",
      pageUrl = "",
      danmakuId = "",
      sources = emptyList(),
      selectedSourceIndex = 0,
      episodes = emptyList(),
      viewerCount = 0,
    )

  fun initialDanmakuForEpisode(danmakuId: String, episodeIndex: Int): List<DanmakuItem> =
    emptyList()

  val videoPlatforms: List<com.example.model.VideoPlatform> =
    listOf(
      com.example.model.VideoPlatform(
        id = "qq",
        name = "腾讯视频",
        desc = "电视剧 · 电影 · 综艺",
        urlPrefix = "https://v.qq.com/x/search/?q=",
        colorArgb = 0xFF006EFF,
      ),
      com.example.model.VideoPlatform(
        id = "iqiyi",
        name = "爱奇艺",
        desc = "电视剧 · 独播剧集",
        urlPrefix = "https://so.iqiyi.com/so/q_",
        colorArgb = 0xFF00AA3C,
      ),
      com.example.model.VideoPlatform(
        id = "youku",
        name = "优酷",
        desc = "电视剧 · 电影 · 动漫",
        urlPrefix = "https://so.youku.com/search_video/q_",
        colorArgb = 0xFF14A0DC,
      ),
      com.example.model.VideoPlatform(
        id = "bilibili",
        name = "B站",
        desc = "番剧 · 影视 · 纪录片",
        urlPrefix = "https://search.bilibili.com/all?keyword=",
        colorArgb = 0xFFFB7299,
      ),
      com.example.model.VideoPlatform(
        id = "mgtv",
        name = "芒果TV",
        desc = "综艺 · 电视剧",
        urlPrefix = "https://so.mgtv.com/so/k-",
        colorArgb = 0xFFFF8C00,
      ),
      com.example.model.VideoPlatform(
        id = "cctv",
        name = "央视网",
        desc = "CCTV 节目 · 经典剧集",
        urlPrefix = "https://search.cctv.com/search.php?qtext=",
        colorArgb = 0xFFC82828,
      ),
    )

  val hotSearchSuggestions: List<String> =
    listOf("我是刑警", "大唐狄公案", "琅琊榜", "庆余年")
}
