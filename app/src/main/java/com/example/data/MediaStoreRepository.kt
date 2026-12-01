package com.example.data

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RecordedVideo(
  val id: Long,
  val uri: Uri,
  val displayName: String,
  val durationMs: Long,
  val sizeBytes: Long,
  val dateAddedSec: Long
)

sealed interface DeleteResult {
  data object Deleted : DeleteResult
  data class RequiresPermission(val intentSender: IntentSender) : DeleteResult
  data object Failed : DeleteResult
}

object MediaStoreRepository {
  val RELATIVE_FOLDER: String = "${Environment.DIRECTORY_MOVIES}/BrowserRecorder"

  suspend fun queryRecordings(context: Context): List<RecordedVideo> =
    withContext(Dispatchers.IO) {
      val videos = mutableListOf<RecordedVideo>()
      val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

      val projection =
        arrayOf(
          MediaStore.Video.Media._ID,
          MediaStore.Video.Media.DISPLAY_NAME,
          MediaStore.Video.Media.DURATION,
          MediaStore.Video.Media.SIZE,
          MediaStore.Video.Media.DATE_ADDED,
          MediaStore.Video.Media.RELATIVE_PATH
        )

      val selection =
        "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0"
      val selectionArgs = arrayOf("%Movies/BrowserRecorder%")
      val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

      try {
        context.contentResolver.query(
          collection,
          projection,
          selection,
          selectionArgs,
          sortOrder
        )?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
          val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
          val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
          val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
          val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

          while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val name = cursor.getString(nameCol) ?: "recording_$id.mp4"
            val duration = cursor.getLong(durCol).coerceAtLeast(0L)
            val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
            val dateAdded = cursor.getLong(dateCol).coerceAtLeast(0L)
            val contentUri = ContentUris.withAppendedId(collection, id)
            videos.add(
              RecordedVideo(
                id = id,
                uri = contentUri,
                displayName = name,
                durationMs = duration,
                sizeBytes = size,
                dateAddedSec = dateAdded
              )
            )
          }
        }
      } catch (_: Exception) {
        // Return empty list if storage query is temporarily unavailable
      }
      videos
    }

  suspend fun deleteRecording(context: Context, uri: Uri): DeleteResult =
    withContext(Dispatchers.IO) {
      try {
        val rows = context.contentResolver.delete(uri, null, null)
        if (rows > 0) DeleteResult.Deleted else DeleteResult.Failed
      } catch (securityEx: SecurityException) {
        val recoverable = securityEx as? RecoverableSecurityException
        if (recoverable != null) {
          DeleteResult.RequiresPermission(recoverable.userAction.actionIntent.intentSender)
        } else {
          DeleteResult.Failed
        }
      } catch (_: Exception) {
        DeleteResult.Failed
      }
    }

  fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  fun formatSize(sizeBytes: Long): String {
    if (sizeBytes < 1024L) return "$sizeBytes B"
    val kb = sizeBytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
  }
}
