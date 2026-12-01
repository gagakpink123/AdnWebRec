package com.example.ui.countdown

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalNeobrutalPalette
import com.example.ui.theme.NeoBrutalContainer

@Composable
fun CountdownOverlay(countdownValue: Int?, modifier: Modifier = Modifier) {
  if (countdownValue == null) return
  val palette = LocalNeobrutalPalette.current

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(palette.scrim)
        .testTag("countdown_overlay"),
    contentAlignment = Alignment.Center
  ) {
    AnimatedContent(
      targetState = countdownValue,
      transitionSpec = {
        (scaleIn(
          initialScale = 0.6f,
          animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        ) + fadeIn()) togetherWith (scaleOut(targetScale = 1.3f) + fadeOut())
      },
      label = "CountdownAnimation"
    ) { number ->
      NeoBrutalContainer(
        backgroundColor = palette.yellow,
        borderWidth = 4.dp,
        shadowOffset = 8.dp,
        cornerRadius = 4.dp
      ) {
        Box(
          modifier = Modifier.size(156.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = number.toString(),
            style = MaterialTheme.typography.displayLarge,
            fontSize = 84.sp,
            fontWeight = FontWeight.Black,
            color = palette.black
          )
        }
      }
    }
  }
}
