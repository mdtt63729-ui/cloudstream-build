# CS3 Extension Manager — Refactor Report

Base: CloudStream (recloudstream/cloudstream) source, converted into a dedicated
`.cs3` extension manager. Two bottom navigation destinations only: **Extensions**
and **Export**.

## 1. What the app does now
1. Add / refresh / delete CloudStream repositories (existing `RepositoryManager`).
2. List extensions from every repository (name, version, author, description,
   repository, download status).
3. Download `.cs3` packages with the existing downloader, verify the archive,
   install/load with the existing `PluginManager`.
4. Export downloaded `.cs3` files, one / several / all, to Downloads or any
   SAF folder, byte-for-byte, with SHA-256 verification.

## 2. Preserved (extension runtime — priority 1)
| Component | Location |
|---|---|
| Extension API (`MainAPI`, `ExtractorApi`, models, `com.lagradost.api.*`) | `library/` (untouched) |
| Plugin class loading, repository JSON parsing, `.cs3` download/install | `app/.../plugins/PluginManager.kt`, `RepositoryManager.kt` |
| Plugin base class + extension entry points | `library/.../plugins/BasePlugin.kt`, `app/.../plugins/Plugin.kt` |
| Repository / extension UI + view models | `app/.../ui/settings/extensions/*`, `shared/.../ExtensionsViewModel2.kt` |
| Auto update (GitHub releases, APK install service) | `ui/settings/ApkUpdater.kt`, `GithubReleases.kt`, `MainActivityScreen.kt`, `services/PackageInstallerService.kt` |
| Compose UI kit / theme | `shared/` |

## 3. Removed source (media / player / browsing)
- `ui/player/**` (29 files): Media3 player, generator, gestures, subtitles, live, source priority.
- `ui/home/**`, `ui/result/**`, `ui/search/**`, `ui/library/**`, `ui/quicksearch/**`.
- `ui/download/**` (video downloader UI, queue, buttons), `utils/downloader/**`.
- `ui/subtitles/**`, `subtitles/**`, `utils/videoskip/**`.
- `ui/account/**`, `syncproviders/**` (Trakt/AniList/MAL/Kitsu/Simkl), `ui/setup/**`.
- `ui/settings/**` except the extension screens, `Globals`, updater and the new
  `SettingsToolbar` helpers.
- `actions/**` + `actions/temp/**` (cast, external player launchers, torrent clients).
- `services/**` except `PackageInstallerService`; `receivers/**` except the installer receiver.
- `widget/**`, `network/*Killer*`, `DohProviders`, `AcraApplication`, `DownloaderTestImpl`,
  `DataStoreHelper`, `BackupUtils`, `CastHelper`, `CastOptionsProvider`,
  `BiometricAuthenticator`, `ImageModuleCoil`, `ImageUtil`, `SubtitleUtils`,
  `SyncUtil`, `TvChannelUtils`, `FillerEpisodeCheck`, `TestingUtils`, `PercentageCropImageView`,
  `LogcatAdapter`, `APIRepository`, `WatchType`, `WebviewFragment`.
- App module: 271 → 66 Kotlin files. Layouts: 147 → 18. Menus: 6 → 1.

## 4. Removed dependencies
media3 (10 artifacts), nextlib (FFmpeg/MediaInfo), coil (3 artifacts), newpipeextractor
(app module), anime-db, colorpicker, juniversalchardet, shimmer, palette-ktx,
tvprovider, overlappingpanels, biometric, previewseekbar-media3, qrcode-kotlin,
torrentserver, work-runtime-ktx, zipline, safefile, constraintlayout, kotlinx-io (app).

## 5. Deliberately kept for extension binary compatibility
- `gson`, `fuzzywuzzy` — published extensions link against them by name.
- `newpipeextractor` in `library/` — `extractors.YoutubeExtractor` is part of the library ABI.
- `rhino`, `jsoup`, `ksoup`, `jackson`, `nicehttp`, `conscrypt` — used by extension code.
- `desugar_jdk_libs` — extension dex files may use `java.nio`.
- `com.lagradost.cloudstream3.actions.VideoClickAction` + `VideoClickActionHolder`
  reduced to name-compatible stubs so `BasePlugin.registerVideoClickAction` still resolves;
  no built-in player actions remain (there is no player to run them).

## 6. New / rewritten code
- `MainActivity.kt` — single activity, 2 bottom destinations, plugin loading, safe mode.
- `CommonActivity.kt` — minimal (activity reference + toasts).
- `CloudStreamApp.kt` — Coil removed.
- `ui/settings/SettingsToolbar.kt`, `ui/ChipsHelper.kt`, `ui/result/LinearListLayout.kt`,
  `utils/FileNameUtils.kt`, `ui/settings/extensions/ExtensionSearchField.kt`.
- `ui/settings/extensions/Cs3ArchiveValidator.kt` — archive health check
  (missing / empty / wrong extension / not a zip / corrupt entry / unsafe path /
  no entries / no dex).
- `ui/settings/extensions/ExtensionExportFragment.kt` — rewritten: per-file health,
  individual + select all + deselect all, export selected / all, Downloads or SAF
  folder (permission persisted), duplicate-name handling, SHA-256 verification,
  per-file result list, no fake success.
- `AndroidManifest.xml` — minimal (no player activity, no cast, no download services,
  no TV watch-next, no QUERY_ALL_PACKAGES).
- `res/navigation/mobile_navigation.xml`, `res/layout/activity_main.xml` — 2-tab shell.

## 7. Build configuration
- R8 (`isMinifyEnabled`) + resource shrinking (`isShrinkResources`) enabled for release.
- Narrow keep rules in `app/proguard-rules.pro`: extension API, plugin runtime,
  extension-facing library packages, reflection/serialization, Rhino/Jackson.
- Packaging: JNI legacy packaging, duplicate licence/metadata files excluded.

## 8. Build + verification results (GitHub Actions, no local build)

Workflow `Build CS3 Extension Manager` (.github/workflows/build.yml), run
`49494616900` on branch `cs3-manager`: **both jobs succeeded**.

| Artefact | Size |
|---|---|
| `app-stable-release.apk` (R8 + resource shrinking, ARM ABIs, signed) | **16,906,409 bytes (16.12 MB)** |
| `app-stable-debug.apk` (unminified) | 42,017,551 bytes (40.07 MB) |
| Source ZIP | see delivery |

Release build = minify + resource shrink, so this is the real "smallest practical" figure.

### APK content checks (`apkanalyzer` on the release APK)
| Package | Classes in APK |
|---|---|
| `androidx.media3` | 0 |
| `coil3` | 0 |
| `org.schabi` (NewPipe extractor) | 0 |
| `com.google.android.gms.cast` | 0 |
| `com.lagradost.player` | 0 |
| `com.lagradost.cloudstream3.plugins` (runtime, kept) | 788 |

Manifest components in the release APK: `MainActivity`, `PackageInstallerService`,
`PackageInstallerStatusReceiver`, Compose `PreviewActivity` (from compose-ui-tooling),
`ProfileInstallReceiver` (from the Compose baseline profile dependency).

### Not verified (needs a phone)
- Installing/launching the APK, adding a real repository, downloading a real `.cs3`,
  exporting through SAF/MediaStore and comparing SHA-256 on the device.
- Extension loading of a third-party `.cs3` (runtime class loading is unchanged, but
  this was not executed here).
