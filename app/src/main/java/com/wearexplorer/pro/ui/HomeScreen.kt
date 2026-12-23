package com.wearexplorer.pro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState
import com.wearexplorer.pro.model.Category
import com.wearexplorer.pro.model.StorageInfo
import com.wearexplorer.pro.model.formatSize

@Composable
fun HomeScreen(
    storage: StorageInfo,
    allFilesAccess: Boolean,
    onRequestAllFilesAccess: () -> Unit,
    onOpenRoot: () -> Unit,
    onCategory: (Category) -> Unit,
    onTransfer: () -> Unit,
) {
    val state = rememberLazyListState()
    FlatList(state) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Explorer", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
                Spacer(Modifier.width(8.dp))
                ProBadge()
            }
            Spacer(Modifier.height(2.dp))
            Text("全功能开放 · 无广告", fontSize = 11.sp, color = Flat.Muted)
        }

        item {
            FlatCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("手表存储", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Flat.Text)
                    Spacer(Modifier.weight(1f))
                    Text("已用 ${(storage.usedPercent * 100).toInt()}%", fontSize = 12.sp, color = Flat.Accent)
                }
                Spacer(Modifier.height(8.dp))
                FlatProgress(storage.usedPercent)
                Spacer(Modifier.height(8.dp))
                Text("可用 ${formatSize(storage.freeBytes)} / 共 ${formatSize(storage.totalBytes)}", fontSize = 12.sp, color = Flat.Muted)
            }
        }

        if (!allFilesAccess) {
            item {
                FlatCard(
                    onClick = onRequestAllFilesAccess,
                    color = Flat.DangerDim,
                    borderColor = Flat.Danger,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, Modifier.size(22.dp), tint = Flat.Danger)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("开启「所有文件访问」", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
                            Text("否则无法新建、复制、移动、删除文件 · 点击前往设置", fontSize = 10.sp, lineHeight = 13.sp, color = Flat.Muted)
                        }
                    }
                }
            }
        }

        item {
            FlatCard(onClick = onOpenRoot, color = Flat.AccentDim, borderColor = Flat.Accent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, null, Modifier.size(24.dp), tint = Flat.Accent)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("内部存储", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
                        Text("浏览全部文件与文件夹", fontSize = 11.sp, color = Flat.Muted)
                    }
                }
            }
        }

        val cats = listOf(
            Category.DOWNLOADS to Icons.Rounded.Download,
            Category.IMAGES to Icons.Rounded.Image,
            Category.AUDIO to Icons.Rounded.Audiotrack,
            Category.VIDEO to Icons.Rounded.VideoFile,
            Category.DOCUMENTS to Icons.Rounded.Description,
            Category.APK to Icons.Rounded.Android,
        )
        item {
            Text("分类", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Flat.Muted, modifier = Modifier.padding(start = 4.dp))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryTile(cats[0].first, cats[0].second, Modifier.weight(1f), onCategory)
                CategoryTile(cats[1].first, cats[1].second, Modifier.weight(1f), onCategory)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryTile(cats[2].first, cats[2].second, Modifier.weight(1f), onCategory)
                CategoryTile(cats[3].first, cats[3].second, Modifier.weight(1f), onCategory)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryTile(cats[4].first, cats[4].second, Modifier.weight(1f), onCategory)
                CategoryTile(cats[5].first, cats[5].second, Modifier.weight(1f), onCategory)
            }
        }

        item {
            FlatCard(onClick = onTransfer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(22.dp), tint = Flat.Accent)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("手机传文件", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
                        Text("同一 Wi-Fi 下浏览器直传", fontSize = 11.sp, color = Flat.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    category: Category,
    icon: ImageVector,
    modifier: Modifier,
    onClick: (Category) -> Unit,
) {
    Surface(
        modifier = modifier,
        color = Flat.Surface,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Flat.Border),
        onClick = { onClick(category) },
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = Flat.Accent)
            Spacer(Modifier.height(6.dp))
            Text(category.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Flat.Text)
        }
    }
}
