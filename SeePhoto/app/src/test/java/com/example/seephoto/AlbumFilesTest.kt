package com.example.seephoto

import com.example.seephoto.data.AlbumFiles
import com.example.seephoto.data.AlbumPath
import com.example.seephoto.data.DEFAULT_ALBUM
import com.example.seephoto.data.FolderPath
import com.example.seephoto.data.Home
import com.example.seephoto.data.child
import com.example.seephoto.data.validName
import com.example.seephoto.data.wordFromName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AlbumFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val library by lazy { AlbumFiles(temp.root).also { it.read() } }
    private val food = FolderPath("Food")
    private val fruit = AlbumPath(food, "Fruit")

    private fun prepare() {
        library.create(food)
        library.create(fruit)
    }

    @Test
    fun onlyTheFinalExtensionIsRemoved() {
        assertEquals("denim", wordFromName("denim.png"))
        assertEquals("blue sky", wordFromName("blue sky.JPG"))
        assertEquals("U.S.A", wordFromName("U.S.A.webp"))
        assertEquals("mother-in-law", wordFromName("mother-in-law"))
    }

    @Test
    fun onlyTwoDirectoryLevelsAreAllowed() {
        assertEquals(food, Home.child("Food"))
        assertEquals(fruit, food.child("Fruit"))
        assertEquals(food, fruit.parent)
        assertEquals(Home, food.parent)
        assertThrows(IllegalStateException::class.java) { fruit.child("A third level") }
        library.create(food)
        assertTrue(library.read().single().albums.isEmpty())
        assertThrows(IOException::class.java) {
            library.add(fruit, "apple.png") { it.writeText("unexpected") }
        }
        assertTrue(library.read().single().albums.isEmpty())
    }

    @Test
    fun unsafeNamesCannotEscapeTheAlbum() {
        listOf("", " ", ".", "..", "a/b", "../apple.jpg", "a\u0000b").forEach {
            assertFalse(validName(it))
        }
        prepare()
        assertThrows(IllegalArgumentException::class.java) { library.create(FolderPath("..")) }
        assertThrows(IllegalArgumentException::class.java) { library.rename(fruit, "../other") }
        assertThrows(IllegalArgumentException::class.java) {
            library.add(fruit, "../outside.png") { it.writeText("unexpected") }
        }
    }

    @Test
    fun oldLibraryMigratesOnceWithTheOriginalBookmarkAndImageData() {
        val old = temp.newFolder("albums", "Food")
        val images = File(old, "images").apply { mkdir() }
        File(images, "banana.png").writeText("second")
        File(images, "apple.png").writeText("first")
        File(old, "position").writeText("banana.png")
        File(old, "incoming").writeText("interrupted")
        // Simulate a process killed after the destination parent was made.
        temp.newFolder("folders", "Food")

        repeat(2) {
            val folder = AlbumFiles(temp.root).read().single()
            assertEquals(food, folder.path)
            val album = folder.albums.single()
            assertEquals(DEFAULT_ALBUM, album.name)
            assertEquals(2, folder.photoCount)
            assertEquals(1, album.position)
            assertEquals("second", album.photos[album.position].file.readText())
        }
        assertFalse(old.exists())
    }

    @Test
    fun migrationNeverOverwritesAnExistingDefaultAlbum() {
        val legacy = temp.newFolder("albums", "Food", "images")
        File(legacy, "apple.png").writeText("old")
        val current = temp.newFolder("folders", "Food", DEFAULT_ALBUM, "images")
        File(current, "apple.png").writeText("new")
        val byName = library.read().single().albums.associate { it.name to it.photos.single().file.readText() }
        assertEquals(mapOf(DEFAULT_ALBUM to "new", "$DEFAULT_ALBUM (2)" to "old"), byName)
    }

    @Test
    fun duplicateAndInterruptedImportsKeepTheFirstCopyIntact() {
        prepare()
        assertTrue(library.add(fruit, "apple.png") { it.writeText("first") })
        assertFalse(library.add(fruit, "apple.png") { error("must skip the duplicate") })
        assertThrows(IOException::class.java) {
            library.add(fruit, "lemon.png") {
                it.writeText("partial")
                throw IOException()
            }
        }
        val photo = library.read().single().albums.single().photos.single()
        assertEquals("apple", photo.word)
        assertEquals("first", photo.file.readText())
        assertEquals("Food (2)", library.unusedName(Home, "Food"))
        assertEquals("Fruit (2)", library.unusedName(food, "Fruit"))
    }

    @Test
    fun sameNamedAlbumsHaveIndependentBookmarksEvenAfterBothLevelsAreRenamed() {
        prepare()
        val other = FolderPath("Other")
        val otherFruit = AlbumPath(other, "Fruit")
        library.create(other)
        library.create(otherFruit)
        for (path in listOf(fruit, otherFruit)) {
            for (word in listOf("pear", "Kiwi")) {
                library.add(path, "$word.png") { it.writeText(word) }
            }
        }
        library.remember(fruit, library.read().first().albums.single().photos.last())
        library.add(fruit, "apple.jpg") { it.writeText("new") }
        library.rename(fruit, "Cards")
        library.rename(food, "Daily")

        val folders = AlbumFiles(temp.root).read()
        val cards = folders.single { it.name == "Daily" }.albums.single()
        assertEquals("Cards", cards.name)
        assertEquals(listOf("apple", "Kiwi", "pear"), cards.photos.map { it.word })
        assertEquals(2, cards.position)
        assertEquals(0, folders.single { it.name == "Other" }.albums.single().position)
        library.delete(FolderPath("Daily"))
        assertEquals(otherFruit, library.read().single().albums.single().path)
    }

    @Test
    fun removingTheCurrentCardChoosesANeighborOrAnEmptyAlbum() {
        prepare()
        val sibling = AlbumPath(food, "Vegetables")
        library.create(sibling)
        for (word in listOf("a", "b", "c")) {
            library.add(fruit, "$word.png") { it.writeText(word) }
        }
        fun firstAlbum() = library.read().single().albums.first()
        library.remove(firstAlbum(), 1)
        val after = firstAlbum()
        assertEquals("c", after.photos[after.position].word)
        library.remove(after, 1)
        assertEquals(0, firstAlbum().position)
        library.remove(firstAlbum(), 0)
        assertTrue(firstAlbum().photos.isEmpty())
        library.delete(fruit)
        assertEquals(sibling, library.read().single().albums.single().path)
    }
}
