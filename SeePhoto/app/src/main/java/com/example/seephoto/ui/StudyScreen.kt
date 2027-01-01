package com.example.seephoto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.seephoto.R
import com.example.seephoto.data.Album
import com.example.seephoto.data.Photo
import kotlinx.coroutines.launch

private enum class StudyMode { PHOTO, CONTROLS, WORD }

@Composable
internal fun StudyScreen(
    album: Album,
    onBack: () -> Unit,
    onSettled: (Int) -> Unit,
    onPickPhotos: () -> Unit,
    onAddFolder: () -> Unit,
    onRemove: (Int) -> Unit,
) {
    val photos = album.photos
    val count = photos.size
    if (photos.isEmpty()) {
        Column(Modifier.widthIn(max = 1024.dp).fillMaxSize().padding(16.dp, 6.dp)) {
            StudyHeader(album, 0, onBack)
            EmptyAlbum(onPickPhotos, onAddFolder)
        }
        return
    }

    val pager = rememberPagerState(initialPage = album.position) { count }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage.coerceIn(photos.indices)
    val moving = pager.isScrollInProgress
    // A drag discards both the overlay and the answer, even when the page snaps back.
    var mode by remember(album.path, page, moving) { mutableStateOf(StudyMode.PHOTO) }
    var removal by rememberSaveable { mutableStateOf<Int?>(null) }
    val notify by rememberUpdatedState(onSettled)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { if (it in photos.indices) notify(it) }
    }

    val colors = MaterialTheme.colorScheme
    val controlsVisible = !moving && mode != StudyMode.PHOTO
    Box(Modifier.fillMaxSize().background(colors.surface)) {
        // The pager stays mounted at the same size while controls appear above it.
        PhotoPager(pager, photos, controlsVisible) {
            mode = if (controlsVisible) StudyMode.PHOTO else StudyMode.CONTROLS
        }

        if (controlsVisible) {
            val panel = colors.background.copy(alpha = 0.96f)
            Box(Modifier.matchParentSize().safeDrawingPadding().padding(12.dp)) {
                Column(
                    Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxWidth()
                        .background(panel, RoundedCornerShape(20.dp)).padding(6.dp),
                ) {
                    StudyHeader(album, page + 1, onBack) {
                        MoreActions(
                            "学习选项",
                            "添加图片" to onPickPhotos,
                            "从文件夹追加" to onAddFolder,
                            "从头开始" to {
                                mode = StudyMode.PHOTO
                                scope.launch { pager.scrollToPage(0) }
                                Unit
                            },
                            "移除这张图片" to { removal = page },
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (page + 1).toFloat() / count },
                        modifier = Modifier.padding(12.dp, 4.dp).fillMaxWidth().height(4.dp),
                        trackColor = colors.surfaceVariant,
                    )
                }
                StudyControls(
                    modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth()
                        .background(panel, RoundedCornerShape(24.dp)).padding(10.dp),
                    answer = if (mode == StudyMode.WORD) photos[page].word else null,
                    page = page,
                    count = count,
                    toggle = {
                        mode = if (mode == StudyMode.WORD) StudyMode.CONTROLS else StudyMode.WORD
                    },
                    dismiss = { mode = StudyMode.PHOTO },
                    move = { to ->
                        mode = StudyMode.PHOTO
                        scope.launch { pager.animateScrollToPage(to) }
                    },
                )
            }
        }
    }

    removal?.let { index ->
        DeleteDialog(
            title = "移除这张图片？",
            message = "仅移除当前子目录中的副本，手机里的原图会保留。",
            confirmLabel = "移除",
            onDismiss = { removal = null },
            onConfirm = {
                removal = null
                if (index in photos.indices) onRemove(index)
            },
        )
    }
}

@Composable
private fun StudyHeader(
    album: Album,
    number: Int,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val count = album.photos.size
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Glyph(R.drawable.ic_left, "返回子目录列表") }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                album.path.parent.name, color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                album.name, fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            "$number / $count",
            Modifier.background(colors.primaryContainer, CircleShape).padding(12.dp, 6.dp),
            color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelLarge,
        )
        actions()
    }
}

@Composable
private fun PhotoPager(
    pager: PagerState,
    photos: List<Photo>,
    controlsVisible: Boolean,
    onTap: () -> Unit,
) {
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        pageSpacing = 14.dp,
        key = { photos[it].file.name },
    ) { index ->
        val number = index + 1
        // A page click is cancelled when the pager takes over a horizontal drag.
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = if (controlsVisible) "收起学习控件" else "显示学习控件",
                onClick = { if (!pager.isScrollInProgress && pager.currentPage == index) onTap() },
            )
        ) {
            PhotoImage(photos[index], "第 $number 张图片")
        }
    }
}

@Composable
private fun StudyControls(
    modifier: Modifier,
    answer: String?,
    page: Int,
    count: Int,
    toggle: () -> Unit,
    dismiss: () -> Unit,
    move: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 38.dp, max = 92.dp)
                .clickable(interactionSource = null, indication = null, onClick = dismiss)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (answer == null) {
                Text(
                    if (count > 1) "左右滑动切换图片" else "这张图片对应哪个单词？",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
            } else {
                val size = when {
                    answer.length <= 14 -> 35
                    answer.length <= 28 -> 27
                    else -> 21
                }
                Text(
                    answer, Modifier.verticalScroll(rememberScrollState()),
                    fontFamily = FontFamily.Serif, fontSize = size.sp, lineHeight = (size + 6).sp,
                    textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { move(page - 1) },
                enabled = page > 0,
                modifier = Modifier.size(48.dp).background(colors.surface, CircleShape),
            ) { Glyph(R.drawable.ic_left, "上一张") }
            ActionButton(
                label = if (answer == null) "显示单词" else "隐藏单词",
                icon = if (answer == null) R.drawable.ic_eye else R.drawable.ic_hide,
                onClick = toggle,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { move(page + 1) },
                enabled = page < count - 1,
                modifier = Modifier.size(48.dp).background(colors.surface, CircleShape),
            ) { Glyph(R.drawable.ic_left, "下一张", Modifier.rotate(180f)) }
        }
    }
}

@Composable
private fun EmptyAlbum(pickPhotos: () -> Unit, addFolder: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(R.drawable.ic_folder) }
        Spacer(Modifier.height(18.dp))
        Text("子目录里还没有图片", fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Text("文件名会自动成为单词，可多选图片。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        ActionButton("添加图片", R.drawable.ic_add, pickPhotos)
        TextButton(onClick = addFolder) { Text("从文件夹导入") }
    }
}
