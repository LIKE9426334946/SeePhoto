package com.example.seephoto.data

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

internal sealed interface Selection {
    data class Directory(val tree: Uri) : Selection
    data class Pictures(val uris: List<Uri>) : Selection
}

internal data class ImportResult(
    val album: String?,
    val added: Int,
    val duplicates: Int,
    val failed: Int,
    val stopped: Boolean,
)

internal class PhotoImporter(
    private val resolver: ContentResolver,
    private val library: AlbumFiles,
) {
    private data class Source(val uri: Uri, val name: String? = null)

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    // Fetch names and types in one query. Subdirectories can be imported as separate albums.
    private fun children(tree: Uri, stopped: () -> Boolean): List<Source> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree)
        )
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE
        )
        val entries = mutableListOf<Source>()
        val suffixes = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
        val cursor = resolver.query(uri, columns, null, null, null) ?: throw IOException()
        cursor.use {
            while (!stopped() && it.moveToNext()) {
                val name = it.getString(1).orEmpty()
                val type = it.getString(2).orEmpty()
                if (type == Document.MIME_TYPE_DIR) continue
                if (!type.startsWith("image/") && name.substringAfterLast('.').lowercase() !in suffixes) {
                    continue
                }
                val child = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                entries.add(Source(child, name))
            }
        }
        return entries
    }

    private fun copyImage(uri: Uri, temp: File, buffer: ByteArray) {
        val input = resolver.openInputStream(uri) ?: throw IOException()
        input.use { stream ->
            temp.outputStream().use { output ->
                while (true) {
                    val size = stream.read(buffer)
                    if (size < 0) break
                    output.write(buffer, 0, size)
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(temp.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException()
    }

    suspend fun importPhotos(
        target: String?,
        selection: Selection,
        stopped: () -> Boolean,
        report: suspend (done: Int, total: Int) -> Unit,
    ): ImportResult {
        val sources = when (selection) {
            is Selection.Directory -> children(selection.tree, stopped)
            is Selection.Pictures -> selection.uris.distinct().map { Source(it) }
        }
        if (sources.isEmpty() || stopped()) return ImportResult(target, 0, 0, 0, stopped())
        val album = target ?: run {
            require(selection is Selection.Directory)
            val tree = selection.tree
            val parent = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree)
            )
            library.unusedName(displayName(parent)).also { library.create(it) }
        }
        var added = 0
        var duplicates = 0
        var failed = 0
        try {
            val buffer = ByteArray(64 * 1024)
            report(0, sources.size)
            var lastReport = SystemClock.elapsedRealtime()
            for ((index, source) in sources.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (stopped()) break
                try {
                    val uri = source.uri
                    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
                    val fileName = source.name ?: displayName(uri) ?: throw IOException()
                    val saved = library.add(album, fileName) { copyImage(uri, it, buffer) }
                    if (saved) added++ else duplicates++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A bad file or revoked provider grant must not roll back previous successes.
                    failed++
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastReport >= 100 || index == sources.lastIndex) {
                    report(index + 1, sources.size)
                    lastReport = now
                }
            }
        } finally {
            if (target == null && added == 0) library.delete(album)
        }
        return ImportResult(target ?: album.takeIf { added > 0 }, added, duplicates, failed, stopped())
    }
}
