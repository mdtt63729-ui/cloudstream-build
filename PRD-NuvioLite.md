# PRD — NuvioLite (Android WebView shell + HTML UI)

**Version:** 1.0 · **Date:** 2026-12-20 · **Owner:** Vibe flow
**Reference implementation:** Nuvio — `NuvioMedia/NuvioMobile` (Kotlin Multiplatform, Compose)
**Target build repo:** `mdtt63729-ui/cloudstream-build`, branch `app-source`

---

## 1. Goal

Ship an Android app that looks and behaves like Nuvio's plugin-driven client, where **all UI lives in one
`index.html`** and the native layer only does what a browser cannot: network access without CORS, and
lifecycle/back-button plumbing.

The app must:

1. Show a Nuvio-style home screen — hero card on top, thumbnail rows below, from plugin/addon data.
2. Open a Nuvio-style details page on thumbnail tap.
3. Let the user paste a repository manifest (URL or raw JSON) in Settings and install its extensions.
4. List installed extensions with on/off switches, including extensions that contain sub-plugins.
5. Provide a **Test All** button that tests every extension (and every sub-plugin), including disabled
   ones, with live per-item millisecond timing and pass/fail.
6. Default content region = India; only Indian content when India is selected.
7. **No media playback.** Sources are listed, copyable and openable externally only.

Non-negotiable: the whole UI is HTML/CSS/JS in one file. Kotlin is a thin shell (target ≤ 300 lines total).

---

## 2. What Nuvio actually does (verified against source)

These facts are read from `NuvioMedia/NuvioMobile` and are the contract we must match.

### 2.1 Plugin manifest (`manifest.json`)

`PluginModels.kt` → `PluginManifest` / `PluginManifestScraper`, validated by `PluginManifestParser.kt`
(`name`, `version` non-blank, `scrapers` non-empty):

```json
{
  "name": "Repo name",
  "version": "1.0.0",
  "description": "optional",
  "author": "optional",
  "scrapers": [
    {
      "id": "netmirror",
      "name": "NetMirror",
      "description": "optional",
      "version": "1.2",
      "filename": "providers/netmirror.js",
      "supportedTypes": ["movie", "tv"],
      "enabled": true,
      "hasSettings": false,
      "logo": "https://…",
      "contentLanguage": ["hi", "ta"],
      "supportedPlatforms": null,
      "disabledPlatforms": null,
      "formats": ["m3u8", "mp4"],
      "supportedFormats": null,
      "supportsExternalPlayer": true,
      "limited": false
    }
  ]
}
```

- `filename` is **relative to the manifest URL**.
- Repositories are refreshed on a 6-hour interval (`PLUGIN_REPOSITORY_REFRESH_INTERVAL_MS`).
- Scraper code is cached on disk so a repo outage does not wipe installed providers.

### 2.2 Plugin code contract

`PluginRuntime.kt` wraps the downloaded file as:

```js
var module = { exports: {} };
var exports = module.exports;
(function(){ /* provider code */ })();
```

then calls, from `JsBindings.staticCallCode`:

```js
var getStreams = module.exports.getStreams || globalThis.getStreams;
var result = await getStreams(tmdbId, mediaType, season, episode);
// season/episode are undefined for movies
```

Optional export: `module.exports.onSettings` → returns a settings layout (drives `hasSettings` UI).

**Injected globals** (`JsBindings.staticPolyfillCode` + bridges) — a provider may rely on any of these:

| Global | Source |
|---|---|
| `SCRAPER_ID`, `SCRAPER_SETTINGS`, `TMDB_API_KEY` | host |
| `global`, `window`, `self` | aliases of globalThis |
| `fetch`, `AbortController`, timers | FetchBridge + polyfills |
| `cheerio` / `$` | DomBridge (Cheerio-compatible) |
| `require` | require polyfill (bundled modules) |
| `atob`/`btoa`, `TextEncoder`, `URL` | base64 / url / textEncoder polyfills |
| `crypto` (hash, PBKDF2, AES) | CryptoBridge |
| WebAssembly | WasmBridge |

### 2.3 Execution limits

- `MAX_CONCURRENT_PLUGINS = 10`
- `PLUGIN_TIMEOUT_MS = 60_000`
- Each execution gets a fresh JS runtime; failure yields `[]`, never a crash.

