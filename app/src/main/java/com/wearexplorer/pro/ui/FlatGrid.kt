package com.wearexplorer.pro.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wearexplorer.pro.MainActivity
import com.wearexplorer.pro.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun FlatGrid(
    gridState: LazyGridState,
    columns: Int = 3,
    horizontalPadding: Dp? = null,
    content: LazyGridScope.() -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    DisposableEffect(gridState) {
        MainActivity.crownScroll = { px -> scope.launch { gridState.scrollBy(px) } }
        onDispose { MainActivity.crownScroll = null }
    }
    val screenMin = minOf(LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp)
    val side = horizontalPadding ?: (screenMin * 0.10f).dp
    val edge = (screenMin * 0.15f).dp
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        var startX = 0f
        var fired = false
        detectHorizontalDragGestures(
            onDragStart = { startX = it.x; fired = false },
            onHorizontalDrag = { change, delta ->
                if (!fired && startX < size.width * 0.30f && delta > 0 &&
                    change.position.x - startX > size.width * 0.22f) {
                    fired = true
                    change.consume()
                    MainActivity.onBackRequest?.invoke()
                }
            },
        )
    }) {
        val info = gridState.layoutInfo
        val firstSize = info.visibleItemsInfo.firstOrNull()?.size?.height ?: 1
        val pos = gridState.firstVisibleItemIndex +
            (gridState.firstVisibleItemScrollOffset.toFloat() / maxOf(1, firstSize))
        val rows = maxOf(1f, info.totalItemsCount / columns.toFloat())
        val progress = (pos / maxOf(1f, rows - 1f)).coerceIn(0f, 1f)
        CrownArc(progress, Modifier.matchParentSize())
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .padding(start = side, end = side)
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    scope.launch { gridState.scrollBy(event.verticalScrollPixels) }
                    true
                },
            contentPadding = PaddingValues(vertical = edge),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileThumbTile(entry: FileEntry, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    var thumb by remember(entry.path) { mutableStateOf<Bitmap?>(ThumbLoader.get(entry.path)) }
    LaunchedEffect(entry.path) {
        if (thumb == null) {
            val loaded = withContext(Dispatchers.IO) { ThumbLoader.load(entry) }
            thumb = loaded
        }
    }
    Surface(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        color = Flat.Surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Flat.Border),
    ) {
        Column(
            Modifier.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (entry.isDir) Flat.AccentDim else Flat.SurfaceAlt),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = entry.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(
                        fileIcon(entry.name, entry.isDir),
                        null,
                        Modifier.size(26.dp),
                        tint = if (entry.isDir) Flat.Accent else Flat.Info,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                entry.name,
                fontSize = 10.sp,
                color = Flat.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
