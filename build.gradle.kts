plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.android.multiplatform.library) apply false
    alias(libs.plugins.buildkonfig) apply false // Universal build config
    alias(libs.plugins.dokka) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// Annotation-only jars. They are not needed at runtime, but on-device builds fail the
// whole dependency resolution when one of them is missing from the local Maven repo.
subprojects {
    configurations.all {
        exclude(group = "com.google.errorprone", module = "error_prone_annotations")
        exclude(group = "com.google.code.findbugs", module = "jsr305")
        exclude(group = "org.checkerframework", module = "checker-qual")
        exclude(group = "org.codehaus.mojo", module = "animal-sniffer-annotations")
    }
}
