package com.example.seephoto

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.seephoto.data.Album
import com.example.seephoto.data.AlbumFiles
import com.example.seephoto.data.AlbumPath
import com.example.seephoto.data.EntryPath
import com.example.seephoto.data.Folder
import com.example.seephoto.data.FolderPath
import com.example.seephoto.data.Home
import com.example.seephoto.data.ImportResult
import com.example.seephoto.data.Location
import com.example.seephoto.data.PhotoImporter
import com.example.seephoto.data.Selection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

internal data class Progress(val done: Int = 0, val total: Int = 0, val stopping: Boolean = false)

internal class LibraryViewModel(
    application: Application,
    private val saved: SavedStateHandle,
) : AndroidViewModel(application) {
    private val files = AlbumFiles(application.noBackupFilesDir)
    private val importer = PhotoImporter(application.contentResolver, files)
    private val queue = Mutex()
    private val stopRequested = AtomicBoolean()
    private val messages = Channel<String>(Channel.BUFFERED)
    val notices = messages.receiveAsFlow()

    var folders by mutableStateOf<List<Folder>>(emptyList())
        private set
    var location by mutableStateOf(saved.get<Location>("location") ?: Home)
        private set
    val currentFolder: Folder?
        get() {
            val path = when (val selected = location) {
                Home -> return null
                is FolderPath -> selected
                is AlbumPath -> selected.parent
            }
            return folders.find { it.path == path }
        }
    val currentAlbum: Album? get() = currentFolder?.albums?.find { it.path == location }
    var loading by mutableStateOf(true)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    var progress by mutableStateOf<Progress?>(null)
        private set

    init {
        reload()
    }

    fun navigate(path: Location) {
        location = path
        saved["location"] = path
    }

    fun back() {
        (location as? EntryPath)?.let { navigate(it.parent) }
    }

    fun reload() = change { null }

    fun create(path: EntryPath) = change {
        files.create(path)
        path
    }

    fun rename(path: EntryPath, new: String) = change {
        files.rename(path, new)
        null
    }

    fun delete(path: EntryPath) = change {
        files.delete(path)
        null
    }

    fun remove(album: Album, index: Int) = change {
        files.remove(album, index)
        null
    }

    fun onSettled(album: Album, index: Int) {
        val photo = album.photos.getOrNull(index) ?: return
        val active = currentAlbum ?: return
        if (active.photos !== album.photos) return
        if (active.position != index) {
            folders = folders.map { folder ->
                if (folder.path != active.path.parent) folder else {
                    folder.copy(albums = folder.albums.map {
                        if (it === active) it.copy(position = index) else it
                    })
                }
            }
        }
        // Save even the first card. A later import can change its sorted position.
        viewModelScope.launch {
            queue.withLock {
                // A rename, removal or import may have replaced this album while waiting.
                val folder = folders.find { it.path == album.path.parent } ?: return@withLock
                if (folder.albums.none { it.photos === album.photos }) return@withLock
                try {
                    withContext(Dispatchers.IO) { files.remember(album.path, photo) }
                } catch (_: IOException) {
                    messages.trySend("未能保存学习位置，请检查手机存储空间")
                }
            }
        }
    }

    fun importPhotos(target: Location, selection: Selection) = change(importing = true) {
        val result = importer.importPhotos(target, selection, stopRequested::get) { done, total ->
            withContext(Dispatchers.Main.immediate) {
                progress = Progress(done, total, stopRequested.get())
            }
        }
        messages.trySend(result.summary())
        result.destination
    }

    fun stopImport() {
        stopRequested.set(true)
        progress = progress?.copy(stopping = true)
    }

    // Queue picker results behind the initial load if Android recreated the activity.
    private fun change(importing: Boolean = false, edit: suspend () -> Location?) {
        viewModelScope.launch {
            queue.withLock {
                if (importing) {
                    stopRequested.set(false)
                    progress = Progress()
                }
                try {
                    val destination = try {
                        withContext(Dispatchers.IO) { edit() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        val error = if (importing) "导入失败，请检查文件权限和可用空间"
                            else "操作失败，请检查目录和可用空间"
                        messages.trySend(error)
                        null
                    }
                    folders = withContext(Dispatchers.IO) { files.read() }
                    loadFailed = false
                    navigate(destination ?: location)
                    // After restoring state or deleting an item, keep the closest existing level.
                    if (location is AlbumPath && currentAlbum == null) back()
                    if (location is FolderPath && currentFolder == null) back()
                } catch (_: IOException) {
                    loadFailed = true
                } finally {
                    progress = null
                    loading = false
                }
            }
        }
    }
}

private fun ImportResult.summary(): String = buildString {
    if (stopped) append("已停止，")
    if (!stopped && added + duplicates + failed == 0) {
        append("没有找到可导入的图片")
    } else {
        append("已导入 $added 张")
        if (duplicates > 0) append("，跳过重名 $duplicates 张")
        if (failed > 0) append("，读取失败 $failed 张")
    }
    if (unreadableFolders > 0) append("，$unreadableFolders 个子文件夹无法读取")
}
