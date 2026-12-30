package com.example.seephoto.data

import java.io.File
import java.io.Serializable

// Only these names travel through the Android saved state and the system file picker.
internal sealed interface Location : Serializable
internal data object Home : Location

internal sealed interface EntryPath : Location {
    val name: String
    val parent: Location
}

internal data class FolderPath(override val name: String) : EntryPath {
    override val parent: Location get() = Home
}

internal data class AlbumPath(
    override val parent: FolderPath,
    override val name: String,
) : EntryPath

internal fun Location.child(name: String): EntryPath = when (this) {
    Home -> FolderPath(name)
    is FolderPath -> AlbumPath(this, name)
    is AlbumPath -> error("Only photos can be added to a subfolder")
}

internal sealed interface LibraryItem {
    val path: EntryPath
    val photoCount: Int
    val name: String get() = path.name
}

internal data class Folder(val albums: List<Album>, override val path: FolderPath) : LibraryItem {
    override val photoCount: Int = albums.sumOf { it.photoCount }
}

internal data class Album(
    override val path: AlbumPath,
    val photos: List<Photo>,
    val position: Int,
) : LibraryItem {
    override val photoCount: Int get() = photos.size
}

internal data class Photo(val file: File, val modified: Long) {
    val word: String get() = wordFromName(file.name)
}

internal const val DEFAULT_ALBUM = "默认子目录"
