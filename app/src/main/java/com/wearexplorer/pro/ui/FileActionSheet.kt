package com.wearexplorer.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wearexplorer.pro.model.FileEntry

enum class FileAction(val label: String, val icon: ImageVector) {
    OPEN("打开", Icons.Rounded.OpenInNew),
    RENAME("重命名", Icons.Rounded.Edit),
    COPY("复制", Icons.Rounded.ContentCopy),
    MOVE("移动", Icons.Rounded.DriveFileMove),
    DELETE("删除", Icons.Rounded.Delete),
}

/**
 * Long-press action menu. Uses a 2-column grid of 38dp-tall tiles so every action stays
 * inside the round dial and is comfortably tappable (the old single-column list was only
 * ~28dp per row and the bottom rows fell into the narrow rim of the circle).
 */
@Composable
fun FileActionSheet(
    entry: FileEntry,
    onDismiss: () -> Unit,
    onAction: (FileAction) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.width(166.dp),
                color = Flat.Surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Flat.Border),
            ) {
                Column(Modifier.padding(8.dp)) {
                    Text(
                        entry.name,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Flat.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActionTile(FileAction.OPEN, Modifier.weight(1f)) { onDismiss(); onAction(it) }
                            ActionTile(FileAction.RENAME, Modifier.weight(1f)) { onDismiss(); onAction(it) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActionTile(FileAction.COPY, Modifier.weight(1f)) { onDismiss(); onAction(it) }
                            ActionTile(FileAction.MOVE, Modifier.weight(1f)) { onDismiss(); onAction(it) }
                        }
                        ActionTile(FileAction.DELETE, Modifier.fillMaxWidth()) { onDismiss(); onAction(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionTile(
    action: FileAction,
    modifier: Modifier,
    onClick: (FileAction) -> Unit,
) {
    val danger = action == FileAction.DELETE
    val bg = if (danger) Flat.Danger else Flat.SurfaceAlt
    val fg = if (danger) Flat.Bg else Flat.Text
    val iconTint: Color = if (danger) Flat.Bg else Flat.Accent
    Surface(
        modifier = modifier.height(38.dp).clickable { onClick(action) },
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (danger) Flat.Danger else Flat.Border),
    ) {
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(action.icon, null, Modifier.size(16.dp), tint = iconTint)
            Spacer(Modifier.width(4.dp))
            Text(action.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
        }
    }
}
