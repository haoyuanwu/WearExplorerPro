package com.wearexplorer.pro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState
import com.wearexplorer.pro.data.FileRepository
import com.wearexplorer.pro.model.FileEntry
import com.wearexplorer.pro.model.formatSize

@Composable
fun DetailScreen(
    entry: FileEntry,
    onBack: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val state = rememberLazyListState()
    FlatList(state) {
        item { Header("文件详情", onBack = onBack) }
        item {
            FlatCard {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Icon(fileIcon(entry.name, entry.isDir), null, Modifier.size(24.dp), tint = Flat.Accent)
                    Spacer(Modifier.width(10.dp))
                    Text(entry.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Flat.Text, maxLines = 2)
                }
                Spacer(Modifier.height(8.dp))
                Text(if (entry.isDir) "文件夹" else formatSize(entry.size), fontSize = 12.sp, color = Flat.Accent)
                Text(entry.path, fontSize = 11.sp, color = Flat.Muted)
                Text("修改于 ${FileRepository.formatDate(entry.lastModified)}", fontSize = 11.sp, color = Flat.Muted)
            }
        }
        item {
            Text("操作", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Flat.Muted, modifier = Modifier.padding(start = 4.dp))
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatButton("打开", Modifier.weight(1f), icon = Icons.Rounded.OpenInNew, accent = true, onClick = onOpen)
                if (!entry.isDir && isMedia(entry.name)) {
                    FlatButton("预览", Modifier.weight(1f), icon = Icons.Rounded.PlayArrow, onClick = onOpen)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatButton("重命名", Modifier.weight(1f), icon = Icons.Rounded.Edit, onClick = onRename)
                FlatButton("复制", Modifier.weight(1f), icon = Icons.Rounded.ContentCopy, onClick = onCopy)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatButton("移动", Modifier.weight(1f), icon = Icons.Rounded.DriveFileMove, onClick = onMove)
                FlatButton("删除", Modifier.weight(1f), icon = Icons.Rounded.Delete, danger = true, onClick = onDelete)
            }
        }
    }
}

@Composable
fun SelectTargetScreen(
    targets: List<Pair<String, String>>,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val state = rememberLazyListState()
    FlatList(state) {
        item { Header("选择目标目录", onBack = onBack) }
        targets.forEach { (label, path) ->
            item {
                FlatCard(onClick = { onSelect(path) }) {
                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Flat.Text)
                    Text(path, fontSize = 11.sp, color = Flat.Muted, maxLines = 2)
                }
            }
        }
    }
}

fun isMedia(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "mp3", "wav", "m4a", "ogg", "txt", "md", "json", "xml", "csv")
}
