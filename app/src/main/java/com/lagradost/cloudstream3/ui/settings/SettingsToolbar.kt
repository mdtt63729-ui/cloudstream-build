package com.lagradost.cloudstream3.ui.settings

import android.widget.ImageView
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.ui.settings.Globals.EMULATOR
import com.lagradost.cloudstream3.ui.settings.Globals.PHONE
import com.lagradost.cloudstream3.ui.settings.Globals.TV
import com.lagradost.cloudstream3.ui.settings.Globals.isLandscape
import com.lagradost.cloudstream3.ui.settings.Globals.isLayout
import com.lagradost.cloudstream3.utils.UIHelper.fixSystemBarsPadding

/**
 * Toolbar / insets helpers for the manager screens.
 *
 * These used to live in the (removed) settings screen; they are kept as a small
 * standalone object so the extension screens do not depend on the settings UI.
 */
object SettingsToolbar {
    fun Fragment?.setToolBarScrollFlags() {
        if (isLayout(TV or EMULATOR)) {
            this?.view?.findViewById<MaterialToolbar>(R.id.settings_toolbar)
                ?.updateLayoutParams<AppBarLayout.LayoutParams> {
                    scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_NO_SCROLL
                }
        }
    }

    fun Fragment?.setUpToolbar(title: String) {
        val toolbar = this?.view?.findViewById<MaterialToolbar>(R.id.settings_toolbar) ?: return
        toolbar.setTitle(title)
        if (isLayout(PHONE or EMULATOR)) {
            toolbar.setNavigationIcon(R.drawable.ic_baseline_arrow_back_24)
            toolbar.setNavigationOnClickListener {
                activity?.onBackPressedDispatcher?.onBackPressed()
            }
        }
    }

    fun Fragment?.setUpToolbar(@StringRes title: Int) {
        val fragment = this ?: return
        val toolbar = fragment.view?.findViewById<MaterialToolbar>(R.id.settings_toolbar) ?: return
        toolbar.setTitle(title)
        if (isLayout(PHONE or EMULATOR)) {
            toolbar.setNavigationIcon(R.drawable.ic_baseline_arrow_back_24)
            toolbar.children.firstOrNull { it is ImageView }?.tag =
                fragment.getString(R.string.tv_no_focus_tag)
            toolbar.setNavigationOnClickListener {
                safe { fragment.activity?.onBackPressedDispatcher?.onBackPressed() }
            }
        }
    }

    fun Fragment.setSystemBarsPadding() {
        view?.let {
            fixSystemBarsPadding(
                it,
                padLeft = isLayout(TV or EMULATOR),
                padBottom = isLandscape()
            )
        }
    }
}
