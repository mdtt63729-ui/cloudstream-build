package com.lagradost.cloudstream3.ui.result

import android.content.Context
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

const val FOCUS_SELF = View.NO_ID - 1
const val FOCUS_INHERIT = FOCUS_SELF - 1

/**
 * Linear list layout with explicit next-focus ids, used by the extension list screens.
 * The player-only focus redirection code of the upstream implementation was dropped.
 */
fun RecyclerView?.setLinearListLayout(
    isHorizontal: Boolean = true,
    nextLeft: Int = FOCUS_INHERIT,
    nextRight: Int = FOCUS_INHERIT,
    nextUp: Int = FOCUS_INHERIT,
    nextDown: Int = FOCUS_INHERIT
) {
    if (this == null) return
    val ctx = this.context ?: return
    this.layoutManager = (this.layoutManager as? LinearListLayout ?: LinearListLayout(ctx)).apply {
        if (isHorizontal) setHorizontal() else setVertical()
        nextFocusLeft =
            if (nextLeft == FOCUS_INHERIT) this@setLinearListLayout.nextFocusLeftId else nextLeft
        nextFocusRight =
            if (nextRight == FOCUS_INHERIT) this@setLinearListLayout.nextFocusRightId else nextRight
        nextFocusUp =
            if (nextUp == FOCUS_INHERIT) this@setLinearListLayout.nextFocusUpId else nextUp
        nextFocusDown =
            if (nextDown == FOCUS_INHERIT) this@setLinearListLayout.nextFocusDownId else nextDown
    }
}

open class LinearListLayout(context: Context?) : LinearLayoutManager(context) {
    var nextFocusLeft: Int = View.NO_ID
    var nextFocusRight: Int = View.NO_ID
    var nextFocusUp: Int = View.NO_ID
    var nextFocusDown: Int = View.NO_ID

    fun setHorizontal() {
        orientation = HORIZONTAL
    }

    fun setVertical() {
        orientation = VERTICAL
    }

    private fun targetFor(direction: Int): Int? {
        val id = when (direction) {
            View.FOCUS_LEFT -> if (isLayoutRTL) nextFocusRight else nextFocusLeft
            View.FOCUS_RIGHT -> if (isLayoutRTL) nextFocusLeft else nextFocusRight
            View.FOCUS_UP -> nextFocusUp
            View.FOCUS_DOWN -> nextFocusDown
            else -> View.NO_ID
        }
        return when (id) {
            View.NO_ID, FOCUS_SELF -> null
            else -> id
        }
    }

    override fun onInterceptFocusSearch(focused: View, direction: Int): View? {
        val targetId = targetFor(direction) ?: return null
        val root = focused.rootView ?: return null
        val target = root.findViewById<View>(targetId) ?: return null
        return if (target.visibility == View.VISIBLE) target else null
    }
}
