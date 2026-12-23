package com.wearexplorer.pro.ui
import androidx.compose.ui.draw.clip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wearexplorer.pro.MainActivity
import kotlin.math.max
import kotlin.math.min
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    color: Color = Flat.Surface,
    borderColor: Color = Flat.Border,
    radius: Dp = 14.dp,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth().let { m ->
            if (onClick != null || onLongClick != null) {
                m.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick)
            } else m
        },
        color = color,
        shape = RoundedCornerShape(radius),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = if (compact) 7.dp else 12.dp)) { content() }
    }
}

@Composable
fun FlatChip(
    label: String,
    icon: ImageVector? = null,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.heightIn(min = 36.dp).clickable(onClick = onClick),
        color = if (accent) Flat.Accent else Flat.Surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, if (accent) Flat.Accent else Flat.Border),
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(15.dp), tint = if (accent) Flat.Bg else Flat.Accent)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                label,
                color = if (accent) Flat.Bg else Flat.Text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/** Large, easy-to-hit round button for a 240dp round watch face (46dp tall). */
@Composable
fun FlatButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        danger -> Flat.Danger
        accent -> Flat.Accent
        else -> Flat.Surface
    }
    val fg = if (danger || accent) Flat.Bg else Flat.Text
    val border = when {
        danger -> Flat.Danger
        accent -> Flat.Accent
        else -> Flat.Border
    }
    Surface(
        modifier = modifier.height(46.dp).clickable(onClick = onClick),
        color = bg,
        shape = RoundedCornerShape(23.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp), tint = if (danger) Flat.Bg else if (accent) Flat.Bg else Flat.Accent)
                Spacer(Modifier.width(5.dp))
            }
            Text(
                label,
                color = fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** Edge-swipe from the left rim to go back, for screens that are not a scrolling list. */
@Composable
fun EdgeBackBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize().pointerInput(Unit) {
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
        },
        content = content,
    )
}

@Composable
fun Header(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.ArrowBack, "返回", Modifier.size(22.dp), tint = Flat.Accent)
            }
            Spacer(Modifier.width(2.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Flat.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = Flat.Muted, maxLines = 1)
        }
        if (actionIcon != null && onAction != null) {
            IconButton(onClick = onAction, modifier = Modifier.size(40.dp)) {
                Icon(actionIcon, actionLabel ?: "切换视图", Modifier.size(22.dp), tint = Flat.Accent)
            }
        }
    }
}

@Composable
fun FlatProgress(value: Float, color: Color = Flat.Accent) {
    LinearProgressIndicator(
        progress = { value.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp),
        color = color,
        trackColor = Flat.SurfaceAlt,
    )
}

@Composable
fun FlatList(
    listState: LazyListState,
    horizontalPadding: Dp? = null,
    itemSpacing: Dp = 8.dp,
    content: LazyListScope.() -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    DisposableEffect(listState) {
        MainActivity.crownScroll = { px -> scope.launch { listState.scrollBy(px) } }
        onDispose { MainActivity.crownScroll = null }
    }
    // Round-watch balance: cards fill most of the dial width while their inner text/controls
    // stay safely inside the circle; the LazyColumn is clipped to the dial shape.
    val screenMin = minOf(LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp)
    val side = horizontalPadding ?: (screenMin * 0.10f).dp
    val edge = (screenMin * 0.15f).dp
    EdgeBackBox {
        val info = listState.layoutInfo
        val firstSize = info.visibleItemsInfo.firstOrNull()?.size ?: 1
        val pos = listState.firstVisibleItemIndex +
            (listState.firstVisibleItemScrollOffset.toFloat() / maxOf(1, firstSize))
        val progress = (pos / maxOf(1f, info.totalItemsCount - 1f)).coerceIn(0f, 1f)
        CrownArc(progress, Modifier.matchParentSize())
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .padding(start = side, end = side)
                .focusRequester(focusRequester)
                .focusable()
                .onRotaryScrollEvent { event ->
                    scope.launch { listState.scrollBy(event.verticalScrollPixels) }
                    true
                },
            contentPadding = PaddingValues(vertical = edge),
            verticalArrangement = Arrangement.spacedBy(itemSpacing),
        ) {
            content()
        }
    }
}

@Composable
fun CrownArc(progress: Float, modifier: Modifier) {
    val p = progress.coerceIn(0f, 1f)
    Canvas(modifier) {
        val d = min(size.width, size.height)
        val r = d * 0.487f
        val stroke = 3.dp.toPx()
        val topLeft = Offset(size.width / 2f - r, size.height / 2f - r)
        val arcSize = Size(r * 2f, r * 2f)
        // Right-side vertical arc: 0 deg is 3 o'clock, sweep from upper-right to lower-right.
        val start = -25f
        val sweep = 50f
        val fill = 8f + p * (sweep - 8f)
        drawArc(Flat.Border, start, sweep, false, style = Stroke(width = stroke, cap = StrokeCap.Round), topLeft = topLeft, size = arcSize)
        drawArc(Flat.Accent, start, fill, false, style = Stroke(width = stroke, cap = StrokeCap.Round), topLeft = topLeft, size = arcSize)
    }
}

@Composable
fun fileIcon(name: String, isDir: Boolean): ImageVector = when {
    isDir -> Icons.Rounded.Folder
    name.endsWith(".apk", true) -> Icons.Rounded.Android
    name.endsWith(".png", true) || name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) || name.endsWith(".webp", true) -> Icons.Rounded.Image
    name.endsWith(".mp3", true) || name.endsWith(".wav", true) || name.endsWith(".m4a", true) || name.endsWith(".ogg", true) -> Icons.Rounded.Audiotrack
    name.endsWith(".mp4", true) || name.endsWith(".mkv", true) || name.endsWith(".webm", true) -> Icons.Rounded.VideoFile
    name.endsWith(".txt", true) || name.endsWith(".pdf", true) || name.endsWith(".md", true) || name.endsWith(".doc", true) -> Icons.Rounded.Description
    else -> Icons.Rounded.InsertDriveFile
}

@Composable
fun ProBadge() {
    Box(
        Modifier.background(Flat.AccentDim, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text("PRO", color = Flat.Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
