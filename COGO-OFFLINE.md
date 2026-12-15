# Building this project offline in Code on the Go (CoGo)

## What is already prepared
* Gradle wrapper pinned to **9.6.1** — the version CoGo ships.
* AGP **9.3.1**, Kotlin **2.4.0**, JDK toolchain **21** — matching CoGo's toolchain.
* No dependency that CoGo cannot resolve once its cache is warm (all media/player
  libraries were removed).
* CI proves the project builds a second time with `--offline` (see
  `.github/workflows/build.yml`, step "Verify the build works with no network").

## One-time online preparation (cannot be avoided)
1. In CoGo's **SDK Manager**, install `platforms;android-37.0` (CoGo ships 36 by
   default; Compose 1.12 refuses to compile against 36).
2. Open the project with internet on and run one build:
   `:app:assembleStableDebug`
   This downloads every Gradle dependency into the Gradle cache.

## After that, everything works offline
* In CoGo, enable offline mode for Gradle, or pass `--offline`:
  `:app:assembleStableDebug --offline`
* No network is needed for subsequent builds; only changed sources are recompiled.

## Notes
* Use **debug** builds on the phone. A release build runs R8 over the whole app and
  needs far more memory than a phone comfortably has.
* CoGo needs roughly 1.5 GB free RAM minimum (4 GB recommended) and about 3.5 GB
  of storage for its toolchain plus build output.
