package com.example.service

import android.net.Uri
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RecordingStatus {
  IDLE,
  RECORDING,
  PAUSED
}

data class RecordingUiState(
  val status: RecordingStatus = RecordingStatus.IDLE,
  val elapsedSeconds: Long = 0L
)

sealed interface RecordingEvent {
  data class Saved(val uri: Uri, val displayName: String) : RecordingEvent
  data class SafetyStopped(val reason: StopReason) : RecordingEvent
  data class Error(val message: String) : RecordingEvent
}

enum class StopReason {
  SCREEN_OFF,
  BATTERY_LOW,
  SHAKE_TO_STOP
}

object RecordingStateHolder {
  private val _state = MutableStateFlow(RecordingUiState())
  val state: StateFlow<RecordingUiState> = _state.asStateFlow()

  private val _events = MutableSharedFlow<RecordingEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<RecordingEvent> = _events.asSharedFlow()

  fun updateStatus(status: RecordingStatus) {
    _state.value = _state.value.copy(status = status)
  }

  fun updateElapsedSeconds(seconds: Long) {
    _state.value = _state.value.copy(elapsedSeconds = seconds)
  }

  fun reset() {
    _state.value = RecordingUiState()
  }

  fun emitEvent(event: RecordingEvent) {
    _events.tryEmit(event)
  }
}
