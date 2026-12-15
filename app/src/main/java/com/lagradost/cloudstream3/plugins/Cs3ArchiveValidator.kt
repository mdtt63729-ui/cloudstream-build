package com.lagradost.cloudstream3.plugins

import java.io.File
import java.util.zip.ZipFile

/**
 * Lightweight health check for a downloaded `.cs3` package: it must exist, be non-empty,
 * carry the `.cs3` extension and be a readable ZIP that contains a dex.
 */
data class Cs3Health(val valid: Boolean, val reason: String? = null)

fun validateCs3(file: File): Cs3Health {
    if (!file.exists() || !file.isFile) return Cs3Health(false, "missing")
    if (!file.name.endsWith(".cs3", ignoreCase = true)) return Cs3Health(false, "not a .cs3 file")
    if (file.length() <= 0L) return Cs3Health(false, "empty file")
    return try {
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            var count = 0
            var hasDex = false
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                count++
                if (entry.name.startsWith("/") || entry.name.contains("..")) {
                    return Cs3Health(false, "unsafe path in archive")
                }
                if (entry.name.endsWith(".dex")) hasDex = true
                if (!entry.isDirectory) {
                    zip.getInputStream(entry).use { stream ->
                        val buffer = ByteArray(8 * 1024)
                        while (stream.read(buffer) != -1) Unit
                    }
                }
            }
            when {
                count == 0 -> Cs3Health(false, "empty archive")
                !hasDex -> Cs3Health(false, "no dex inside")
                else -> Cs3Health(true)
            }
        }
    } catch (t: Throwable) {
        Cs3Health(false, t.message ?: "unreadable archive")
    }
}