### 2.4 Result shape (`PluginRuntimeResult`)

```json
{ "title": "…", "name": "…", "url": "https://…", "quality": "1080p", "size": "1.4 GB",
  "language": "hi", "provider": "NetMirror", "type": "hls", "seeders": 0, "peers": 0,
  "infoHash": null, "headers": {"Referer": "…"},
  "subtitles": [{"url": "…", "language": "en", "name": "English", "headers": {}}],
  "clearKeys": null }
```

Our UI needs at least `title|name`, `url`, `quality`, `size`, `language`, `provider`, `headers`.

### 2.5 Stremio addons (`AddonModels.kt`)

`AddonManifest { id, name, description, version, logoUrl, resources[{name, types, idPrefixes}],
types, idPrefixes, catalogs[], behaviorHints, transportUrl }`.

- `supportsResource(name, type, id)` gates every request by resource name, type and id prefix.
- Home rows are built **only** from enabled addons' `catalogs` (`HomeCatalogDefinitions.kt`), honouring a
  required `genre` extra default and pagination support.
- Endpoints: `/manifest.json`, `/catalog/{type}/{id}.json`, `/meta/{type}/{id}.json`,
  `/stream/{type}/{id}.json`, `/subtitles/…`.

### 2.6 Distribution flavours

Plugins exist only in the `full` flavour (`fullCommonMain`, `androidFull`). Play-Store flavour
(`androidPlaystore`) ships without the plugin runtime. **We build the `full` equivalent** — plugins always on.

### 2.7 Per-provider test (what we extend)

`PluginsSettingsScreen.kt` has a per-provider **"Test provider"** button that runs the scraper against the
current title and lists results (`plugins_test_results_count`, `plugins_test_failed`, `plugins_test_error_title`).
Nuvio has **no** "test all" and no timing. Our PRD adds both (see §7).

---

## 3. Architecture

```
app/
├─ app/src/main/
│  ├─ AndroidManifest.xml
│  ├─ kotlin/com/nuviolite/MainActivity.kt      (~150 lines)
│  ├─ kotlin/com/nuviolite/NativeBridge.kt      (~80 lines, @JavascriptInterface)
│  └─ assets/index.html                         (the whole UI, single file)
└─ .github/workflows/build-apk.yml
```

**Layers**

1. **WebView** loads `assets/index.html` over `https://appassets.androidplatform.net/index.html`
   (`WebViewAssetLoader`) so the page has a real, stable origin — this keeps `localStorage` durable and
   avoids `file://` quirks.
2. **HTML/JS UI** — all screens, state, storage, rendering. Same code as the delivered `NuvioLite.html`.
3. **JS plugin runtime** — providers run in a `Worker` inside the WebView (same engine, sandboxed).
   All `fetch` calls inside the worker are rewritten to the native bridge.
4. **Native bridge** (`NativeBridge.kt`) — `httpGet(url, headersJson)` performs the request with OkHttp
   (no CORS, custom UA/Referer, cookie jar) and returns `{status, body, headers}`.
5. **Back handling** — `OnBackPressedCallback` calls `window.nuvioBack()`; JS decides (close sheet →
   details → home → finish).

**Why a Worker and not the main thread:** provider code is untrusted and may loop; a worker can be
`terminate()`d on timeout without freezing the UI.

---

## 4. CORS strategy (the reason for the shell)

Three layers, in order of preference:

1. **Primary — native fetch bridge.** `WebViewClient.shouldInterceptRequest` is *not* used for XHR in all
   cases, so do it explicitly: the worker's `fetch` shim posts `{url, method, headers}` to the bridge,
   the bridge fetches with OkHttp, and posts the body back. Because the request never leaves from a web
   origin, CORS does not apply at all.
2. **Fallback — universal access.** `settings.allowUniversalAccessFromFileURLs = true` and
   `allowFileAccessFromFileURLs = true`, so if the bridge is unavailable the page can still fetch directly.
3. **Last resort — response header injection.** If we ever intercept, add
   `Access-Control-Allow-Origin: *` to the returned `WebResourceResponse` headers.

Mandatory WebView settings:

