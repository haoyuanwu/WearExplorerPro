package com.wearexplorer.pro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wearexplorer.pro.model.Category
import com.wearexplorer.pro.model.FileEntry
import com.wearexplorer.pro.model.SortMode
import com.wearexplorer.pro.model.formatSize

@Composable
fun BrowserScreen(
    title: String,
    entries: List<FileEntry>,
    sortMode: SortMode,
    canCreateDir: Boolean,
    gridView: Boolean,
    allFilesAccess: Boolean = true,
    onRequestAllFilesAccess: () -> Unit = {},
    onToggleView: () -> Unit,
    onBack: () -> Unit,
    onEntry: (FileEntry) -> Unit,
    onFileAction: (FileEntry, FileAction) -> Unit,
    onSort: () -> Unit,
    onCreateDir: () -> Unit,
) {
    val actionIcon = if (gridView) Icons.Rounded.ViewList else Icons.Rounded.GridView
    val actionLabel = if (gridView) "列表视图" else "缩略图视图"
    var menuEntry by remember { mutableStateOf<FileEntry?>(null) }

    val header: @Composable () -> Unit = {
        Header(
            title = title,
            subtitle = "${entries.size} 项",
            onBack = onBack,
            actionIcon = actionIcon,
            actionLabel = actionLabel,
            onAction = onToggleView,
        )
    }
    val chips: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FlatChip("${sortMode.label}", Icons.Rounded.Sort, onClick = onSort)
            if (canCreateDir) FlatChip("新建目录", Icons.Rounded.Add, onClick = onCreateDir)
        }
    }
    val permissionBanner: @Composable () -> Unit = {
        if (!allFilesAccess) {
            FlatCard(
                onClick = onRequestAllFilesAccess,
                color = Flat.DangerDim,
                borderColor = Flat.Danger,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, Modifier.size(18.dp), tint = Flat.Danger)
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text("开启「所有文件访问」", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
                        Text("点击前往设置，否则无法新建或管理文件", fontSize = 10.sp, lineHeight = 13.sp, color = Flat.Muted)
                    }
                }
            }
        }
    }
    val emptyCard: @Composable () -> Unit = {
        FlatCard {
            Text("空目录", fontSize = 14.sp, color = Flat.Muted)
            Text("可在手机上通过「手机传文件」推送文件", fontSize = 11.sp, color = Flat.Muted)
        }
    }

    if (gridView) {
        val gridState = rememberLazyGridState()
        FlatGrid(gridState) {
            item(span = { GridItemSpan(3) }) { header() }
            item(span = { GridItemSpan(3) }) { chips() }
            if (!allFilesAccess) item(span = { GridItemSpan(3) }) { permissionBanner() }
            if (entries.isEmpty()) item(span = { GridItemSpan(3) }) { emptyCard() }
            gridItems(entries, key = { it.path }) { entry ->
                FileThumbTile(
                    entry = entry,
                    onClick = { onEntry(entry) },
                    onLongClick = { menuEntry = entry },
                )
            }
        }
    } else {
        val state = rememberLazyListState()
        FlatList(state, itemSpacing = 5.dp) {
            item { header() }
            item { chips() }
            if (!allFilesAccess) item { permissionBanner() }
            if (entries.isEmpty()) item { emptyCard() }
            listItems(entries, key = { it.path }) { entry ->
                FlatCard(
                    compact = true,
                    onClick = { onEntry(entry) },
                    onLongClick = { menuEntry = entry },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            fileIcon(entry.name, entry.isDir),
                            null,
                            Modifier.size(18.dp),
                            tint = if (entry.isDir) Flat.Accent else Flat.Info,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = Flat.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val detail = when {
                                !entry.isDir -> formatSize(entry.size)
                                entry.childCount < 0 -> "文件夹"
                                entry.childCount == 0 -> "空"
                                else -> "${entry.childCount} 个文件"
                            }
                            Text(detail, fontSize = 10.sp, lineHeight = 12.sp, color = Flat.Muted)
                        }
                    }
                }
            }
            item { Spacer(Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
        }
    }

    menuEntry?.let { selected ->
        FileActionSheet(
            entry = selected,
            onDismiss = { menuEntry = null },
            onAction = { onFileAction(selected, it) },
        )
    }
}

fun categoryTitle(category: Category): String = category.label
