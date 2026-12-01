package com.example.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.MediaStoreRepository
import com.example.data.RecordedVideo
import com.example.ui.theme.LocalNeobrutalPalette
import com.example.ui.theme.NeoBrutalButton
import com.example.ui.theme.NeoBrutalContainer
import com.example.ui.theme.NeoBrutalIconButton

@Composable
fun RecordingsGalleryDialog(
  recordings: List<RecordedVideo>,
  isLoading: Boolean,
  onPlayClick: (RecordedVideo) -> Unit,
  onShareClick: (RecordedVideo) -> Unit,
  onDeleteConfirm: (RecordedVideo) -> Unit,
  onDismiss: () -> Unit
) {
  val palette = LocalNeobrutalPalette.current
  var pendingDelete by remember { mutableStateOf<RecordedVideo?>(null) }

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
        // Header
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
                  .background(palette.mint, RoundedCornerShape(4.dp))
                  .border(2.dp, palette.black, RoundedCornerShape(4.dp)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = null,
                tint = palette.black,
                modifier = Modifier.size(20.dp)
              )
            }
            Column {
              Text(
                text = stringResource(R.string.gallery_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = palette.black
              )
              Text(
                text = stringResource(R.string.gallery_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = palette.mutedInk
              )
            }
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

        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 420.dp)) {
          when {
            isLoading -> {
              CircularProgressIndicator(
                color = palette.black,
                modifier = Modifier.align(Alignment.Center)
              )
            }
            recordings.isEmpty() -> {
              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .background(palette.white, RoundedCornerShape(4.dp))
                    .border(2.dp, palette.black, RoundedCornerShape(4.dp))
                    .padding(vertical = 28.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
              ) {
                Box(
                  modifier =
                    Modifier.size(56.dp)
                      .background(palette.yellow, RoundedCornerShape(4.dp))
                      .border(2.5.dp, palette.black, RoundedCornerShape(4.dp)),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = palette.black,
                    modifier = Modifier.size(30.dp)
                  )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = stringResource(R.string.gallery_empty_title),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Black,
                  color = palette.black
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = stringResource(R.string.gallery_empty_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.mutedInk,
                  textAlign = TextAlign.Center
                )
              }
            }
            else -> {
              LazyColumn(
                modifier = Modifier.fillMaxWidth().testTag("gallery_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                items(recordings, key = { it.id }) { video ->
                  RecordingItemCard(
                    video = video,
                    onPlayClick = { onPlayClick(video) },
                    onShareClick = { onShareClick(video) },
                    onDeleteClick = { pendingDelete = video }
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        NeoBrutalButton(
          onClick = onDismiss,
          backgroundColor = palette.yellow,
          contentColor = palette.black,
          borderWidth = 2.5.dp,
          shadowOffset = 4.dp,
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier = Modifier.fillMaxWidth().testTag("gallery_close_button")
        ) {
          Text(
            text = stringResource(R.string.gallery_close),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black
          )
        }
      }
    }
  }

  pendingDelete?.let { target ->
    Dialog(onDismissRequest = { pendingDelete = null }) {
      NeoBrutalContainer(
        backgroundColor = palette.cream,
        borderWidth = 3.dp,
        shadowOffset = 6.dp,
        cornerRadius = 4.dp
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
          Text(
            text = stringResource(R.string.gallery_delete_confirm_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
            color = palette.black
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = stringResource(R.string.gallery_delete_confirm_msg, target.displayName),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.black
          )
          Spacer(modifier = Modifier.height(16.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            NeoBrutalButton(
              onClick = { pendingDelete = null },
              backgroundColor = palette.white,
              contentColor = palette.black,
              borderWidth = 2.dp,
              shadowOffset = 3.dp,
              modifier = Modifier.weight(1f)
            ) {
              Text(
                text = stringResource(R.string.gallery_cancel),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black
              )
            }
            NeoBrutalButton(
              onClick = {
                onDeleteConfirm(target)
                pendingDelete = null
              },
              backgroundColor = palette.red,
              contentColor = palette.white,
              borderWidth = 2.dp,
              shadowOffset = 3.dp,
              modifier = Modifier.weight(1f)
            ) {
              Text(
                text = stringResource(R.string.gallery_delete).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RecordingItemCard(
  video: RecordedVideo,
  onPlayClick: () -> Unit,
  onShareClick: () -> Unit,
  onDeleteClick: () -> Unit
) {
  val palette = LocalNeobrutalPalette.current

  NeoBrutalContainer(
    backgroundColor = palette.white,
    borderWidth = 2.dp,
    shadowOffset = 4.dp,
    cornerRadius = 4.dp,
    modifier = Modifier.fillMaxWidth().testTag("recording_card_${video.id}")
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .background(palette.yellow, RoundedCornerShape(4.dp))
              .border(2.dp, palette.black, RoundedCornerShape(4.dp)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Rounded.Movie,
            contentDescription = null,
            tint = palette.black
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = video.displayName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Black,
            color = palette.black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text =
              "${MediaStoreRepository.formatDuration(video.durationMs)} • ${MediaStoreRepository.formatSize(video.sizeBytes)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = palette.mutedInk
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        NeoBrutalButton(
          onClick = onPlayClick,
          backgroundColor = palette.mint,
          contentColor = palette.black,
          borderWidth = 2.dp,
          shadowOffset = 3.dp,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier.weight(1f).testTag("play_video_${video.id}")
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.gallery_play),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black
          )
        }

        NeoBrutalButton(
          onClick = onShareClick,
          backgroundColor = palette.yellow,
          contentColor = palette.black,
          borderWidth = 2.dp,
          shadowOffset = 3.dp,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier.weight(1f).testTag("share_video_${video.id}")
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.gallery_share),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black
          )
        }

        NeoBrutalIconButton(
          onClick = onDeleteClick,
          backgroundColor = palette.red,
          contentColor = palette.white,
          buttonSize = 38.dp,
          borderWidth = 2.dp,
          shadowOffset = 3.dp,
          modifier = Modifier.testTag("delete_video_${video.id}")
        ) {
          Icon(
            imageVector = Icons.Rounded.Delete,
            contentDescription = stringResource(R.string.gallery_delete),
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
  }
}
