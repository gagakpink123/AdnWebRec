package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class NeobrutalPalette(
  val cream: Color = NeoCream,
  val white: Color = NeoWhite,
  val black: Color = NeoBlack,
  val mutedInk: Color = NeoMutedInk,
  val yellow: Color = NeoYellow,
  val red: Color = NeoRed,
  val mint: Color = NeoMint,
  val disabledBg: Color = NeoDisabledBg,
  val scrim: Color = NeoScrim
)

val LocalNeobrutalPalette = staticCompositionLocalOf { NeobrutalPalette() }

private val NeobrutalColorScheme =
  lightColorScheme(
    primary = NeoYellow,
    onPrimary = NeoBlack,
    primaryContainer = NeoYellow,
    onPrimaryContainer = NeoBlack,
    secondary = NeoMint,
    onSecondary = NeoBlack,
    secondaryContainer = NeoWhite,
    onSecondaryContainer = NeoBlack,
    tertiary = NeoRed,
    onTertiary = NeoWhite,
    background = NeoCream,
    onBackground = NeoBlack,
    surface = NeoCream,
    onSurface = NeoBlack,
    surfaceVariant = NeoWhite,
    onSurfaceVariant = NeoMutedInk,
    outline = NeoBlack,
    error = NeoRed,
    onError = NeoWhite
  )

@Composable
fun MyApplicationTheme(
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(LocalNeobrutalPalette provides NeobrutalPalette()) {
    MaterialTheme(
      colorScheme = NeobrutalColorScheme,
      typography = Typography,
      content = content
    )
  }
}
