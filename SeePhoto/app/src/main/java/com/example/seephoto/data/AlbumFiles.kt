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

internal data class Photo(val file: File, val modified: Long) {
    val word: String get() = wordFromName(file.name)
}

internal data class Album(val name: String, val photos: List<Photo>, val position: Int)

/** Only touches the private library. Call from the serialized IO queue in LibraryViewModel. */
internal class AlbumFiles(private val root: File) {
    private val byName = compareBy<File, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        .thenBy { it.name }

    private fun folder(name: String): File {
        require(validName(name))
        return File(root, name)
    }

    fun read(): List<Album> {
        if (!root.exists() && !root.mkdirs()) throw IOException()
        return root.children().filter { it.isDirectory }.sortedWith(byName).map { dir ->
            File(dir, "incoming").delete() // Left over only if the process died mid-copy.
            val images = File(dir, "images")
            val photos = if (images.isDirectory) {
                images.children().sortedWith(byName).map { Photo(it, it.lastModified()) }
            } else {
                emptyList()
            }
            val bookmark = File(dir, "position").takeIf { it.isFile }?.readText()
            Album(dir.name, photos, photos.indexOfFirst { it.file.name == bookmark }.coerceAtLeast(0))
        }
    }

    private fun File.children(): List<File> = listFiles()?.toList() ?: throw IOException()

    fun create(name: String) {
        if (!folder(name).mkdir()) throw IOException()
    }

    fun unusedName(suggested: String?): String {
        val base = suggested?.trim()?.takeIf { validName(it) && it.toByteArray().size <= 240 }
            ?: "图片单词"
        var name = base
        var suffix = 2
        while (folder(name).exists()) {
            name = "$base ($suffix)"
            suffix++
        }
        return name
    }

    fun rename(oldName: String, newName: String) {
        val target = folder(newName)
        if (target.exists() || !folder(oldName).renameTo(target)) throw IOException()
    }

    fun delete(name: String) {
        if (!folder(name).deleteRecursively()) throw IOException()
    }

    fun remember(name: String, photo: Photo) {
        File(folder(name), "position").writeText(photo.file.name)
    }

    fun remove(album: Album, index: Int) {
        val photo = album.photos[index]
        val images = File(folder(album.name), "images")
        require(photo.file.parentFile == images)
        if (!photo.file.delete()) throw IOException()
        val next = album.photos.getOrNull(index + 1) ?: album.photos.getOrNull(index - 1)
        if (next == null) File(folder(album.name), "position").delete() else remember(album.name, next)
    }

    // Stage on the same volume. A failed or cancelled copy never becomes a study card.
    fun add(name: String, fileName: String, writeAndCheck: (File) -> Unit): Boolean {
        require(validName(fileName) && wordFromName(fileName).isNotBlank())
        val dir = folder(name)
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