```kotlin
settings.javaScriptEnabled = true
settings.domStorageEnabled = true
settings.databaseEnabled = true
settings.mediaPlaybackRequiresUserGesture = false
settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
settings.userAgentString = "<desktop Chrome UA>"   // many sources serve mobile pages otherwise
settings.allowFileAccess = true
settings.allowContentAccess = true
settings.allowUniversalAccessFromFileURLs = true
settings.allowFileAccessFromFileURLs = true
```

**Acceptance:** a provider that scrapes a CORS-blocked site returns sources inside the APK while the same
`index.html` in mobile Chrome returns none.

---

## 5. Data model (localStorage, key `nuviolite.v2`)

```json
{
  "settings": { "regionMode": "india|global", "testMode": "quick|deep",
                "tmdbKey": "…", "sampleId": 20453, "bridgeEnabled": true },
  "repos":     [{ "id", "name", "url", "kind": "nuvio|stremio", "at" }],
  "providers": [{ "key", "repoId", "repoName", "id", "name", "description", "version", "author",
                  "logo", "langs[]", "types[]", "formats[]", "enabled", "group", "parentKey",
                  "fileUrl", "filename" }],
  "addons":    [{ "key", "repoId", "name", "baseUrl", "manifest", "catalogs[]", "enabled", "langs[]" }],
  "tests":     { "<key>": { "ok", "ms", "detail", "error", "at", "mode" } }
}
```

Rules:

- `providers` is a flat list; `parentKey` builds the tree. Order is insertion order (parent then children).
- `enabled` on a parent cascades to children unless a child was explicitly overridden (`childOverride: true`).
- Nothing is stored server-side. No account, no sync.

---

## 6. Screens & requirements

### 6.1 Home

| # | Requirement |
|---|---|
| H1 | Sticky top bar: app name left; region chip + **Test All** button right (always reachable) |
| H2 | **Hero card** at the very top: backdrop image, title, year, rating, language, type, 2-line synopsis, primary "Details" button |
| H3 | Below hero: horizontal rows of 2:3 thumbnails (104×156 px on 360 dp), title under each, rating and language chips on the poster |
| H4 | Row header shows row title + source badge (e.g. `TMDB · India`, `Addon`) |
| H5 | Rows come from: TMDB India catalogs (when region = India) + every enabled Stremio addon's `catalogs` |
| H6 | Skeleton placeholders while loading; per-row failure must not blank the screen |
| H7 | Pull-to-refresh (or a refresh affordance) re-runs all row fetches |
| H8 | Bottom tab bar: Home / Settings |

India rows (region = India, in this order): Trending in India, Hindi movies, Tamil, Telugu, Malayalam,
Hindi series, Tamil/Telugu series. Region = Global swaps in worldwide rows and stops filtering addons.

### 6.2 Details

| # | Requirement |
|---|---|
| D1 | Backdrop hero + title, year, rating, runtime/seasons, original language, up to 3 genres |
| D2 | Synopsis, then cast strip (round avatars, 12 max) |
| D3 | **Sources** block: one row per enabled addon and per enabled Nuvio provider, each with its own live timer → `✓ 812 ms · 4 sources` or `✗ HTTP 403` |
| D4 | Each source row expands to a list: quality chip, name (truncated), **Copy**, **Open** (external) |
| D5 | No player, no embedded playback, no autoplay |
| D6 | Empty state when nothing is enabled, with a direct link to Settings |
| D7 | Sources resolve for movies and series (season/episode passed through) |

### 6.3 Settings → Extensions

| # | Requirement |
|---|---|
| S1 | **Add repository**: capsule input, accepts a manifest URL *or* raw JSON; buttons: Install, JSON paste mode, Paste from clipboard, sample repo |
| S2 | Install feedback: repo name, detected kind (`nuvio`/`stremio`), `N added (M groups, K sub-plugins)`, or the exact error |
| S3 | **Installed** list: logo/letter tile, name, version · languages, test badge, switch |
| S4 | Parent with children shows `+N` badge and an expand arrow; expanded children are indented, dashed, with their own switch and test badge |
| S5 | Switch toggles persist immediately; parent toggle cascades to children |
| S6 | Repo list with per-repo remove (removes its providers/addons) |
| S7 | Region segmented control (India / Global), test mode (Quick / Deep), TMDB key field |
| S8 | Build stamp visible (`vX.Y.Z · date`), so a stale copy is obvious |

