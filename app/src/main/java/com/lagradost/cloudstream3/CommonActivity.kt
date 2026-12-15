package com.lagradost.cloudstream3

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.StringRes
import com.lagradost.cloudstream3.utils.UiText
import java.lang.ref.WeakReference

/**
 * Minimal replacement for the upstream CloudStream helper.
 *
 * The extension manager only needs a reference to the current activity (used by
 * the repository/download layer) and toast helpers, so everything related to the
 * player, cast sessions, dialogs and theme switching was dropped with the media
 * subsystem.
 */
object CommonActivity {
    private var _activity: WeakReference<Activity>? = null

    var activity: Activity?
        get() = _activity?.get()
        private set(value) {
            _activity = value?.let { WeakReference(it) }
        }

    fun setActivityInstance(activity: Activity?) {
        this.activity = activity
    }

    fun showToast(@StringRes stringRes: Int, length: Int = Toast.LENGTH_SHORT) {
        activity?.let { showToast(it.getString(stringRes), length) }
    }

    fun showToast(text: String?, length: Int = Toast.LENGTH_SHORT) {
        val message = text ?: return
        val ctx = activity ?: return
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(ctx, message, length).show()
        }
    }

    fun showToast(text: UiText?, length: Int = Toast.LENGTH_SHORT) {
        val ctx = activity ?: return
        showToast(text?.asString(ctx), length)
    }
}
