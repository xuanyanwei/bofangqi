package com.example.model

enum class DanmakuMode(val label: String, val value: String) {
  TOP("顶部", "top"),
  SCROLL("滚动", "right"),
  BOTTOM("底部", "bottom"),
}

enum class DanmakuSize(val label: String, val spSize: Float) {
  XLARGE("超大", 24f),
  LARGE("较大", 20f),
  STANDARD("标准", 16f),
  SMALL("较小", 13f),
}

val DanmakuPresetColors: List<Long> =
  listOf(
    0xFFFE0302,
    0xFFFF7204,
    0xFFFFAA02,
    0xFFFFD302,
    0xFFFFFF00,
    0xFFA0EE00,
    0xFF00CD00,
    0xFF019899,
    0xFF4266BE,
    0xFF89D5FF,
    0xFFCC0273,
    0xFF222222,
    0xFF9B9B9B,
    0xFFFFFFFF,
  )

val PlaybackSpeedOptions: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

data class EpisodeItem(
  val index: Int,
  val title: String,
  val streamUrl: String,
  val webPlayUrl: String,
)

data class SourceFlag(
  val id: String,
  val name: String,
  val episodes: List<EpisodeItem> = emptyList(),
)

data class ParsingLine(
  val id: String,
  val name: String,
  val badge: String,
  val description: String,
)

data class VideoMedia(
  val id: String,
  val title: String,
  val pageUrl: String,
  val danmakuId: String,
  val sources: List<SourceFlag>,
  val selectedSourceIndex: Int = 0,
  val episodes: List<EpisodeItem>,
  val viewerCount: Int = 33,
)

data class DanmakuItem(
  val id: String,
  val text: String,
  val timeMs: Long,
  val colorArgb: Long = 0xFFFFFFFF,
  val mode: DanmakuMode = DanmakuMode.SCROLL,
  val size: DanmakuSize = DanmakuSize.STANDARD,
  val sentAt: String = "刚刚",
  val isSelf: Boolean = false,
)

enum class VideoFillMode(
  val label: String,
  val webObjectFit: String,
) {
  FIT("适应", "contain"),
  ZOOM("铺满", "cover"),
  FILL("拉伸", "fill");

  fun next(): VideoFillMode =
    when (this) {
      ZOOM -> FILL
      FILL -> FIT
      FIT -> ZOOM
    }
}

data class PlayerSettings(
  val speed: Float = 1.0f,
  val isLoop: Boolean = false,
  val skipIntroEnabled: Boolean = false,
  val skipIntroSec: Int = 90,
  val skipOutroEnabled: Boolean = false,
  val skipOutroSec: Int = 120,
  val danmakuEnabled: Boolean = false,
  val danmakuOpacity: Float = 1.0f,
  val danmakuUnlimited: Boolean = false,
  val composeMode: DanmakuMode = DanmakuMode.SCROLL,
  val composeSize: DanmakuSize = DanmakuSize.STANDARD,
  val composeColorArgb: Long = 0xFFFFFFFF,
  val useWebParser: Boolean = false,
  val selectedLineId: String = "0",
  val fullscreenFillMode: VideoFillMode = VideoFillMode.ZOOM,
  val floatingWindowWidthDp: Float = 240f,
)

data class VideoTechnicalStats(
  val playerVersion: String = "Media3 ExoPlayer 1.5.1",
  val fps: Float = 25.0f,
  val videoType: String = "HLS (M3U8)",
  val videoUrl: String = "",
  val resolution: String = "自动探测中",
  val durationMs: Long = 0L,
)

data class SearchResultItem(
  val title: String,
  val pageUrl: String,
  val sourceLabel: String = "解析站",
  val subtitle: String = "",
  val vodId: String = "",
  val flagIndex: String = "0",
)

data class LastPlaybackSession(
  val media: VideoMedia,
  val episodeIndex: Int,
)

data class VideoPlatform(
  val id: String,
  val name: String,
  val desc: String,
  val urlPrefix: String,
  val colorArgb: Long,
)
