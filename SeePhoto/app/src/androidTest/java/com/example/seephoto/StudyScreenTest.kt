package com.example.seephoto

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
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

    @Test
    fun answerIsHiddenOnBothForwardAndBackwardSwipes() {
        check(folder.mkdir())
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val photos = listOf("apple.png", "blue sky.png").map { name ->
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
        compose.onNodeWithText("测试目录").assertIsDisplayed()
        compose.onNodeWithText("测试子目录").assertIsDisplayed()
        compose.onNodeWithContentDescription("上一张").assertIsNotEnabled()
        compose.onNodeWithText("apple").assertDoesNotExist()
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithText("apple").assertIsDisplayed()
        compose.onNodeWithContentDescription("第 1 张图片").performTouchInput { swipeLeft() }

        compose.onNodeWithText("2 / 2").assertIsDisplayed()
        compose.onNodeWithText("apple").assertDoesNotExist()
        compose.onNodeWithText("blue sky").assertDoesNotExist()
        compose.onNodeWithContentDescription("下一张").assertIsNotEnabled()
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithText("blue sky").assertIsDisplayed()
        compose.onNodeWithText("隐藏单词").performClick()
        compose.onNodeWithText("blue sky").assertDoesNotExist()
        compose.onNodeWithText("显示单词").performClick()
        compose.onNodeWithContentDescription("第 2 张图片").performTouchInput { swipeRight() }

        compose.onNodeWithText("1 / 2").assertIsDisplayed()
        compose.onNodeWithText("apple").assertDoesNotExist()
        compose.onNodeWithText("blue sky").assertDoesNotExist()
    }
}
