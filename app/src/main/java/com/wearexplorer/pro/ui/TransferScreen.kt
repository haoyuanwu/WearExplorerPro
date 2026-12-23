package com.wearexplorer.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wearexplorer.pro.data.TransferProgress
import com.wearexplorer.pro.model.FileEntry
import com.wearexplorer.pro.model.formatSize

@Composable
fun TransferScreen(
    address: String,
    status: String,
    running: Boolean,
    progress: TransferProgress?,
    received: List<FileEntry>,
    onOpenReceived: (FileEntry) -> Unit,
    onToggle: () -> Unit,
    onBack: () -> Unit,
) {
    val state = rememberLazyListState()
    FlatList(state) {
        item { Header("手机传文件", onBack = onBack) }
        item {
            FlatCard {
                Text("1. 手机与手表连同一 Wi-Fi", fontSize = 12.sp, color = Flat.Muted)
                Spacer(Modifier.height(4.dp))
                Text("2. 手机浏览器打开：", fontSize = 12.sp, color = Flat.Muted)
                Spacer(Modifier.height(4.dp))
                Text(address, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Flat.Accent)
                Spacer(Modifier.height(4.dp))
                Text("3. 选文件发送，按类型自动归入 图片 / 音乐 / 视频 / 下载", fontSize = 12.sp, color = Flat.Muted)
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatChip(if (running) "关闭服务" else "开启服务",
                    if (running) Icons.Rounded.Stop else Icons.Rounded.CloudDownload,
                    accent = !running, onClick = onToggle)
            }
        }

        if (progress != null) {
            item {
                val frac = progress.fraction.coerceIn(0.02f, 1f)
                FlatCard(color = Flat.SurfaceAlt) {
                    Text("正在接收", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Flat.Accent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        progress.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Flat.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Flat.Border)
                    ) {
                        Box(
                            Modifier.fillMaxWidth(frac).height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Flat.Accent)
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${formatSize(progress.done)} / ${formatSize(progress.total)}",
                            fontSize = 10.sp,
                            color = Flat.Muted,
                        )
                        Text(
                            "${(progress.fraction * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Flat.Accent,
                        )
                    }
                }
            }
        }

        item {
            FlatCard(color = Flat.SurfaceAlt) {
                Text("状态", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Flat.Muted)
                Spacer(Modifier.height(4.dp))
                Text(status, fontSize = 13.sp, color = Flat.Text)
            }
        }
        if (received.isNotEmpty()) {
            item {
                FlatCard(color = Flat.SurfaceAlt) {
                    Text("已接收文件（已存入分类，点击可打开/安装）", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Flat.Muted)
                }
            }
            listItems(received, key = { "${it.path}:${it.lastModified}" }) { entry ->
                val isApk = entry.extension == "apk"
                FlatCard(
                    compact = true,
                    onClick = { onOpenReceived(entry) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            fileIcon(entry.name, false),
                            null,
                            Modifier.size(18.dp),
                            tint = if (isApk) Flat.Accent else Flat.Info,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = Flat.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (isApk) "点击安装 · ${formatSize(entry.size)}" else formatSize(entry.size),
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                color = if (isApk) Flat.Accent else Flat.Muted,
                            )
                        }
                    }
                }
            }
        }
    }
}
