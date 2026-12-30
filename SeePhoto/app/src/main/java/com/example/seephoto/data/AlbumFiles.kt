package com.example.seephoto.data

import java.io.File
import java.io.IOException

internal fun wordFromName(name: String): String {
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(0, dot) else name
}

// Both picker display names and typed folder names must be a single path component.
internal fun validName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." && '/' !in name &&
        '\u0000' !in name && name.toByteArray().size <= 255

/** Only touches the private library. Call from the serialized IO queue in LibraryViewModel. */
internal class AlbumFiles(private val base: File) {
    private val root = File(base, "folders")
    private val byName = compareBy<File, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        .thenBy { it.name }

    private fun resolve(path: Location): File = when (path) {
        Home -> root
        is EntryPath -> {
            require(validName(path.name))
            File(resolve(path.parent), path.name)
        }
    }

    // The old albums/<name> directory already contains images and the bookmark. Move it
    // as one unit, on the same volume. An interruption before rename leaves it for retry.
    private fun migrateLegacyAlbums() {
        val legacy = File(base, "albums")
        if (!legacy.isDirectory) return
        for (old in legacy.subfolders()) {
            val parent = FolderPath(old.name)
            val dir = resolve(parent)
            if (!dir.isDirectory && !dir.mkdir()) throw IOException()
            val destination = resolve(AlbumPath(parent, unusedName(parent, DEFAULT_ALBUM)))
            if (destination.exists() || !old.renameTo(destination)) throw IOException()
        }
    }

    fun read(): List<Folder> {
        if (!root.isDirectory && !root.mkdirs()) throw IOException()
        migrateLegacyAlbums()
        return root.subfolders().map { dir ->
            val parent = FolderPath(dir.name)
            val albums = dir.subfolders().map { readAlbum(AlbumPath(parent, it.name)) }
            Folder(albums, parent)
        }
    }

    private fun readAlbum(path: AlbumPath): Album {
        val dir = resolve(path)
        File(dir, "incoming").delete() // Left over only if the process died mid-copy.
        val images = File(dir, "images")
        val photos = if (images.isDirectory) {
            images.children().filter { it.isFile }.sortedWith(byName).map { Photo(it, it.lastModified()) }
        } else {
            emptyList()
        }
        val bookmark = File(dir, "position").takeIf { it.isFile }?.readText()
        return Album(path, photos, photos.indexOfFirst { it.file.name == bookmark }.coerceAtLeast(0))
    }

    private fun File.children(): List<File> = listFiles()?.toList() ?: throw IOException()

    private fun File.subfolders(): List<File> = children().filter { it.isDirectory }.sortedWith(byName)

    fun create(path: EntryPath) {
        if (!resolve(path).mkdir()) throw IOException()
    }

    fun unusedName(parent: Location, suggested: String?): String {
        val base = suggested?.trim()?.takeIf { validName(it) && it.toByteArray().size <= 240 }
            ?: "图片单词"
        var name = base
        var suffix = 2
        while (resolve(parent.child(name)).exists()) {
            name = "$base ($suffix)"
            suffix++
        }
        return name
    }

    fun rename(path: EntryPath, newName: String) {
        val target = resolve(path.parent.child(newName))
        if (target.exists() || !resolve(path).renameTo(target)) throw IOException()
    }

    fun delete(path: EntryPath) {
        if (!resolve(path).deleteRecursively()) throw IOException()
    }

    fun remember(path: AlbumPath, photo: Photo) {
        val dir = resolve(path)
        require(photo.file.parentFile == File(dir, "images"))
        File(dir, "position").writeText(photo.file.name)
    }

    fun remove(album: Album, index: Int) {
        val photo = album.photos[index]
        val dir = resolve(album.path)
        require(photo.file.parentFile == File(dir, "images"))
        if (!photo.file.delete()) throw IOException()
        val next = album.photos.getOrNull(index + 1) ?: album.photos.getOrNull(index - 1)
        if (next == null) File(dir, "position").delete() else remember(album.path, next)
    }

    // Stage on the same volume. A failed or cancelled copy never becomes a study card.
    fun add(path: AlbumPath, fileName: String, writeAndCheck: (File) -> Unit): Boolean {
        require(validName(fileName) && wordFromName(fileName).isNotBlank())
        val dir = resolve(path)
        val images = File(dir, "images")
        if (!images.isDirectory && !images.mkdir()) throw IOException()
        val target = File(images, fileName)
        if (target.exists()) return false
        val temp = File(dir, "incoming")
        try {
            writeAndCheck(temp)
            if (!temp.renameTo(target)) throw IOException()
            return true
        } finally {
            temp.delete()
        }
    }
}
