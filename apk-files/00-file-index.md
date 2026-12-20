# Nuvio Manager — file-by-file plan for HTML2APK_Engine.zip

App name: **Nuvio Manager** · package `com.nuviomanager.app` · version 1.1.0
Base template: `HTML2APK_Engine.zip` (AGP 9.5.0 · Kotlin 2.5.0 · Gradle 9.6.0 · compileSdk 35 · minSdk 23)

Every new or changed file has its own `.md` in this set, with the complete file content — copy the code
block as-is, nothing is elided.

## The files, in order

| # | .md file | Put it at | Action |
|---|---|---|---|
| 1 | `MainActivity.kt.md` | `app/src/main/java/com/nuviomanager/app/MainActivity.kt` | **new** |
| 2 | `NativeHttp.kt.md` | `app/src/main/java/com/nuviomanager/app/NativeHttp.kt` | **new** |
| 3 | `AndroidManifest.xml.md` | `app/src/main/AndroidManifest.xml` | replace |
| 4 | `app-build.gradle.kts.md` | `app/build.gradle.kts` | replace |
| 5 | `settings.gradle.kts.md` | `settings.gradle.kts` | replace |
| 6 | `build-apk.yml.md` | `.github/workflows/build-apk.yml` | **new** |
| 7 | `index.html-name-changes.md` | `app/src/main/assets/index.html` | 5-line edit of `NuvioLite.html` |

## Also do this

- **Delete** `app/src/main/java/com/example/html2apk/` (old package; it no longer matches `namespace`).
- **Keep unchanged:** `build.gradle.kts` (root), `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties`, `app/src/main/res/values/styles.xml`.
- Copy `NuvioLite.html` → `app/src/main/assets/index.html`, then apply the 5 edits in `index.html-name-changes.md`.

## Final tree

```
HTML2APK_Engine/
├─ app/
│  ├─ build.gradle.kts                      ← replace (#4)
│  └─ src/main/
│     ├─ AndroidManifest.xml                ← replace (#3)
│     ├─ assets/index.html                  ← NuvioLite.html + 5 edits (#7)
│     ├─ java/com/nuviomanager/app/
│     │  ├─ MainActivity.kt                 ← new (#1)
│     │  └─ NativeHttp.kt                   ← new (#2)
│     └─ res/values/styles.xml              ← unchanged
├─ .github/workflows/build-apk.yml          ← new (#6)
├─ build.gradle.kts                         ← unchanged
├─ settings.gradle.kts                      ← replace (#5)
├─ gradle.properties                        ← unchanged
└─ gradle/wrapper/gradle-wrapper.properties ← unchanged
```

## Build

1. Delete the old package folder, add the files above.
2. `gradle :app:assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
3. Push to the `app-source` branch → the workflow builds the release APK (signed if the four secrets exist,
   otherwise `app-release-unsigned.apk` as an artifact).

## Verify on the phone, in this order

| # | Check | Expected |
|---|---|---|
| 1 | Open the app | Hero card + thumbnail rows, title bar reads **Nuvio Manager** |
| 2 | Settings → About | `Build: v1.1.0 · 2026-12-20` (proves the right HTML is packaged) |
| 3 | Paste a real Nuvio manifest URL → Install | `N added` |
| 4 | Expand a grouped extension | `+N` badge, children listed, switches work |
| 5 | Kill and reopen | Repo list and switches still there |
| 6 | Test All | Every row ends with ✓/✗ and ms, disabled ones included |
| 7 | Open a title → Sources | Providers that failed in Chrome now return sources |
| 8 | Back button | Sheet → details → home → exit |

## Where the name appears (all covered)

| Place | File |
|---|---|
| Launcher label | `AndroidManifest.xml` → `android:label="Nuvio Manager"` |
| Package / applicationId | `app/build.gradle.kts` → `com.nuviomanager.app` |
| Gradle project name | `settings.gradle.kts` → `rootProject.name = "NuvioManager"` |
| Kotlin package + log tag | `MainActivity.kt`, `NativeHttp.kt` → `package com.nuviomanager.app`, log tag `NuvioManager` |
| APK / artifact / release name | `.github/workflows/build-apk.yml` → `NuvioManager-apk`, `Nuvio Manager <build>` |
| Page title, top-bar brand, About card, build stamp | `index.html` (5 edits) |

## Limits (unchanged)

Only `GET` is proxied through `NativeHttp`; responses cap at 24 MB; Cloudflare-style challenges still block
because the request is still a normal HTTP client. Kotlin was not compiled in my sandbox (no JDK/Android SDK),
so the first real compile is yours or the CI run's.
