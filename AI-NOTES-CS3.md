# CS3 Extension Manager — refactor notes

This file documents what was changed for the "Ultra Lightweight Edition" and why.

## Kept (extension runtime — priority 1)
* `library/` (extension API: `com.lagradost.api.*`, `MainAPI`, `ExtractorApi`, models,
  extractors, networking). Untouched.
* `shared/` (Compose UI kit + `ExtensionsViewModel2` + GitHub updater view model).
* `app/plugins/` — `PluginManager`, `RepositoryManager`, `Plugin` (BasePlugin runtime,
  class loading, repository JSON parsing, `.cs3` download and install).
* `app/ui/settings/extensions/` — the repository/extension manager screens.
* Auto update: `ApkUpdater`, `GithubReleases`, `MainActivityScreen` (GitHub dialog),
  `PackageInstallerService`, `PackageInstallerStatusReceiver`.

## Removed (media / player / browsing)
Player, Media3/ExoPlayer, FFmpeg/NextLib, Coil, cast, subtitles, downloads (video),
library/watchlist, search, home, result pages, account/sync providers, setup wizard,
TV watch-next, torrent server, anime-db filler, shimmer/palette/colorpicker/
previewseekbar/qrcode/biometric/overlapping-panels/WorkManager/Zipline/SafeFile.

## Compromises kept for extension binary compatibility (documented, not accidental)
* `com.lagradost.cloudstream3.actions.VideoClickAction` + `VideoClickActionHolder`
  are kept as name-compatible stubs so `BasePlugin.registerVideoClickAction` still
  resolves. No built-in player actions exist any more.
* `gson` and `fuzzywuzzy` stay in the dependency graph: published extensions link
  against them by name even though the manager never calls them.
* `newpipeextractor` stays in the `library` module because
  `com.lagradost.cloudstream3.extractors.YoutubeExtractor` is part of the library ABI
  that extensions compile against.
* `desugar_jdk_libs` stays: extension dex files may use `java.nio` APIs.
