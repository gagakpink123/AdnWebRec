package com.example

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MediaStoreRepository
import com.example.data.RecordOrientation
import com.example.data.RecordedVideo
import com.example.data.RecordingSettings
import com.example.service.RecordingEvent
import com.example.service.RecordingStatus
import com.example.service.ScreenRecordService
import com.example.service.StopReason
import com.example.ui.browser.BrowserTopBar
import com.example.ui.browser.WebViewContainer
import com.example.ui.countdown.CountdownOverlay
import com.example.ui.floating.FloatingControlMenu
import com.example.ui.gallery.RecordingsGalleryDialog
import com.example.ui.settings.SettingsDialog
import com.example.ui.theme.LocalNeobrutalPalette
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NeoBrutalContainer
import com.example.viewmodel.BrowserViewModel
import com.example.viewmodel.UiCommand
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val viewModel: BrowserViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        AdnWebRecApp(
          activity = this,
          viewModel = viewModel
        )
      }
    }
  }
}

@Composable
private fun AdnWebRecApp(
  activity: ComponentActivity,
  viewModel: BrowserViewModel
) {
  val context = LocalContext.current
  val palette = LocalNeobrutalPalette.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()

  var pendingDeleteUri by remember { mutableStateOf<Uri?>(null) }
  var wasFullscreenBeforeRecording by remember { mutableStateOf(false) }

  val isActivelyRecording = recordingState.status != RecordingStatus.IDLE
  val effectiveImmersive =
    uiState.isFullscreen || uiState.isVideoCustomFullscreen || isActivelyRecording

  // Apply Immersive Fullscreen, FLAG_KEEP_SCREEN_ON, and Orientation Lock during recording
  LaunchedEffect(effectiveImmersive, isActivelyRecording, uiState.settings.orientation) {
    val window = activity.window
    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
    insetsController.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

    if (effectiveImmersive) {
      insetsController.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      insetsController.show(WindowInsetsCompat.Type.systemBars())
    }

    if (isActivelyRecording) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      activity.requestedOrientation =
        when (uiState.settings.orientation) {
          RecordOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
          RecordOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
          RecordOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  // Register BroadcastReceiver for Shake-to-Stop completion
  DisposableEffect(context) {
    val shakeStopReceiver =
      object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          if (intent?.action == ScreenRecordService.ACTION_RECORDING_STOPPED_BY_SHAKE) {
            viewModel.setFullscreen(wasFullscreenBeforeRecording)
            viewModel.refreshRecordings()
            Toast.makeText(
                context,
                context.getString(R.string.msg_recording_stopped_shake),
                Toast.LENGTH_LONG
              )
              .show()
          }
        }
      }

    val filter = IntentFilter(ScreenRecordService.ACTION_RECORDING_STOPPED_BY_SHAKE)
    ContextCompat.registerReceiver(
      context,
      shakeStopReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED
    )

    onDispose {
      try {
        context.unregisterReceiver(shakeStopReceiver)
      } catch (_: Exception) {}
      activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
  }

  BackHandler(enabled = uiState.isFullscreen && !isActivelyRecording && !uiState.isVideoCustomFullscreen) {
    viewModel.setFullscreen(false)
  }

  val projectionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val resultData = result.data
      if (result.resultCode == Activity.RESULT_OK && resultData != null) {
        wasFullscreenBeforeRecording = uiState.isFullscreen
        val startAction = {
          viewModel.setFullscreen(true)
          startRecordingService(
            context = context,
            resultCode = result.resultCode,
            resultData = resultData,
            settings = uiState.settings
          )
        }
        if (uiState.settings.countdownEnabled) {
          viewModel.runCountdownThen(startAction)
        } else {
          startAction()
        }
      }
    }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
      val audioGranted =
        grants[Manifest.permission.RECORD_AUDIO]
          ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED)

      if (audioGranted) {
        val mgr =
          context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
      } else {
        coroutineScope.launch {
          snackbarHostState.showSnackbar(
            context.getString(R.string.msg_audio_permission_required)
          )
        }
      }
    }

  val deletePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        pendingDeleteUri?.let { uri ->
          coroutineScope.launch {
            MediaStoreRepository.deleteRecording(context, uri)
            viewModel.refreshRecordings()
          }
        }
      }
      pendingDeleteUri = null
    }

  LaunchedEffect(Unit) {
    launch {
      viewModel.commands.collect { cmd ->
        if (cmd is UiCommand.RequestDeletePermission) {
          pendingDeleteUri = cmd.pendingUri
          deletePermissionLauncher.launch(IntentSenderRequest.Builder(cmd.intentSender).build())
        }
      }
    }

    launch {
      viewModel.recordingEvents.collect { event ->
        when (event) {
          is RecordingEvent.Saved -> {
            viewModel.setFullscreen(wasFullscreenBeforeRecording)
            viewModel.refreshRecordings()
            snackbarHostState.showSnackbar(context.getString(R.string.msg_recording_saved))
          }
          is RecordingEvent.SafetyStopped -> {
            viewModel.setFullscreen(wasFullscreenBeforeRecording)
            viewModel.refreshRecordings()
            when (event.reason) {
              StopReason.SCREEN_OFF ->
                snackbarHostState.showSnackbar(
                  context.getString(R.string.msg_recording_stopped_screen_off)
                )
              StopReason.BATTERY_LOW ->
                snackbarHostState.showSnackbar(
                  context.getString(R.string.msg_recording_stopped_battery)
                )
              StopReason.SHAKE_TO_STOP -> Unit // Handled by ACTION_RECORDING_STOPPED_BY_SHAKE Toast
            }
          }
          is RecordingEvent.Error -> {
            viewModel.setFullscreen(wasFullscreenBeforeRecording)
            snackbarHostState.showSnackbar(
              context.getString(R.string.msg_recording_error, event.message)
            )
          }
        }
      }
    }
  }

  val requestStartRecording: () -> Unit = {
    if (recordingState.status == RecordingStatus.IDLE && uiState.countdownValue == null) {
      val needed = mutableListOf<String>()
      if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
        PackageManager.PERMISSION_GRANTED
      ) {
        needed.add(Manifest.permission.RECORD_AUDIO)
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
      ) {
        needed.add(Manifest.permission.POST_NOTIFICATIONS)
      }

      if (needed.isNotEmpty()) {
        permissionLauncher.launch(needed.toTypedArray())
      } else {
        val mgr =
          context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
      }
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = palette.cream,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
      ) { data ->
        NeoBrutalContainer(
          backgroundColor = palette.yellow,
          borderWidth = 2.5.dp,
          shadowOffset = 4.dp,
          cornerRadius = 4.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = data.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Black,
            color = palette.black,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
          )
        }
      }
    }
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
          visible = !effectiveImmersive,
          enter = expandVertically(),
          exit = shrinkVertically()
        ) {
          BrowserTopBar(
            urlText = uiState.urlBarText,
            canGoBack = uiState.canGoBack,
            canGoForward = uiState.canGoForward,
            isLoading = uiState.isLoading,
            loadingProgress = uiState.loadingProgress,
            isSettingsEnabled = !isActivelyRecording,
            onUrlTextChange = viewModel::onUrlBarTextChanged,
            onSubmitUrl = viewModel::submitUrl,
            onBackClick = viewModel::goBack,
            onForwardClick = viewModel::goForward,
            onRefreshClick = viewModel::refreshOrStop,
            onGalleryClick = viewModel::openGallery,
            onSettingsClick = viewModel::openSettings,
            onFullscreenClick = viewModel::toggleFullscreen
          )
        }

        val webViewModifier =
          if (effectiveImmersive) {
            Modifier.weight(1f).fillMaxWidth()
          } else {
            Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()
          }

        WebViewContainer(
          initialUrl = BrowserViewModel.DEFAULT_HOME_URL,
          commands = viewModel.commands,
          canGoBack = uiState.canGoBack,
          onNavigationStateChanged = viewModel::onNavigationStateChanged,
          onProgressChanged = viewModel::onProgressChanged,
          onTitleChanged = viewModel::onTitleChanged,
          onVideoCustomFullscreenChanged = viewModel::onVideoCustomFullscreenChanged,
          modifier = webViewModifier
        )
      }

      if (uiState.countdownValue == null && !uiState.isVideoCustomFullscreen) {
        FloatingControlMenu(
          recordingStatus = recordingState.status,
          elapsedSeconds = recordingState.elapsedSeconds,
          isFullscreen = uiState.isFullscreen,
          onStartRecClick = requestStartRecording,
          onSettingsClick = viewModel::openSettings,
          onFullscreenToggleClick = viewModel::toggleFullscreen,
          onPauseResumeClick = { sendServiceAction(context, ScreenRecordService.ACTION_PAUSE_RESUME) },
          onStopClick = { sendServiceAction(context, ScreenRecordService.ACTION_STOP) }
        )
      }

      CountdownOverlay(
        countdownValue = uiState.countdownValue,
        modifier = Modifier.align(Alignment.Center)
      )

      if (uiState.showSettingsDialog && !isActivelyRecording) {
        SettingsDialog(
          settings = uiState.settings,
          onSettingsChange = viewModel::updateSettings,
          onDismiss = viewModel::closeSettings
        )
      }

      if (uiState.showGalleryDialog) {
        RecordingsGalleryDialog(
          recordings = uiState.recordings,
          isLoading = uiState.isLoadingRecordings,
          onPlayClick = { video -> playVideo(context, video, snackbarHostState, coroutineScope) },
          onShareClick = { video -> shareVideo(context, video) },
          onDeleteConfirm = viewModel::deleteRecording,
          onDismiss = viewModel::closeGallery
        )
      }
    }
  }
}

