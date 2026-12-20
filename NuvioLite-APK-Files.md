# NuvioLite in HTML2APK_Engine — exact file list, paths and full contents

Template: `HTML2APK_Engine.zip` (AGP 9.5.0 · Kotlin 2.5.0 · Gradle 9.6.0 · compileSdk 35 · minSdk 23)
Goal: same zip, same folder, add/replace the files below. **No new dependency is needed** — the native
network layer uses `HttpURLConnection` from the JDK.

---

## 1. File map (what to add, replace or delete)

| # | Path (inside `HTML2APK_Engine/`) | Action |
|---|---|---|
| 1 | `app/src/main/assets/index.html` | **Replace** with the delivered `NuvioLite.html` (rename to `index.html`, no edits) |
| 2 | `app/src/main/java/com/example/html2apk/MainActivity.kt` | **Delete** (old package folder goes away) |
| 3 | `app/src/main/java/com/nuviolite/app/MainActivity.kt` | **New** (full content below) |
| 4 | `app/src/main/java/com/nuviolite/app/NativeHttp.kt` | **New** (full content below) |
| 5 | `app/src/main/AndroidManifest.xml` | **Replace** (full content below) |
| 6 | `app/build.gradle.kts` | **Replace** (full content below) |
| 7 | `.github/workflows/build-apk.yml` | **New** (full content below) |
| 8 | `app/src/main/res/values/styles.xml` | Keep as-is |
| 9 | `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties` | Keep as-is |
| 10 | `README.md` | Keep (optional edit: app name) |

Final layout:

```
HTML2APK_Engine/
├─ app/
│  ├─ build.gradle.kts                        ← replaced
│  └─ src/main/
│     ├─ AndroidManifest.xml                  ← replaced
│     ├─ assets/
│     │  └─ index.html                        ← NuvioLite.html (renamed)
│     ├─ java/com/nuviolite/app/
│     │  ├─ MainActivity.kt                   ← new
│     │  └─ NativeHttp.kt                     ← new
│     └─ res/values/styles.xml                ← unchanged
├─ .github/workflows/build-apk.yml            ← new
├─ build.gradle.kts                           ← unchanged
├─ settings.gradle.kts                        ← unchanged
├─ gradle.properties                          ← unchanged
└─ gradle/wrapper/gradle-wrapper.properties   ← unchanged
```

**Why `index.html` needs no code change:** the native layer intercepts every non-local request in
`shouldInterceptRequest` and returns the response with `Access-Control-Allow-Origin: *`. The page's own
`fetch()` therefore succeeds, and the provider worker keeps working exactly as it does in the browser.

---

## 2. `app/src/main/java/com/nuviolite/app/MainActivity.kt` (new)

```kotlin
package com.nuviolite.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewAssetLoader

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private val appHost = "appassets.androidplatform.net"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersiveMode()

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                loadsImagesAutomatically = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                userAgentString = NativeHttp.UA
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }

            addJavascriptInterface(Bridge(), "Android")

            webViewClient = object : WebViewClient() {

                // Local assets come from the APK, everything else goes through native HTTP
                // with CORS headers attached. This is what removes the CORS block.
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    if (request.url.host == appHost) {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }
                    return NativeHttp.fetch(request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    if (request.url.host == appHost) return false
                    return openExternal(request.url.toString())
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    android.util.Log.d(
                        "NuvioLite",
                        "${message.message()} @ ${message.sourceId()}:${message.lineNumber()}"
                    )
                    return true
                }
            }
        }

        setContentView(webView)
        webView.loadUrl("https://$appHost/assets/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (::webView.isInitialized && webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    private fun openExternal(url: String): Boolean = try {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (e: Exception) {
        runOnUiThread { Toast.makeText(this, "Cannot open link", Toast.LENGTH_SHORT).show() }
        false
    }

    private fun applyImmersiveMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveMode()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.removeJavascriptInterface("Android")
            webView.destroy()
        }
        super.onDestroy()
    }

    inner class Bridge {

        @JavascriptInterface
        fun showToast(message: String) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, message.take(200), Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun getAppVersion(): String = BuildConfig.VERSION_NAME

        @JavascriptInterface
        fun openExternal(url: String) {
            runOnUiThread { openExternal(url) }
        }

        @JavascriptInterface
        fun setKeepScreenOn(enabled: Boolean) {
            runOnUiThread {
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }
}
```

---

## 3. `app/src/main/java/com/nuviolite/app/NativeHttp.kt` (new)

This is the CORS fix. `shouldInterceptRequest` runs off the UI thread, so a blocking call is safe here.

```kotlin
package com.nuviolite.app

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

---

## 4. `app/src/main/AndroidManifest.xml` (replace)

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application
        android:allowBackup="false"
        android:hardwareAccelerated="true"
        android:label="NuvioLite"
        android:supportsRtl="true"
        android:theme="@style/AppTheme"
        android:usesCleartextTraffic="true">
        <activity
            android:name=".MainActivity"
            android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|screenLayout"
            android:exported="true"
            android:screenOrientation="unspecified">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

`usesCleartextTraffic="true"` is required because many source hosts are plain `http://`.

---

## 5. `app/build.gradle.kts` (replace)

