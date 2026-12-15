package com.lagradost.cloudstream3

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.InputType
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.lagradost.cloudstream3.network.initClient
import com.lagradost.cloudstream3.plugins.PluginData
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.plugins.RepoStore
import com.lagradost.cloudstream3.plugins.RepositoryManager
import com.lagradost.cloudstream3.plugins.RepositoryData
import com.lagradost.cloudstream3.plugins.validateCs3
import com.lagradost.cloudstream3.ui.settings.Globals.updateTv
import com.lagradost.cloudstream3.utils.Coroutines.ioSafe
import com.lagradost.cloudstream3.utils.Event
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.security.MessageDigest

/**
 * CS3 Extension Manager - mini edition.
 *
 * One activity, two screens (Extensions / Export), plain Android views, no Compose.
 * The extension runtime (repositories, .cs3 download, plugin loading) is the existing
 * CloudStream implementation and is untouched.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        const val TAG = "MAINACT"
        var lastError: String? = null
        private const val FILE_DELETE_KEY = "FILES_TO_DELETE_KEY"
        private const val PREFS = "cs3_mini"
        private const val KEY_TREE = "export_tree"

        val afterPluginsLoadedEvent = Event<Boolean>()
        val afterRepositoryLoadedEvent = Event<Boolean>()

        private var filesToDelete: Set<String>
            get() = CloudStreamApp.getKey<Set<String>>(FILE_DELETE_KEY) ?: setOf()
            private set(value) {
                CloudStreamApp.setKey(FILE_DELETE_KEY, value)
            }

        fun deleteFileOnExit(file: File) {
            filesToDelete = filesToDelete + file.path
        }

        fun setLastError(context: Context) {
            if (lastError != null) return
            val errorFile = context.filesDir.resolve("last_error")
            lastError = if (errorFile.exists() && errorFile.isFile) {
                errorFile.readText(Charset.defaultCharset()).also { errorFile.delete() }
            } else null
        }
    }

    private lateinit var content: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var status: TextView
    private lateinit var tabExtensions: Button
    private lateinit var tabExport: Button

    private var showExport = false
    private var openRepo: RepositoryData? = null
    private val selected = linkedSetOf<String>()
    private var busy = false

    private val folderPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                prefs().edit().putString(KEY_TREE, tree.toString()).apply()
                exportTo(tree)
            }
        }

    private val legacyPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) exportToDownloads() else toast("Storage permission is required")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        app.initClient(this, ignoreSSL = false)
        @OptIn(UnsafeSSL::class)
        insecureApp.initClient(this, ignoreSSL = true)

        super.onCreate(savedInstanceState)
        this.updateTv()
        setLastError(this)
        setContentView(buildUi())

        if (PluginManager.checkSafeModeFile() || lastError != null) {
            AlertDialog.Builder(this)
                .setTitle(R.string.safe_mode_title)
                .setMessage(R.string.safe_mode_description)
                .setPositiveButton(R.string.ok, null)
                .show()
        }
        loadPlugins()
        render()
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
        filesToDelete.forEach { runCatching { File(it).delete() } }
        filesToDelete = setOf()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ ui shell

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(android.R.attr.colorBackground))
        }

        root.addView(TextView(this).apply {
            text = "CS3 Manager"
            textSize = 20f
            setPadding(dp(16), dp(14), dp(16), dp(2))
            setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
        })

        status = TextView(this).apply {
            textSize = 12f
            setPadding(dp(16), 0, dp(16), dp(8))
            setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
            alpha = 0.7f
        }
        root.addView(status)

        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), dp(4))
        }
        tabExtensions = tab("Extensions") { showExport = false; openRepo = null; render() }
        tabExport = tab("Export") { showExport = true; openRepo = null; render() }
        tabs.addView(tabExtensions, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        tabs.addView(tabExport, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(tabs)

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollView = ScrollView(this).apply {
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
        root.addView(scrollView, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun tab(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 13f
        setOnClickListener { onClick() }
    }

    private fun render() {
        tabExtensions.isSelected = !showExport
        tabExport.isSelected = showExport
        val previousScroll = if (::scrollView.isInitialized) scrollView.scrollY else 0
        content.removeAllViews()
        if (showExport) renderExport() else renderExtensions()
        updateStatus()
        if (::scrollView.isInitialized) {
            scrollView.post { scrollView.scrollTo(0, previousScroll) }
        }
    }

    private fun updateStatus() {
        val text = when {
            busy -> "Working…"
            showExport -> "${downloadedFiles().size} downloaded extension(s)"
            openRepo != null -> openRepo?.name ?: ""
            else -> "${RepositoryManager.getRepositories().size} repository(ies)"
        }
        status.text = text
    }

    // -------------------------------------------------------------- extensions

    private fun renderExtensions() {
        val repo = openRepo
        if (repo == null) renderRepoList() else renderPluginList(repo)
    }

    private fun renderRepoList() {
        val repos = RepositoryManager.getRepositories().toList()
        if (repos.isEmpty()) {
            content.addView(hint("No repository yet. Add a CloudStream repository URL below."))
        }
        repos.forEach { data ->
            content.addView(row(data.name, data.url) {
                openRepo = data
                render()
            }, rowParams())
        }

        content.addView(button("Add repository") { addRepositoryDialog() }, buttonParams())
        content.addView(button("Refresh") {
            render()
            toast("Repository list reloaded")
        }, buttonParams())
    }

    private fun renderPluginList(repo: RepositoryData) {
        content.addView(button("‹ Repositories") { openRepo = null; render() }, buttonParams())
        content.addView(hint("Extensions of ${repo.name}"))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(box)

        ioSafe {
            val plugins = RepositoryManager.getRepoPlugins(repo)
            withContext(Dispatchers.Main) {
                box.removeAllViews()
                if (plugins.isNullOrEmpty()) {
                    box.addView(hint("No extensions found in this repository."))
                    return@withContext
                }
                plugins.forEach { wrapper ->
                    val plugin = wrapper.plugin
                    val installed = PluginManager.getPluginsOnline()
                        .any { it.internalName == plugin.internalName }
                    val title = "${plugin.name}  ·  v${plugin.version}"
                    val sub = buildString {
                        if (plugin.authors.isNotEmpty()) append(plugin.authors.joinToString(", ")).append(" · ")
                        append(if (installed) "Downloaded" else "Not downloaded")
                        plugin.description?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
                    }
                    val view = pluginRow(title, sub, installed) { button ->
                        downloadPlugin(repo, plugin.url, plugin.internalName, plugin.name, button)
                    }
                    box.addView(view, rowParams())
                }
            }
        }
    }

    private fun addRepositoryDialog() {
        val input = EditText(this).apply {
            hint = "https://example.com/repo.json"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
        }
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        wrapper.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Add repository")
            .setView(wrapper)
            .setPositiveButton("Add", null)
            .setNegativeButton("Cancel", null)
            .create()
            .apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val url = input.text?.toString()?.trim().orEmpty()
                        if (url.isEmpty()) {
                            toast("Enter a repository URL")
                            return@setOnClickListener
                        }
                        dismiss()
                        addRepository(url)
                    }
                }
            }
            .show()
    }

    private fun addRepository(url: String) {
        setBusy(true)
        ioSafe {
            try {
                val parsed = RepositoryManager.parseRepository(
                    RepositoryManager.parseRepoUrl(url) ?: url
                )
                if (parsed == null) {
                    mainThread { toast("Could not read this repository") }
                    return@ioSafe
                }
                RepositoryManager.addRepository(
                    RepositoryData(parsed.iconUrl, parsed.name, url, parsed.description)
                )
                afterRepositoryLoadedEvent.invoke(true)
                mainThread {
                    toast("Added ${parsed.name}")
                    render()
                }
            } catch (t: Throwable) {
                mainThread { toast(t.message ?: "Could not add repository") }
            } finally {
                mainThread { setBusy(false) }
            }
        }
    }

    private fun downloadPlugin(
        repo: RepositoryData,
        pluginUrl: String,
        internalName: String,
        displayName: String,
        button: Button,
    ) {
        button.isEnabled = false
        button.text = "Downloading…"
        setBusy(true)
        ioSafe {
            var ok = false
            var error: String? = null
            try {
                ok = PluginManager.downloadPlugin(
                    activity = this@MainActivity,
                    pluginUrl = pluginUrl,
                    pluginHash = null,
                    internalName = internalName,
                    repositoryUrl = repo.url,
                    loadPlugin = true
                )
            } catch (t: Throwable) {
                error = t.message ?: "Download failed"
            }
            mainThread {
                setBusy(false)
                // Only this row changes, so the list keeps its scroll position.
                button.text = when {
                    ok -> "Downloaded"
                    else -> "Retry"
                }
                button.isEnabled = !ok
                toast(
                    when {
                        ok -> "$displayName downloaded"
                        error != null -> error
                        else -> "$displayName failed"
                    } ?: "Download failed"
                )
            }
        }
    }

    /** A row with the extension text on the left and its own download button on the right. */
    private fun pluginRow(
        title: String,
        subtitle: String?,
        installed: Boolean,
        onDownload: (Button) -> Unit,
    ): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(8), dp(12), dp(8))
            gravity = Gravity.CENTER_VERTICAL
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
        })
        if (!subtitle.isNullOrBlank()) texts.addView(TextView(this).apply {
            text = subtitle
            textSize = 12f
            alpha = 0.7f
            setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
        })
        container.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))

        val action = Button(this).apply {
            text = if (installed) "Downloaded" else "Download"
            textSize = 12f
            isEnabled = !installed
            isAllCaps = false
            setOnClickListener { if (isEnabled) onDownload(this) }
        }
        container.addView(action, LinearLayout.LayoutParams(-2, -2))
        return container
    }

    // ------------------------------------------------------------------ export

    private fun renderExport() {
        val files = downloadedFiles()
        if (files.isEmpty()) {
            content.addView(hint("Nothing downloaded yet. Download an extension first."))
            return
        }
        files.forEach { (data, file) ->
            val check = CheckBox(this).apply {
                text = "${data.internalName}  ·  ${file.name}\n" +
                    Formatter.formatShortFileSize(this@MainActivity, file.length())
                textSize = 13f
                isChecked = selected.contains(file.absolutePath)
                setOnCheckedChangeListener { _, value ->
                    if (value) selected.add(file.absolutePath) else selected.remove(file.absolutePath)
                    updateStatus()
                }
            }
            content.addView(check, rowParams())
        }

        content.addView(button("Select all") {
            files.forEach { selected.add(it.second.absolutePath) }
            render()
        }, buttonParams())
        content.addView(button("Deselect all") {
            selected.clear()
            render()
        }, buttonParams())
        content.addView(button("Export selected (${selected.size})") {
            if (selected.isEmpty()) toast("Select at least one extension") else exportToDownloads()
        }, buttonParams())
        content.addView(button("Export all to a folder…") {
            selected.clear()
            files.forEach { selected.add(it.second.absolutePath) }
            folderPicker.launch(prefs().getString(KEY_TREE, null)?.let(Uri::parse))
        }, buttonParams())
        content.addView(button("Export selected to a folder…") {
            if (selected.isEmpty()) toast("Select at least one extension")
            else folderPicker.launch(prefs().getString(KEY_TREE, null)?.let(Uri::parse))
        }, buttonParams())
    }

    private fun downloadedFiles(): List<Pair<PluginData, File>> =
        (PluginManager.getPluginsOnline().asList() + PluginManager.getPluginsLocal().asList())
            .distinctBy { it.filePath }
            .map { it to File(it.filePath) }
            .filter { it.second.isFile }

    private fun exportToDownloads() {
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        setBusy(true)
        ioSafe {
            val reserved = mutableSetOf<String>()
            var ok = 0
            val errors = mutableListOf<String>()
            selectedFiles().forEach { source ->
                var uri: Uri? = null
                try {
                    requireValid(source)
                    val name = uniqueName(source.name, reserved)
                    val hash = sha256(source)
                    if (Build.VERSION.SDK_INT >= 29) {
                        val values = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, name)
                            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                        uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                            ?: error("cannot create $name")
                        copy(source, uri)
                        require(sha256(uri) == hash) { "hash mismatch" }
                    } else {
                        val dir = Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS
                        )
                        if (!dir.exists() && !dir.mkdirs()) error("no Downloads folder")
                        val target = File(dir, name)
                        copy(source, target)
                        require(sha256(target) == hash) { "hash mismatch" }
                    }
                    ok++
                } catch (t: Throwable) {
                    uri?.let { runCatching { contentResolver.delete(it, null, null) } }
                    errors += "${source.name}: ${t.message}"
                }
            }
            mainThread {
                setBusy(false)
                toast(
                    if (errors.isEmpty()) "$ok file(s) exported and verified"
                    else "$ok exported, ${errors.size} failed: ${errors.first()}"
                )
            }
        }
    }

    private fun exportTo(tree: Uri) {
        setBusy(true)
        ioSafe {
            val parent = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree)
            )
            val reserved = existingTreeNames(tree)
            var ok = 0
            val errors = mutableListOf<String>()
            selectedFiles().forEach { source ->
                var created: Uri? = null
                try {
                    requireValid(source)
                    val name = uniqueName(source.name, reserved)
                    val hash = sha256(source)
                    created = DocumentsContract.createDocument(
                        contentResolver, parent, "application/octet-stream", name
                    ) ?: error("cannot create $name")
                    copy(source, created)
                    require(sha256(created) == hash) { "hash mismatch" }
                    ok++
                } catch (t: Throwable) {
                    created?.let { runCatching { DocumentsContract.deleteDocument(contentResolver, it) } }
                    errors += "${source.name}: ${t.message}"
                }
            }
            mainThread {
                setBusy(false)
                toast(
                    if (errors.isEmpty()) "$ok file(s) exported and verified"
                    else "$ok exported, ${errors.size} failed"
                )
            }
        }
    }

    private fun selectedFiles(): List<File> = downloadedFiles()
        .filter { selected.contains(it.second.absolutePath) }
        .map { it.second }

    private fun requireValid(file: File) {
        val result = validateCs3(file)
        require(result.valid) { "${file.name} is not a valid .cs3 archive" }
    }

    private fun copy(source: File, destination: Uri) {
        contentResolver.openOutputStream(destination, "w")?.use { out ->
            source.inputStream().use { input ->
                val bytes = input.copyTo(out)
                require(bytes == source.length()) { "incomplete copy" }
            }
        } ?: error("cannot open destination")
    }

    private fun copy(source: File, destination: File) {
        destination.outputStream().use { out ->
            source.inputStream().use { input ->
                val bytes = input.copyTo(out)
                require(bytes == source.length()) { "incomplete copy" }
            }
        }
    }

    private fun uniqueName(original: String, reserved: MutableSet<String>): String {
        if (reserved.add(original)) return original
        val base = original.removeSuffix(".cs3")
        var index = 2
        while (true) {
            val candidate = "$base ($index).cs3"
            if (reserved.add(candidate)) return candidate
            index++
        }
    }

    private fun existingTreeNames(tree: Uri): MutableSet<String> {
        val names = mutableSetOf<String>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree)
        )
        runCatching {
            contentResolver.query(
                children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) if (index >= 0) names += cursor.getString(index)
            }
        }
        return names
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        } ?: error("cannot read back the export")
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    // ----------------------------------------------------------------- helpers

    private fun loadPlugins() {
        ioSafe {
            PluginManager.___DO_NOT_CALL_FROM_A_PLUGIN_loadAllOnlinePlugins(this@MainActivity)
            PluginManager.___DO_NOT_CALL_FROM_A_PLUGIN_loadAllLocalPlugins(this@MainActivity, false)
        }
    }

    private fun setBusy(value: Boolean) {
        busy = value
        updateStatus()
    }

    private fun mainThread(block: () -> Unit) {
        runOnUiThread(block)
    }

    private fun prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun row(title: String, subtitle: String?, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            isClickable = true
            setOnClickListener { onClick() }
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 15f
                setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
            })
            if (!subtitle.isNullOrBlank()) addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 12f
                alpha = 0.7f
                setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
            })
        }

    private fun hint(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        alpha = 0.7f
        setPadding(dp(16), dp(10), dp(16), dp(10))
        setTextColor(color(com.google.android.material.R.attr.colorOnBackground))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun rowParams() = LinearLayout.LayoutParams(-1, -2)

    private fun buttonParams() =
        LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), dp(4), dp(12), dp(4)) }

    private fun color(attr: Int): Int {
        val value = android.util.TypedValue()
        theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(this, value.resourceId)
        else value.data
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
