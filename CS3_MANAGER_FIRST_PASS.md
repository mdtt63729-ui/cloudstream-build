# CS3 Extension Manager — implementation notes

## User-facing app structure
- Bottom navigation contains exactly two destinations: **Extensions** and **Export**.
- **Extensions** opens the existing CloudStream repository/extension manager so repositories can be added/refreshed and `.cs3` packages downloaded.
- First-run language/media onboarding is bypassed; the app opens directly on Extensions.
- Remote repository/plugin artwork is not loaded in the active extension screens; static extension icons are used.
- **Export** lists the `.cs3` packages already stored by CloudStream, supports individual and select-all multi-selection, and provides a refresh action.
- Export defaults to the public `Downloads` folder. The user can instead open Android's folder picker and choose another folder.
- Export validates that each source exists and is a non-empty ZIP archive, then copies the original bytes. It does not download again, repackage, or re-encode the extension.
- R8/resource shrinking remains disabled for now because CloudStream extensions link against app classes by binary name; enabling obfuscation before auditing the full extension ABI could break third-party `.cs3` loading.
- CloudStream app auto-update startup call remains enabled.

## Important limitations / verification
This is a focused manager UI pass, not a complete source-level removal of every movie/player subsystem. Upstream player/media source files and compile-time media dependencies (including Media3/ExoPlayer, NextLib, and Coil) remain in the project because many upstream Kotlin files still reference them. The active manager flow no longer exposes playback screens and does not load remote artwork, but a separate dependency-aware refactor is required to guarantee those libraries are absent from the APK. R8 is intentionally not enabled until the extension ABI keep rules are audited. No APK size is claimed.

Build verification could not be completed in this environment: the Gradle wrapper needs to download Gradle 9.4.1 from `services.gradle.org`, but network DNS is unavailable, and no Android SDK is installed. XML resources were parsed successfully, but Kotlin compilation, R8 output, APK size, and on-device SAF/MediaStore behavior remain unverified.
