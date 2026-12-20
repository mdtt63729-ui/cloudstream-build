# app/build.gradle.kts

**Replace at:** `app/build.gradle.kts`

Changes from the template:
- `namespace` and `applicationId` → `com.nuviomanager.app` (matches the new Kotlin package);
- `versionCode 2`, `versionName "1.1.0"`;
- optional release signing: if `SIGNING_KEY_PATH`/`KEY_STORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` are present the release is signed, otherwise it builds unsigned and still succeeds;
- `buildFeatures { buildConfig = true }` — required, otherwise `BuildConfig.VERSION_NAME` is an unresolved reference;
- dependencies unchanged — **no OkHttp needed**.

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nuviomanager.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nuviomanager.app"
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

    // AGP 8+ disables BuildConfig generation by default; MainActivity uses BuildConfig.VERSION_NAME.
    buildFeatures {
        buildConfig = true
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
