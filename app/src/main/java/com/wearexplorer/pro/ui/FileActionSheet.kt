package com.wearexplorer.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.wearexplorer.pro.model.FileEntry

enum class FileAction(val label: String, val icon: ImageVector) {
    OPEN("打开", Icons.Rounded.OpenInNew),
    RENAME("重命名", Icons.Rounded.Edit),
    COPY("复制", Icons.Rounded.ContentCopy),
    MOVE("移动", Icons.Rounded.DriveFileMove),
    DELETE("删除", Icons.Rounded.Delete),
}

@Composable
fun FileActionSheet(
    entry: FileEntry,
    onDismiss: () -> Unit,
    onAction: (FileAction) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.width(164.dp),
            color = Flat.Surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Flat.Border),
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    entry.name,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Flat.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                FileAction.entries.forEach { action ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onDismiss(); onAction(action) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            action.icon,
                            null,
                            Modifier.size(16.dp),
                            tint = if (action == FileAction.DELETE) Flat.Danger else Flat.Text,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            action.label,
                            fontSize = 12.sp,
                            color = if (action == FileAction.DELETE) Flat.Danger else Flat.Text,
                        )
                    }
                }
            }
        }
    }
}
