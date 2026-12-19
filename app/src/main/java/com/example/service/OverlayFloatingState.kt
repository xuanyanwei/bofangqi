package com.example.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OverlaySyncSnapshot(
  val positionMs: Long,
  val widthDp: Float,
  val wasPlaying: Boolean,
  val useWebParser: Boolean,
)

object OverlayFloatingState {
  private val _isRunning = MutableStateFlow(false)
  val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

  @Volatile
  var lastPositionMs: Long = 0L
    private set

  @Volatile
  var lastWidthDp: Float = 260f
    private set

  @Volatile
  var wasPlaying: Boolean = true
    private set

  @Volatile
  var lastUseWebParser: Boolean = false
    private set

  @Volatile
  private var pendingSync: Boolean = false

  fun markLaunching(widthDp: Float, positionMs: Long, useWebParser: Boolean) {
    lastWidthDp = widthDp
    lastPositionMs = positionMs
    wasPlaying = true
    lastUseWebParser = useWebParser
    pendingSync = false
    _isRunning.value = true
  }

  fun markStarted(widthDp: Float, positionMs: Long, useWebParser: Boolean) {
    lastWidthDp = widthDp
    lastPositionMs = positionMs
    wasPlaying = true
    lastUseWebParser = useWebParser
    pendingSync = false
    _isRunning.value = true
  }

  fun updateProgress(positionMs: Long, widthDp: Float, isPlaying: Boolean, useWebParser: Boolean) {
    if (positionMs > 0L) {
      lastPositionMs = positionMs
    }
    lastWidthDp = widthDp
    wasPlaying = isPlaying
    lastUseWebParser = useWebParser
  }

  fun markStopped(positionMs: Long, widthDp: Float, isPlaying: Boolean, useWebParser: Boolean) {
    if (positionMs > 0L) {
      lastPositionMs = positionMs
    }
    lastWidthDp = widthDp
    wasPlaying = isPlaying
    lastUseWebParser = useWebParser
    pendingSync = true
    _isRunning.value = false
  }

  fun consumePendingSync(): OverlaySyncSnapshot? {
    if (!pendingSync) return null
    pendingSync = false
    return OverlaySyncSnapshot(
      positionMs = lastPositionMs,
      widthDp = lastWidthDp,
      wasPlaying = wasPlaying,
      useWebParser = lastUseWebParser,
    )
  }
}
