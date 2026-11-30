package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val CinemaDarkColorScheme =
  darkColorScheme(
    primary = CinemaCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A3A54),
    onPrimaryContainer = CinemaCyanLight,
    secondary = DanmakuPink,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF4A182B),
    onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = CinemaBlue,
    onTertiary = Color.White,
    background = ObsidianBg,
    onBackground = CinemaOnDark,
    surface = CinemaSurface,
    onSurface = CinemaOnDark,
    surfaceVariant = CinemaSurfaceVariant,
    onSurfaceVariant = CinemaOnDarkMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CinemaSurface,
    surfaceContainer = CinemaSurfaceVariant,
    surfaceContainerHigh = CinemaSurfaceHigh,
    outline = CinemaOutline,
    outlineVariant = Color(0xFF1F2838),
  )

private val CinemaLightColorScheme =
  lightColorScheme(
    primary = CinemaCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F1FF),
    onPrimaryContainer = Color(0xFF00354A),
    secondary = DanmakuPinkDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF3E001A),
    tertiary = CinemaBlue,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightOnText,
    surface = LightSurface,
    onSurface = LightOnText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnTextMuted,
    outline = LightOutline,
  )

val CinemaShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun CinemaPlayerTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> CinemaDarkColorScheme
      else -> CinemaLightColorScheme
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    shapes = CinemaShapes,
    content = content,
  )
}
