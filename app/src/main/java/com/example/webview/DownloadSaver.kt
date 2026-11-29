package com.example.webview

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.R
import java.io.File
import java.io.FileOutputStream

object DownloadSaver {
  private const val XLSX_MIME =
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
  private const val XLS_MIME = "application/vnd.ms-excel"
  private const val CSV_MIME = "text/csv"
  private const val DEFAULT_FILE_NAME = "City_Dashboard_Export.xlsx"

  private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

  fun saveBase64OrDataUrl(
    context: Context,
    base64OrDataUrl: String,
    rawFileName: String?,
    rawMimeType: String?,
    onNeedSafSave: ((bytes: ByteArray, fileName: String, mimeType: String) -> Unit)? = null,
  ) {
    val (parsedMime, cleanBase64) = parseDataUrl(base64OrDataUrl)
    val bytes =
      try {
        Base64.decode(cleanBase64.trim(), Base64.DEFAULT)
      } catch (_: IllegalArgumentException) {
        showToast(
          context,
          context.getString(R.string.download_failed_toast, sanitizeFileName(rawFileName, null)),
        )
        return
      }

    val effectiveMime = resolveMimeType(rawFileName, rawMimeType, parsedMime)
    val fileName = sanitizeFileName(rawFileName, effectiveMime)
    saveBytesToDownloads(context, bytes, fileName, effectiveMime, onNeedSafSave)
  }

  fun saveBytesToDownloads(
    context: Context,
    bytes: ByteArray,
    fileName: String,
    mimeType: String,
    onNeedSafSave: ((bytes: ByteArray, fileName: String, mimeType: String) -> Unit)? = null,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val savedName = saveViaMediaStore(context, bytes, fileName, mimeType)
      if (savedName != null) {
        showToast(context, context.getString(R.string.download_saved_toast, savedName))
      } else {
        showToast(context, context.getString(R.string.download_failed_toast, fileName))
      }
      return
    }

    val hasWritePermission =
      ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED

    if (hasWritePermission) {
      val savedName = saveToLegacyDownloadsDir(context, bytes, fileName, mimeType)
      if (savedName != null) {
        showToast(context, context.getString(R.string.download_saved_toast, savedName))
      } else {
        showToast(context, context.getString(R.string.download_failed_toast, fileName))
      }
    } else if (onNeedSafSave != null) {
      mainHandler.post { onNeedSafSave(bytes, fileName, mimeType) }
    } else {
      showToast(context, context.getString(R.string.download_failed_toast, fileName))
    }
  }

  private fun saveViaMediaStore(
    context: Context,
    bytes: ByteArray,
    fileName: String,
    mimeType: String,
  ): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val resolver = context.contentResolver
    val values =
      ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
      }

    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
      resolver.openOutputStream(uri)?.use { output ->
        output.write(bytes)
        output.flush()
      } ?: run {
        resolver.delete(uri, null, null)
        return null
      }

      val completedValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
      resolver.update(uri, completedValues, null, null)

      var actualName = fileName
      resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use {
        cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
          if (index >= 0) {
            actualName = cursor.getString(index) ?: fileName
          }
        }
      }
      actualName
    } catch (_: Exception) {
      resolver.delete(uri, null, null)
      null
    }
  }

  @Suppress("DEPRECATION")
  private fun saveToLegacyDownloadsDir(
    context: Context,
    bytes: ByteArray,
    fileName: String,
    mimeType: String,
  ): String? {
    return try {
      val downloadsDir =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      if (!downloadsDir.exists()) {
        downloadsDir.mkdirs()
      }
      val targetFile = resolveUniqueFile(downloadsDir, fileName)
      FileOutputStream(targetFile).use { output ->
        output.write(bytes)
        output.flush()
      }
      MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf(mimeType), null)
      targetFile.name
    } catch (_: Exception) {
      null
    }
  }

  private fun resolveUniqueFile(directory: File, desiredName: String): File {
    var candidate = File(directory, desiredName)
    if (!candidate.exists()) return candidate

    val dotIndex = desiredName.lastIndexOf('.')
    val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
    val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""

    var counter = 1
    while (candidate.exists()) {
      candidate = File(directory, "$base ($counter)$ext")
      counter++
    }
    return candidate
  }

  private fun parseDataUrl(input: String): Pair<String?, String> {
    if (!input.startsWith("data:", ignoreCase = true)) {
      return null to input
    }
    val commaIndex = input.indexOf(',')
    if (commaIndex == -1) {
      return null to input
    }
    val header = input.substring(5, commaIndex)
    val payload = input.substring(commaIndex + 1)
    val mimePart = header.substringBefore(';').takeIf { it.contains('/') }
    return mimePart to payload
  }

  fun resolveMimeType(
    rawFileName: String?,
    rawMimeType: String?,
    parsedDataUrlMime: String?,
  ): String {
    val fileNameLower = rawFileName?.lowercase().orEmpty()
    if (fileNameLower.endsWith(".xlsx")) return XLSX_MIME
    if (fileNameLower.endsWith(".xls")) return XLS_MIME
    if (fileNameLower.endsWith(".csv")) return CSV_MIME

    val candidate =
      listOf(rawMimeType, parsedDataUrlMime)
        .firstOrNull { !it.isNullOrBlank() && it != "application/octet-stream" }
    if (candidate != null) return candidate

    val ext = MimeTypeMap.getFileExtensionFromUrl(rawFileName.orEmpty())
    if (!ext.isNullOrBlank()) {
      val mapped = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
      if (!mapped.isNullOrBlank()) return mapped
    }
    return XLSX_MIME
  }

  fun sanitizeFileName(rawFileName: String?, mimeType: String?): String {
    val stripped =
      rawFileName
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        ?.trim()
        .orEmpty()

    if (stripped.isNotBlank() && stripped != "." && stripped != "..") {
      if (stripped.contains('.')) return stripped
      val ext =
        when (mimeType) {
          XLSX_MIME -> "xlsx"
          XLS_MIME -> "xls"
          CSV_MIME -> "csv"
          else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        }
      return if (!ext.isNullOrBlank()) "$stripped.$ext" else stripped
    }

    return when (mimeType) {
      XLS_MIME -> "City_Dashboard_Export.xls"
      CSV_MIME -> "City_Dashboard_Export.csv"
      else -> DEFAULT_FILE_NAME
    }
  }

  fun showToast(context: Context, message: String) {
    mainHandler.post { Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
  }
}