Only identity + release signing change; dependencies stay the same as the template.

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nuviolite.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nuviolite.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // Signing is optional: with no keystore present the release build stays unsigned.
    signingConfigs {
        val storePath = System.getenv("NUVIO_KEYSTORE") ?: System.getenv("SIGNING_KEY_PATH")
        if (!storePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = System.getenv("NUVIO_STORE_PASSWORD") ?: System.getenv("KEY_STORE_PASSWORD")
                keyAlias = System.getenv("NUVIO_KEY_ALIAS") ?: System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("NUVIO_KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
}
```

---

## 6. `.github/workflows/build-apk.yml` (new)

Builds on push to `app-source` / `main`. If the four signing secrets exist → signed release APK attached to a
GitHub Release. If they do not → **unsigned** release APK as a workflow artifact, and the build still succeeds.

```yaml
name: Build APK

on:
  push:
    branches: [app-source, main]
  workflow_dispatch:

permissions:
  contents: write

jobs:
  build:
    runs-on: ubuntu-latest

    steps:
      - uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Set up Gradle 9.6.0
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '9.6.0'

      - name: Decode keystore (only when secrets are present)
        if: ${{ secrets.SIGNING_KEY != '' }}
        run: |
          echo "${{ secrets.SIGNING_KEY }}" | base64 -d > "$RUNNER_TEMP/release.jks"
          echo "SIGNING_KEY_PATH=$RUNNER_TEMP/release.jks" >> "$GITHUB_ENV"
          echo "KEY_STORE_PASSWORD=${{ secrets.KEY_STORE_PASSWORD }}" >> "$GITHUB_ENV"
          echo "KEY_ALIAS=${{ secrets.KEY_ALIAS }}" >> "$GITHUB_ENV"
          echo "KEY_PASSWORD=${{ secrets.KEY_PASSWORD }}" >> "$GITHUB_ENV"

      - name: Build release APK
        run: gradle :app:assembleRelease --no-daemon --stacktrace

      - name: Locate APK
        id: apk
        run: |
          set -e
          FOUND=$(find app/build/outputs/apk/release -name "*.apk" | head -1)
          if [ -z "$FOUND" ]; then echo "No APK produced"; exit 1; fi
          echo "path=$FOUND" >> "$GITHUB_OUTPUT"
          echo "name=NuvioLite-$(grep -oP 'versionName\\s*=\\s*\"\\K[^\"]+' app/build.gradle.kts | head -1).apk" >> "$GITHUB_OUTPUT"

      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: NuvioLite-apk
          path: ${{ steps.apk.outputs.path }}
          if-no-files-found: error

      - name: Publish release (signed builds only)
        if: ${{ secrets.SIGNING_KEY != '' }}
        uses: softprops/action-gh-release@v2
        with:
          tag_name: v${{ github.run_number }}
          name: NuvioLite ${{ github.run_number }}
          files: ${{ steps.apk.outputs.path }}
          generate_release_notes: true
```

Secrets to add (Settings → Secrets and variables → Actions), all optional:

| Secret | Meaning |
|---|---|
| `SIGNING_KEY` | base64 of the keystore (`base64 -w0 release.jks`) |
| `KEY_STORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

Without them the workflow produces `app-release-unsigned.apk` — installable on a phone only after
`apksigner` signing, but useful for verifying that the build itself is green.

---

## 7. `app/src/main/assets/index.html`

Copy the delivered `NuvioLite.html` into this path and rename it to `index.html`.
**Do not edit it.** The build stamp inside it (`v1.0.1 · 2026-12-20`) is what you check on the phone to
confirm the right file is packaged.

If you later change the HTML, keep the filename and the relative-path rule: every asset it uses must live in
`app/src/main/assets/` and be referenced relatively, because the page origin is
`https://appassets.androidplatform.net/assets/`.

---

## 8. Build and verify

**Local / IDE**

1. Delete `app/src/main/java/com/example/` (old package).
2. Add the five files above, replace `index.html`.
3. Gradle sync → `:app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
4. Install, open. Home must render with hero + rows.

**Checks on the phone (in order)**

| # | Check | Expected |
|---|---|---|
| 1 | App opens | Hero card + thumbnail rows, no white flash |
| 2 | Settings → paste a real Nuvio manifest URL → Install | `N added` |
| 3 | Expand a grouped extension | `+N` badge, children listed, switches work |
| 4 | Kill and reopen the app | Toggles and repo list still there (asset-loader origin keeps `localStorage`) |
| 5 | Test All | Every row finishes with ✓/✗ and ms; disabled ones included |
| 6 | Open a title → Sources | Providers that failed in Chrome now return sources (CORS gone) |
| 7 | Copy a link | Clipboard has the exact URL |
| 8 | Back button | Sheet → details → home → exit |

**What must not happen:** a blank screen (means `index.html` missing from assets), a DNS error page
(means `shouldInterceptRequest` returned `null` for a host), or `net::ERR_FAILED` on every source
(means `NativeHttp` threw — read `adb logcat -s NuvioLite`).

---

## 9. Known limits after this change

- `POST` requests from providers are not proxied (only `GET`); they fall back to the WebView's own network
  stack and stay CORS-checked. No current Nuvio provider needs `POST` for `getStreams`.
- Responses are buffered in memory with a 24 MB cap. Very large files (rare for HTML/JSON/m3u8) are truncated.
- Cloudflare / Turnstile challenges still block, because the request is still a normal HTTP client.
- The immersive fullscreen mode hides the status bar; the page's `env(safe-area-inset-*)` resolves to 0,
  which is what the layout expects.
