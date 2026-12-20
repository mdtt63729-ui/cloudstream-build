# build-apk.yml

**Add at:** `.github/workflows/build-apk.yml`  (new file, note the leading dot in `.github`)

- runs on push to `app-source` or `main`, or manually;
- uses JDK 17 and Gradle 9.6.0 (the wrapper jar is not in the zip, so CI installs Gradle itself);
- if `SIGNING_KEY` exists → signed APK, published to a GitHub Release;
- if it does not exist → `app-release-unsigned.apk` uploaded as a workflow artifact, build stays green.

Secrets (all optional): `SIGNING_KEY` (base64 of the keystore), `KEY_STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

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
          echo "name=NuvioManager-$(grep -oP 'versionName\\s*=\\s*\"\\K[^\"]+' app/build.gradle.kts | head -1).apk" >> "$GITHUB_OUTPUT"

      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: NuvioManager-apk
          path: ${{ steps.apk.outputs.path }}
          if-no-files-found: error

      - name: Publish release (signed builds only)
        if: ${{ secrets.SIGNING_KEY != '' }}
        uses: softprops/action-gh-release@v2
        with:
          tag_name: v${{ github.run_number }}
          name: Nuvio Manager ${{ github.run_number }}
          files: ${{ steps.apk.outputs.path }}
          generate_release_notes: true
```
