package com.azam.musiccleaner

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val requestFolder = 41
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private val duplicateUris = mutableListOf<Uri>()
    private val selected = linkedSetOf<Uri>()
    private var scanned = 0
    private var duplicateCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Music Duplicate Cleaner"
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 20)
            setBackgroundColor(0xFF10131B.toInt())
        }
        val titleView = TextView(this).apply {
            text = "♫  Music Duplicate Cleaner"
            textSize = 23f
            setTextColor(0xFFF3F5FA.toInt())
        }
        status = TextView(this).apply {
            text = "Pilih folder musik untuk mulai memindai."
            textSize = 14f
            setTextColor(0xFFB8C0D4.toInt())
            setPadding(0, 16, 0, 16)
        }
        val choose = Button(this).apply {
            text = "Pilih folder musik"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                startActivityForResult(intent, requestFolder)
            }
        }
        val selectAll = Button(this).apply {
            text = "Pilih semua duplikat"
            setOnClickListener {
                resultsTagChecks(true)
            }
        }
        val delete = Button(this).apply {
            text = "Hapus yang dipilih"
            setOnClickListener { confirmDelete() }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(selectAll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(delete, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        root.addView(titleView)
        root.addView(status)
        root.addView(choose)
        root.addView(controls)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    @Deprecated("Deprecated in Android API, retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestFolder && resultCode == RESULT_OK) {
            val tree = data?.data ?: return
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(tree, flags)
            scanTree(tree)
        }
    }

    private data class AudioFile(val uri: Uri, val name: String, val size: Long)

    private fun scanTree(tree: Uri) {
        status.text = "Memindai file musik…"
        results.removeAllViews()
        duplicateUris.clear()
        selected.clear()
        executor.execute {
            try {
                val all = mutableListOf<AudioFile>()
                collectFiles(tree, all)
                val groups = linkedMapOf<String, MutableList<AudioFile>>()
                var processed = 0
                for (file in all) {
                    val digest = sha256(file.uri) ?: continue
                    val key = "${file.size}:$digest"
                    groups.getOrPut(key) { mutableListOf() }.add(file)
                    processed++
                    runOnUiThread { status.text = "Memeriksa $processed / ${all.size} file…" }
                }
                val duplicates = groups.values.filter { it.size > 1 }
                runOnUiThread {
                    scanned = all.size
                    duplicateCount = duplicates.sumOf { it.size - 1 }
                    status.text = "Selesai: $scanned file dipindai, $duplicateCount duplikat ditemukan. Satu file pertama tiap grup dipertahankan."
                    showGroups(duplicates)
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Gagal memindai: ${e.message ?: "kesalahan akses"}" }
            }
        }
    }

    private fun collectFiles(parent: Uri, out: MutableList<AudioFile>) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            parent, DocumentsContract.getDocumentId(parent))
        contentResolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol)
                val name = cursor.getString(nameCol) ?: "Tanpa nama"
                val mime = cursor.getString(mimeCol) ?: ""
                val uri = DocumentsContract.buildDocumentUriUsingTree(parent, id)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    collectFiles(uri, out)
                } else if (isAudio(name, mime)) {
                    val size = if (cursor.isNull(sizeCol)) -1L else cursor.getLong(sizeCol)
                    out.add(AudioFile(uri, name, size))
                }
            }
        }
    }

    private fun isAudio(name: String, mime: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return mime.startsWith("audio/") || ext in setOf(
            "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "aiff", "alac"
        )
    }

    private fun sha256(uri: Uri): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    digest.update(buffer, 0, n)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) { null }
    }

    private fun showGroups(groups: List<List<AudioFile>>) {
        results.removeAllViews()
        duplicateUris.clear()
        if (groups.isEmpty()) {
            results.addView(TextView(this).apply {
                text = "Tidak ditemukan file yang identik."
                setTextColor(0xFFF3F5FA.toInt())
                setPadding(0, 24, 0, 24)
            })
            return
        }
        groups.forEachIndexed { index, group ->
            results.addView(TextView(this).apply {
                text = "Grup ${index + 1} · ${group.size} file sama"
                textSize = 16f
                setTextColor(0xFFBDB4FF.toInt())
                setPadding(0, 18, 0, 6)
            })
            group.forEachIndexed { itemIndex, file ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(8, 8, 8, 8)
                }
                val check = CheckBox(this).apply {
                    text = (if (itemIndex == 0) "SIMPAN · " else "DUPLIKAT · ") + file.name
                    setTextColor(0xFFF3F5FA.toInt())
                    textSize = 14f
                    isChecked = itemIndex > 0
                    isEnabled = itemIndex > 0
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) selected.add(file.uri) else selected.remove(file.uri)
                    }
                }
                if (itemIndex > 0) {
                    duplicateUris.add(file.uri)
                    selected.add(file.uri)
                }
                val detail = TextView(this).apply {
                    text = "Ukuran: ${if (file.size >= 0) file.size.toString() + " byte" else "tidak diketahui"}"
                    textSize = 12f
                    setTextColor(0xFF9AA5B8.toInt())
                }
                row.addView(check)
                row.addView(detail)
                results.addView(row)
            }
        }
    }

    private fun resultsTagChecks(checked: Boolean) {
        // All duplicate entries are selected by default after scanning.
        if (checked) selected.addAll(duplicateUris) else selected.clear()
        status.text = if (checked) "Semua duplikat dipilih." else "Pilihan dibatalkan."
        // Refresh checkboxes to reflect the selection state.
        var duplicateIndex = 0
        for (i in 0 until results.childCount) {
            val child = results.getChildAt(i)
            if (child is LinearLayout && child.childCount > 0) {
                val cb = child.getChildAt(0) as? CheckBox ?: continue
                if (cb.isEnabled) cb.isChecked = checked
            }
        }
    }

    private fun confirmDelete() {
        val targets = selected.toList()
        if (targets.isEmpty()) {
            Toast.makeText(this, "Belum ada duplikat yang dipilih.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Hapus ${targets.size} file duplikat?")
            .setMessage("File yang dihapus tidak masuk Recycle Bin. Pastikan salinan yang dipertahankan benar.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                executor.execute {
                    var deleted = 0
                    targets.forEach { uri ->
                        try {
                            if (DocumentsContract.deleteDocument(contentResolver, uri)) deleted++
                        } catch (_: Exception) { }
                    }
                    runOnUiThread {
                        Toast.makeText(this, "$deleted dari ${targets.size} file dihapus.", Toast.LENGTH_LONG).show()
                        selected.clear()
                        status.text = "Penghapusan selesai. Pindai ulang untuk memperbarui hasil."
                    }
                }
            }.show()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }
}
