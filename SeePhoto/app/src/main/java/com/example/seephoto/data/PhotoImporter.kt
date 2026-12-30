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
    val destination: Location?,
    val added: Int,
    val duplicates: Int,
    val failed: Int,
    val stopped: Boolean,
    val unreadableFolders: Int = 0,
)

internal class PhotoImporter(
    private val resolver: ContentResolver,
    private val library: AlbumFiles,
) {
    private data class Source(val uri: Uri, val name: String? = null)

    private data class Child(val id: String, val name: String)
    private data class Batch(val name: String?, val photos: List<Source>)
    private data class Plan(val title: String?, val batches: List<Batch>, val unreadable: Int = 0)

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun children(
        tree: Uri,
        documentId: String,
        stopped: () -> Boolean,
        folders: MutableList<Child>? = null,
    ): List<Source> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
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
                if (type == Document.MIME_TYPE_DIR) {
                    folders?.add(Child(it.getString(0), name))
                    continue
                }
                if (!type.startsWith("image/") && name.substringAfterLast('.').lowercase() !in suffixes) {
                    continue
                }
                val child = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                entries.add(Source(child, name))
            }
        }
        return entries
    }

    // Only a home import creates a whole directory tree. Importing into a directory
    // or a subfolder reads just the selected level, so unrelated pictures never mix.
    private fun plan(target: Location, selection: Selection, stopped: () -> Boolean): Plan {
        if (selection is Selection.Pictures) {
            require(target is AlbumPath)
            return Plan(null, listOf(Batch(null, selection.uris.distinct().map { Source(it) })))
        }
        require(selection is Selection.Directory)
        val tree = selection.tree
        val id = DocumentsContract.getTreeDocumentId(tree)
        val title = if (target is AlbumPath) {
            null
        } else {
            displayName(DocumentsContract.buildDocumentUriUsingTree(tree, id))
        }
        val folders = mutableListOf<Child>()
        val direct = children(tree, id, stopped, if (target == Home) folders else null)
        val batches = mutableListOf<Batch>()
        if (direct.isNotEmpty()) {
            batches.add(Batch(if (target == Home) DEFAULT_ALBUM else title, direct))
        }
        var unreadable = 0
        for (folder in folders) {
            if (stopped()) break
            try {
                val photos = children(tree, folder.id, stopped)
                if (photos.isNotEmpty()) batches.add(Batch(folder.name, photos))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                unreadable++
            }
        }
        return Plan(title, batches, unreadable)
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

    private fun savePhoto(album: AlbumPath, source: Source, buffer: ByteArray): Boolean {
        val uri = source.uri
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val name = source.name ?: displayName(uri) ?: throw IOException()
        return library.add(album, name) { copyImage(uri, it, buffer) }
    }

    suspend fun importPhotos(
        target: Location,
        selection: Selection,
        stopped: () -> Boolean,
        report: suspend (done: Int, total: Int) -> Unit,
    ): ImportResult {
        val plan = plan(target, selection, stopped)
        val total = plan.batches.sumOf { it.photos.size }
        if (total == 0 || stopped()) return ImportResult(null, 0, 0, 0, stopped(), plan.unreadable)
        val parent = when (target) {
            Home -> FolderPath(library.unusedName(Home, plan.title)).also { library.create(it) }
            is FolderPath -> target
            is AlbumPath -> target.parent
        }
        var destination: Location? = null
        var added = 0
        var duplicates = 0
        var failed = 0
        try {
            val buffer = ByteArray(64 * 1024)
            report(0, total)
            var lastReport = SystemClock.elapsedRealtime()
            for (batch in plan.batches) {
                if (stopped()) break
                val album = if (target is AlbumPath) target else {
                    AlbumPath(parent, library.unusedName(parent, batch.name)).also { library.create(it) }
                }
                val before = added
                try {
                    for (source in batch.photos) {
                        currentCoroutineContext().ensureActive()
                        if (stopped()) break
                        try {
                            if (savePhoto(album, source, buffer)) added++ else duplicates++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed++
                        }
                        val now = SystemClock.elapsedRealtime()
                        val done = added + duplicates + failed
                        if (now - lastReport >= 100 || done == total) {
                            report(done, total)
                            lastReport = now
                        }
                    }
                } finally {
                    if (added == before && target !is AlbumPath) library.delete(album)
                }
                if (added > before) destination = if (target == Home) parent else album
            }
        } finally {
            if (target == Home && added == 0) library.delete(parent)
        }
        return ImportResult(destination, added, duplicates, failed, stopped(), plan.unreadable)
    }
}
