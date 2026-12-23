package com.wearexplorer.pro.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wearexplorer.pro.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Small bitmap cache so swiping back and forth between neighbours stays instant. */
private val previewCache = LruCache<String, Bitmap>(4)

@Composable
fun FullImageScreen(
    entries: List<FileEntry>,
    startIndex: Int = 0,
    onBack: () -> Unit,
) {
    val pages = remember(entries) { entries }
    if (pages.isEmpty()) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
            Text("无法解码图片", color = Flat.Muted, fontSize = 13.sp)
        }
        return
    }

    val last = pages.lastIndex
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, last)) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(1) }
    var scale by remember(index) { mutableFloatStateOf(1f) }
    var offset by remember(index) { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }

    // Ease the page offset back to 0 after a drag or a page switch.
    fun settle(from: Float, durationMs: Long = 150L) {
        settleJob?.cancel()
        settleJob = scope.launch {
            val start = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val t = ((now - start) / 1_000_000f / durationMs).coerceIn(0f, 1f)
                val eased = 1f - (1f - t) * (1f - t)
                dragX = from * (1f - eased)
                if (t >= 1f) break
            }
            dragX = 0f
        }
    }

    // Warm up the previous / next image in the background.
    LaunchedEffect(index) {
        val neighbours = listOfNotNull(pages.getOrNull(index - 1), pages.getOrNull(index + 1))
        withContext(Dispatchers.IO) {
            neighbours.forEach { e ->
                if (previewCache.get(e.path) == null) {
                    decodePreview(e.path)?.let { previewCache.put(e.path, it) }
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Color.Black)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    if (newScale <= 1f) {
                        offset = Offset.Zero
                    } else {
                        offset = Offset(
                            (offset.x + pan.x).coerceIn(-600f, 600f),
                            (offset.y + pan.y).coerceIn(-600f, 600f),
                        )
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else onBack()
                    },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else scale = 2.5f
                    },
                )
            }
            // Swipe left/right to change image; swipe right on the first image goes back.
            // Disabled while zoomed so the same finger can pan the enlarged picture.
            .pointerInput(scale > 1f) {
                if (scale > 1f) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { settleJob?.cancel() },
                    onDragCancel = { settle(dragX, 180L) },
                    onDragEnd = {
                        val dx = dragX
                        val pageThreshold = widthPx * 0.24f
                        val backThreshold = widthPx * 0.18f
                        when {
                            dx <= -pageThreshold && index < last -> {
                                index += 1
                                val from = (widthPx + dx).coerceAtLeast(0f)
                                dragX = from
                                settle(from)
                            }
                            dx >= pageThreshold && index > 0 -> {
                                index -= 1
                                val from = (dx - widthPx).coerceAtMost(0f)
                                dragX = from
                                settle(from)
                            }
                            dx >= backThreshold && index == 0 -> {
                                dragX = 0f
                                onBack()
                            }
                            else -> settle(dx, 180L)
                        }
                    },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        val raw = dragX + delta
                        val atStart = index == 0 && raw > 0f
                        val atEnd = index == last && raw < 0f
                        val resisted = when {
                            atStart -> raw * 0.5f
                            atEnd -> raw * 0.22f
                            else -> raw
                        }
                        dragX = resisted.coerceIn(-widthPx * 0.95f, widthPx * 0.95f)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val dx = dragX

        // Neighbour pages slide in underneath the current one.
        if (dx < -0.5f) {
            pages.getOrNull(index + 1)?.let { next ->
                PageImage(
                    entry = next,
                    modifier = Modifier.fillMaxSize().graphicsLayer { translationX = dx + widthPx },
                )
            }
        } else if (dx > 0.5f) {
            pages.getOrNull(index - 1)?.let { prev ->
                PageImage(
                    entry = prev,
                    modifier = Modifier.fillMaxSize().graphicsLayer { translationX = dx - widthPx },
                )
            }
        }

        PageImage(
            entry = pages[index],
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x + dx
                translationY = offset.y
            },
        )

        if (pages.size > 1 && scale <= 1f) {
            Text(
                text = "${index + 1} / ${pages.size}",
                color = Flat.Text,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun PageImage(entry: FileEntry, modifier: Modifier) {
    var bmp by remember(entry.path) { mutableStateOf(previewCache.get(entry.path)) }
    var failed by remember(entry.path) { mutableStateOf(false) }
    LaunchedEffect(entry.path) {
        if (bmp == null && !failed) {
            previewCache.get(entry.path)?.let {
                bmp = it
                return@LaunchedEffect
            }
            val decoded = withContext(Dispatchers.IO) { decodePreview(entry.path) }
            if (decoded != null) {
                previewCache.put(entry.path, decoded)
                bmp = decoded
            } else {
                failed = true
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val image = bmp
        when {
            image != null -> Image(
                bitmap = image.asImageBitmap(),
                contentDescription = entry.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            failed -> Text("无法解码图片", color = Flat.Muted, fontSize = 13.sp)
            else -> CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = Flat.Accent,
                strokeWidth = 2.dp,
            )
        }
    }
}

private fun decodePreview(path: String): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1440) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return runCatching { BitmapFactory.decodeFile(path, opts) }.getOrNull()
}
