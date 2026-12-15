package com.lagradost.cloudstream3.ui.settings.extensions

import java.io.File
import java.util.zip.ZipFile

/**
 * Lightweight health check for a downloaded `.cs3` package.
 *
 * A `.cs3` file is a ZIP archive containing the extension dex. Opening the ZIP is
 * necessary but not sufficient, so the result distinguishes a valid archive from a
 * missing / empty / truncated / malformed one, and reports whether the archive even
 * looks like an extension package (contains a dex).
 *
 * Runtime loading is deliberately NOT part of this check: an extension may fail to
 * load for reasons that have nothing to do with the file (safe mode, missing host
 * API version, ...), so a file is never deleted because of a load failure.
 */
object Cs3ArchiveValidator {

    enum class Status {
        VALID,
        MISSING,
        EMPTY,
        WRONG_EXTENSION,
        NOT_A_ZIP,
        CORRUPT_ENTRY,
        UNSAFE_ENTRY,
        NO_ENTRIES,
        NO_DEX,
    }

    data class Result(
        val status: Status,
        val detail: String? = null,
        val entryCount: Int = 0,
        val hasDex: Boolean = false,
    ) {
        val isValid: Boolean get() = status == Status.VALID
        /** A valid archive that does not contain a dex is suspicious but not corrupt. */
        val isUsable: Boolean get() = isValid
    }

    fun validate(file: File): Result {
        if (!file.exists() || !file.isFile) return Result(Status.MISSING, file.name)
        if (!file.name.endsWith(".cs3", ignoreCase = true)) {
            return Result(Status.WRONG_EXTENSION, file.name)
        }
        if (file.length() <= 0L) return Result(Status.EMPTY, file.name)

        return try {
            ZipFile(file).use { zip ->
                val entries = zip.entries()
                var count = 0
                var hasDex = false
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    count++
                    val name = entry.name
                    // Defend against zip-slip style names before anything is extracted.
                    if (name.startsWith("/") || name.contains("..")) {
                        return Result(Status.UNSAFE_ENTRY, name, count, hasDex)
                    }
                    if (name.endsWith(".dex")) hasDex = true
                    // Reading the entry proves the local header and data are intact.
                    if (!entry.isDirectory) {
                        zip.getInputStream(entry).use { stream ->
                            val buffer = ByteArray(8 * 1024)
                            while (stream.read(buffer) != -1) {
                                // drain
                            }
                        }
                    }
                }
                when {
                    count == 0 -> Result(Status.NO_ENTRIES, file.name, count, hasDex)
                    !hasDex -> Result(Status.NO_DEX, "no dex in archive", count, hasDex)
                    else -> Result(Status.VALID, null, count, hasDex)
                }
            }
        } catch (t: Throwable) {
            val detail = t.message ?: t::class.java.simpleName
            val status = if (t is java.util.zip.ZipException) Status.NOT_A_ZIP else Status.CORRUPT_ENTRY
            Result(status, detail)
        }
    }
}
