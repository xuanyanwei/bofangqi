package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CinemaCyan

@Composable
fun FloatingPlayerPlaceholderCard(
  title: String,
  episodeTitle: String,
  onRestore: () -> Unit,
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
        text = stringResource(R.string.floating_window_overlay_running),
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
    }
  }
}
