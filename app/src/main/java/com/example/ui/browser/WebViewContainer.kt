package com.example.ui.browser

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.example.viewmodel.UiCommand
import kotlinx.coroutines.flow.SharedFlow

private const val MODERN_CHROME_MOBILE_UA =
  "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewContainer(
  initialUrl: String,
  commands: SharedFlow<UiCommand>,
  canGoBack: Boolean,
  onNavigationStateChanged: (url: String, canGoBack: Boolean, canGoForward: Boolean, isLoading: Boolean) -> Unit,
  onProgressChanged: (Int) -> Unit,
  onTitleChanged: (String) -> Unit,
  onVideoCustomFullscreenChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var customViewContainerRef by remember { mutableStateOf<FrameLayout?>(null) }
  var customView by remember { mutableStateOf<View?>(null) }
  var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  val isInCustomFullscreen = customView != null

  // Handle Android system Back button cleanly for custom fullscreen video and web history
  BackHandler(enabled = isInCustomFullscreen || canGoBack) {
    if (isInCustomFullscreen) {
      customViewCallback?.onCustomViewHidden()
    } else {
      webViewRef?.let { wv ->
        if (wv.canGoBack()) {
          wv.goBack()
        }
      }
    }
  }

  LaunchedEffect(commands) {
    commands.collect { command ->
      val wv = webViewRef ?: return@collect
      when (command) {
        is UiCommand.LoadUrl -> wv.loadUrl(command.url)
        is UiCommand.GoBack -> if (wv.canGoBack()) wv.goBack()
        is UiCommand.GoForward -> if (wv.canGoForward()) wv.goForward()
        is UiCommand.Reload -> wv.reload()
        is UiCommand.StopLoading -> wv.stopLoading()
        is UiCommand.RequestDeletePermission -> Unit
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    AndroidView(
      modifier = Modifier.fillMaxSize().testTag("browser_webview"),
      factory = { ctx ->
        val rootContainer = FrameLayout(ctx).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
          )
        }

        val fullscreenOverlay = FrameLayout(ctx).apply {
          layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
          )
          visibility = View.GONE
          setBackgroundColor(android.graphics.Color.BLACK)
        }

        val wv = WebView(ctx).apply {
          layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
          )
          // Hardware acceleration for smooth 60fps scrolling & video playback
          setLayerType(View.LAYER_TYPE_HARDWARE, null)

          settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            javaScriptCanOpenWindowsAutomatically = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = MODERN_CHROME_MOBILE_UA
          }

          val webViewInstance = this
          CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webViewInstance, true)
          }

          webViewClient =
            object : WebViewClient() {
              override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
              ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                  return false
                }
                return try {
                  val intent = Intent(Intent.ACTION_VIEW, uri)
                  intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  context.startActivity(intent)
                  true
                } catch (_: Exception) {
                  true
                }
              }

              override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (view != null && url != null) {
                  onNavigationStateChanged(url, view.canGoBack(), view.canGoForward(), true)
                }
              }

              override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                if (view != null && url != null) {
                  onNavigationStateChanged(url, view.canGoBack(), view.canGoForward(), false)
                }
              }

              override fun doUpdateVisitedHistory(
                view: WebView?,
                url: String?,
                isReload: Boolean
              ) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (view != null && url != null) {
                  onNavigationStateChanged(url, view.canGoBack(), view.canGoForward(), false)
                }
              }
            }

          webChromeClient =
            object : WebChromeClient() {
              override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onProgressChanged(newProgress)
              }

              override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                if (!title.isNullOrBlank()) {
                  onTitleChanged(title)
                }
              }

              override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                if (customView != null) {
                  callback?.onCustomViewHidden()
                  return
                }
                customView = view
                customViewCallback = callback
                fullscreenOverlay.removeAllViews()
                fullscreenOverlay.addView(
                  view,
                  FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                  )
                )
                fullscreenOverlay.visibility = View.VISIBLE
                this@apply.visibility = View.GONE
                onVideoCustomFullscreenChanged(true)
              }

              override fun onHideCustomView() {
                val activeView = customView ?: return
                fullscreenOverlay.removeView(activeView)
                fullscreenOverlay.visibility = View.GONE
                this@apply.visibility = View.VISIBLE
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                onVideoCustomFullscreenChanged(false)
              }
            }

          loadUrl(initialUrl)
        }

        webViewRef = wv
        customViewContainerRef = fullscreenOverlay
        rootContainer.addView(wv)
        rootContainer.addView(fullscreenOverlay)
        rootContainer
      },
      update = { /* State updates handled via SharedFlow commands to avoid reloading WebView */ }
    )
  }
}
