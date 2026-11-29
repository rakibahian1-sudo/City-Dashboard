package com.example.webview

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient

object FileChooserHelper {
  private val EXTENSION_MIME_OVERRIDES =
    mapOf(
      "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      "xls" to "application/vnd.ms-excel",
      "xlsm" to "application/vnd.ms-excel.sheet.macroEnabled.12",
      "csv" to "text/csv",
      "tsv" to "text/tab-separated-values",
      "json" to "application/json",
      "pdf" to "application/pdf",
    )

  fun createChooserIntent(params: WebChromeClient.FileChooserParams?): Intent {
    return buildDocumentIntent(Intent.ACTION_OPEN_DOCUMENT, params)
  }

  fun createFallbackChooserIntent(params: WebChromeClient.FileChooserParams?): Intent {
    return buildDocumentIntent(Intent.ACTION_GET_CONTENT, params)
  }

  private fun buildDocumentIntent(
    action: String,
    params: WebChromeClient.FileChooserParams?,
  ): Intent {
    val allowMultiple =
      params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE

    val mimeTypes = resolveMimeTypes(params?.acceptTypes)

    return Intent(action).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      type = "*/*"
      if (mimeTypes.isNotEmpty() && !mimeTypes.contains("*/*")) {
        putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes.toTypedArray())
      }
      if (allowMultiple) {
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
      }
    }
  }

  fun parseChooserResult(resultCode: Int, data: Intent?): Array<Uri>? {
    if (resultCode != Activity.RESULT_OK || data == null) {
      return null
    }

    val uris = mutableListOf<Uri>()
    val clipData = data.clipData
    if (clipData != null && clipData.itemCount > 0) {
      for (index in 0 until clipData.itemCount) {
        clipData.getItemAt(index)?.uri?.let { uris.add(it) }
      }
    } else {
      data.data?.let { uris.add(it) }
    }

    return if (uris.isNotEmpty()) uris.toTypedArray() else null
  }

  private fun resolveMimeTypes(acceptTypes: Array<String>?): List<String> {
    if (acceptTypes.isNullOrEmpty()) return emptyList()

    val resolved = linkedSetOf<String>()
    for (rawEntry in acceptTypes) {
      for (token in rawEntry.split(',')) {
        val item = token.trim().lowercase()
        if (item.isBlank()) continue

        if (item == "*/*") {
          return emptyList()
        } else if (item.contains('/')) {
          resolved.add(item)
        } else {
          val ext = item.removePrefix(".")
          val overrideMime = EXTENSION_MIME_OVERRIDES[ext]
          if (overrideMime != null) {
            resolved.add(overrideMime)
            if (ext == "csv") {
              resolved.add("text/comma-separated-values")
              resolved.add("application/csv")
            }
          } else {
            val systemMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!systemMime.isNullOrBlank()) {
              resolved.add(systemMime)
            } else {
              // Unknown extension filter — allow all files so user is never blocked
              return emptyList()
            }
          }
        }
      }
    }
    return resolved.toList()
  }
}
