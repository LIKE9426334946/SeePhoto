package com.example.seephoto.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.seephoto.R
import com.example.seephoto.data.Album
import com.example.seephoto.data.validName

@Composable
internal fun LibraryScreen(
    albums: List<Album>,
    listState: LazyListState,
    onOpen: (String) -> Unit,
    onCreate: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onImport: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(max = 660.dp).fillMaxWidth().fillMaxHeight().padding(horizontal = 20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(40.dp).background(Color(0xFF096B5B), RoundedCornerShape(13.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "SeePhoto", Modifier.weight(1f), fontSize = 24.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, maxLines = 1,
            )
            TextButton(onClick = { editing = "" }) {
                Glyph(R.drawable.ic_add)
                Spacer(Modifier.width(4.dp))
                Text("新建目录")
            }
        }

        if (albums.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(painterResource(R.drawable.first_album), null, Modifier.size(206.dp, 152.dp))
                Spacer(Modifier.height(24.dp))
                Text("看图，想单词", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(
                    "把图片命名为单词，例如 blue sky.jpg。\n可以导入整个文件夹，也可以新建目录后选图。",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 24.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
            }
        } else {
            val count = albums.sumOf { it.photos.size }
            LazyColumn(
                Modifier.weight(1f), state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("我的目录", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("共 $count 张", color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
                items(albums, key = { it.name }) { album ->
                    AlbumRow(
                        album,
                        onOpen = { onOpen(album.name) },
                        onRename = { editing = album.name },
                        onDelete = { removing = album.name },
                    )
                }
            }
        }
        ActionButton(
            "导入文件夹", R.drawable.ic_folder, onImport,
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        )
        Text(
            "只复制当前层的图片，原图保留在手机中",
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }

    editing?.let { old ->
        NameDialog(old, albums, onDismiss = { editing = null }) { name ->
            editing = null
            if (old.isEmpty()) onCreate(name) else onRename(old, name)
        }
    }
    removing?.let { name ->
        DeleteDialog(
            title = "删除目录？",
            message = "将移除「$name」和其中的所有图片副本。手机里的原图会保留。",
            confirmLabel = "删除目录",
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                onDelete(name)
            },
        )
    }
}

@Composable
private fun AlbumRow(album: Album, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val count = album.photos.size
    val number = album.position + 1
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(70.dp).clip(RoundedCornerShape(14.dp)).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                val cover = album.photos.getOrNull(album.position)
                if (cover != null) PhotoImage(cover, null, cover = true) else Glyph(R.drawable.ic_folder)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    album.name, fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        count == 0 -> "点此添加图片"
                        number == 1 -> "$count 张图片"
                        else -> "$count 张图片  ·  看到第 $number 张"
                    },
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            MoreActions("目录操作", "重命名" to onRename, "删除目录" to onDelete)
        }
    }
}

@Composable
private fun NameDialog(old: String, albums: List<Album>, onDismiss: () -> Unit, save: (String) -> Unit) {
    var input by rememberSaveable(old) { mutableStateOf(old) }
    val name = input.trim()
    val error = when {
        input.isEmpty() -> null
        !validName(name) -> "请输入有效的目录名，不能包含 /"
        name != old && albums.any { it.name == name } -> "已经有同名目录"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (old.isEmpty()) "新建目录" else "重命名目录") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                label = { Text("目录名称") },
                placeholder = { Text("例如，日常用品") },
                isError = error != null,
                supportingText = { if (error != null) Text(error) },
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        confirmButton = {
            TextButton(
                enabled = error == null && name.isNotEmpty() && name != old,
                onClick = { save(name) },
            ) { Text(if (old.isEmpty()) "创建" else "保存") }
        },
    )
}
