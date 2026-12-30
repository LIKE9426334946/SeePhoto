package com.example.seephoto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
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
    val pager = rememberPagerState(initialPage = album.position) { count }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage.coerceIn(0, photos.lastIndex.coerceAtLeast(0))
    val number = if (count == 0) 0 else page + 1
    val moving = pager.isScrollInProgress
    // Discard the answer as soon as a drag begins, including swipes back to a previous card.
    var revealed by remember(page, moving) { mutableStateOf(false) }
    var removal by rememberSaveable { mutableStateOf<Int?>(null) }
    val notify by rememberUpdatedState(onSettled)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { if (it in photos.indices) notify(it) }
    }

    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(max = 1024.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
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
            if (count > 0) {
                MoreActions(
                    "学习选项",
                    "添加图片" to onPickPhotos,
                    "从文件夹追加" to onAddFolder,
                    "从头开始" to {
                        revealed = false
                        scope.launch { pager.scrollToPage(0) }
                        Unit
                    },
                    "移除这张图片" to { removal = page },
                )
            }
        }
        if (count == 0) {
            EmptyAlbum(onPickPhotos, onAddFolder)
        } else {
            LinearProgressIndicator(
                progress = { number.toFloat() / count },
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp),
                trackColor = colors.surfaceVariant,
            )
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = 14.dp, bottom = 10.dp)) {
                val controls: @Composable (Modifier) -> Unit = { modifier ->
                    StudyControls(
                        modifier = modifier,
                        answer = if (revealed && !moving) photos[page].word else null,
                        page = page,
                        count = count,
                        moving = moving,
                        toggle = { revealed = !revealed },
                        move = { to ->
                            revealed = false
                            scope.launch { pager.animateScrollToPage(to) }
                        },
                    )
                }
                if (maxWidth >= 560.dp && maxHeight < 440.dp) {
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        PhotoPager(pager, photos, Modifier.weight(1f).fillMaxHeight())
                        controls(Modifier.weight(0.85f).padding(start = 16.dp))
                    }
                } else {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        PhotoPager(pager, photos, Modifier.weight(1f).fillMaxWidth())
                        controls(Modifier.widthIn(max = 480.dp).fillMaxWidth())
                    }
                }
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
private fun PhotoPager(pager: PagerState, photos: List<Photo>, modifier: Modifier) {
    HorizontalPager(
        state = pager,
        modifier = modifier,
        beyondViewportPageCount = 1,
        pageSpacing = 14.dp,
        key = { photos[it].file.name },
    ) { index ->
        val number = index + 1
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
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
    moving: Boolean,
    toggle: () -> Unit,
    move: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Keep the picture and the controls stationary, even for long phrases.
        Box(Modifier.fillMaxWidth().height(92.dp), contentAlignment = Alignment.Center) {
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { move(page - 1) },
                enabled = !moving && page > 0,
                modifier = Modifier.size(52.dp).background(colors.surface, CircleShape),
            ) { Glyph(R.drawable.ic_left, "上一张") }
            ActionButton(
                label = if (answer == null) "显示单词" else "隐藏单词",
                icon = if (answer == null) R.drawable.ic_eye else R.drawable.ic_hide,
                onClick = toggle,
                modifier = Modifier.weight(1f),
                enabled = !moving,
            )
            IconButton(
                onClick = { move(page + 1) },
                enabled = !moving && page < count - 1,
                modifier = Modifier.size(52.dp).background(colors.surface, CircleShape),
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
