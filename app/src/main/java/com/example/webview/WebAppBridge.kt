package com.example.webview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WebAppBridge(
  private val context: Context,
  private val currentUrlProvider: () -> String?,
  private val onNeedSafSave: (bytes: ByteArray, fileName: String, mimeType: String) -> Unit,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun saveBase64File(base64Data: String?, fileName: String?, mimeType: String?) {
    if (!isTrustedOrigin()) return
    if (base64Data.isNullOrBlank()) return

    scope.launch {
      DownloadSaver.saveBase64OrDataUrl(
        context = context.applicationContext,
        base64OrDataUrl = base64Data,
        rawFileName = fileName,
        rawMimeType = mimeType,
        onNeedSafSave = onNeedSafSave,
      )
    }
  }

  @JavascriptInterface
  fun copyToClipboard(text: String?) {
    if (!isTrustedOrigin()) return
    val value = text ?: ""
    mainHandler.post {
      val clipboard =
        context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
      clipboard?.setPrimaryClip(ClipData.newPlainText("City Dashboard", value))
    }
  }

  private fun isTrustedOrigin(): Boolean {
    val url = currentUrlProvider() ?: return false
    val host = Uri.parse(url).host ?: return false
    return host.equals(DashboardConfig.ALLOWED_HOST, ignoreCase = true)
  }
}
