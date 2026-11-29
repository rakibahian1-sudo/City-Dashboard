package com.example.webview

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.R
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.MidnightBg
import com.example.ui.theme.MidnightSurface
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CityDashboardScreen(
  viewModel: CityDashboardViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var pendingFilePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var pendingSafBytes by remember { mutableStateOf<ByteArray?>(null) }
  var pendingSafFileName by remember { mutableStateOf<String>("City_Dashboard_Export.xlsx") }
  val currentUrlRef = remember { AtomicReference<String?>(DashboardConfig.DASHBOARD_URL) }

  val fileChooserLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      val uris = FileChooserHelper.parseChooserResult(result.resultCode, result.data)
      pendingFilePathCallback?.onReceiveValue(uris)
      pendingFilePathCallback = null
    }

  val createDocumentLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
      val bytes = pendingSafBytes
      val fileName = pendingSafFileName
      pendingSafBytes = null
      if (uri != null && bytes != null) {
        coroutineScope.launch(Dispatchers.IO) {
          val saved =
            try {
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
              }
              true
            } catch (_: Exception) {
              false
            }
          val toastMsg =
            if (saved) context.getString(R.string.download_saved_toast, fileName)
            else context.getString(R.string.download_failed_toast, fileName)
          DownloadSaver.showToast(context, toastMsg)
        }
      }
    }

  BackHandler(enabled = uiState.canGoBack) {
    webViewRef?.let { webView ->
      if (webView.canGoBack()) {
        webView.goBack()
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      pendingFilePathCallback?.onReceiveValue(null)
      pendingFilePathCallback = null
      webViewRef?.apply {
        stopLoading()
        removeJavascriptInterface(DashboardConfig.JS_BRIDGE_NAME)
        (parent as? ViewGroup)?.removeView(this)
        destroy()
      }
      webViewRef = null
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(MidnightBg)
        .windowInsetsPadding(WindowInsets.safeDrawing),
  ) {
    AndroidView(
      modifier = Modifier.fillMaxSize().testTag("dashboard_webview_container"),
      factory = { ctx ->
        val swipeRefreshLayout =
          SwipeRefreshLayout(ctx).apply {
            layoutParams =
              ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
            setColorSchemeColors(
              android.graphics.Color.parseColor("#38BDF8"),
              android.graphics.Color.parseColor("#10B981"),
            )
            setProgressBackgroundColorSchemeColor(android.graphics.Color.parseColor("#0F172A"))
          }

        val webView =
          WebView(ctx).apply {
            layoutParams =
              ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
            setBackgroundColor(android.graphics.Color.parseColor(DashboardConfig.APP_BG_HEX))
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

            settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
              cacheMode = WebSettings.LOAD_DEFAULT
              allowFileAccess = false
              allowContentAccess = true
              useWideViewPort = true
              loadWithOverviewMode = true
              builtInZoomControls = false
              displayZoomControls = false
              javaScriptCanOpenWindowsAutomatically = true
            }

            val bridge =
              WebAppBridge(
                context = ctx,
                currentUrlProvider = { currentUrlRef.get() },
                onNeedSafSave = { bytes, fileName, _ ->
                  pendingSafBytes = bytes
                  pendingSafFileName = fileName
                  createDocumentLauncher.launch(fileName)
                },
              )
            addJavascriptInterface(bridge, DashboardConfig.JS_BRIDGE_NAME)

            webViewClient =
              object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): Boolean {
                  val targetUri = request?.url ?: return false
                  val scheme = targetUri.scheme?.lowercase()
                  if (scheme == "http" || scheme == "https") {
                    val host = targetUri.host.orEmpty()
                    if (host.equals(DashboardConfig.ALLOWED_HOST, ignoreCase = true)) {
                      return false
                    }
                    openExternalUri(ctx, targetUri)
                    return true
                  }
                  openExternalUri(ctx, targetUri)
                  return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                  super.onPageStarted(view, url, favicon)
                  currentUrlRef.set(url)
                  viewModel.onPageStarted()
                }

                override fun doUpdateVisitedHistory(
                  view: WebView?,
                  url: String?,
                  isReload: Boolean,
                ) {
                  super.doUpdateVisitedHistory(view, url, isReload)
                  currentUrlRef.set(url)
                  viewModel.updateCanGoBack(view?.canGoBack() == true)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  super.onPageFinished(view, url)
                  currentUrlRef.set(url)
                  if (isTrustedUrl(url)) {
                    view?.evaluateJavascript(WebViewScripts.BRIDGE_INJECTION_SCRIPT, null)
                  }
                  viewModel.onPageFinished(canGoBack = view?.canGoBack() == true)
                }

                override fun onReceivedError(
                  view: WebView?,
                  request: WebResourceRequest?,
                  error: WebResourceError?,
                ) {
                  super.onReceivedError(view, request, error)
                  if (request?.isForMainFrame == true) {
                    val code = error?.errorCode ?: ERROR_UNKNOWN
                    val desc = error?.description?.toString().orEmpty()
                    val isAborted = desc.contains("ERR_ABORTED", ignoreCase = true)
                    val isNetworkError =
                      !isAborted &&
                        code in
                          setOf(
                            ERROR_HOST_LOOKUP,
                            ERROR_CONNECT,
                            ERROR_TIMEOUT,
                            ERROR_IO,
                            ERROR_PROXY_AUTHENTICATION,
                            ERROR_UNKNOWN,
                          )
                    viewModel.onMainFrameError(isLikelyOfflineError = isNetworkError)
                  }
                }
              }

            webChromeClient =
              object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                  super.onProgressChanged(view, newProgress)
                  viewModel.onProgressChanged(
                    newProgress = newProgress,
                    canGoBack = view?.canGoBack() == true,
                  )
                }

                override fun onShowFileChooser(
                  webView: WebView?,
                  filePathCallback: ValueCallback<Array<Uri>>?,
                  fileChooserParams: FileChooserParams?,
                ): Boolean {
                  pendingFilePathCallback?.onReceiveValue(null)
                  pendingFilePathCallback = filePathCallback

                  return try {
                    val intent = FileChooserHelper.createChooserIntent(fileChooserParams)
                    fileChooserLauncher.launch(intent)
                    true
                  } catch (_: ActivityNotFoundException) {
                    try {
                      val fallbackIntent =
                        FileChooserHelper.createFallbackChooserIntent(fileChooserParams)
                      fileChooserLauncher.launch(fallbackIntent)
                      true
                    } catch (_: ActivityNotFoundException) {
                      pendingFilePathCallback?.onReceiveValue(null)
                      pendingFilePathCallback = null
                      false
                    }
                  }
                }
              }

            setDownloadListener(
              DownloadListener { url, _, contentDisposition, mimetype, _ ->
                if (url.isNullOrBlank()) return@DownloadListener
                val guessedName =
                  URLUtil.guessFileName(url, contentDisposition, mimetype).ifBlank {
                    "City_Dashboard_Export.xlsx"
                  }

                when {
                  url.startsWith("blob:", ignoreCase = true) -> {
                    evaluateJavascript(
                      WebViewScripts.buildBlobFetchScript(
                        blobUrl = url,
                        fileName = guessedName,
                        mimeType = mimetype.orEmpty(),
                      ),
                      null,
                    )
                  }
                  url.startsWith("data:", ignoreCase = true) -> {
                    coroutineScope.launch(Dispatchers.IO) {
                      DownloadSaver.saveBase64OrDataUrl(
                        context = ctx.applicationContext,
                        base64OrDataUrl = url,
                        rawFileName = guessedName,
                        rawMimeType = mimetype,
                        onNeedSafSave = { bytes, fileName, _ ->
                          pendingSafBytes = bytes
                          pendingSafFileName = fileName
                          createDocumentLauncher.launch(fileName)
                        },
                      )
                    }
                  }
                  url.startsWith("http://", ignoreCase = true) ||
                    url.startsWith("https://", ignoreCase = true) -> {
                    enqueueSystemDownload(ctx, url, guessedName, mimetype)
                  }
                }
              },
            )

            if (NetworkUtils.isNetworkAvailable(ctx)) {
              loadUrl(DashboardConfig.DASHBOARD_URL)
            }
          }

        swipeRefreshLayout.addView(webView)
        swipeRefreshLayout.setOnChildScrollUpCallback { _, _ ->
          webView.scrollY > 0 || webView.canScrollVertically(-1)
        }
        swipeRefreshLayout.setOnRefreshListener {
          if (viewModel.onPullToRefresh()) {
            val currentUrl = webView.url
            if (currentUrl.isNullOrBlank() || currentUrl == "about:blank") {
              webView.loadUrl(DashboardConfig.DASHBOARD_URL)
            } else {
              webView.reload()
            }
          } else {
            swipeRefreshLayout.isRefreshing = false
          }
        }

        webViewRef = webView
        swipeRefreshLayout
      },
      update = { swipeRefreshLayout ->
        if (swipeRefreshLayout.isRefreshing != uiState.isRefreshing) {
          swipeRefreshLayout.isRefreshing = uiState.isRefreshing
        }
        webViewRef?.let { webView ->
          val desiredVisibility = if (uiState.isOffline) View.INVISIBLE else View.VISIBLE
          if (webView.visibility != desiredVisibility) {
            webView.visibility = desiredVisibility
          }
        }
      },
    )

    // Initial cold-start loading overlay before first render completes
    AnimatedVisibility(
      visible = uiState.isLoading && !uiState.hasLoadedOnce && !uiState.isOffline,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.Center),
    ) {
      CircularProgressIndicator(
        modifier = Modifier.size(40.dp).testTag("initial_loading_indicator"),
        color = CyanAccent,
        trackColor = MidnightSurface,
        strokeWidth = 3.dp,
      )
    }

    // Subtle top progress bar during page loads
    AnimatedVisibility(
      visible = uiState.isLoading && !uiState.isOffline && !uiState.isRefreshing,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      LinearProgressIndicator(
        progress = { (uiState.progress.coerceIn(5, 100)) / 100f },
        modifier = Modifier.fillMaxWidth().height(3.dp).testTag("top_progress_indicator"),
        color = CyanAccent,
        trackColor = Color.Transparent,
      )
    }

    // Friendly offline screen with Retry button
    AnimatedVisibility(
      visible = uiState.isOffline,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      OfflineScreen(
        onRetry = {
          if (viewModel.onRetryClicked()) {
            webViewRef?.let { webView ->
              val currentUrl = webView.url
              if (currentUrl.isNullOrBlank() || currentUrl == "about:blank") {
                webView.loadUrl(DashboardConfig.DASHBOARD_URL)
              } else {
                webView.reload()
              }
            }
          }
        },
      )
    }
  }
}

private fun isTrustedUrl(url: String?): Boolean {
  if (url.isNullOrBlank()) return false
  val host = Uri.parse(url).host ?: return false
  return host.equals(DashboardConfig.ALLOWED_HOST, ignoreCase = true)
}

private fun openExternalUri(context: Context, uri: Uri) {
  try {
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
  } catch (_: ActivityNotFoundException) {}
}

private fun enqueueSystemDownload(
  context: Context,
  url: String,
  fileName: String,
  mimeType: String?,
) {
  try {
    val request =
      DownloadManager.Request(Uri.parse(url)).apply {
        setTitle(fileName)
        setMimeType(DownloadSaver.resolveMimeType(fileName, mimeType, null))
        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
      }
    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
    manager?.enqueue(request)
    DownloadSaver.showToast(context, context.getString(R.string.download_saved_toast, fileName))
  } catch (_: Exception) {
    DownloadSaver.showToast(context, context.getString(R.string.download_failed_toast, fileName))
  }
}
