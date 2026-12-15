package com.lagradost.cloudstream3.ui

import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.databinding.TvtypesChipsBinding
import com.lagradost.cloudstream3.ui.settings.Globals.TV
import com.lagradost.cloudstream3.ui.settings.Globals.isLayout

/**
 * TV-type chip filter used by the extension screens.
 *
 * Extracted from the removed home screen so the manager keeps the provider-type
 * filter without keeping the browsing UI.
 */
object ChipsHelper {
    private fun pairList(
        anime: Chip?,
        cartoons: Chip?,
        tvs: Chip?,
        docs: Chip?,
        movies: Chip?,
        asian: Chip?,
        livestream: Chip?,
        torrent: Chip?,
        nsfw: Chip?,
        others: Chip?,
    ): List<Pair<Chip?, List<TvType>>> = listOf(
        Pair(movies, listOf(TvType.Movie)),
        Pair(tvs, listOf(TvType.TvSeries)),
        Pair(anime, listOf(TvType.Anime, TvType.OVA, TvType.AnimeMovie)),
        Pair(asian, listOf(TvType.AsianDrama)),
        Pair(cartoons, listOf(TvType.Cartoon)),
        Pair(docs, listOf(TvType.Documentary)),
        Pair(livestream, listOf(TvType.Live)),
        Pair(torrent, listOf(TvType.Torrent)),
        Pair(nsfw, listOf(TvType.NSFW)),
        Pair(others, listOf(TvType.Others)),
    )

    private fun pairList(header: TvtypesChipsBinding) = pairList(
        header.homeSelectAnime,
        header.homeSelectCartoons,
        header.homeSelectTvSeries,
        header.homeSelectDocumentaries,
        header.homeSelectMovies,
        header.homeSelectAsian,
        header.homeSelectLivestreams,
        header.homeSelectTorrents,
        header.homeSelectNsfw,
        header.homeSelectOthers
    )

    fun bindChips(
        header: TvtypesChipsBinding?,
        selectedTypes: List<TvType>,
        validTypes: List<TvType>,
        callback: (List<TvType>) -> Unit,
        nextFocusDown: Int? = null,
        nextFocusUp: Int? = null
    ) {
        if (header == null) return
        val pairs = pairList(header)
        for ((button, types) in pairs) {
            val isValid = validTypes.any { types.contains(it) }
            button?.isVisible = isValid
            button?.isChecked = isValid && selectedTypes.any { types.contains(it) }
            button?.isFocusable = true
            if (isLayout(TV)) {
                button?.isFocusableInTouchMode = true
            }

            if (nextFocusDown != null) button?.nextFocusDownId = nextFocusDown
            if (nextFocusUp != null) button?.nextFocusUpId = nextFocusUp

            button?.setOnCheckedChangeListener { _, _ ->
                val list = ArrayList<TvType>()
                for ((chip, chipTypes) in pairs) {
                    if (chip?.isChecked == true) list.addAll(chipTypes)
                }
                callback(list)
            }
        }
    }
}
