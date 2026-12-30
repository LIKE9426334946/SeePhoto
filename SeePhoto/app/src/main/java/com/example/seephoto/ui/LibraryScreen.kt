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
import androidx.compose.material3.IconButton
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
import com.example.seephoto.data.EntryPath
import com.example.seephoto.data.Folder
import com.example.seephoto.data.FolderPath
import com.example.seephoto.data.Home
import com.example.seephoto.data.LibraryItem
import com.example.seephoto.data.child
import com.example.seephoto.data.validName

@Composable
internal fun LibraryScreen(
    folder: FolderPath?,
    entries: List<LibraryItem>,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpen: (EntryPath) -> Unit,
    onCreate: (EntryPath) -> Unit,
    onRename: (EntryPath, String) -> Unit,
    onDelete: (EntryPath) -> Unit,
    onImport: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val kind = if (folder == null) "目录" else "子目录"
    val parent = folder ?: Home
    Column(
        Modifier.widthIn(max = 660.dp).fillMaxWidth().fillMaxHeight().padding(horizontal = 20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (folder == null) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(40.dp).background(Color(0xFF096B5B), RoundedCornerShape(13.dp)),
                )
                Spacer(Modifier.width(10.dp))
            } else {
                IconButton(onClick = onBack) { Glyph(R.drawable.ic_left, "返回我的目录") }
            }
            Text(
                folder?.name ?: "SeePhoto", Modifier.weight(1f), fontSize = 24.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { editing = "" }) {
                Glyph(R.drawable.ic_add)
                Spacer(Modifier.width(4.dp))
                Text("新建$kind")
            }
        }

        if (entries.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(painterResource(R.drawable.first_album), null, Modifier.size(206.dp, 152.dp))
                Spacer(Modifier.height(24.dp))
                Text(
                    if (folder == null) "看图，想单词" else "还没有子目录",
                    fontSize = 26.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    if (folder == null) "新建目录，再按主题创建子目录。\n例如「日常英语」里的「水果」和「餐具」。"
                    else "新建子目录后就能添加图片。\n图片名就是单词，例如 blue sky.jpg。",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 24.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
            }
        } else {
            val count = entries.sumOf { it.photoCount }
            LazyColumn(
                Modifier.weight(1f), state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (folder == null) "我的目录" else "子目录",
                            Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        )
                        Text("共 $count 张", color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
                items(entries, key = { it.name }) { entry ->
                    LibraryRow(
                        entry,
                        onOpen = { onOpen(entry.path) },
                        onRename = { editing = entry.name },
                        onDelete = { removing = entry.name },
                    )
                }
            }
        }
        ActionButton(
            if (folder == null) "导入文件夹" else "导入为子目录",
            R.drawable.ic_folder, onImport,
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        )
        Text(
            if (folder == null) "保留一层子文件夹，当前层图片放入「默认子目录」"
            else "只复制所选文件夹当前层的图片，保留原图",
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }

    editing?.let { old ->
        NameDialog(old, entries, kind, onDismiss = { editing = null }) { name ->
            editing = null
            if (old.isEmpty()) onCreate(parent.child(name)) else onRename(parent.child(old), name)
        }
    }
    entries.find { it.name == removing }?.let { entry ->
        val name = entry.name
        val count = entry.photoCount
        val contents = if (entry is Folder) {
            val size = entry.albums.size
            "$size 个子目录和 $count 张图片副本"
        } else {
            "$count 张图片副本"
        }
        DeleteDialog(
            title = "删除$kind？",
            message = "将删除「$name」及其中的" + contents + "。手机里的原图会保留。",
            confirmLabel = "删除$kind",
            onDismiss = { removing = null },
            onConfirm = {
                removing = null
                onDelete(entry.path)
            },
        )
    }
}

@Composable
private fun LibraryRow(
    entry: LibraryItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val kind = if (entry is Folder) "目录" else "子目录"
    val count = entry.photoCount
    val subtitle = when (entry) {
        is Folder -> {
            val size = entry.albums.size
            if (size == 0) "点此创建子目录" else "$size 个子目录  ·  $count 张图片"
        }
        is Album -> {
            val number = entry.position + 1
            when {
                count == 0 -> "点此添加图片"
                number == 1 -> "$count 张图片"
                else -> "$count 张图片  ·  看到第 $number 张"
            }
        }
    }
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
                val cover = if (entry is Album) entry.photos.getOrNull(entry.position) else null
                if (cover != null) PhotoImage(cover, null, cover = true)
                else Glyph(R.drawable.ic_folder, modifier = Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    entry.name, fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            MoreActions(kind + "操作", "重命名" to onRename, "删除$kind" to onDelete)
        }
    }
}

@Composable
private fun NameDialog(
    old: String,
    entries: List<LibraryItem>,
    kind: String,
    onDismiss: () -> Unit,
    save: (String) -> Unit,
) {
    var input by rememberSaveable(old) { mutableStateOf(old) }
    val name = input.trim()
    val error = when {
        input.isEmpty() -> null
        !validName(name) -> "请输入有效的名称，不能包含 /"
        name != old && entries.any { it.name == name } -> "已经有同名$kind"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (old.isEmpty()) "新建$kind" else "重命名$kind") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                label = { Text(kind + "名称") },
                placeholder = { Text(if (kind == "目录") "例如，日常英语" else "例如，水果") },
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
