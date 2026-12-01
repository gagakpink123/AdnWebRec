package com.example.viewmodel

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DeleteResult
import com.example.data.MediaStoreRepository
import com.example.data.RecordedVideo
import com.example.data.RecordingPreferences
import com.example.data.RecordingSettings
import com.example.service.RecordingEvent
import com.example.service.RecordingStateHolder
import com.example.service.RecordingStatus
import com.example.service.RecordingUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowserUiState(
  val currentUrl: String = BrowserViewModel.DEFAULT_HOME_URL,
  val urlBarText: String = BrowserViewModel.DEFAULT_HOME_URL,
  val pageTitle: String = "",
  val loadingProgress: Int = 100,
  val isLoading: Boolean = false,
  val canGoBack: Boolean = false,
  val canGoForward: Boolean = false,
  val isFullscreen: Boolean = false,
  val isVideoCustomFullscreen: Boolean = false,
  val showSettingsDialog: Boolean = false,
  val showGalleryDialog: Boolean = false,
  val countdownValue: Int? = null,
  val recordings: List<RecordedVideo> = emptyList(),
  val isLoadingRecordings: Boolean = false,
  val settings: RecordingSettings = RecordingSettings()
)

sealed interface UiCommand {
  data class LoadUrl(val url: String) : UiCommand
  data object GoBack : UiCommand
  data object GoForward : UiCommand
  data object Reload : UiCommand
  data object StopLoading : UiCommand
  data class RequestDeletePermission(val intentSender: IntentSender, val pendingUri: Uri) : UiCommand
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
  private val preferences = RecordingPreferences(application)

  private val _uiState =
    MutableStateFlow(BrowserUiState(settings = preferences.loadSettings()))
  val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

  val recordingState: StateFlow<RecordingUiState> = RecordingStateHolder.state
  val recordingEvents: SharedFlow<RecordingEvent> = RecordingStateHolder.events

  private val _commands = MutableSharedFlow<UiCommand>(extraBufferCapacity = 16)
  val commands: SharedFlow<UiCommand> = _commands.asSharedFlow()

  fun onUrlBarTextChanged(text: String) {
    _uiState.update { it.copy(urlBarText = text) }
  }

  fun submitUrl(rawInput: String) {
    val formatted = formatUrlInput(rawInput)
    _uiState.update { it.copy(urlBarText = formatted, currentUrl = formatted) }
    _commands.tryEmit(UiCommand.LoadUrl(formatted))
  }

  fun onNavigationStateChanged(
    url: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isLoading: Boolean
  ) {
    _uiState.update { state ->
      state.copy(
        currentUrl = url,
        urlBarText = url,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        isLoading = isLoading
      )
    }
  }

  fun onProgressChanged(progress: Int) {
    _uiState.update {
      it.copy(
        loadingProgress = progress.coerceIn(0, 100),
        isLoading = progress in 1..99
      )
    }
  }

  fun onTitleChanged(title: String) {
    _uiState.update { it.copy(pageTitle = title) }
  }

  fun onVideoCustomFullscreenChanged(active: Boolean) {
    _uiState.update { it.copy(isVideoCustomFullscreen = active) }
  }

  fun goBack() {
    _commands.tryEmit(UiCommand.GoBack)
  }

  fun goForward() {
    _commands.tryEmit(UiCommand.GoForward)
  }

  fun refreshOrStop() {
    if (_uiState.value.isLoading) {
      _commands.tryEmit(UiCommand.StopLoading)
    } else {
      _commands.tryEmit(UiCommand.Reload)
    }
  }

  fun toggleFullscreen() {
    _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
  }

  fun setFullscreen(enabled: Boolean) {
    _uiState.update { it.copy(isFullscreen = enabled) }
  }

  fun openSettings() {
    if (recordingState.value.status == RecordingStatus.IDLE) {
      _uiState.update { it.copy(showSettingsDialog = true) }
    }
  }

  fun closeSettings() {
    _uiState.update { it.copy(showSettingsDialog = false) }
  }

  fun updateSettings(newSettings: RecordingSettings) {
    preferences.saveSettings(newSettings)
    _uiState.update { it.copy(settings = newSettings) }
  }

  fun openGallery() {
    _uiState.update { it.copy(showGalleryDialog = true) }
    refreshRecordings()
  }

  fun closeGallery() {
    _uiState.update { it.copy(showGalleryDialog = false) }
  }

  fun refreshRecordings() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingRecordings = true) }
      val items = MediaStoreRepository.queryRecordings(getApplication())
      _uiState.update { it.copy(recordings = items, isLoadingRecordings = false) }
    }
  }

  fun deleteRecording(video: RecordedVideo) {
    viewModelScope.launch {
      when (val result = MediaStoreRepository.deleteRecording(getApplication(), video.uri)) {
        is DeleteResult.Deleted -> refreshRecordings()
        is DeleteResult.RequiresPermission -> {
          _commands.tryEmit(UiCommand.RequestDeletePermission(result.intentSender, video.uri))
        }
        is DeleteResult.Failed -> Unit
      }
    }
  }

  fun runCountdownThen(onFinished: () -> Unit) {
    viewModelScope.launch {
      for (step in 3 downTo 1) {
        _uiState.update { it.copy(countdownValue = step) }
        delay(1000L)
      }
      _uiState.update { it.copy(countdownValue = null) }
      onFinished()
    }
  }

  companion object {
    const val DEFAULT_HOME_URL = "https://www.google.com"

    fun formatUrlInput(raw: String): String {
      val trimmed = raw.trim()
      if (trimmed.isEmpty()) return DEFAULT_HOME_URL
      if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("about:", ignoreCase = true)
      ) {
        return trimmed
      }
      if (trimmed.contains(" ") || !trimmed.contains(".")) {
        val encoded = Uri.encode(trimmed)
        return "https://www.google.com/search?q=$encoded"
      }
      val candidate = "https://$trimmed"
      return if (Patterns.WEB_URL.matcher(candidate).matches()) {
        candidate
      } else {
        "https://www.google.com/search?q=${Uri.encode(trimmed)}"
      }
    }
  }
}
