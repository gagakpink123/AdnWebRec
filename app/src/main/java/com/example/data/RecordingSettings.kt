package com.example.data

import android.content.Context
import android.content.SharedPreferences

enum class VideoResolution(val label: String, val shortSide: Int?) {
  RES_720P("720p (Direkomendasikan Anti-Lag)", 720),
  RES_1080P("1080p (Full HD)", 1080),
  RES_NATIVE("Native (Asli Layar)", null)
}

enum class FrameRate(val label: String, val fps: Int) {
  FPS_30("30 FPS (Stabil)", 30),
  FPS_60("60 FPS", 60)
}

enum class BitrateQuality(val label: String, val bps: Int) {
  LOW_4M("4 Mbps (Hemat & Lancar)", 4_000_000),
  NORMAL_6M("6 Mbps (Normal)", 6_000_000),
  HIGH_10M("10 Mbps (Tinggi)", 10_000_000)
}

enum class RecordOrientation(val label: String) {
  AUTO("Otomatis (Kunci Posisi Saat Ini)"),
  PORTRAIT("Portrait"),
  LANDSCAPE("Landscape")
}

enum class ShakeSensitivity(val label: String, val thresholdG: Float) {
  LOW("Rendah (3.2G)", 3.2f),
  MEDIUM("Sedang (2.5G)", 2.5f),
  HIGH("Tinggi (1.9G)", 1.9f)
}

data class RecordingSettings(
  val resolution: VideoResolution = VideoResolution.RES_720P,
  val frameRate: FrameRate = FrameRate.FPS_30,
  val bitrate: BitrateQuality = BitrateQuality.NORMAL_6M,
  val orientation: RecordOrientation = RecordOrientation.AUTO,
  val countdownEnabled: Boolean = true,
  val shakeToStopEnabled: Boolean = true,
  val shakeSensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM
)

class RecordingPreferences(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun loadSettings(): RecordingSettings {
    val resName = prefs.getString(KEY_RESOLUTION, VideoResolution.RES_720P.name)
    val fpsName = prefs.getString(KEY_FPS, FrameRate.FPS_30.name)
    val bitrateName = prefs.getString(KEY_BITRATE, BitrateQuality.NORMAL_6M.name)
    val orientName = prefs.getString(KEY_ORIENTATION, RecordOrientation.AUTO.name)
    val countdown = prefs.getBoolean(KEY_COUNTDOWN, true)
    val shakeEnabled = prefs.getBoolean(KEY_SHAKE_ENABLED, true)
    val shakeSensName = prefs.getString(KEY_SHAKE_SENSITIVITY, ShakeSensitivity.MEDIUM.name)

    return RecordingSettings(
      resolution = enumValueOrDefault(resName, VideoResolution.RES_720P),
      frameRate = enumValueOrDefault(fpsName, FrameRate.FPS_30),
      bitrate = enumValueOrDefault(bitrateName, BitrateQuality.NORMAL_6M),
      orientation = enumValueOrDefault(orientName, RecordOrientation.AUTO),
      countdownEnabled = countdown,
      shakeToStopEnabled = shakeEnabled,
      shakeSensitivity = enumValueOrDefault(shakeSensName, ShakeSensitivity.MEDIUM)
    )
  }

  fun saveSettings(settings: RecordingSettings) {
    prefs
      .edit()
      .putString(KEY_RESOLUTION, settings.resolution.name)
      .putString(KEY_FPS, settings.frameRate.name)
      .putString(KEY_BITRATE, settings.bitrate.name)
      .putString(KEY_ORIENTATION, settings.orientation.name)
      .putBoolean(KEY_COUNTDOWN, settings.countdownEnabled)
      .putBoolean(KEY_SHAKE_ENABLED, settings.shakeToStopEnabled)
      .putString(KEY_SHAKE_SENSITIVITY, settings.shakeSensitivity.name)
      .apply()
  }

  private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T {
    if (name == null) return default
    return try {
      enumValueOf<T>(name)
    } catch (_: IllegalArgumentException) {
      default
    }
  }

  companion object {
    private const val PREFS_NAME = "browserec_prefs"
    private const val KEY_RESOLUTION = "key_resolution"
    private const val KEY_FPS = "key_fps"
    private const val KEY_BITRATE = "key_bitrate"
    private const val KEY_ORIENTATION = "key_orientation"
    private const val KEY_COUNTDOWN = "key_countdown"
    private const val KEY_SHAKE_ENABLED = "key_shake_enabled"
    private const val KEY_SHAKE_SENSITIVITY = "key_shake_sensitivity"
  }
}
