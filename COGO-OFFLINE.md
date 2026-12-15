# CS3 Manager Mini — Code on the Go notes

## What this build is
A total rewrite of the manager UI: **one activity, two tabs (Extensions / Export), plain
Android views, no Compose, no `shared` module**. Everything else is the existing
CloudStream extension runtime (repositories, `.cs3` download, plugin loading).

Working features:
* add / list / remove CloudStream repositories (URL is parsed and verified before saving)
* list the extensions of a repository (name, version, authors, description, download state)
* download a `.cs3` and load it through the existing plugin runtime
* list downloaded `.cs3` files, multi-select, export to Downloads or any SAF folder,
  byte-for-byte copy verified with SHA-256, duplicate names never overwritten

## Toolchain (matches what Code on the Go ships)
| Setting | Value |
|---|---|
| AGP | 9.3.1 |
| Gradle | 9.6.1 |
| Kotlin | 2.3.21 |
| JDK toolchain | 21 |
| compileSdk / targetSdk | 36 / 36 |
| minSdk | 23 |

Because Compose is gone, the project no longer needs Android platform 37 — CoGo's stock
SDK 36 is enough.

## Offline reality (read this)
The project itself needs no changes for CoGo, but a **first build must have a network
once**, for one reason only: the extension runtime depends on third-party libraries that
CoGo does not bundle — `jackson`, `nicehttp`/`okhttp`, `ksoup`, `jsoup`, `rhino`, `ktor`,
`conscrypt`. Gradle has to download them into its cache the first time.

After that first sync everything builds offline:

```
:app:assembleStableDebug --offline
```

If you want a ZIP that builds with **zero network from the very first build**, those
libraries have to be vendored into the project as a local Maven folder. Say the word and
that variant can be produced.

## On the phone
* Use debug builds; a release build runs R8 over everything and needs more memory than a
  phone comfortably has.
* CoGo needs ~1.5 GB free RAM minimum (4 GB recommended) and ~3.5 GB storage.
