package com.lagradost.cloudstream3

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.setPadding
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.cloudstream3.insecureApp
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.UnsafeSSL
import com.lagradost.cloudstream3.network.initClient
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.ui.settings.Globals.updateTv
import com.lagradost.cloudstream3.utils.Coroutines.ioSafe
import com.lagradost.cloudstream3.utils.Event
import java.io.File
import java.nio.charset.Charset

/**
 * The only activity of the CS3 Extension Manager.
 *
 * It hosts exactly two bottom navigation destinations - Extensions and Export -
 * and loads the existing CloudStream plugin runtime. All player, browsing and
 * library screens were removed with the media subsystem.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        const val TAG = "MAINACT"

        /** Contents of the crash file written by [ExceptionHandler], if any. */
        var lastError: String? = null

        private const val FILE_DELETE_KEY = "FILES_TO_DELETE_KEY"

        /** Fired by [PluginManager] every time a batch of plugins finished loading. */
        val afterPluginsLoadedEvent = Event<Boolean>()

        /** Fired when a repository was added/refreshed. */
        val afterRepositoryLoadedEvent = Event<Boolean>()

        /** Files that must be removed when the activity is destroyed. */
        private var filesToDelete: Set<String>
            get() = CloudStreamApp.getKey<Set<String>>(FILE_DELETE_KEY) ?: setOf()
            private set(value) {
                CloudStreamApp.setKey(FILE_DELETE_KEY, value)
            }

        fun deleteFileOnExit(file: File) {
            filesToDelete = filesToDelete + file.path
        }

        /**
         * Reads the crash file written by the uncaught exception handler so the app
         * can start in safe mode instead of crashing on every launch.
         */
        fun setLastError(context: Context) {
            if (lastError != null) return
            val errorFile = context.filesDir.resolve("last_error")
            lastError = if (errorFile.exists() && errorFile.isFile) {
                errorFile.readText(Charset.defaultCharset()).also { errorFile.delete() }
            } else {
                null
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The HTTP client must be configured before anything is fetched: Conscrypt TLS,
        // the DNS provider preference, the disk cache and the Cloudflare / DDoS-Guard
        // interceptors all live here. Without this, repository and extension downloads
        // fail on most hosts.
        app.initClient(this, ignoreSSL = false)
        @OptIn(UnsafeSSL::class)
        insecureApp.initClient(this, ignoreSSL = true)

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        this.updateTv()

        val navHost =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        findViewById<BottomNavigationView>(R.id.nav_view).setupWithNavController(navHost.navController)

        // Hosts the (unchanged) GitHub auto-update dialog of the CloudStream updater.
        findViewById<ComposeView>(R.id.update_dialog_host).setContent {
            MainActivityScreen.Content()
        }

        setLastError(this)

        if (PluginManager.checkSafeModeFile() || lastError != null) {
            showSafeModeDialog()
        } else {
            loadPlugins()
        }
    }

    override fun onStart() {
        super.onStart()
        CommonActivity.setActivityInstance(this)
    }

    override fun onStop() {
        CommonActivity.setActivityInstance(null)
        super.onStop()
    }

    override fun onDestroy() {
        filesToDelete.forEach { path ->
            safe { File(path).delete() }
        }
        filesToDelete = setOf()
        super.onDestroy()
    }

    /** Loads already downloaded extensions and then the local ones, using the existing runtime. */
    private fun loadPlugins() {
        ioSafe {
            PluginManager.___DO_NOT_CALL_FROM_A_PLUGIN_loadAllOnlinePlugins(this@MainActivity)
            PluginManager.___DO_NOT_CALL_FROM_A_PLUGIN_loadAllLocalPlugins(this@MainActivity, false)
        }
    }

    private fun showSafeModeDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.safe_mode_title)
            .setMessage(R.string.safe_mode_description)
            .setPositiveButton(R.string.safe_mode_crash_info) { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle(R.string.safe_mode_title)
                    .setMessage(lastError)
                    .show()
            }
            .setNegativeButton(R.string.ok) { _, _ -> }
            .show()
    }
}
