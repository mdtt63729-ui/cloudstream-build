package com.lagradost.cloudstream3.utils

/** Filename helpers extracted from the removed download subsystem. */
object FileNameUtils {
    /**
     * Spits out a safe filename. Used for repository folders (from the repo url)
     * and extension file names (from the plugin internal name), so the result must
     * stay deterministic for the same input.
     */
    fun sanitizeFilename(name: String, allowSpace: Boolean = false): String {
        val illegal = if (allowSpace) {
            Regex("[\\\\/:*?\"<>|]")
        } else {
            Regex("[\\\\/:*?\"<>|\\s]")
        }
        return name.replace(illegal, "_")
    }
}
