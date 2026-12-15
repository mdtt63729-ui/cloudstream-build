package com.lagradost.cloudstream3.ui.settings.extensions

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
import android.text.format.Formatter
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.lagradost.cloudstream3.plugins.PluginData
import com.lagradost.cloudstream3.plugins.PluginManager
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Exports already downloaded `.cs3` packages.
 *
 * Guarantees (see PRD "Export Integrity"):
 *  - copies the original downloaded bytes, never re-downloads or repackages,
 *  - verifies the archive before copying,
 *  - verifies the copy by comparing the SHA-256 of source and destination,
 *  - never reports a failed export as successful,
 *  - never silently overwrites an existing file.
 */
class ExtensionExportFragment : Fragment() {

    private data class Entry(
        val data: PluginData,
        val file: File,
        val check: MaterialCheckBox,
        val health: Cs3ArchiveValidator.Result,
    )

    private data class ExportOutcome(val name: String, val error: String?)

    private val entries = mutableListOf<Entry>()
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView
    private lateinit var results: TextView
    private lateinit var exportSelectedButton: MaterialButton
    private lateinit var exportAllButton: MaterialButton
    private lateinit var selectAllButton: MaterialButton
    private lateinit var deselectAllButton: MaterialButton

    private val prefs by lazy {
        requireContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val folderPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree == null) return@registerForActivityResult
            persistFolderPermission(tree)
            prefs.edit().putString(KEY_EXPORT_TREE, tree.toString()).apply()
            exportToFolder(tree, selectedFiles())
        }

    private val legacyPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) performDownloadsExport(selectedFiles())
            else toast("Storage permission is required to export on this Android version")
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        state: Bundle?,
    ): View {
        val context = requireContext()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(attrColor(com.google.android.material.R.attr.colorSurface))
        }

        root.addView(TextView(context).apply {
            text = "Export extensions"
            textSize = 22f
            setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurface))
            setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(TextView(context).apply {
            text = "Copies the downloaded .cs3 files byte for byte. Nothing is downloaded, " +
                "repackaged or modified."
            textSize = 13f
            setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurfaceVariant))
            setPadding(0, 0, 0, dp(8))
        })

        summary = TextView(context).apply {
            textSize = 13f
            setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurfaceVariant))
            setPadding(0, dp(4), 0, dp(4))
        }
        root.addView(summary)

        val selectionRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        selectAllButton = outlined(context, "Select all") {
            entries.forEach { it.check.isChecked = true }
            updateSelection()
        }
        deselectAllButton = outlined(context, "Deselect all") {
            entries.forEach { it.check.isChecked = false }
            updateSelection()
        }
        selectionRow.addView(selectAllButton, LinearLayout.LayoutParams(0, -2, 1f))
        selectionRow.addView(deselectAllButton, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(selectionRow)

        list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(context).apply { addView(list, FrameLayout.LayoutParams(-1, -2)) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        results = TextView(context).apply {
            textSize = 12f
            setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurfaceVariant))
            setPadding(0, dp(4), 0, dp(4))
        }
        root.addView(results)

        exportSelectedButton = MaterialButton(context).apply {
            text = "Export selected"
            setOnClickListener {
                val files = selectedFiles()
                if (files.isEmpty()) toast("Select at least one extension")
                else exportToDownloads(files)
            }
        }
        exportAllButton = outlined(context, "Export all downloaded") {
            val files = entries.map { it.file }
            if (files.isEmpty()) toast("No downloaded extensions")
            else exportToDownloads(files)
        }
        val chooseFolder = outlined(context, "Export selected to another folder…") {
            val files = selectedFiles()
            if (files.isEmpty()) toast("Select at least one extension")
            else folderPicker.launch(prefs.getString(KEY_EXPORT_TREE, null)?.let(Uri::parse))
        }
        val refresh = outlined(context, "Refresh") { loadEntries() }

        root.addView(exportSelectedButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        root.addView(exportAllButton, LinearLayout.LayoutParams(-1, -2))
        root.addView(chooseFolder, LinearLayout.LayoutParams(-1, -2))
        root.addView(refresh, LinearLayout.LayoutParams(-1, -2))

        loadEntries()
        return root
    }

    override fun onResume() {
        super.onResume()
        if (::list.isInitialized) loadEntries()
    }

    // ------------------------------------------------------------------ listing

    private fun loadEntries() {
        if (!::list.isInitialized) return
        entries.clear()
        list.removeAllViews()
        results.text = ""

        val downloaded = (
            PluginManager.getPluginsOnline().asList() + PluginManager.getPluginsLocal().asList()
            )
            .distinctBy { it.filePath }
            .map { it to File(it.filePath) }
            .filter { (_, file) -> file.isFile }
            .sortedBy { it.second.name.lowercase(Locale.ROOT) }

        if (downloaded.isEmpty()) {
            list.addView(TextView(requireContext()).apply {
                text = "No downloaded extensions yet. Download one from the Extensions tab first."
                textSize = 14f
                setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurfaceVariant))
                setPadding(0, dp(24), 0, dp(24))
            })
        }

        downloaded.forEach { (data, file) ->
            val health = Cs3ArchiveValidator.validate(file)
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(2), 0, dp(6))
            }
            val check = MaterialCheckBox(requireContext()).apply {
                text = data.internalName
                textSize = 14f
                isChecked = health.isValid
                setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurface))
                setOnCheckedChangeListener { _, _ -> updateSelection() }
            }
            val detail = TextView(requireContext()).apply {
                text = buildString {
                    append(file.name)
                    append("  •  v").append(data.version)
                    append("  •  ").append(Formatter.formatShortFileSize(requireContext(), file.length()))
                    if (!health.isValid) {
                        append("\n⚠ ").append(healthText(health))
                    }
                }
                textSize = 12f
                setTextColor(
                    if (health.isValid) attrColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
                    else attrColor(com.google.android.material.R.attr.colorPrimary)
                )
                setPadding(dp(36), 0, 0, 0)
            }
            row.addView(check, LinearLayout.LayoutParams(-1, -2))
            row.addView(detail, LinearLayout.LayoutParams(-1, -2))
            list.addView(row)
            entries.add(Entry(data, file, check, health))
        }
        updateSelection()
    }

    private fun healthText(result: Cs3ArchiveValidator.Result): String = when (result.status) {
        Cs3ArchiveValidator.Status.VALID -> "Valid archive"
        Cs3ArchiveValidator.Status.MISSING -> "File is missing"
        Cs3ArchiveValidator.Status.EMPTY -> "File is empty (incomplete download)"
        Cs3ArchiveValidator.Status.WRONG_EXTENSION -> "Not a .cs3 file"
        Cs3ArchiveValidator.Status.NOT_A_ZIP -> "Not a ZIP archive"
        Cs3ArchiveValidator.Status.CORRUPT_ENTRY -> "Archive entries cannot be read"
        Cs3ArchiveValidator.Status.UNSAFE_ENTRY -> "Archive contains an unsafe path"
        Cs3ArchiveValidator.Status.NO_ENTRIES -> "Archive is empty"
        Cs3ArchiveValidator.Status.NO_DEX -> "No dex inside the archive"
    }

    private fun selectedFiles(): List<File> = entries.filter { it.check.isChecked }.map { it.file }

    private fun updateSelection() {
        val selected = selectedFiles().size
        val invalid = entries.count { !it.health.isValid }
        summary.text = buildString {
            append(selected).append(" of ").append(entries.size).append(" selected")
            if (invalid > 0) append("  •  ").append(invalid).append(" invalid")
        }
        exportSelectedButton.isEnabled = selected > 0
        exportSelectedButton.text =
            if (selected == 0) "Export selected" else "Export $selected selected"
        selectAllButton.isEnabled = entries.isNotEmpty()
        deselectAllButton.isEnabled = entries.isNotEmpty()
        exportAllButton.isEnabled = entries.isNotEmpty()
    }

    // ------------------------------------------------------------------- export

    private fun exportToDownloads(files: List<File>) {
        if (files.isEmpty()) return toast("Select at least one extension")
        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        performDownloadsExport(files)
    }

    private fun performDownloadsExport(files: List<File>) {
        val reserved = existingDownloadNames()
        val outcomes = files.map { source ->
            var destinationUri: Uri? = null
            var destinationFile: File? = null
            try {
                requireHealthy(source)
                val outputName = reserveUniqueName(source.name, reserved)
                val expectedHash = sha256(source)
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, outputName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = requireContext().contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                    ) ?: error("Could not create $outputName")
                    destinationUri = uri
                    copy(source, uri)
                    require(sha256(uri) == expectedHash) { "Hash mismatch after copy" }
                } else {
                    val dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS
                    )
                    if (!dir.exists() && !dir.mkdirs()) error("Could not create Downloads folder")
                    val target = File(dir, outputName)
                    destinationFile = target
                    copy(source, target)
                    require(sha256(target) == expectedHash) { "Hash mismatch after copy" }
                }
                ExportOutcome(outputName, null)
            } catch (t: Throwable) {
                destinationUri?.let { uri ->
                    runCatching { requireContext().contentResolver.delete(uri, null, null) }
                }
                destinationFile?.let { runCatching { it.delete() } }
                ExportOutcome(source.name, t.message ?: t::class.java.simpleName)
            }
        }
        showOutcomes(outcomes)
    }

    private fun exportToFolder(tree: Uri, files: List<File>) {
        if (files.isEmpty()) return toast("Select at least one extension")
        val reserved = existingTreeNames(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree)
        )
        val outcomes = files.map { source ->
            var created: Uri? = null
            try {
                requireHealthy(source)
                val outputName = reserveUniqueName(source.name, reserved)
                val expectedHash = sha256(source)
                val uri = DocumentsContract.createDocument(
                    requireContext().contentResolver,
                    parent,
                    "application/octet-stream",
                    outputName
                ) ?: error("Could not create $outputName")
                created = uri
                copy(source, uri)
                require(sha256(uri) == expectedHash) { "Hash mismatch after copy" }
                ExportOutcome(outputName, null)
            } catch (t: Throwable) {
                created?.let { uri ->
                    runCatching {
                        DocumentsContract.deleteDocument(requireContext().contentResolver, uri)
                    }
                }
                ExportOutcome(source.name, t.message ?: t::class.java.simpleName)
            }
        }
        showOutcomes(outcomes)
    }

    private fun requireHealthy(file: File) {
        val health = Cs3ArchiveValidator.validate(file)
        require(health.isValid) { "${file.name}: ${healthText(health)}" }
    }

    private fun copy(source: File, destination: Uri) {
        requireContext().contentResolver.openOutputStream(destination, "w")?.use { output ->
            source.inputStream().use { input ->
                val bytes = input.copyTo(output)
                require(bytes == source.length()) { "Incomplete copy (${bytes}/${source.length()})" }
            }
        } ?: error("Could not open destination")
    }

    private fun copy(source: File, destination: File) {
        destination.outputStream().use { output ->
            source.inputStream().use { input ->
                val bytes = input.copyTo(output)
                require(bytes == source.length()) { "Incomplete copy (${bytes}/${source.length()})" }
            }
        }
    }

    private fun showOutcomes(outcomes: List<ExportOutcome>) {
        val ok = outcomes.count { it.error == null }
        val failed = outcomes.filter { it.error != null }
        results.text = buildString {
            append("Exported ").append(ok).append(" of ").append(outcomes.size).append(" file(s).")
            if (failed.isNotEmpty()) {
                append("\nFailed:")
                failed.forEach { append("\n• ").append(it.name).append(": ").append(it.error) }
            }
        }
        val message = if (failed.isEmpty()) "$ok file(s) exported and verified"
        else "$ok exported, ${failed.size} failed"
        toast(message)
    }

    // ------------------------------------------------------------------ helpers

    private fun persistFolderPermission(tree: Uri) {
        runCatching {
            requireContext().contentResolver.takePersistableUriPermission(
                tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    private fun existingDownloadNames(): MutableSet<String> {
        val names = mutableSetOf<String>()
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching {
                requireContext().contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Downloads.DISPLAY_NAME),
                    "${MediaStore.Downloads.RELATIVE_PATH} = ?",
                    arrayOf(Environment.DIRECTORY_DOWNLOADS + "/"),
                    null
                )?.use { cursor ->
                    val index = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                    while (cursor.moveToNext()) if (index >= 0) names += cursor.getString(index)
                }
            }
        } else {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                .listFiles()?.forEach { names += it.name }
        }
        return names
    }

    private fun existingTreeNames(tree: Uri): MutableSet<String> {
        val names = mutableSetOf<String>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree)
        )
        runCatching {
            requireContext().contentResolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) if (index >= 0) names += cursor.getString(index)
            }
        }
        return names
    }

    /** Never silently overwrite: "name.cs3" -> "name (2).cs3". */
    private fun reserveUniqueName(original: String, reserved: MutableSet<String>): String {
        if (reserved.add(original)) return original
        val base = original.removeSuffix(".cs3")
        var index = 2
        while (true) {
            val candidate = "$base ($index).cs3"
            if (reserved.add(candidate)) return candidate
            index++
        }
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
        requireContext().contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        } ?: error("Could not read back the exported file")
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun outlined(context: Context, label: String, onClick: () -> Unit) =
        MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = label
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
        }

    private fun attrColor(attr: Int): Int {
        val value = android.util.TypedValue()
        requireContext().theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(requireContext(), value.resourceId)
        else value.data
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) =
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()

    companion object {
        private const val PREFS_NAME = "cs3_manager_export"
        private const val KEY_EXPORT_TREE = "export_tree_uri"
    }
}
