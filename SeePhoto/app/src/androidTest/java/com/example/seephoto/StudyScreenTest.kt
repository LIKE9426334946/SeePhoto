package com.example.seephoto

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.seephoto.data.Album
import com.example.seephoto.data.AlbumPath
import com.example.seephoto.data.FolderPath
import com.example.seephoto.data.Photo
import com.example.seephoto.ui.StudyScreen
import com.example.seephoto.ui.theme.SeePhotoTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StudyScreenTest {
    @get:Rule val compose = createComposeRule()
    private val folder = File(
        InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
        UUID.randomUUID().toString(),
    )

    @After
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun openAlbum(names: List<String> = listOf("apple.png", "blue sky.png")) {
        check(folder.mkdir())
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val photos = names.map { name ->
            val file = File(folder, name)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            Photo(file, file.lastModified())
        }
        bitmap.recycle()
        val album = Album(AlbumPath(FolderPath("测试目录"), "测试子目录"), photos, 0)
        compose.setContent {
            SeePhotoTheme {
                StudyScreen(album, onBack = {}, onSettled = {}, onPickPhotos = {}, onAddFolder = {}, onRemove = {})
            }
        }
    }

    private fun photo(number: Int) = compose.onNodeWithContentDescription("第 $number 张图片")

    private fun assertOnlyPhoto(number: Int) {
        photo(number).assertIsDisplayed()
        for (text in listOf("测试目录", "测试子目录", "显示单词", "隐藏单词", "左右滑动切换图片", "apple", "blue sky")) {
            compose.onNodeWithText(text).assertDoesNotExist()
        }
        for (control in listOf("返回子目录列表", "学习选项", "上一张", "下一张")) {
            compose.onNodeWithContentDescription(control).assertDoesNotExist()
        }
    }

    @Test
    fun tapsToggleTheOverlayWithoutResizingTheImageOrLeakingAnAnswer() {
        openAlbum()
        assertOnlyPhoto(1)
        val initialBounds = photo(1).fetchSemanticsNode().boundsInRoot
        photo(1).performTouchInput { click() }
        compose.onNodeWithText("测试目录").assertIsDisplayed()
        compose.onNodeWithText("测试子目录").assertIsDisplayed()
        compose.onNodeWithText("1 / 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("上一张").assertIsNotEnabled()
        compose.onNodeWithContentDescription("学习选项").assertIsDisplayed()
        compose.onNodeWithText("显示单词").assertIsDisplayed()
        compose.onNodeWithText("apple").assertDoesNotExist()
        assertEquals(initialBounds, photo(1).fetchSemanticsNode().boundsInRoot)
        photo(1).performTouchInput { click() }
        assertOnlyPhoto(1)

        photo(1).performTouchInput { click() }
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithText("apple").assertIsDisplayed()
        photo(1).performTouchInput { click() }
        assertOnlyPhoto(1)
        photo(1).performTouchInput { click() }
        compose.onNodeWithText("apple").assertDoesNotExist()
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithText("隐藏单词").performClick()
        compose.onNodeWithText("apple").assertDoesNotExist()
        compose.onNodeWithText("显示单词").assertIsDisplayed()
    }

    @Test
    fun swipesInBothDirectionsAlwaysReturnToImageOnly() {
        openAlbum()
        photo(1).performTouchInput { swipeLeft() }
        assertOnlyPhoto(2)
        photo(2).performTouchInput { click() }
        compose.onNodeWithContentDescription("下一张").assertIsNotEnabled()
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithText("blue sky").assertIsDisplayed()
        photo(2).performTouchInput { swipeRight() }
        assertOnlyPhoto(1)
        photo(1).performTouchInput { click() }
        compose.onNodeWithText("显示单词").performClick()
        photo(1).performTouchInput { swipeLeft() }
        assertOnlyPhoto(2)
        photo(2).performTouchInput { click() }
        compose.onNodeWithText("2 / 2").assertIsDisplayed()
        compose.onNodeWithText("blue sky").assertDoesNotExist()
        compose.onNodeWithContentDescription("上一张").performClick()
        assertOnlyPhoto(1)
    }

    @Test
    fun singleImageStillSupportsTapToReveal() {
        openAlbum(listOf("apple.png"))
        assertOnlyPhoto(1)
        photo(1).performTouchInput { click() }
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithText("apple").assertIsDisplayed()
        photo(1).performTouchInput { click() }
        assertOnlyPhoto(1)
    }

    @Test
    fun emptyAlbumKeepsTheImportAndBackActionsVisible() {
        openAlbum(emptyList())
        compose.onNodeWithText("添加图片").assertIsDisplayed()
        compose.onNodeWithText("从文件夹导入").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回子目录列表").assertIsDisplayed()
        compose.onNodeWithText("显示单词").assertDoesNotExist()
    }
}
