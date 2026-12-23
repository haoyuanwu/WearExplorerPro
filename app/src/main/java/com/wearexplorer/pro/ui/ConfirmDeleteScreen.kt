package com.wearexplorer.pro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Delete confirmation centred on the round dial so the two large buttons sit on the
 * widest part of the circle and are always reachable (not clipped at the bottom rim).
 */
@Composable
fun ConfirmDeleteScreen(
    name: String,
    isDir: Boolean,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    EdgeBackBox {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("确认删除", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Flat.Text)
            Spacer(Modifier.height(5.dp))
            Text(
                name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Flat.Accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (isDir) "将删除文件夹及其中全部内容，不可撤销" else "此操作不可撤销",
                fontSize = 11.sp,
                color = Flat.Muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlatButton("取消", Modifier.weight(1f), onClick = onCancel)
                FlatButton("删除", Modifier.weight(1f), danger = true, onClick = onConfirm)
            }
        }
    }
}
