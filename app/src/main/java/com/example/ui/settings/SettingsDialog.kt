package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.BitrateQuality
import com.example.data.FrameRate
import com.example.data.RecordOrientation
import com.example.data.RecordingSettings
import com.example.data.ShakeSensitivity
import com.example.data.VideoResolution
import com.example.ui.theme.LocalNeobrutalPalette
import com.example.ui.theme.NeoBrutalButton
import com.example.ui.theme.NeoBrutalContainer
import com.example.ui.theme.NeoBrutalIconButton
import com.example.ui.theme.NeoBrutalSwitch

@Composable
fun SettingsDialog(
  settings: RecordingSettings,
  onSettingsChange: (RecordingSettings) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalNeobrutalPalette.current

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    NeoBrutalContainer(
      backgroundColor = palette.cream,
      borderWidth = 3.dp,
      shadowOffset = 6.dp,
      cornerRadius = 4.dp,
      modifier = Modifier.fillMaxWidth(0.92f)
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        // Dialog Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
          ) {
            Box(
              modifier =
                Modifier.size(36.dp)
                  .background(palette.yellow, RoundedCornerShape(4.dp))
                  .border(2.dp, palette.black, RoundedCornerShape(4.dp)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = palette.black,
                modifier = Modifier.size(20.dp)
              )
            }
            Text(
              text = stringResource(R.string.settings_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Black,
              color = palette.black
            )
          }

          NeoBrutalIconButton(
            onClick = onDismiss,
            backgroundColor = palette.white,
            buttonSize = 36.dp,
            borderWidth = 2.dp,
            shadowOffset = 3.dp
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.gallery_close),
              modifier = Modifier.size(18.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Box(modifier = Modifier.fillMaxWidth().height(2.5.dp).background(palette.black))
        Spacer(modifier = Modifier.height(12.dp))

        // Scrollable Settings Body
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 440.dp)
              .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          SettingSectionTitle(stringResource(R.string.settings_resolution))
          VideoResolution.entries.forEach { option ->
            NeoRadioRow(
              label = option.label,
              selected = settings.resolution == option,
              onClick = { onSettingsChange(settings.copy(resolution = option)) },
              tag = "setting_res_${option.name}"
            )
          }

          Spacer(modifier = Modifier.height(4.dp))
          SettingSectionTitle(stringResource(R.string.settings_fps))
          FrameRate.entries.forEach { option ->
            NeoRadioRow(
              label = option.label,
              selected = settings.frameRate == option,
              onClick = { onSettingsChange(settings.copy(frameRate = option)) },
              tag = "setting_fps_${option.name}"
            )
          }

          Spacer(modifier = Modifier.height(4.dp))
          SettingSectionTitle(stringResource(R.string.settings_bitrate))
          BitrateQuality.entries.forEach { option ->
            NeoRadioRow(
              label = option.label,
              selected = settings.bitrate == option,
              onClick = { onSettingsChange(settings.copy(bitrate = option)) },
              tag = "setting_bitrate_${option.name}"
            )
          }

          Spacer(modifier = Modifier.height(4.dp))
          SettingSectionTitle(stringResource(R.string.settings_orientation))
          RecordOrientation.entries.forEach { option ->
            NeoRadioRow(
              label = option.label,
              selected = settings.orientation == option,
              onClick = { onSettingsChange(settings.copy(orientation = option)) },
              tag = "setting_orient_${option.name}"
            )
          }

          Spacer(modifier = Modifier.height(4.dp))
          // Countdown 3s Toggle
          NeoToggleCard(
            title = stringResource(R.string.settings_countdown),
            description = stringResource(R.string.settings_countdown_desc),
            checked = settings.countdownEnabled,
            onCheckedChange = { checked ->
              onSettingsChange(settings.copy(countdownEnabled = checked))
            },
            switchTag = "setting_countdown_switch"
          )

          // Shake to Stop Toggle + Sensitivity
          NeoToggleCard(
            title = stringResource(R.string.settings_shake_to_stop),
            description = stringResource(R.string.settings_shake_to_stop_desc),
            checked = settings.shakeToStopEnabled,
            onCheckedChange = { checked ->
              onSettingsChange(settings.copy(shakeToStopEnabled = checked))
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Vibration,
                contentDescription = null,
                tint = palette.black,
                modifier = Modifier.size(18.dp)
              )
            },
            switchTag = "setting_shake_switch"
          )

          Column(
            modifier =
              Modifier.fillMaxWidth()
                .alpha(if (settings.shakeToStopEnabled) 1f else 0.45f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            SettingSectionTitle(stringResource(R.string.settings_shake_sensitivity))
            ShakeSensitivity.entries.forEach { option ->
              NeoRadioRow(
                label = option.label,
                selected = settings.shakeSensitivity == option,
                enabled = settings.shakeToStopEnabled,
                onClick = {
                  if (settings.shakeToStopEnabled) {
                    onSettingsChange(settings.copy(shakeSensitivity = option))
                  }
                },
                tag = "setting_shake_sens_${option.name}"
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        NeoBrutalButton(
          onClick = onDismiss,
          backgroundColor = palette.mint,
          contentColor = palette.black,
          borderWidth = 2.5.dp,
          shadowOffset = 4.dp,
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier = Modifier.fillMaxWidth().testTag("settings_done_button")
        ) {
          Text(
            text = stringResource(R.string.settings_done),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black
          )
        }
      }
    }
  }
}

@Composable
private fun SettingSectionTitle(title: String) {
  val palette = LocalNeobrutalPalette.current
  Text(
    text = title,
    style = MaterialTheme.typography.labelMedium,
    color = palette.black,
    fontWeight = FontWeight.Black
  )
}

@Composable
private fun NeoRadioRow(
  label: String,
  selected: Boolean,
  enabled: Boolean = true,
  onClick: () -> Unit,
  tag: String
) {
  val palette = LocalNeobrutalPalette.current
  val shape = RoundedCornerShape(4.dp)
  val bg = if (selected) palette.yellow else palette.white

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(bg, shape)
        .border(2.dp, palette.black, shape)
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier =
        Modifier.size(20.dp)
          .background(if (selected) palette.black else palette.cream, RoundedCornerShape(2.dp))
          .border(2.dp, palette.black, RoundedCornerShape(2.dp)),
      contentAlignment = Alignment.Center
    ) {
      if (selected) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          tint = palette.yellow,
          modifier = Modifier.size(14.dp)
        )
      }
    }
    Spacer(modifier = Modifier.width(10.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
      color = palette.black
    )
  }
}

@Composable
private fun NeoToggleCard(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchTag: String,
  leadingIcon: (@Composable () -> Unit)? = null
) {
  val palette = LocalNeobrutalPalette.current
  val shape = RoundedCornerShape(4.dp)

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(shape)
        .background(palette.white, shape)
        .border(2.5.dp, palette.black, shape)
        .clickable { onCheckedChange(!checked) }
        .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        if (leadingIcon != null) leadingIcon()
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Black,
          color = palette.black
        )
      }
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = palette.mutedInk
      )
    }
    Spacer(modifier = Modifier.width(10.dp))
    NeoBrutalSwitch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(switchTag)
    )
  }
}
