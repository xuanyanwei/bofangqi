package com.example.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DanmakuItem
import com.example.model.DanmakuMode
import kotlin.math.roundToInt

private const val SCROLL_DURATION_MS = 7_500L
private const val PINNED_DURATION_MS = 4_000L

@Composable
fun DanmakuOverlay(
  danmakuList: List<DanmakuItem>,
  currentPositionMs: Long,
  isPlaying: Boolean,
  enabled: Boolean,
  opacity: Float,
  unlimited: Boolean,
  playbackSpeed: Float,
  modifier: Modifier = Modifier,
) {
  if (!enabled || danmakuList.isEmpty()) return

  // Smooth 60fps local clock interpolated between ViewModel 250ms updates
  var smoothPosMs by remember { mutableLongStateOf(currentPositionMs) }
  LaunchedEffect(currentPositionMs) { smoothPosMs = currentPositionMs }

  LaunchedEffect(isPlaying, playbackSpeed) {
    if (!isPlaying) return@LaunchedEffect
    var lastFrame = withFrameMillis { it }
    while (true) {
      val now = withFrameMillis { it }
      val delta = ((now - lastFrame) * playbackSpeed).toLong().coerceIn(0L, 100L)
      lastFrame = now
      smoothPosMs += delta
    }
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize().clipToBounds().alpha(opacity.coerceIn(0.1f, 1.0f))
  ) {
    val density = LocalDensity.current
    val widthPx = with(density) { maxWidth.toPx() }
    val heightPx = with(density) { maxHeight.toPx() }
    val laneHeightPx = with(density) { 26.dp.toPx() }
    val totalLanes = ((heightPx * 0.78f) / laneHeightPx).toInt().coerceAtLeast(3)

    // Precompute deterministic lane assignment for scrolling danmaku to prevent lane-jumping
    val scrollItems =
      remember(danmakuList, unlimited, totalLanes) {
        val scrollOnly = danmakuList.filter { it.mode == DanmakuMode.SCROLL }
        val laneFreeAt = LongArray(totalLanes) { Long.MIN_VALUE }
        buildList {
          scrollOnly.forEachIndexed { idx, item ->
            val preferred =
              (0 until totalLanes).firstOrNull { lane -> laneFreeAt[lane] <= item.timeMs }
            val lane =
              when {
                preferred != null -> preferred
                unlimited -> idx % totalLanes
                else -> -1
              }
            if (lane >= 0) {
              laneFreeAt[lane] = item.timeMs + 1_900L
              add(item to lane)
            }
          }
        }
      }

    // Active scrolling items
    val activeScroll =
      scrollItems.filter { (item, _) ->
        smoothPosMs in item.timeMs..(item.timeMs + SCROLL_DURATION_MS)
      }

    // Active top & bottom pinned items
    val activeTop =
      danmakuList
        .filter {
          it.mode == DanmakuMode.TOP &&
            smoothPosMs in it.timeMs..(it.timeMs + PINNED_DURATION_MS)
        }
        .take(if (unlimited) 8 else 3)

    val activeBottom =
      danmakuList
        .filter {
          it.mode == DanmakuMode.BOTTOM &&
            smoothPosMs in it.timeMs..(it.timeMs + PINNED_DURATION_MS)
        }
        .take(if (unlimited) 8 else 3)

    // Render scrolling tracks
    activeScroll.forEach { (item, lane) ->
      val progress = (smoothPosMs - item.timeMs).toFloat() / SCROLL_DURATION_MS.toFloat()
      val estWidthPx = with(density) { (item.text.length * item.size.spSize * 1.1f + 32f).dp.toPx() }
      val xPx = widthPx - progress * (widthPx + estWidthPx)
      val yPx = laneHeightPx * 0.4f + lane * laneHeightPx

      Box(modifier = Modifier.offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }) {
        DanmakuTextPill(item = item)
      }
    }

    // Render top-pinned tracks
    activeTop.forEachIndexed { idx, item ->
      val yPx = laneHeightPx * 0.35f + idx * laneHeightPx
      Box(
        modifier =
          Modifier.align(Alignment.TopCenter).offset { IntOffset(0, yPx.roundToInt()) }
      ) {
        DanmakuTextPill(item = item)
      }
    }

    // Render bottom-pinned tracks
    activeBottom.forEachIndexed { idx, item ->
      val yPx = -(laneHeightPx * 1.4f + idx * laneHeightPx)
      Box(
        modifier =
          Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, yPx.roundToInt()) }
      ) {
        DanmakuTextPill(item = item)
      }
    }
  }
}

@Composable
private fun DanmakuTextPill(item: DanmakuItem) {
  val textColor = Color(item.colorArgb)
  val borderMod =
    if (item.isSelf) {
      Modifier.border(1.dp, Color(0xFF00A1D6), RoundedCornerShape(6.dp))
        .padding(horizontal = 6.dp, vertical = 1.dp)
    } else {
      Modifier
    }
  Text(
    text = item.text,
    maxLines = 1,
    softWrap = false,
    modifier = borderMod,
    style =
      TextStyle(
        color = textColor,
        fontSize = item.size.spSize.sp,
        fontWeight = FontWeight.Bold,
        shadow =
          Shadow(
            color = Color.Black.copy(alpha = 0.92f),
            offset = Offset(1.5f, 1.5f),
            blurRadius = 3.5f,
          ),
      ),
  )
}
