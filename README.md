# NuvioLite — single-file plugin streaming front-end

A Nuvio-style OTT home screen in **one HTML file**. No server, no build step, no player.
Everything (repo list, extensions, toggles, test results) is stored in `localStorage`.

![home](docs/home.png)

## What it does

- **Home**: hero card at the top, thumbnail rows below (Nuvio / JioHotstar style).
- **Details page**: backdrop, year, rating, runtime, genres, synopsis, cast, and the **source list**.
- **Add repository**: paste a Nuvio `manifest.json` (URL or raw JSON) or a Stremio addon URL.
- **Installed**: every provider/addon with an on/off switch, plus a `+N` badge and an expand
  arrow for extensions that carry sub-plugins (e.g. NetMirror → Hindi / Tamil / Telugu).
- **Test All** (top right): tests *every* extension — including the ones switched off and every
  sub-plugin — with live millisecond timing, ✓/✗ and the error text.
  - `Quick`: downloads the provider JS and compiles it (fast).
  - `Deep`: actually calls `getStreams(...)` and counts the sources it returns.
- **Region**: India (default) shows only Indian rows/languages; Global shows worldwide rows.
- No playback by design — the source list gives name, quality, copy and open.

## Supported manifests

**Nuvio** (`manifest.json` → `scrapers[]`, provider code is JS with `module.exports = { getStreams }`):

```json
{ "name": "Repo", "version": "1.0", "scrapers": [
  { "id": "netmirror", "name": "NetMirror", "filename": "providers/nm.js", "enabled": true,
    "contentLanguage": ["hi","ta"],
    "plugins": [ { "id": "nm-hi", "name": "NetMirror Hindi", "filename": "providers/nm.js" } ] }
] }
```

**Stremio addon** (`resources` / `catalogs`) — used for home rows, details and streams.

## Spec

The full build spec for the Android WebView version is in [`PRD-NuvioLite.md`](PRD-NuvioLite.md).

## Run it

Open `NuvioLite.html` in a browser (mobile Chrome recommended), or serve it:

```bash
python3 -m http.server 8080   # then http://localhost:8080/NuvioLite.html
```

## Honest limits of a browser build

- Provider code runs in a sandboxed Web Worker. Browsers block cross-origin requests to most
  streaming sites (CORS), so many Nuvio providers can be installed, toggled and tested but will
  return no sources. A native/APK build has no such limit.
- Opening the file from `file://` falls back to running provider code on the main thread.
- The bundled TMDB key is a public demo key; put your own in Settings → TMDB key.

Build: `v1.0.1 · 2026-12-20`
