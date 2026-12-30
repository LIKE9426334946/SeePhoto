package com.example.seephoto

import com.example.seephoto.data.AlbumFiles
import com.example.seephoto.data.validName
import com.example.seephoto.data.wordFromName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class AlbumFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val library by lazy { AlbumFiles(temp.root) }

    @Test
    fun onlyTheFinalExtensionIsRemoved() {
        assertEquals("denim", wordFromName("denim.png"))
        assertEquals("blue sky", wordFromName("blue sky.JPG"))
        assertEquals("U.S.A", wordFromName("U.S.A.webp"))
        assertEquals("mother-in-law", wordFromName("mother-in-law"))
    }

    @Test
    fun unsafeNamesCannotEscapeTheAlbum() {
        listOf("", " ", ".", "..", "a/b", "../apple.jpg", "a\u0000b").forEach {
            assertFalse(validName(it))
        }
        library.create("Food")
        assertThrows(IllegalArgumentException::class.java) {
            library.add("Food", "../outside.png") { it.writeText("unexpected") }
        }
    }

    @Test
    fun duplicateAndInterruptedImportsKeepTheFirstCopyIntact() {
        library.create("Food")
        assertTrue(library.add("Food", "apple.png") { it.writeText("first") })
        assertFalse(library.add("Food", "apple.png") { error("must skip the duplicate") })
        assertThrows(IOException::class.java) {
            library.add("Food", "lemon.png") {
                it.writeText("partial")
                throw IOException()
            }
        }
        val photo = library.read().single().photos.single()
        assertEquals("apple", photo.word)
        assertEquals("first", photo.file.readText())
        assertEquals("Food (2)", library.unusedName("Food"))
    }

    @Test
    fun bookmarkFollowsTheFileAfterSortingRenamingAndReopening() {
        library.create("A")
        library.create("B")
        for (word in listOf("cat", "Bee")) {
            library.add("A", "$word.png") { it.writeText(word) }
        }
        library.add("B", "cat.png") { it.writeText("other") }
        library.remember("A", library.read().first().photos.last())
        library.add("A", "apple.jpg") { it.writeText("new") }
        library.rename("A", "Cards")

        val albums = AlbumFiles(temp.root).read()
        val cards = albums.single { it.name == "Cards" }
        assertEquals(listOf("apple", "Bee", "cat"), cards.photos.map { it.word })
        assertEquals(2, cards.position)
        assertEquals(0, albums.single { it.name == "B" }.position)
        library.delete("Cards")
        assertEquals("other", library.read().single().photos.single().file.readText())
    }

    @Test
    fun removingTheCurrentCardChoosesANeighborOrAnEmptyAlbum() {
        library.create("Cards")
        for (word in listOf("a", "b", "c")) {
            library.add("Cards", "$word.png") { it.writeText(word) }
        }
        library.remove(library.read().single(), 1)
        val after = library.read().single()
        assertEquals("c", after.photos[after.position].word)
        library.remove(after, 1)
        assertEquals(0, library.read().single().position)
        library.remove(library.read().single(), 0)
        assertTrue(library.read().single().photos.isEmpty())
    }
}