private fun startRecordingService(
  context: Context,
  resultCode: Int,
  resultData: Intent,
  settings: RecordingSettings
) {
  val serviceIntent =
    Intent(context, ScreenRecordService::class.java).apply {
      action = ScreenRecordService.ACTION_START
      putExtra(ScreenRecordService.EXTRA_RESULT_CODE, resultCode)
      putExtra(ScreenRecordService.EXTRA_RESULT_DATA, resultData)
      putExtra(ScreenRecordService.EXTRA_RESOLUTION, settings.resolution.name)
      putExtra(ScreenRecordService.EXTRA_FPS, settings.frameRate.fps)
      putExtra(ScreenRecordService.EXTRA_BITRATE, settings.bitrate.bps)
      putExtra(ScreenRecordService.EXTRA_ORIENTATION, settings.orientation.name)
      putExtra(ScreenRecordService.EXTRA_SHAKE_ENABLED, settings.shakeToStopEnabled)
      putExtra(
        ScreenRecordService.EXTRA_SHAKE_THRESHOLD_G,
        settings.shakeSensitivity.thresholdG
      )
    }
  ContextCompat.startForegroundService(context, serviceIntent)
}

private fun sendServiceAction(context: Context, actionName: String) {
  val intent = Intent(context, ScreenRecordService::class.java).apply { action = actionName }
  context.startService(intent)
}

private fun playVideo(
  context: Context,
  video: RecordedVideo,
  snackbarHostState: SnackbarHostState,
  scope: kotlinx.coroutines.CoroutineScope
) {
  val intent =
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(video.uri, "video/mp4")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  try {
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    scope.launch {
      snackbarHostState.showSnackbar(context.getString(R.string.msg_no_video_player))
    }
  }
}

private fun shareVideo(context: Context, video: RecordedVideo) {
  val shareIntent =
    Intent(Intent.ACTION_SEND).apply {
      type = "video/mp4"
      putExtra(Intent.EXTRA_STREAM, video.uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  context.startActivity(
    Intent.createChooser(shareIntent, context.getString(R.string.msg_share_chooser))
  )
}
