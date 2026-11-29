package com.example.webview

import org.json.JSONObject

object WebViewScripts {
  val BRIDGE_INJECTION_SCRIPT =
    """
    (function() {
      if (window.__cityDashboardBridgeInstalled) return;
      window.__cityDashboardBridgeInstalled = true;

      var blobStore = new Map();
      window.__cityDashboardBlobStore = blobStore;

      // 1. Track blob URLs so quick revokeObjectURL calls don't break async FileReader reads
      if (window.URL && typeof window.URL.createObjectURL === 'function') {
        var origCreateObjectURL = window.URL.createObjectURL.bind(window.URL);
        var origRevokeObjectURL = window.URL.revokeObjectURL
          ? window.URL.revokeObjectURL.bind(window.URL)
          : null;

        window.URL.createObjectURL = function(obj) {
          var url = origCreateObjectURL(obj);
          try {
            if (obj instanceof Blob) {
              blobStore.set(url, obj);
            }
          } catch (_) {}
          return url;
        };

        if (origRevokeObjectURL) {
          window.URL.revokeObjectURL = function(url) {
            setTimeout(function() {
              blobStore.delete(url);
              try { origRevokeObjectURL(url); } catch (_) {}
            }, 15000);
          };
        }
      }

      function sendBlobToAndroid(blob, filename, fallbackMime) {
        if (!window.AndroidBridge || typeof window.AndroidBridge.saveBase64File !== 'function') {
          return;
        }
        var reader = new FileReader();
        reader.onloadend = function() {
          if (typeof reader.result === 'string') {
            window.AndroidBridge.saveBase64File(
              reader.result,
              filename || 'City_Dashboard_Export.xlsx',
              blob.type || fallbackMime || ''
            );
          }
        };
        reader.readAsDataURL(blob);
      }

      function handleAnchorDownload(anchor) {
        if (!anchor) return false;
        var href = anchor.href || anchor.getAttribute('href') || '';
        if (!href) return false;

        var isBlob = href.indexOf('blob:') === 0;
        var isData = href.indexOf('data:') === 0;
        if (!isBlob && !isData) return false;

        var filename = anchor.download || anchor.getAttribute('download') || 'City_Dashboard_Export.xlsx';

        if (isData) {
          if (window.AndroidBridge && typeof window.AndroidBridge.saveBase64File === 'function') {
            window.AndroidBridge.saveBase64File(href, filename, '');
            return true;
          }
          return false;
        }

        var cachedBlob = blobStore.get(href);
        if (cachedBlob) {
          sendBlobToAndroid(cachedBlob, filename, '');
          return true;
        }

        fetch(href)
          .then(function(res) { return res.blob(); })
          .then(function(blob) { sendBlobToAndroid(blob, filename, ''); })
          .catch(function() {
            try {
              var xhr = new XMLHttpRequest();
              xhr.open('GET', href, true);
              xhr.responseType = 'blob';
              xhr.onload = function() {
                if (xhr.status === 200 || xhr.status === 0) {
                  sendBlobToAndroid(xhr.response, filename, '');
                }
              };
              xhr.send();
            } catch (_) {}
          });
        return true;
      }

      // 2. Intercept detached and DOM-attached <a download> clicks (used by SheetJS)
      var origAnchorClick = HTMLAnchorElement.prototype.click;
      HTMLAnchorElement.prototype.click = function() {
        if (handleAnchorDownload(this)) {
          return;
        }
        return origAnchorClick.apply(this, arguments);
      };

      document.addEventListener('click', function(event) {
        var target = event.target;
        while (target && target.tagName !== 'A') {
          target = target.parentElement;
        }
        if (target && handleAnchorDownload(target)) {
          event.preventDefault();
          event.stopPropagation();
        }
      }, true);

      // Hook legacy msSaveBlob / msSaveOrOpenBlob if called
      var saveBlobFallback = function(blob, filename) {
        sendBlobToAndroid(blob, filename || 'City_Dashboard_Export.xlsx', '');
        return true;
      };
      if (typeof navigator.msSaveOrOpenBlob === 'function' || !navigator.msSaveOrOpenBlob) {
        try { navigator.msSaveOrOpenBlob = saveBlobFallback; } catch (_) {}
      }
      if (typeof navigator.msSaveBlob === 'function' || !navigator.msSaveBlob) {
        try { navigator.msSaveBlob = saveBlobFallback; } catch (_) {}
      }

      // 3. Bridge navigator.clipboard.writeText to Android ClipboardManager
      var writeTextImpl = function(text) {
        return new Promise(function(resolve, reject) {
          try {
            var value = (text === undefined || text === null) ? '' : String(text);
            if (window.AndroidBridge && typeof window.AndroidBridge.copyToClipboard === 'function') {
              window.AndroidBridge.copyToClipboard(value);
              resolve();
            } else {
              reject(new Error('AndroidBridge unavailable'));
            }
          } catch (err) {
            reject(err);
          }
        });
      };

      try {
        if (typeof Clipboard !== 'undefined' && Clipboard.prototype) {
          Object.defineProperty(Clipboard.prototype, 'writeText', {
            value: writeTextImpl,
            configurable: true,
            writable: true
          });
        }
      } catch (_) {}

      try {
        if (!navigator.clipboard) {
          Object.defineProperty(navigator, 'clipboard', {
            value: { writeText: writeTextImpl },
            configurable: true
          });
        } else {
          Object.defineProperty(navigator.clipboard, 'writeText', {
            value: writeTextImpl,
            configurable: true,
            writable: true
          });
        }
      } catch (_) {
        try {
          Object.defineProperty(navigator, 'clipboard', {
            value: { writeText: writeTextImpl },
            configurable: true
          });
        } catch (__) {}
      }
    })();
    """
      .trimIndent()

  fun buildBlobFetchScript(blobUrl: String, fileName: String, mimeType: String): String {
    val quotedUrl = JSONObject.quote(blobUrl)
    val quotedName = JSONObject.quote(fileName)
    val quotedMime = JSONObject.quote(mimeType)
    return """
      (function() {
        var url = $quotedUrl;
        var fileName = $quotedName;
        var mimeType = $quotedMime;
        var cached = window.__cityDashboardBlobStore && window.__cityDashboardBlobStore.get(url);
        var processBlob = function(blob) {
          var reader = new FileReader();
          reader.onloadend = function() {
            if (typeof reader.result === 'string' && window.AndroidBridge) {
              window.AndroidBridge.saveBase64File(reader.result, fileName, blob.type || mimeType);
            }
          };
          reader.readAsDataURL(blob);
        };
        if (cached) {
          processBlob(cached);
        } else {
          fetch(url)
            .then(function(r) { return r.blob(); })
            .then(processBlob)
            .catch(function() {
              try {
                var xhr = new XMLHttpRequest();
                xhr.open('GET', url, true);
                xhr.responseType = 'blob';
                xhr.onload = function() {
                  if (xhr.status === 200 || xhr.status === 0) {
                    processBlob(xhr.response);
                  }
                };
                xhr.send();
              } catch (_) {}
            });
        }
      })();
    """
      .trimIndent()
  }
}
