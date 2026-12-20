# settings.gradle.kts

**Replace at:** `settings.gradle.kts`

Only one line changes — the project name. Everything else must stay identical (repositories are pinned with `FAIL_ON_PROJECT_REPOS`).

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "NuvioManager"
include(":app")
```