### 6.4 Test All (headline feature)

| # | Requirement |
|---|---|
| T1 | Button pinned top-right on every screen |
| T2 | Tests **everything**: every provider, every sub-plugin, every addon — **including disabled ones** |
| T3 | Bottom sheet: one row per item, live ticking elapsed time (updates ≥ every 100 ms), then final `✓ 412 ms · 4 sources` / `✗ 1.20 s · HTTP 403` |
| T4 | Summary bar: `running 4/17 · 3.2 s · ✓ 3 ✗ 1`, final `done · total 18.4 s · ✓ 14 ✗ 3` |
| T5 | Failure reason is shown in the row (never swallowed): timeout, HTTP status, CORS/bridge error, `getStreams not found`, JS exception message |
| T6 | Group row aggregates its children (`✓ 3/3 running`) |
| T7 | Quick mode = download + compile + confirm `getStreams` exists. Deep mode = actually call `getStreams(sampleId, "movie")` and count results |
| T8 | Results persist and appear next to each extension until the next run |
| T9 | Concurrency 3 (mobile-safe); a stuck item times out (8 s quick / 22 s deep) and cannot block the queue |
| T10 | Re-entrancy guard: pressing Test All while running does not start a second run |

### 6.5 Sub-plugin grouping rule

Real Nuvio manifests are flat (`scrapers[]`). Grouping must therefore be derived, in this order:

1. Explicit `group` (or `parent`) field on the scraper → use it.
2. Scraper `id` prefix before the first `-` or `_` (e.g. `netmirror-hindi`, `netmirror-tamil` → one
   "NetMirror" group).
3. Otherwise: no group.

A group's display name is the scraper whose `id` equals the prefix, else the title-cased prefix.
Group rows are containers: they run no code themselves, aggregate child results, and their switch
cascades.

---

## 7. Plugin runtime requirements (JS side)

| # | Requirement |
|---|---|
| R1 | Run each provider in a dedicated `Worker`, `terminate()` on timeout |
| R2 | Inject the Nuvio globals: `SCRAPER_ID`, `SCRAPER_SETTINGS`, `TMDB_API_KEY`, `global/window/self`, `require`, `cheerio`/`$`, `atob/btoa`, `URL`, `TextEncoder`, `crypto` |
| R3 | Load Cheerio from a bundled copy inside the APK (`assets/cheerio.min.js`), **not** a CDN — offline-first and no CDN dependency |
| R4 | Wrap the provider exactly like Nuvio (`module.exports` wrapper), call `getStreams(tmdbId, mediaType, season, episode)` |
| R5 | Accept `module.exports.getStreams`, `globalThis.getStreams`, and `onSettings` for `hasSettings` providers |
| R6 | Normalise results to `{title,name,url,quality,size,language,provider,headers,subtitles}` |
| R7 | Bridge `fetch` to native (see §4); pass through method, headers, body; return status + text |
| R8 | Never let a provider exception escape: log it, return `[]`, surface the message in Test All |
| R9 | Support `crypto` primitives used by real providers (SHA-256, HMAC, AES-CBC, PBKDF2) via native bridge |

---

## 8. Non-functional

| Area | Requirement |
|---|---|
| APK size | ≤ 6 MB (WebView shell + assets; no bundled player, no Compose UI) |
| Cold start | Home skeletons visible < 500 ms; first row < 3 s on 4G |
| Memory | Provider worker terminated after each call; no more than 3 concurrent |
| Offline | Installed list, toggles and last test results work with no network |
| Errors | Every failed network call shows status + short reason in the UI; no silent catches |
| Security | Provider JS runs sandboxed; no native file access from JS; bridge exposes only `httpGet` and `back` |
| Legal | No content hosting, no bundled keys for paid services; user supplies sources |

---

## 9. Build & delivery

