package com.lagradost.cloudstream3.plugins

import android.content.Context
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Dedicated storage for the repository list.
 *
 * The list used to be written through the generic key/value store, which returns
 * null when a value cannot be (de)serialised. That made an added repository vanish
 * with no error at all. This store uses explicit serializers, its own preferences
 * file, a synchronous commit and a read-back check, so a failed write is visible.
 */
object RepoStore {
    private const val PREFS_NAME = "cs3_repositories"
    private const val KEY_REPOSITORIES = "repositories"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }
    private val serializer = ListSerializer(RepositoryData.serializer())

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun resolve(context: Context?): Context? = context ?: CloudStreamApp.context

    fun getAll(context: Context? = null): List<RepositoryData> {
        val ctx = resolve(context) ?: return emptyList()
        val raw = prefs(ctx).getString(KEY_REPOSITORIES, null) ?: return emptyList()
        return try {
            json.decodeFromString(serializer, raw)
        } catch (t: Throwable) {
            logError(t)
            emptyList()
        }
    }

    /** @return true only when the list was stored and read back unchanged. */
    fun save(context: Context?, repositories: List<RepositoryData>): Boolean {
        val ctx = resolve(context) ?: return false
        return try {
            val encoded = json.encodeToString(serializer, repositories)
            val committed = prefs(ctx).edit().putString(KEY_REPOSITORIES, encoded).commit()
            if (!committed) return false
            prefs(ctx).getString(KEY_REPOSITORIES, null) == encoded
        } catch (t: Throwable) {
            logError(t)
            false
        }
    }
}
