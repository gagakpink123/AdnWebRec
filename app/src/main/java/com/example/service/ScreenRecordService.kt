package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BitrateQuality
import com.example.data.FrameRate
import com.example.data.MediaStoreRepository
import com.example.data.RecordOrientation
import com.example.data.ShakeSensitivity
import com.example.data.VideoResolution
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class ScreenRecordService : Service(), SensorEventListener {

  private data class PendingSample(
    val data: ByteArray,
    val flags: Int,
    val presentationTimeUs: Long
  )

  private data class VideoConfig(
    val width: Int,
    val height: Int,
    val densityDpi: Int,
    val fps: Int,
    val bitrate: Int
  )

  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var videoEncoder: MediaCodec? = null
  private var inputSurface: Surface? = null
  private var audioRecord: AudioRecord? = null
  private var audioEncoder: MediaCodec? = null
  private var mediaMuxer: MediaMuxer? = null

  private var tempOutputFile: File? = null

  private val isRecording = AtomicBoolean(false)
  private val isPaused = AtomicBoolean(false)
  private val isStopping = AtomicBoolean(false)
  private val forceStopLoops = AtomicBoolean(false)

  private val muxerLock = Object()
  @Volatile private var muxerStarted = false
  @Volatile private var videoTrackIndex = -1
  @Volatile private var audioTrackIndex = -1
  @Volatile private var audioCaptureEnabled = false
  @Volatile private var videoEosReceived = false
  @Volatile private var audioEosReceived = false

  private val pendingVideoSamples = mutableListOf<PendingSample>()
  private val pendingAudioSamples = mutableListOf<PendingSample>()

  // Strictly monotonic PTS tracking
  @Volatile private var videoBasePtsUs = -1L
  @Volatile private var lastVideoPtsUs = -1L
  @Volatile private var lastAudioPtsUs = -1L

  private val pauseStartNs = AtomicLong(0L)
  private val totalPausedUs = AtomicLong(0L)
  private val activeTimerSeconds = AtomicLong(0L)

  private var videoDrainThread: Thread? = null
  private var audioCaptureThread: Thread? = null
  private var audioDrainThread: Thread? = null
  private var timerThread: Thread? = null

  private var receiverRegistered = false
  private var sensorManager: SensorManager? = null
  private var shakeSensorRegistered = false
  @Volatile private var shakeToStopEnabled = true
  @Volatile private var shakeThresholdG = ShakeSensitivity.MEDIUM.thresholdG
  private var firstShakeTimestampMs = 0L
  private val stoppedByShake = AtomicBoolean(false)

  private val safetyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (!isRecording.get() || isStopping.get()) return
        when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> {
            RecordingStateHolder.emitEvent(RecordingEvent.SafetyStopped(StopReason.SCREEN_OFF))
            stopRecordingInternal()
          }
          Intent.ACTION_BATTERY_LOW -> {
            RecordingStateHolder.emitEvent(RecordingEvent.SafetyStopped(StopReason.BATTERY_LOW))
            stopRecordingInternal()
          }
        }
      }
    }

  private val projectionCallback =
    object : MediaProjection.Callback() {
      override fun onStop() {
        if (isRecording.get() && !isStopping.get()) {
          stopRecordingInternal()
        }
      }
    }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    registerSafetyReceiver()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START -> {
        if (isRecording.get()) return START_NOT_STICKY

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val resultData: Intent? =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
          } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_RESULT_DATA)
          }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
          RecordingStateHolder.emitEvent(RecordingEvent.Error("Izin MediaProjection tidak valid."))
          stopSelf()
          return START_NOT_STICKY
        }

        val resolution =
          enumValueOrDefault(
            intent.getStringExtra(EXTRA_RESOLUTION),
            VideoResolution.RES_720P
          )
        val fps = intent.getIntExtra(EXTRA_FPS, FrameRate.FPS_30.fps)
        val bitrate = intent.getIntExtra(EXTRA_BITRATE, BitrateQuality.NORMAL_6M.bps)
        val orientation =
          enumValueOrDefault(
            intent.getStringExtra(EXTRA_ORIENTATION),
            RecordOrientation.AUTO
          )
        val shakeEnabled = intent.getBooleanExtra(EXTRA_SHAKE_ENABLED, true)
        val shakeThreshold =
          intent.getFloatExtra(EXTRA_SHAKE_THRESHOLD_G, ShakeSensitivity.MEDIUM.thresholdG)

        startForegroundCompat(isPaused = false)
        startRecordingInternal(
          resultCode = resultCode,
          resultData = resultData,
          resolution = resolution,
          fps = fps,
          bitrate = bitrate,
          orientation = orientation,
          shakeEnabled = shakeEnabled,
          shakeThreshold = shakeThreshold
        )
      }
      ACTION_PAUSE_RESUME -> {
        if (isRecording.get() && !isStopping.get()) {
          if (isPaused.get()) resumeRecording() else pauseRecording()
        }
      }
      ACTION_STOP -> {
        stopRecordingInternal()
      }
    }
    return START_NOT_STICKY
  }

  private fun startForegroundCompat(isPaused: Boolean) {
    val notification = buildNotification(isPaused)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ServiceCompat.startForeground(
        this,
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun createNotificationChannel() {
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notif_channel_name),
        NotificationManager.IMPORTANCE_LOW
      )
        .apply {
          description = getString(R.string.notif_channel_desc)
          setSound(null, null)
          enableVibration(false)
        }
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(channel)
  }

  private fun buildNotification(paused: Boolean): Notification {
    val openAppIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        this,
        10,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

    val pauseResumeIntent =
      Intent(this, ScreenRecordService::class.java).apply { action = ACTION_PAUSE_RESUME }
    val pauseResumePendingIntent =
      PendingIntent.getService(
        this,
        11,
        pauseResumeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

    val stopIntent = Intent(this, ScreenRecordService::class.java).apply { action = ACTION_STOP }
    val stopPendingIntent =
      PendingIntent.getService(
        this,
        12,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

    val title =
      getString(if (paused) R.string.notif_title_paused else R.string.notif_title_recording)
    val content =
      getString(if (paused) R.string.notif_text_paused else R.string.notif_text_recording)
    val pauseLabel =
      getString(if (paused) R.string.notif_action_resume else R.string.notif_action_pause)

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle(title)
      .setContentText(content)
      .setContentIntent(openPendingIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .addAction(
        if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
        pauseLabel,
        pauseResumePendingIntent
      )
      .addAction(
        android.R.drawable.ic_menu_close_clear_cancel,
        getString(R.string.notif_action_stop),
        stopPendingIntent
      )
      .build()
  }

  private fun updateNotification(paused: Boolean) {
    val nm = getSystemService(NotificationManager::class.java)
    nm.notify(NOTIFICATION_ID, buildNotification(paused))
  }

  private fun startRecordingInternal(
    resultCode: Int,
    resultData: Intent,
    resolution: VideoResolution,
    fps: Int,
    bitrate: Int,
    orientation: RecordOrientation,
    shakeEnabled: Boolean,
    shakeThreshold: Float
  ) {
    try {
      val projectionManager =
        getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
      val projection = projectionManager.getMediaProjection(resultCode, resultData)
      if (projection == null) {
        RecordingStateHolder.emitEvent(RecordingEvent.Error("MediaProjection gagal dimulai."))
        cleanupAndStopService()
        return
      }
      mediaProjection = projection
      projection.registerCallback(projectionCallback, null)

      resetCounters()

      val tempFile = File(cacheDir, "rec_${System.currentTimeMillis()}.mp4")
      tempOutputFile = tempFile
      mediaMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

      val primaryConfig = computeVideoConfig(resolution, fps, bitrate, orientation)
      val activeConfig = setupVideoEncoderWithFallback(primaryConfig, orientation)

      setupAudioPipeline(projection)

      virtualDisplay =
        projection.createVirtualDisplay(
          "BrowseRecDisplay",
          activeConfig.width,
          activeConfig.height,
          activeConfig.densityDpi,
          DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
          inputSurface,
          null,
          null
        )

      isRecording.set(true)
      isPaused.set(false)
      isStopping.set(false)
      stoppedByShake.set(false)
      shakeToStopEnabled = shakeEnabled
      shakeThresholdG = shakeThreshold
      firstShakeTimestampMs = 0L
      if (shakeEnabled) {
        registerShakeSensor()
      }
      RecordingStateHolder.updateStatus(RecordingStatus.RECORDING)
      RecordingStateHolder.updateElapsedSeconds(0L)

      startWorkerThreads()
    } catch (e: Exception) {
      RecordingStateHolder.emitEvent(
        RecordingEvent.Error(e.localizedMessage ?: "Kesalahan inisialisasi perekam.")
      )
      releaseHardwareResources()
      cleanupAndStopService()
    }
  }

  private fun resetCounters() {
    forceStopLoops.set(false)
    muxerStarted = false
    videoTrackIndex = -1
    audioTrackIndex = -1
    audioCaptureEnabled = false
    videoEosReceived = false
    audioEosReceived = false
    pendingVideoSamples.clear()
    pendingAudioSamples.clear()
    videoBasePtsUs = -1L
    lastVideoPtsUs = -1L
    lastAudioPtsUs = -1L
    pauseStartNs.set(0L)
    totalPausedUs.set(0L)
    activeTimerSeconds.set(0L)
  }

  private fun computeVideoConfig(
    resolution: VideoResolution,
    fps: Int,
    bitrate: Int,
    orientation: RecordOrientation
  ): VideoConfig {
    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val screenW: Int
    val screenH: Int
    val densityDpi: Int

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = wm.currentWindowMetrics.bounds
      screenW = bounds.width().coerceAtLeast(16)
      screenH = bounds.height().coerceAtLeast(16)
      densityDpi = resources.displayMetrics.densityDpi
    } else {
      val dm = DisplayMetrics()
      @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
      screenW = dm.widthPixels.coerceAtLeast(16)
      screenH = dm.heightPixels.coerceAtLeast(16)
      densityDpi = dm.densityDpi
    }

    val orientedW: Int
    val orientedH: Int
    when (orientation) {
      RecordOrientation.PORTRAIT -> {
        orientedW = min(screenW, screenH)
        orientedH = max(screenW, screenH)
      }
      RecordOrientation.LANDSCAPE -> {
        orientedW = max(screenW, screenH)
        orientedH = min(screenW, screenH)
      }
      RecordOrientation.AUTO -> {
        orientedW = screenW
        orientedH = screenH
      }
    }

    val shortSideTarget = resolution.shortSide
    val rawTargetW: Int
    val rawTargetH: Int
    if (shortSideTarget == null) {
      rawTargetW = orientedW
      rawTargetH = orientedH
    } else {
      val currentShort = min(orientedW, orientedH).toFloat()
      val scale = shortSideTarget.toFloat() / currentShort
      rawTargetW = (orientedW * scale).toInt()
      rawTargetH = (orientedH * scale).toInt()
    }

    // Always round down to nearest multiple of 16 while keeping aspect ratio for H.264 compatibility
    val alignedW = ((rawTargetW / 16) * 16).coerceAtLeast(16)
    val alignedH = ((rawTargetH / 16) * 16).coerceAtLeast(16)

    return VideoConfig(
      width = alignedW,
      height = alignedH,
      densityDpi = densityDpi,
      fps = fps,
      bitrate = bitrate
    )
  }

  private fun setupVideoEncoderWithFallback(
    primary: VideoConfig,
    orientation: RecordOrientation
  ): VideoConfig {
    return try {
      configureVideoEncoder(primary)
      primary
    } catch (e: MediaCodec.CodecException) {
      releaseVideoEncoder()
      val fallbackBase = computeVideoConfig(VideoResolution.RES_720P, 30, 4_000_000, orientation)
      configureVideoEncoder(fallbackBase)
      fallbackBase
    } catch (e: IllegalArgumentException) {
      releaseVideoEncoder()
      val fallbackBase = computeVideoConfig(VideoResolution.RES_720P, 30, 4_000_000, orientation)
      configureVideoEncoder(fallbackBase)
      fallbackBase
    }
  }

  private fun configureVideoEncoder(config: VideoConfig) {
    val format =
      MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, config.width, config.height)
        .apply {
          setInteger(
            MediaFormat.KEY_COLOR_FORMAT,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
          )
          setInteger(MediaFormat.KEY_BIT_RATE, config.bitrate)
          setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
          setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
          setInteger(
            MediaFormat.KEY_BITRATE_MODE,
            MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
          )
        }

    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    inputSurface = codec.createInputSurface()
    codec.start()
    videoEncoder = codec
  }

  @SuppressLint("MissingPermission")
  private fun setupAudioPipeline(projection: MediaProjection) {
    val hasAudioPerm =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasAudioPerm) {
      audioCaptureEnabled = false
      return
    }

    try {
      val captureConfig =
        AudioPlaybackCaptureConfiguration.Builder(projection)
          .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
          .addMatchingUsage(AudioAttributes.USAGE_GAME)
          .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
          .build()

      val audioFormat =
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(AUDIO_SAMPLE_RATE)
          .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
          .build()

      val minBufferSize =
        AudioRecord.getMinBufferSize(
          AUDIO_SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_STEREO,
          AudioFormat.ENCODING_PCM_16BIT
        )
      val bufferSize = max(minBufferSize * 2, AUDIO_MIN_BUFFER_BYTES)

      val recorder =
        AudioRecord.Builder()
          .setAudioFormat(audioFormat)
          .setBufferSizeInBytes(bufferSize)
          .setAudioPlaybackCaptureConfig(captureConfig)
          .build()

      if (recorder.state != AudioRecord.STATE_INITIALIZED) {
        recorder.release()
        audioCaptureEnabled = false
        return
      }

      val aacFormat =
        MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            AUDIO_SAMPLE_RATE,
            AUDIO_CHANNEL_COUNT
          )
          .apply {
            setInteger(
              MediaFormat.KEY_AAC_PROFILE,
              MediaCodecInfo.CodecProfileLevel.AACObjectLC
            )
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferSize)
          }

      val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
      encoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      encoder.start()

      recorder.startRecording()
      audioRecord = recorder
      audioEncoder = encoder
      audioCaptureEnabled = true
    } catch (_: Exception) {
      audioRecord?.release()
      audioRecord = null
      audioEncoder?.release()
      audioEncoder = null
      audioCaptureEnabled = false
    }
  }

  private fun startWorkerThreads() {
    timerThread =
      Thread(
          {
            while (isRecording.get()) {
              try {
                Thread.sleep(1000L)
              } catch (_: InterruptedException) {
                break
              }
              if (isRecording.get() && !isPaused.get()) {
                val next = activeTimerSeconds.incrementAndGet()
                RecordingStateHolder.updateElapsedSeconds(next)
              }
            }
          },
          "BrowseRec-Timer"
        )
        .apply { start() }

    videoDrainThread =
      Thread({ drainVideoEncoderLoop() }, "BrowseRec-VideoDrain").apply { start() }

    if (audioCaptureEnabled) {
      audioCaptureThread =
        Thread({ captureAudioLoop() }, "BrowseRec-AudioCap").apply { start() }
      audioDrainThread =
        Thread({ drainAudioEncoderLoop() }, "BrowseRec-AudioDrain").apply { start() }
    } else {
      audioEosReceived = true
    }
  }

  private fun pauseRecording() {
    if (!isRecording.get() || isPaused.get()) return
    isPaused.set(true)
    pauseStartNs.set(System.nanoTime())
    try {
      virtualDisplay?.setSurface(null)
    } catch (_: Exception) {}
    RecordingStateHolder.updateStatus(RecordingStatus.PAUSED)
    updateNotification(paused = true)
  }

  private fun resumeRecording() {
    if (!isRecording.get() || !isPaused.get()) return
    val pauseStart = pauseStartNs.getAndSet(0L)
    if (pauseStart > 0L) {
      val deltaUs = ((System.nanoTime() - pauseStart) / 1000L).coerceAtLeast(0L)
      totalPausedUs.addAndGet(deltaUs)
    }
    try {
      virtualDisplay?.setSurface(inputSurface)
    } catch (_: Exception) {}
    isPaused.set(false)
    RecordingStateHolder.updateStatus(RecordingStatus.RECORDING)
    updateNotification(paused = false)
  }

  private fun drainVideoEncoderLoop() {
    val codec = videoEncoder ?: return
    val bufferInfo = MediaCodec.BufferInfo()

    while (true) {
      val outputIndex =
        try {
          codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
        } catch (_: MediaCodec.CodecException) {
          break
        } catch (_: IllegalStateException) {
          break
        }

      when {
        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
          if (forceStopLoops.get() || (!isRecording.get() && videoEosReceived)) break
        }
        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
          synchronized(muxerLock) {
            val muxer = mediaMuxer
            if (muxer != null && videoTrackIndex < 0) {
              videoTrackIndex = muxer.addTrack(codec.outputFormat)
              tryStartMuxerLocked()
            }
          }
        }
        outputIndex >= 0 -> {
          val encodedData = codec.getOutputBuffer(outputIndex)
          if (encodedData != null) {
            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

            if (!isConfig && bufferInfo.size > 0) {
              encodedData.position(bufferInfo.offset)
              encodedData.limit(bufferInfo.offset + bufferInfo.size)

              val rawPts = bufferInfo.presentationTimeUs
              if (videoBasePtsUs < 0L) {
                videoBasePtsUs = rawPts
              }
              val adjusted = rawPts - videoBasePtsUs - totalPausedUs.get()
              val monotonicPts =
                if (lastVideoPtsUs < 0L) {
                  maxOf(0L, adjusted)
                } else {
                  maxOf(lastVideoPtsUs + 1L, adjusted)
                }
              lastVideoPtsUs = monotonicPts
              bufferInfo.presentationTimeUs = monotonicPts

              writeOrQueueSample(
                isVideo = true,
                buffer = encodedData,
                info = bufferInfo
              )
            }

            try {
              codec.releaseOutputBuffer(outputIndex, false)
            } catch (_: Exception) {}

            if (isEos) {
              videoEosReceived = true
              break
            }
          } else {
            try {
              codec.releaseOutputBuffer(outputIndex, false)
            } catch (_: Exception) {}
          }
        }
      }
    }
  }

  private fun captureAudioLoop() {
    val recorder = audioRecord ?: return
    val codec = audioEncoder ?: return
    val readChunkSize = AUDIO_FRAME_READ_BYTES
    val pcmBuffer = ByteArray(readChunkSize)
    var totalAudioFrames = 0L

    while (isRecording.get()) {
      val bytesRead =
        try {
          recorder.read(pcmBuffer, 0, pcmBuffer.size)
        } catch (_: Exception) {
          -1
        }

      if (bytesRead <= 0) continue

      // When paused, drain AudioRecord so buffer stays fresh, but do not feed AAC encoder
      if (isPaused.get()) continue

      val inputIndex =
        try {
          codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
        } catch (_: Exception) {
          -1
        }

      if (inputIndex >= 0) {
        val inputBuffer = codec.getInputBuffer(inputIndex)
        if (inputBuffer != null) {
          inputBuffer.clear()
          val toCopy = min(bytesRead, inputBuffer.remaining())
          inputBuffer.put(pcmBuffer, 0, toCopy)
          val ptsUs = (totalAudioFrames * 1_000_000L) / AUDIO_SAMPLE_RATE
          totalAudioFrames += (toCopy / AUDIO_BYTES_PER_FRAME)
          try {
            codec.queueInputBuffer(inputIndex, 0, toCopy, ptsUs, 0)
          } catch (_: Exception) {}
        }
      }
    }

    // Signal end of stream to audio encoder
    val eosIndex =
      try {
        codec.dequeueInputBuffer(CODEC_TIMEOUT_US * 4)
      } catch (_: Exception) {
        -1
      }
    if (eosIndex >= 0) {
      val ptsUs = (totalAudioFrames * 1_000_000L) / AUDIO_SAMPLE_RATE
      try {
        codec.queueInputBuffer(eosIndex, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
      } catch (_: Exception) {}
    }
  }

  private fun drainAudioEncoderLoop() {
    val codec = audioEncoder ?: run {
      audioEosReceived = true
      return
    }
    val bufferInfo = MediaCodec.BufferInfo()

    while (true) {
      val outputIndex =
        try {
          codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
        } catch (_: MediaCodec.CodecException) {
          audioEosReceived = true
          break
        } catch (_: IllegalStateException) {
          audioEosReceived = true
          break
        }

      when {
        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
          if (forceStopLoops.get() || (!isRecording.get() && audioEosReceived)) break
        }
        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
          synchronized(muxerLock) {
            val muxer = mediaMuxer
            if (muxer != null && audioTrackIndex < 0) {
              audioTrackIndex = muxer.addTrack(codec.outputFormat)
              tryStartMuxerLocked()
            }
          }
        }
        outputIndex >= 0 -> {
          val encodedData = codec.getOutputBuffer(outputIndex)
          if (encodedData != null) {
            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

            if (!isConfig && bufferInfo.size > 0) {
              encodedData.position(bufferInfo.offset)
              encodedData.limit(bufferInfo.offset + bufferInfo.size)

              val candidatePts = bufferInfo.presentationTimeUs
              val monotonicPts =
                if (lastAudioPtsUs < 0L) {
                  maxOf(0L, candidatePts)
                } else {
                  maxOf(lastAudioPtsUs + 1L, candidatePts)
                }
              lastAudioPtsUs = monotonicPts
              bufferInfo.presentationTimeUs = monotonicPts

              writeOrQueueSample(
                isVideo = false,
                buffer = encodedData,
                info = bufferInfo
              )
            }

            try {
              codec.releaseOutputBuffer(outputIndex, false)
            } catch (_: Exception) {}

            if (isEos) {
              audioEosReceived = true
              break
            }
          } else {
            try {
              codec.releaseOutputBuffer(outputIndex, false)
            } catch (_: Exception) {}
          }
        }
      }
    }
  }

  private fun tryStartMuxerLocked() {
    if (muxerStarted) return
    val muxer = mediaMuxer ?: return
    val videoReady = videoTrackIndex >= 0
    val audioReady = !audioCaptureEnabled || audioTrackIndex >= 0
    if (videoReady && audioReady) {
      muxer.start()
      muxerStarted = true
      flushPendingSamplesLocked(muxer)
    }
  }

  private fun flushPendingSamplesLocked(muxer: MediaMuxer) {
    val info = MediaCodec.BufferInfo()
    for (sample in pendingVideoSamples) {
      info.set(0, sample.data.size, sample.presentationTimeUs, sample.flags)
      muxer.writeSampleData(videoTrackIndex, ByteBuffer.wrap(sample.data), info)
    }
    pendingVideoSamples.clear()

    if (audioTrackIndex >= 0) {
      for (sample in pendingAudioSamples) {
        info.set(0, sample.data.size, sample.presentationTimeUs, sample.flags)
        muxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(sample.data), info)
      }
    }
    pendingAudioSamples.clear()
  }

  private fun writeOrQueueSample(
    isVideo: Boolean,
    buffer: ByteBuffer,
    info: MediaCodec.BufferInfo
  ) {
    synchronized(muxerLock) {
      val muxer = mediaMuxer ?: return
      if (!muxerStarted) {
        val bytes = ByteArray(info.size)
        buffer.get(bytes)
        val sample = PendingSample(bytes, info.flags, info.presentationTimeUs)
        if (isVideo) {
          if (pendingVideoSamples.size < MAX_PENDING_SAMPLES) {
            pendingVideoSamples.add(sample)
          }
        } else {
          if (pendingAudioSamples.size < MAX_PENDING_SAMPLES) {
            pendingAudioSamples.add(sample)
          }
        }
      } else {
        val trackIndex = if (isVideo) videoTrackIndex else audioTrackIndex
        if (trackIndex >= 0) {
          try {
            muxer.writeSampleData(trackIndex, buffer, info)
          } catch (_: Exception) {}
        }
      }
    }
  }

  private fun stopRecordingInternal() {
    if (!isStopping.compareAndSet(false, true)) return
    unregisterShakeSensor()
    if (!isRecording.get()) {
      cleanupAndStopService()
      return
    }

    Thread(
        {
          // If stopped while paused, account for final paused duration and restore cleanly
          if (isPaused.get()) {
            val pauseStart = pauseStartNs.getAndSet(0L)
            if (pauseStart > 0L) {
              val deltaUs = ((System.nanoTime() - pauseStart) / 1000L).coerceAtLeast(0L)
              totalPausedUs.addAndGet(deltaUs)
            }
            isPaused.set(false)
          }

          isRecording.set(false)

          // 1. Signal end of input stream to video encoder BEFORE stopping muxer
          try {
            virtualDisplay?.setSurface(inputSurface)
          } catch (_: Exception) {}
          try {
            videoEncoder?.signalEndOfInputStream()
          } catch (_: Exception) {}

          // 2. Wait for audio capture + audio drain + video drain to receive EOS
          try {
            audioCaptureThread?.join(2500L)
          } catch (_: InterruptedException) {}
          try {
            audioDrainThread?.join(2500L)
          } catch (_: InterruptedException) {}
          try {
            videoDrainThread?.join(3500L)
          } catch (_: InterruptedException) {}
          try {
            timerThread?.join(500L)
          } catch (_: InterruptedException) {}

          forceStopLoops.set(true)

          // 3. Safely stop & release MediaMuxer inside try-catch
          synchronized(muxerLock) {
            try {
              if (muxerStarted) {
                mediaMuxer?.stop()
              }
            } catch (_: Exception) {}
            try {
              mediaMuxer?.release()
            } catch (_: Exception) {}
            mediaMuxer = null
            muxerStarted = false
          }

          // 4. Release codecs, display, projection
          releaseHardwareResources()

          // 5. Export valid MP4 to Movies/BrowserRecorder via MediaStore with IS_PENDING = 1 -> 0
          val savedPair = exportToMediaStore(tempOutputFile)
          tempOutputFile?.delete()
          tempOutputFile = null

          if (savedPair != null) {
            if (stoppedByShake.get()) {
              RecordingStateHolder.emitEvent(
                RecordingEvent.SafetyStopped(StopReason.SHAKE_TO_STOP)
              )
              sendBroadcast(
                Intent(ACTION_RECORDING_STOPPED_BY_SHAKE).setPackage(packageName)
              )
            } else {
              RecordingStateHolder.emitEvent(
                RecordingEvent.Saved(savedPair.first, savedPair.second)
              )
            }
          } else {
            RecordingStateHolder.emitEvent(
              RecordingEvent.Error("Gagal menyimpan video ke Galeri.")
            )
          }

          cleanupAndStopService()
        },
        "AdnWebRec-StopFinalizer"
      )
      .start()
  }

  private fun exportToMediaStore(sourceFile: File?): Pair<Uri, String>? {
    if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0L) return null

    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val displayName = "AdnWebRec_$timestamp.mp4"

    val values =
      ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, MediaStoreRepository.RELATIVE_FOLDER)
        put(MediaStore.Video.Media.IS_PENDING, 1)
      }

    val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val uri = contentResolver.insert(collection, values) ?: return null

    return try {
      contentResolver.openOutputStream(uri)?.use { out ->
        FileInputStream(sourceFile).use { input ->
          val buffer = ByteArray(65536)
          var bytesRead: Int
          while (input.read(buffer).also { bytesRead = it } != -1) {
            out.write(buffer, 0, bytesRead)
          }
          out.flush()
        }
      } ?: run {
        contentResolver.delete(uri, null, null)
        return null
      }

      val publishValues =
        ContentValues().apply {
          put(MediaStore.Video.Media.IS_PENDING, 0)
        }
      contentResolver.update(uri, publishValues, null, null)
      uri to displayName
    } catch (_: Exception) {
      try {
        contentResolver.delete(uri, null, null)
      } catch (_: Exception) {}
      null
    }
  }

  private fun releaseVideoEncoder() {
    try {
      videoEncoder?.stop()
    } catch (_: Exception) {}
    try {
      videoEncoder?.release()
    } catch (_: Exception) {}
    videoEncoder = null
    try {
      inputSurface?.release()
    } catch (_: Exception) {}
    inputSurface = null
  }

  private fun releaseHardwareResources() {
    try {
      virtualDisplay?.release()
    } catch (_: Exception) {}
    virtualDisplay = null

    releaseVideoEncoder()

    try {
      audioRecord?.stop()
    } catch (_: Exception) {}
    try {
      audioRecord?.release()
    } catch (_: Exception) {}
    audioRecord = null

    try {
      audioEncoder?.stop()
    } catch (_: Exception) {}
    try {
      audioEncoder?.release()
    } catch (_: Exception) {}
    audioEncoder = null

    try {
      mediaProjection?.unregisterCallback(projectionCallback)
    } catch (_: Exception) {}
    try {
      mediaProjection?.stop()
    } catch (_: Exception) {}
    mediaProjection = null
  }

  private fun cleanupAndStopService() {
    RecordingStateHolder.reset()
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun registerSafetyReceiver() {
    if (receiverRegistered) return
    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_BATTERY_LOW)
      }
    ContextCompat.registerReceiver(
      this,
      safetyReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED
    )
    receiverRegistered = true
  }

  private fun unregisterSafetyReceiver() {
    if (!receiverRegistered) return
    try {
      unregisterReceiver(safetyReceiver)
    } catch (_: Exception) {}
    receiverRegistered = false
  }

  private fun registerShakeSensor() {
    if (shakeSensorRegistered) return
    val mgr = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
    val accelerometer = mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
    sensorManager = mgr
    mgr.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    shakeSensorRegistered = true
  }

  private fun unregisterShakeSensor() {
    if (!shakeSensorRegistered) return
    try {
      sensorManager?.unregisterListener(this)
    } catch (_: Exception) {}
    shakeSensorRegistered = false
    firstShakeTimestampMs = 0L
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
    if (!shakeToStopEnabled || !isRecording.get() || isStopping.get()) return

    val x = event.values[0]
    val y = event.values[1]
    val z = event.values[2]
    val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH

    if (gForce >= shakeThresholdG) {
      val now = SystemClock.elapsedRealtime()
      val first = firstShakeTimestampMs
      if (first == 0L || (now - first) > SHAKE_WINDOW_MS) {
        firstShakeTimestampMs = now
      } else if ((now - first) >= SHAKE_MIN_INTERVAL_MS) {
        // Double-shake confirmed within 500ms window
        firstShakeTimestampMs = 0L
        stoppedByShake.set(true)
        triggerStopVibration()
        unregisterShakeSensor()
        stopRecordingInternal()
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  private fun triggerStopVibration() {
    try {
      val effect = VibrationEffect.createOneShot(150L, VibrationEffect.DEFAULT_AMPLITUDE)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager =
          getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vibratorManager?.defaultVibrator?.vibrate(effect)
      } else {
        @Suppress("DEPRECATION")
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vibrator?.vibrate(effect)
      }
    } catch (_: Exception) {}
  }

  override fun onDestroy() {
    unregisterShakeSensor()
    unregisterSafetyReceiver()
    if (isRecording.get() && !isStopping.get()) {
      isRecording.set(false)
      releaseHardwareResources()
      RecordingStateHolder.reset()
    }
    super.onDestroy()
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
    const val ACTION_START = "com.example.action.START_RECORDING"
    const val ACTION_PAUSE_RESUME = "com.example.action.PAUSE_RESUME"
    const val ACTION_STOP = "com.example.action.STOP_RECORDING"
    const val ACTION_RECORDING_STOPPED_BY_SHAKE =
      "com.example.action.RECORDING_STOPPED_BY_SHAKE"

    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_RESULT_DATA = "extra_result_data"
    const val EXTRA_RESOLUTION = "extra_resolution"
    const val EXTRA_FPS = "extra_fps"
    const val EXTRA_BITRATE = "extra_bitrate"
    const val EXTRA_ORIENTATION = "extra_orientation"
    const val EXTRA_SHAKE_ENABLED = "extra_shake_enabled"
    const val EXTRA_SHAKE_THRESHOLD_G = "extra_shake_threshold_g"

    private const val CHANNEL_ID = "browserec_recording_channel"
    private const val NOTIFICATION_ID = 4001

    private const val SHAKE_MIN_INTERVAL_MS = 100L
    private const val SHAKE_WINDOW_MS = 500L

    private const val CODEC_TIMEOUT_US = 10_000L
    private const val AUDIO_SAMPLE_RATE = 44100
    private const val AUDIO_CHANNEL_COUNT = 2
    private const val AUDIO_BYTES_PER_FRAME = 4 // 16-bit PCM * 2 channels
    private const val AUDIO_BITRATE = 128_000
    private const val AUDIO_MIN_BUFFER_BYTES = 8192
    private const val AUDIO_FRAME_READ_BYTES = 4096
    private const val MAX_PENDING_SAMPLES = 250
  }
}