- Gradle project: `app` module, `minSdk 24`, `targetSdk 34`, Kotlin, no Compose, OkHttp only.
- `.github/workflows/build-apk.yml`: on push to `app-source` → JDK 17 + Android SDK → `assembleRelease`.
- **Signing:** if `SIGNING_KEY` / `KEY_STORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` secrets exist, sign and
  publish the signed APK to a GitHub Release. If they do not exist, build **unsigned** release APK and
  attach it as a workflow artifact (`app-release-unsigned.apk`) — never fail the build for missing secrets.
- Artifact name: `NuvioLite-<version>.apk`.
- Every build prints the HTML build stamp into the artifact notes.

---

## 10. Review of the current `index.html` (v1.0.1)

**Working, keep as-is:** hero + rows layout; details page; capsule repo install (URL and JSON); installed
list with switches; `+N` badge and expand arrow; Test All with live timings and per-row errors; region
filter; source fan-out with per-provider timers; Quick/Deep modes; worker sandbox with inline fallback;
build stamp.

**Must fix or add for the APK build:**

| # | Gap | Fix |
|---|---|---|
| 1 | CORS blocks scraping | Native fetch bridge (§4) |
| 2 | `TMDB_API_KEY`, `SCRAPER_ID`, `SCRAPER_SETTINGS` not injected | Inject in worker bootstrap (§7 R2) |
| 3 | Cheerio loaded from CDN on a regex match | Bundle locally, always inject `$` (§7 R3) |
| 4 | No `onSettings` support for `hasSettings` providers | Settings sheet rendered from the returned layout |
| 5 | Grouping is read only from an invented `plugins[]` field | Derive by prefix per §6.5 |
| 6 | Parent switch does not cascade to children | Cascade + `childOverride` |
| 7 | `openGroups` not persisted | Persist in localStorage |
| 8 | Catalog `extra` (genre/skip) ignored; no pagination | Honour `extraRequired` defaults, add "See all" paging |
| 9 | Addon gating ignores `resources`/`idPrefixes` | Use `supportsResource()` before every call |
| 10 | Detail/source fetch has no retry and no per-source cap | Cap 40 sources/provider, single retry on 5xx |
| 11 | Back button exits the WebView instead of navigating | `window.nuvioBack()` bridge |
| 12 | localStorage on `file://` can be wiped | Serve via `WebViewAssetLoader` origin |
| 13 | No pull-to-refresh; rows cannot be re-ordered | Add refresh + row order in settings |
| 14 | Sample TMDB key is a public demo key | Ship empty; first-run screen asks for a key with a link |
| 15 | Test All has no cancel | Add a Stop button; abort in-flight fetches |

---

## 11. Acceptance checklist (QA)

1. Fresh install → Home shows hero + ≥ 5 rows without any repo added.
2. Paste a real Nuvio manifest URL → install → provider count matches `scrapers.length`.
3. Paste a NetMirror-style grouped manifest → one row with `+3`, expand shows exactly 3 children.
4. Toggle a child off, kill the app, reopen → still off.
5. Test All with 3 disabled providers → all 3 are tested and their timings shown.
6. Test All row for a dead host shows `✗` + HTTP/network reason, never a blank row.
7. Open a title → every enabled provider reports its own ms and source count.
8. Copy a source link → clipboard contains the exact URL.
9. Region = India → no non-Indian addon rows; region = Global → worldwide rows return.
10. Airplane mode → installed list, switches and previous test results still render.
11. APK ≤ 6 MB; installs on Android 7+.
12. The same `index.html` in Chrome shows the CORS failures that the APK does not.

---

## 12. Out of scope

- Any video player, transcoding, downloads, subtitles rendering.
- Accounts, sync, Trakt, debrid, torrents.
- iOS/desktop builds.
- Play-Store flavour (plugins always enabled).

---

## 13. Open decisions (need an answer before build)

1. **Grouping source of truth:** derived prefix rule (§6.5) — acceptable, or should manifests carry an
   explicit `group` field we control?
2. **Test All sample:** fixed TMDB id (20453) or the currently open title?
3. **Signing:** will `SIGNING_KEY`/`KEY_ALIAS`/`KEY_STORE_PASSWORD`/`KEY_PASSWORD` secrets be added to the repo,
   or should every build be an unsigned release APK?
4. **Cheerio version:** 1.0.0-rc.12 (small, proven) vs 1.1.x (newer API surface)?
