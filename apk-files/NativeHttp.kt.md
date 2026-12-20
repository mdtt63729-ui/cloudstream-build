# NativeHttp.kt

**Add at:** `app/src/main/java/com/nuviomanager/app/NativeHttp.kt`  (new file)

What this file does:
- fetches any cross-origin URL with `HttpURLConnection` (no extra dependency, no OkHttp);
- returns the body plus `Access-Control-Allow-Origin: *`, so the page and its provider worker are never blocked;
- answers `OPTIONS` preflight with 204 + CORS headers, caps a response at 24 MB, and returns a readable 502 body instead of throwing.

`shouldInterceptRequest` runs off the UI thread, so the blocking call is safe here.

```kotlin
package com.nuviomanager.app

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches cross-origin requests natively and hands the response back to the WebView with
 * permissive CORS headers, so the bundled page (and its provider worker) is never blocked.
 */
object NativeHttp {

    const val UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Mobile Safari/537.36"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_BYTES = 24 * 1024 * 1024

    // Headers we must not copy back into the WebResourceResponse.
    private val DROP_RESPONSE = setOf(
        "content-length", "transfer-encoding", "connection", "keep-alive",
        "content-encoding", "content-security-policy", "x-frame-options"
    )

    // Headers we must not forward to the remote host.
    private val DROP_REQUEST = setOf(
        "host", "accept-encoding", "origin", "connection", "content-length", "user-agent"
    )

    fun fetch(request: WebResourceRequest): WebResourceResponse {
        val method = request.method?.uppercase() ?: "GET"

        if (method == "OPTIONS") {
            return WebResourceResponse(
                "text/plain", "utf-8", 204, "No Content",
                corsHeaders(), ByteArrayInputStream(ByteArray(0))
            )
        }
        if (method != "GET") return failure("unsupported method $method")

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(request.url.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = true
                setRequestProperty("User-Agent", request.requestHeaders["User-Agent"] ?: UA)
                setRequestProperty("Accept", request.requestHeaders["Accept"] ?: "*/*")
                setRequestProperty("Accept-Encoding", "identity")
                request.requestHeaders.forEach { (key, value) ->
                    if (DROP_REQUEST.none { it.equals(key, true) }) {
                        runCatching { setRequestProperty(key, value) }
                    }
                }
            }

            val code = conn.responseCode
            val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?: ByteArrayInputStream(ByteArray(0))
            val bytes = raw.use { it.readBytes().take(MAX_BYTES).toByteArray() }

            val mime = (conn.contentType ?: "application/octet-stream")
                .substringBefore(";").trim().ifEmpty { "application/octet-stream" }

            val textual = mime.startsWith("text/") ||
                mime.contains("json") || mime.contains("javascript") || mime.contains("xml")

            val headers = HashMap<String, String>(corsHeaders())
            conn.headerFields?.forEach { (key, values) ->
                if (key != null && !values.isNullOrEmpty() &&
                    DROP_RESPONSE.none { it.equals(key, true) }
                ) {
                    headers[key] = values.first()
                }
            }

            WebResourceResponse(
                mime,
                if (textual) "utf-8" else null,
                code,
                conn.responseMessage ?: "",
                headers,
                ByteArrayInputStream(bytes)
            )
        } catch (e: Exception) {
            failure("native fetch failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun corsHeaders(): MutableMap<String, String> = mutableMapOf(
        "Access-Control-Allow-Origin" to "*",
        "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
        "Access-Control-Allow-Headers" to "*",
        "Access-Control-Expose-Headers" to "*"
    )

    private fun failure(message: String): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        502,
        "Bad Gateway",
        corsHeaders(),
        ByteArrayInputStream(message.toByteArray())
    )
}
```
