package com.example.ui.floating

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaStoreRepository
import com.example.service.RecordingStatus
import com.example.ui.theme.LocalNeobrutalPalette
import com.example.ui.theme.NeoBrutalButton
import com.example.ui.theme.NeoBrutalContainer
import com.example.ui.theme.NeoBrutalIconButton
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun FloatingControlMenu(
  recordingStatus: RecordingStatus,
  elapsedSeconds: Long,
  isFullscreen: Boolean,
  onStartRecClick: () -> Unit,
  onSettingsClick: () -> Unit,
  onFullscreenToggleClick: () -> Unit,
  onPauseResumeClick: () -> Unit,
  onStopClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
  val palette = LocalNeobrutalPalette.current

  var isIdleExpanded by remember { mutableStateOf(false) }
  var ghostMenuVisible by remember { mutableStateOf(false) }
  var interactionTick by remember { mutableIntStateOf(0) }

  var widgetSize by remember { mutableStateOf(IntSize.Zero) }
  var hasInitializedPosition by remember { mutableStateOf(false) }
  var offsetX by remember { mutableFloatStateOf(0f) }
  var offsetY by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(recordingStatus) {
    when (recordingStatus) {
      RecordingStatus.IDLE -> {
        ghostMenuVisible = false
      }
      RecordingStatus.RECORDING -> {
        isIdleExpanded = false
        ghostMenuVisible = false
      }
      RecordingStatus.PAUSED -> {
        isIdleExpanded = false
        ghostMenuVisible = true
      }
    }
  }

  LaunchedEffect(recordingStatus, ghostMenuVisible, interactionTick) {
    if (recordingStatus == RecordingStatus.RECORDING && ghostMenuVisible) {
      delay(3000L)
      ghostMenuVisible = false
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val maxWidthPx = with(density) { maxWidth.toPx() }
    val maxHeightPx = with(density) { maxHeight.toPx() }

    val edgeMarginPx = with(density) { 12.dp.toPx() }
    val minX = with(density) { safeInsets.calculateLeftPadding(layoutDirection).toPx() } + edgeMarginPx
    val minY =
      with(density) { safeInsets.calculateTopPadding().toPx() } +
        edgeMarginPx +
        with(density) { 96.dp.toPx() }
    val maxSafeX =
      (maxWidthPx - with(density) { safeInsets.calculateRightPadding(layoutDirection).toPx() } - edgeMarginPx - widgetSize.width)
        .coerceAtLeast(minX)
    val maxSafeY =
      (maxHeightPx - with(density) { safeInsets.calculateBottomPadding().toPx() } - edgeMarginPx - widgetSize.height)
        .coerceAtLeast(minY)

    LaunchedEffect(maxWidthPx, maxHeightPx, widgetSize) {
      if (widgetSize != IntSize.Zero) {
        if (!hasInitializedPosition) {
          offsetX = maxSafeX
          offsetY = (maxSafeY * 0.78f).coerceIn(minY, maxSafeY)
          hasInitializedPosition = true
        } else {
          offsetX = offsetX.coerceIn(minX, maxSafeX)
          offsetY = offsetY.coerceIn(minY, maxSafeY)
        }
      }
    }

    LaunchedEffect(recordingStatus, ghostMenuVisible) {
      if (recordingStatus == RecordingStatus.RECORDING && !ghostMenuVisible && widgetSize != IntSize.Zero) {
        val midX = (minX + maxSafeX) / 2f
        offsetX = if (offsetX <= midX) minX else maxSafeX
      }
    }

    val isGhostStealthDot = recordingStatus == RecordingStatus.RECORDING && !ghostMenuVisible
    val containerAlpha = if (isGhostStealthDot) 0.03f else 1f

    Box(
      modifier =
        Modifier.offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
          .onSizeChanged { newSize ->
            widgetSize = newSize
            if (hasInitializedPosition) {
              val newMaxX =
                (maxWidthPx - with(density) { safeInsets.calculateRightPadding(layoutDirection).toPx() } - edgeMarginPx - newSize.width)
                  .coerceAtLeast(minX)
              val newMaxY =
                (maxHeightPx - with(density) { safeInsets.calculateBottomPadding().toPx() } - edgeMarginPx - newSize.height)
                  .coerceAtLeast(minY)
              offsetX = offsetX.coerceIn(minX, newMaxX)
              offsetY = offsetY.coerceIn(minY, newMaxY)
            }
          }
          .pointerInput(maxWidthPx, maxHeightPx, widgetSize) {
            detectDragGestures { change, dragAmount ->
              change.consume()
              val rightPad = safeInsets.calculateRightPadding(layoutDirection).toPx()
              val bottomPad = safeInsets.calculateBottomPadding().toPx()
              val currentMaxX =
                (maxWidthPx - rightPad - edgeMarginPx - widgetSize.width).coerceAtLeast(minX)
              val currentMaxY =
                (maxHeightPx - bottomPad - edgeMarginPx - widgetSize.height).coerceAtLeast(minY)
              offsetX = (offsetX + dragAmount.x).coerceIn(minX, currentMaxX)
              offsetY = (offsetY + dragAmount.y).coerceIn(minY, currentMaxY)
              if (recordingStatus == RecordingStatus.RECORDING && ghostMenuVisible) {
                interactionTick++
              }
            }
          }
          .alpha(containerAlpha)
    ) {
      AnimatedContent(
        targetState = Triple(recordingStatus, isIdleExpanded, ghostMenuVisible),
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "FloatingMenuTransition"
      ) { (status, idleExpanded, ghostVisible) ->
        when (status) {
          RecordingStatus.IDLE -> {
            if (!idleExpanded) {
              // Collapsed Idle Neobrutalist Trigger Box
              NeoBrutalIconButton(
                onClick = { isIdleExpanded = true },
                backgroundColor = palette.yellow,
                contentColor = palette.black,
                buttonSize = 54.dp,
                borderWidth = 3.dp,
                shadowOffset = 5.dp,
                cornerRadius = 4.dp,
                modifier = Modifier.testTag("floating_menu_collapsed")
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Box(
                    modifier =
                      Modifier.size(16.dp)
                        .clip(CircleShape)
                        .background(palette.red)
                        .border(2.dp, palette.black, CircleShape)
                  )
                  Text(
                    text = stringResource(R.string.btn_rec),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Black,
                    color = palette.black
                  )
                }
              }
            } else {
              // Expanded Idle Neobrutalist Control Card: REC, Settings, Fullscreen
              NeoBrutalContainer(
                backgroundColor = palette.cream,
                borderWidth = 3.dp,
                shadowOffset = 6.dp,
                cornerRadius = 4.dp
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    NeoBrutalButton(
                      onClick = {
                        isIdleExpanded = false
                        onStartRecClick()
                      },
                      backgroundColor = palette.red,
                      contentColor = palette.white,
                      borderWidth = 2.5.dp,
                      shadowOffset = 4.dp,
                      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                      modifier = Modifier.testTag("floating_rec_button")
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.FiberManualRecord,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = stringResource(R.string.btn_rec),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black
                      )
                    }

                    NeoBrutalIconButton(
                      onClick = { isIdleExpanded = false },
                      backgroundColor = palette.white,
                      contentColor = palette.black,
                      buttonSize = 40.dp,
                      borderWidth = 2.dp,
                      shadowOffset = 3.dp,
                      modifier = Modifier.testTag("floating_collapse_button")
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_collapse_menu),
                        modifier = Modifier.size(20.dp)
                      )
                    }
                  }

                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    NeoBrutalButton(
                      onClick = {
                        isIdleExpanded = false
                        onSettingsClick()
                      },
                      backgroundColor = palette.yellow,
                      contentColor = palette.black,
                      borderWidth = 2.dp,
                      shadowOffset = 3.dp,
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                      modifier = Modifier.testTag("floating_settings_button")
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = stringResource(R.string.btn_settings),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Black
                      )
                    }

                    NeoBrutalButton(
                      onClick = {
                        isIdleExpanded = false
                        onFullscreenToggleClick()
                      },
                      backgroundColor = if (isFullscreen) palette.mint else palette.white,
                      contentColor = palette.black,
                      borderWidth = 2.dp,
                      shadowOffset = 3.dp,
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                      modifier = Modifier.testTag("floating_fullscreen_button")
                    ) {
                      Icon(
                        imageVector =
                          if (isFullscreen) Icons.Rounded.FullscreenExit
                          else Icons.Rounded.Fullscreen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = stringResource(R.string.btn_fullscreen),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Black
                      )
                    }
                  }
                }
              }
            }
          }

          RecordingStatus.RECORDING, RecordingStatus.PAUSED -> {
            if (status == RecordingStatus.RECORDING && !ghostVisible) {
              // Ghost / Stealth Mode dot (alpha = 0.03f applied on outer container)
              Box(
                modifier =
                  Modifier.size(48.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(palette.red)
                    .clickable {
                      ghostMenuVisible = true
                      interactionTick++
                    }
                    .testTag("floating_ghost_dot"),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Rounded.Settings,
                  contentDescription = stringResource(R.string.cd_floating_menu),
                  tint = palette.white,
                  modifier = Modifier.size(20.dp)
                )
              }
            } else {
              val isPaused = status == RecordingStatus.PAUSED
              NeoBrutalContainer(
                backgroundColor = palette.cream,
                borderWidth = 3.dp,
                shadowOffset = 6.dp,
                cornerRadius = 4.dp
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                      Modifier.background(
                          if (isPaused) palette.yellow else palette.white,
                          RoundedCornerShape(4.dp)
                        )
                        .border(2.dp, palette.black, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                  ) {
                    Box(
                      modifier =
                        Modifier.size(8.dp)
                          .clip(CircleShape)
                          .background(if (isPaused) palette.black else palette.red)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text = MediaStoreRepository.formatDuration(elapsedSeconds * 1000L),
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Black,
                      color = palette.black
                    )
                  }

                  NeoBrutalButton(
                    onClick = {
                      interactionTick++
                      onPauseResumeClick()
                    },
                    backgroundColor = if (isPaused) palette.mint else palette.yellow,
                    contentColor = palette.black,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("floating_pause_resume_button")
                  ) {
                    Icon(
                      imageVector =
                        if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text =
                        stringResource(if (isPaused) R.string.btn_resume else R.string.btn_pause),
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Black
                    )
                  }

                  NeoBrutalButton(
                    onClick = onStopClick,
                    backgroundColor = palette.red,
                    contentColor = palette.white,
                    borderWidth = 2.dp,
                    shadowOffset = 3.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("floating_stop_button")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Stop,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = stringResource(R.string.btn_stop),
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = FontWeight.Black
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
