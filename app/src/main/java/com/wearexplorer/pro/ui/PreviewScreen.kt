package com.wearexplorer.pro.ui

import androidx.compose.foundation.layout.Column
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState
import com.wearexplorer.pro.model.FileEntry
import java.io.File
import java.util.Locale

private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

@Composable
fun PreviewScreen(entry: FileEntry, onBack: () -> Unit) {
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    if (ext in IMAGE_EXTS) {
        val pages = remember(entry.path) { galleryFor(entry) }
        val start = pages.indexOfFirst { it.path == entry.path }.coerceAtLeast(0)
        FullImageScreen(pages, start, onBack)
    } else {
        val state = rememberLazyListState()
        FlatList(state) {
            item { Header(entry.name, onBack = onBack) }
            when (ext) {
                "mp3", "wav", "m4a", "ogg" -> item { AudioPlayer(entry.path) }
                else -> item {
                    FlatCard {
                        val content = remember(entry.path) {
                            runCatching {
                                File(entry.path).readText(Charsets.UTF_8).take(1600)
                            }.getOrDefault("无法读取文本文件内容")
                        }
                        Text(content, fontSize = 12.sp, color = Flat.Text, lineHeight = 17.sp)
                    }
                }
            }
        }
    }
}

/** All images in the same folder as [entry], sorted by name, with [entry] guaranteed present. */
private fun galleryFor(entry: FileEntry): List<FileEntry> {
    val siblings = runCatching {
        File(entry.path).parentFile?.listFiles()
            ?.filter { it.isFile && it.extension.lowercase(Locale.ROOT) in IMAGE_EXTS }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map { f ->
                FileEntry(
                    name = f.name,
                    path = f.absolutePath,
                    isDir = false,
                    size = f.length(),
                    lastModified = f.lastModified(),
                )
            }
    }.getOrNull()
    return if (siblings.isNullOrEmpty() || siblings.none { it.path == entry.path }) listOf(entry) else siblings
}

@Composable
private fun AudioPlayer(path: String) {
    val player = remember { MediaPlayer() }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { runCatching { player.release() } }
    }
    FlatCard {
        Text("音频播放", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (playing) {
                        player.pause()
                        playing = false
                    } else {
                        runCatching {
                            if (!player.isPlaying) {
                                player.reset()
                                player.setDataSource(path)
                                player.prepare()
                            }
                            player.start()
                            playing = true
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp),
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (playing) "暂停" else "播放", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
