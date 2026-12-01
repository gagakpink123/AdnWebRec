package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Draws a crisp 0-blur hard shadow offset by (shadowOffset, shadowOffset)
 * and renders a sharp-bordered Neobrutalist surface on top.
 */
@Composable
fun NeoBrutalContainer(
  modifier: Modifier = Modifier,
  backgroundColor: Color = LocalNeobrutalPalette.current.cream,
  borderColor: Color = LocalNeobrutalPalette.current.black,
  shadowColor: Color = LocalNeobrutalPalette.current.black,
  borderWidth: Dp = 2.5.dp,
  shadowOffset: Dp = 4.dp,
  cornerRadius: Dp = 4.dp,
  content: @Composable BoxScope.() -> Unit
) {
  val density = LocalDensity.current
  val shadowPx = with(density) { shadowOffset.toPx() }
  val radiusPx = with(density) { cornerRadius.toPx() }
  val shape: Shape = RoundedCornerShape(cornerRadius)

  Box(
    modifier =
      modifier
        .padding(end = shadowOffset, bottom = shadowOffset)
        .drawBehind {
          drawRoundRect(
            color = shadowColor,
            topLeft = Offset(shadowPx, shadowPx),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(radiusPx, radiusPx)
          )
        }
        .clip(shape)
        .background(backgroundColor, shape)
        .border(borderWidth, borderColor, shape),
    content = content
  )
}

/**
 * Neobrutalist tactile button whose hard shadow shortens cleanly on press.
 */
@Composable
fun NeoBrutalButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  backgroundColor: Color = LocalNeobrutalPalette.current.yellow,
  contentColor: Color = LocalNeobrutalPalette.current.black,
  borderWidth: Dp = 2.dp,
  shadowOffset: Dp = 4.dp,
  cornerRadius: Dp = 4.dp,
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  content: @Composable RowScope.() -> Unit
) {
  val palette = LocalNeobrutalPalette.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val density = LocalDensity.current
  val shadowPx = with(density) { shadowOffset.toPx() }
  val radiusPx = with(density) { cornerRadius.toPx() }
  val pressShiftPx =
    if (isPressed && enabled) with(density) { (shadowOffset - 1.dp).coerceAtLeast(1.dp).toPx() }
    else 0f

  val shape = RoundedCornerShape(cornerRadius)
  val fill = if (enabled) backgroundColor else palette.disabledBg
  val ink = if (enabled) contentColor else palette.mutedInk.copy(alpha = 0.55f)
  val borderInk = if (enabled) palette.black else palette.mutedInk.copy(alpha = 0.5f)

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .padding(end = shadowOffset, bottom = shadowOffset)
        .drawBehind {
          drawRoundRect(
            color = borderInk,
            topLeft = Offset(shadowPx, shadowPx),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(radiusPx, radiusPx)
          )
        }
  ) {
    Row(
      modifier =
        Modifier.offset { IntOffset(pressShiftPx.roundToInt(), pressShiftPx.roundToInt()) }
          .clip(shape)
          .background(fill, shape)
          .border(borderWidth, borderInk, shape)
          .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
          )
          .padding(contentPadding),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically
    ) {
      CompositionLocalProvider(LocalContentColor provides ink) {
        content()
      }
    }
  }
}

/**
 * Square Neobrutalist icon button with thick black border and press-shortening hard shadow.
 */
@Composable
fun NeoBrutalIconButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  backgroundColor: Color = LocalNeobrutalPalette.current.white,
  contentColor: Color = LocalNeobrutalPalette.current.black,
  buttonSize: Dp = 40.dp,
  borderWidth: Dp = 2.dp,
  shadowOffset: Dp = 3.dp,
  cornerRadius: Dp = 4.dp,
  content: @Composable BoxScope.() -> Unit
) {
  val palette = LocalNeobrutalPalette.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val density = LocalDensity.current
  val shadowPx = with(density) { shadowOffset.toPx() }
  val radiusPx = with(density) { cornerRadius.toPx() }
  val pressShiftPx =
    if (isPressed && enabled) with(density) { (shadowOffset - 1.dp).coerceAtLeast(1.dp).toPx() }
    else 0f

  val shape = RoundedCornerShape(cornerRadius)
  val fill = if (enabled) backgroundColor else palette.disabledBg
  val ink = if (enabled) contentColor else palette.mutedInk.copy(alpha = 0.45f)
  val borderInk = if (enabled) palette.black else palette.mutedInk.copy(alpha = 0.45f)

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .padding(end = shadowOffset, bottom = shadowOffset)
        .drawBehind {
          drawRoundRect(
            color = borderInk,
            topLeft = Offset(shadowPx, shadowPx),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(radiusPx, radiusPx)
          )
        }
  ) {
    Box(
      modifier =
        Modifier.offset { IntOffset(pressShiftPx.roundToInt(), pressShiftPx.roundToInt()) }
          .size(buttonSize)
          .clip(shape)
          .background(fill, shape)
          .border(borderWidth, borderInk, shape)
          .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
          ),
      contentAlignment = Alignment.Center
    ) {
      CompositionLocalProvider(LocalContentColor provides ink) {
        content()
      }
    }
  }
}

/**
 * Blocky Neobrutalist toggle switch with crisp black border.
 */
@Composable
fun NeoBrutalSwitch(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalNeobrutalPalette.current
  val trackShape = RoundedCornerShape(4.dp)
  val trackBg = if (checked) palette.mint else palette.white

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .width(56.dp)
        .height(32.dp)
        .clip(trackShape)
        .background(trackBg, trackShape)
        .border(2.5.dp, palette.black, trackShape)
        .clickable(role = Role.Switch) { onCheckedChange(!checked) }
        .padding(3.dp)
  ) {
    Box(
      modifier =
        Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
          .size(22.dp)
          .background(palette.black, RoundedCornerShape(2.dp))
    )
  }
}
