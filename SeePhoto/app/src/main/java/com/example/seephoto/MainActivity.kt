package com.example.seephoto

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.Window
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.seephoto.data.AlbumPath
import com.example.seephoto.data.Home
import com.example.seephoto.data.Location
import com.example.seephoto.data.Selection
import com.example.seephoto.ui.LibraryScreen
import com.example.seephoto.ui.StudyScreen
import com.example.seephoto.ui.theme.SeePhotoTheme

class MainActivity : ComponentActivity() {
    private val library by viewModels<LibraryViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SeePhotoTheme {
                SeePhoto(library, window)
            }
        }
    }
}

@Composable
private fun SeePhoto(model: LibraryViewModel, window: Window) {
    val context = LocalContext.current
    val directoryList = rememberLazyListState()
    var target by rememberSaveable { mutableStateOf<Location>(Home) }
    val directoryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { tree ->
        if (tree != null) model.importPhotos(target, Selection.Directory(tree))
    }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty() && target is AlbumPath) model.importPhotos(target, Selection.Pictures(uris))
    }
    fun launchPicker(destination: Location, launch: () -> Unit) {
        target = destination
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "无法打开系统文件选择器，请检查手机的文件管理应用", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(model) {
        model.notices.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    val folder = model.currentFolder
    val album = model.currentAlbum
    val subdirectoryList = key(folder?.path) { rememberLazyListState() }
    BackHandler(enabled = model.location != Home, onBack = model::back)
    val viewingPhotos = !model.loading && !model.loadFailed && !album?.photos.isNullOrEmpty()
    if (viewingPhotos) {
        // Keep the system bars out of the pager's layout for the entire viewing session.
        DisposableEffect(window) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val previousBehavior = controller.systemBarsBehavior
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.systemBarsBehavior = previousBehavior
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val frame = if (viewingPhotos) Modifier else Modifier.safeDrawingPadding()
        Box(Modifier.fillMaxSize().then(frame), contentAlignment = Alignment.Center) {
            when {
                model.loading -> CircularProgressIndicator()
                model.loadFailed -> Button(onClick = model::reload) { Text("读取失败，点击重试") }
                album == null -> key(folder?.path) {
                    LibraryScreen(
                        folder = folder?.path,
                        entries = folder?.albums ?: model.folders,
                        listState = if (folder == null) directoryList else subdirectoryList,
                        onBack = model::back,
                        onOpen = model::navigate,
                        onCreate = model::create,
                        onRename = model::rename,
                        onDelete = model::delete,
                        onImport = { launchPicker(folder?.path ?: Home) { directoryPicker.launch(null) } },
                    )
                }
                else -> key(album.path, album.photos.size) {
                    StudyScreen(
                        album = album,
                        onBack = model::back,
                        onSettled = { model.onSettled(album, it) },
                        onPickPhotos = {
                            launchPicker(album.path) { photoPicker.launch(arrayOf("image/*")) }
                        },
                        onAddFolder = {
                            launchPicker(album.path) { directoryPicker.launch(null) }
                        },
                        onRemove = { model.remove(album, it) },
                    )
                }
            }
        }
    }
    model.progress?.let { ImportDialog(it, model::stopImport) }
}

@Composable
private fun ImportDialog(progress: Progress, onStop: () -> Unit) {
    val total = progress.total
    val done = progress.done
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (progress.stopping) "正在停止…" else "导入图片") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (total == 0) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("正在查找图片…")
                } else {
                    LinearProgressIndicator(
                        progress = { done.toFloat() / total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("已处理 $done / $total 张，停止后保留已导入的图片。")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onStop, enabled = !progress.stopping) { Text("停止导入") }
        },
    )
}
