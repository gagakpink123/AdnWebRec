package com.example.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalNeobrutalPalette
import com.example.ui.theme.NeoBrutalButton
import com.example.ui.theme.NeoBrutalContainer
import com.example.ui.theme.NeoBrutalIconButton

@Composable
fun BrowserTopBar(
  urlText: String,
  canGoBack: Boolean,
  canGoForward: Boolean,
  isLoading: Boolean,
  loadingProgress: Int,
  isSettingsEnabled: Boolean,
  onUrlTextChange: (String) -> Unit,
  onSubmitUrl: (String) -> Unit,
  onBackClick: () -> Unit,
  onForwardClick: () -> Unit,
  onRefreshClick: () -> Unit,
  onGalleryClick: () -> Unit,
  onSettingsClick: () -> Unit,
  onFullscreenClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val palette = LocalNeobrutalPalette.current
  val focusManager = LocalFocusManager.current
  val statusBarPadding = WindowInsets.statusBars.asPaddingValues()
  var isFocused by remember { mutableStateOf(false) }
  val isHttps = urlText.startsWith("https://", ignoreCase = true)

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.cream)
        .padding(top = statusBarPadding.calculateTopPadding())
  ) {
    // Row 1: AdnWR Brand Badge + Sharp URL Input + Refresh
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      // AdnWR Neobrutalist Logo Badge
      NeoBrutalContainer(
        backgroundColor = palette.yellow,
        borderWidth = 2.5.dp,
        shadowOffset = 3.dp,
        cornerRadius = 4.dp,
        modifier = Modifier.testTag("brand_logo_badge")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Text(
            text = stringResource(R.string.brand_short),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black,
            fontSize = 14.sp,
            letterSpacing = (-0.5).sp,
            color = palette.black
          )
          Box(
            modifier =
              Modifier.size(7.dp)
                .clip(CircleShape)
                .background(palette.red)
                .border(1.dp, palette.black, CircleShape)
          )
        }
      }

      // Sharp Neobrutalist URL Input Box
      NeoBrutalContainer(
        backgroundColor = palette.white,
        borderWidth = 2.dp,
        shadowOffset = 4.dp,
        cornerRadius = 4.dp,
        modifier = Modifier.weight(1f)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = if (isHttps) Icons.Rounded.Lock else Icons.Rounded.Public,
            contentDescription = null,
            tint = palette.black,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))

          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (urlText.isEmpty()) {
              Text(
                text = stringResource(R.string.hint_url_bar),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            BasicTextField(
              value = urlText,
              onValueChange = onUrlTextChange,
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  color = palette.black,
                  fontWeight = FontWeight.Bold
                ),
              cursorBrush = SolidColor(palette.black),
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = KeyboardType.Uri,
                  imeAction = ImeAction.Go
                ),
              keyboardActions =
                KeyboardActions(
                  onGo = {
                    focusManager.clearFocus()
                    onSubmitUrl(urlText)
                  }
                ),
              modifier =
                Modifier.fillMaxWidth()
                  .onFocusChanged { isFocused = it.isFocused }
                  .testTag("url_input_field")
            )
          }

          if (isFocused && urlText.isNotEmpty()) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = null,
              tint = palette.black,
              modifier = Modifier.size(18.dp).clickable { onUrlTextChange("") }
            )
          }
        }
      }

      NeoBrutalIconButton(
        onClick = onRefreshClick,
        backgroundColor = if (isLoading) palette.red else palette.white,
        contentColor = if (isLoading) palette.white else palette.black,
        buttonSize = 40.dp,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.testTag("browser_refresh_button")
      ) {
        Icon(
          imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
          contentDescription =
            stringResource(if (isLoading) R.string.cd_stop_loading else R.string.cd_refresh),
          modifier = Modifier.size(20.dp)
        )
      }
    }

    // Row 2: Action Strip (Back, Forward, Daftar Rekaman, Settings, Fullscreen)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      NeoBrutalIconButton(
        onClick = onBackClick,
        enabled = canGoBack,
        backgroundColor = palette.white,
        buttonSize = 38.dp,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.testTag("browser_back_button")
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.cd_back),
          modifier = Modifier.size(19.dp)
        )
      }

      NeoBrutalIconButton(
        onClick = onForwardClick,
        enabled = canGoForward,
        backgroundColor = palette.white,
        buttonSize = 38.dp,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.testTag("browser_forward_button")
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = stringResource(R.string.cd_forward),
          modifier = Modifier.size(19.dp)
        )
      }

      NeoBrutalButton(
        onClick = onGalleryClick,
        backgroundColor = palette.mint,
        contentColor = palette.black,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.weight(1f).testTag("browser_gallery_button")
      ) {
        Icon(
          imageVector = Icons.Rounded.VideoLibrary,
          contentDescription = stringResource(R.string.cd_gallery),
          modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.label_gallery_short),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Black,
          maxLines = 1
        )
      }

      NeoBrutalIconButton(
        onClick = onSettingsClick,
        enabled = isSettingsEnabled,
        backgroundColor = palette.yellow,
        buttonSize = 38.dp,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.testTag("browser_settings_button")
      ) {
        Icon(
          imageVector = Icons.Rounded.Tune,
          contentDescription = stringResource(R.string.cd_settings),
          modifier = Modifier.size(19.dp)
        )
      }

      NeoBrutalIconButton(
        onClick = onFullscreenClick,
        backgroundColor = palette.white,
        buttonSize = 38.dp,
        borderWidth = 2.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.testTag("browser_fullscreen_button")
      ) {
        Icon(
          imageVector = Icons.Rounded.Fullscreen,
          contentDescription = stringResource(R.string.cd_fullscreen),
          modifier = Modifier.size(20.dp)
        )
      }
    }

    // Thick Neobrutalist Top Bar bottom divider + progress bar
    Box(
      modifier = Modifier.fillMaxWidth().height(3.dp).background(palette.black)
    ) {
      if (isLoading && loadingProgress in 1..99) {
        Box(
          modifier =
            Modifier.fillMaxWidth(loadingProgress / 100f)
              .height(3.dp)
              .background(palette.yellow)
        )
      }
    }
  }
}
