package com.example

import com.example.webview.DownloadSaver
import org.junit.Assert.assertEquals
import org.junit.Test

class WebViewHelpersTest {
  @Test
  fun sanitizeFileName_preservesValidExcelName() {
    val result =
      DownloadSaver.sanitizeFileName(
        "city_metrics_2026.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      )
    assertEquals("city_metrics_2026.xlsx", result)
  }

  @Test
  fun sanitizeFileName_stripsPathTraversalAndIllegalChars() {
    val result =
      DownloadSaver.sanitizeFileName(
        "../../report:2026*.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      )
    assertEquals("report_2026_.xlsx", result)
  }

  @Test
  fun sanitizeFileName_addsMissingExtensionFromMime() {
    val result =
      DownloadSaver.sanitizeFileName(
        "export",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      )
    assertEquals("export.xlsx", result)
  }

  @Test
  fun resolveMimeType_detectsXlsxFromFilenameOverOctetStream() {
    val mime =
      DownloadSaver.resolveMimeType(
        rawFileName = "dashboard_export.xlsx",
        rawMimeType = "application/octet-stream",
        parsedDataUrlMime = null,
      )
    assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", mime)
  }
}
