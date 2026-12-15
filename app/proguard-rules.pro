# =============================================================================
# CS3 Extension Manager - R8 keep rules
#
# Priority is extension compatibility: a .cs3 file is a separate dex that links
# against host classes *by name*, so every class an extension can reference must
# keep its original name and signature. Everything that no extension can reach
# (the manager UI, the download/export layer) is left to the shrinker.
# =============================================================================

# --- Extension API (published library, com.lagradost.api) --------------------
-keep class com.lagradost.api.** { *; }

# --- Plugin runtime ---------------------------------------------------------
-keep class com.lagradost.cloudstream3.plugins.** { public protected *; }
-keep class * extends com.lagradost.cloudstream3.plugins.BasePlugin { *; }
-keep class * extends com.lagradost.cloudstream3.plugins.Plugin { *; }

# --- Extension-facing library classes (root package: MainAPI, models, ...) ---
-keep class com.lagradost.cloudstream3.* { public protected *; }

# --- Extension-facing library sub packages ---------------------------------
-keep class com.lagradost.cloudstream3.utils.** { public protected *; }
-keep class com.lagradost.cloudstream3.extractors.** { *; }
-keep class com.lagradost.cloudstream3.network.** { public protected *; }
-keep class com.lagradost.cloudstream3.mvvm.** { public protected *; }
-keep class com.lagradost.cloudstream3.syncproviders.** { public protected *; }
-keep class com.lagradost.cloudstream3.metaproviders.** { *; }
-keep class com.lagradost.cloudstream3.actions.** { public protected *; }

# --- Reflection / serialization --------------------------------------------
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Jackson is used by extensions through the host runtime.
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**

# kotlinx.serialization generated serializers.
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lagradost.cloudstream3.**$$serializer { *; }

# Rhino (JS engine used by extensions) accesses classes reflectively.
-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**

# --- Optional / absent dependencies ---------------------------------------
# These libraries are only referenced from code paths that are never taken on
# Android (or belong to deps we intentionally removed); R8 only needs to know
# that the missing classes are not a hard error.
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn javax.script.**
-dontwarn org.jetbrains.annotations.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn kotlinx.coroutines.debug.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
