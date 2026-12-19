package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CinemaCyan

@Composable
fun FloatingPlayerPlaceholderCard(
  title: String,
  episodeTitle: String,
  isOverlayRunning: Boolean = false,
  onRestore: () -> Unit,
  onOpenSystemOverlay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier =
      modifier
        .clickable { onRestore() }
        .testTag("floating_player_placeholder"),
    color = Color(0xFF0E131D),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(16.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = Icons.Default.PictureInPictureAlt,
        contentDescription = null,
        tint = CinemaCyan,
        modifier = Modifier.size(30.dp),
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text =
          stringResource(
            if (isOverlayRunning) R.string.floating_window_overlay_running
            else R.string.floating_window_active
          ),
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = "【$title】 $episodeTitle",
        color = Color.White.copy(alpha = 0.65f),
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
      )
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
          onClick = onRestore,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = CinemaCyan.copy(alpha = 0.2f),
              contentColor = CinemaCyan,
            ),
          modifier = Modifier.testTag("btn_placeholder_restore"),
        ) {
          Icon(Icons.Default.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.size(6.dp))
          Text(stringResource(R.string.floating_window_restore))
        }
        if (!isOverlayRunning) {
          FilledTonalButton(
            onClick = onOpenSystemOverlay,
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = Color.White.copy(alpha = 0.12f),
                contentColor = Color.White,
              ),
            modifier = Modifier.testTag("btn_placeholder_system_overlay"),
          ) {
            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(R.string.floating_window_system_overlay))
          }
        }
      }
    }
  }
}

@Composable
fun FloatingPlayerTopBar(
  canShrink: Boolean,
  canExpand: Boolean,
  pipSupported: Boolean,
  onDragMove: (Float, Float) -> Unit,
  onShrink: () -> Unit,
  onExpand: () -> Unit,
  onOpenSystemOverlay: () -> Unit,
  onEnterSystemPip: () -> Unit,
  onRestore: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val latestOnDragMove by rememberUpdatedState(onDragMove)
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .height(48.dp)
        .background(Color(0xF2121824))
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            latestOnDragMove(dragAmount.x, dragAmount.y)
          }
        },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    IconButton(
      onClick = onShrink,
      enabled = canShrink,
      modifier = Modifier.size(48.dp).testTag("btn_floating_shrink"),
    ) {
      Icon(
        imageVector = Icons.Default.Remove,
        contentDescription = stringResource(R.string.floating_window_shrink),
        tint = if (canShrink) Color.White else Color.White.copy(alpha = 0.35f),
        modifier = Modifier.size(20.dp),
      )
    }

    IconButton(
      onClick = onExpand,
      enabled = canExpand,
      modifier = Modifier.size(48.dp).testTag("btn_floating_expand"),
    ) {
      Icon(
        imageVector = Icons.Default.Add,
        contentDescription = stringResource(R.string.floating_window_expand),
        tint = if (canExpand) Color.White else Color.White.copy(alpha = 0.35f),
        modifier = Modifier.size(20.dp),
      )
    }

    IconButton(
      onClick = onOpenSystemOverlay,
      modifier = Modifier.size(48.dp).testTag("btn_floating_system_overlay"),
    ) {
      Icon(
        imageVector = Icons.Default.OpenInNew,
        contentDescription = stringResource(R.string.floating_window_system_overlay),
        tint = CinemaCyan,
        modifier = Modifier.size(18.dp),
      )
    }

    if (pipSupported) {
      IconButton(
        onClick = onEnterSystemPip,
        modifier = Modifier.size(48.dp).testTag("btn_floating_system_pip"),
      ) {
        Icon(
          imageVector = Icons.Default.PictureInPictureAlt,
          contentDescription = stringResource(R.string.floating_window_system_pip),
          tint = Color.White,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    IconButton(
      onClick = onRestore,
      modifier = Modifier.size(48.dp).testTag("btn_floating_restore"),
    ) {
      Icon(
        imageVector = Icons.Default.OpenInFull,
        contentDescription = stringResource(R.string.floating_window_restore),
        tint = Color.White,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
fun FloatingResizeCornerHandle(
  onResizeDrag: (Float, Float) -> Unit,
  onResizeEnd: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val desc = stringResource(R.string.floating_window_resize_handle)
  val latestOnResizeDrag by rememberUpdatedState(onResizeDrag)
  val latestOnResizeEnd by rememberUpdatedState(onResizeEnd)
  Box(
    modifier =
      modifier
        .size(48.dp)
        .semantics { contentDescription = desc }
        .testTag("btn_floating_resize_handle")
        .pointerInput(Unit) {
          detectDragGestures(
            onDragEnd = { latestOnResizeEnd() },
            onDragCancel = { latestOnResizeEnd() },
            onDrag = { change, dragAmount ->
              change.consume()
              latestOnResizeDrag(dragAmount.x, dragAmount.y)
            },
          )
        },
    contentAlignment = Alignment.BottomEnd,
  ) {
    // Visual corner badge stays crisp and small inside the 48.dp touch target
    Box(
      modifier =
        Modifier.padding(4.dp)
          .size(22.dp)
          .background(Color(0x99000000), RoundedCornerShape(topStart = 8.dp, bottomEnd = 10.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.size(12.dp)) {
        val stroke = 2.dp.toPx()
        drawLine(
          color = CinemaCyan,
          start = Offset(size.width * 0.15f, size.height),
          end = Offset(size.width, size.height * 0.15f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = Color.White.copy(alpha = 0.9f),
          start = Offset(size.width * 0.55f, size.height),
          end = Offset(size.width, size.height * 0.55f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
      }
    }
  }
}
