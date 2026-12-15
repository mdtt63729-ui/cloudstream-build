package com.lagradost.cloudstream3.actions

import android.content.Context
import com.lagradost.cloudstream3.utils.Coroutines.atomicListOf
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.UiText

/**
 * Plugin-facing "video click action" API.
 *
 * The class names, the [BasePlugin.registerVideoClickAction] entry point and the
 * registration list are preserved so existing extensions keep loading, but all
 * built-in player actions (VLC/mpv/Kodi/cast/...) and the player model types they
 * needed were removed together with the media subsystem. A registered action is
 * simply never executed, because this app has no player to hand a stream to.
 */
abstract class VideoClickAction {
    abstract val name: UiText

    /** if true, the app would show a source selection dialog - unused without a player. */
    open val oneSource: Boolean = false

    /** if true, this action could be selected as default player - unused without a player. */
    open val isPlayer: Boolean = false

    /** Which type of sources this action can handle. */
    open val sourceTypes: Set<ExtractorLinkType> = ExtractorLinkType.entries.toSet()

    /** Determines which plugin a given provider is from. This is the full path to the plugin. */
    var sourcePlugin: String? = null

    fun uniqueId() = "$sourcePlugin:${this::class.qualifiedName}"

    /** Kept for API shape; the manager never plays media. */
    open fun shouldShow(context: Context?): Boolean = false
}

object VideoClickActionHolder {
    /** Registered actions, kept for binary compatibility with extensions. */
    val allVideoClickActions = atomicListOf<VideoClickAction>()
}
