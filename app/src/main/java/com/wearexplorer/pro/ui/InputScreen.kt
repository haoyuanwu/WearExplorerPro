package com.wearexplorer.pro.ui

import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState

@Composable
fun InputScreen(
    title: String,
    initial: String,
    onBack: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val state = rememberLazyListState()
    var value by remember(initial) { mutableStateOf(initial) }
    FlatList(state) {
        item { Header(title, onBack = onBack) }
        item {
            TextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                label = { Text("名称", fontSize = 12.sp) },
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatButton("取消", Modifier.weight(1f), onClick = onBack)
                FlatButton("确定", Modifier.weight(1f), accent = true, onClick = {
                    if (value.isNotBlank()) onConfirm(value.trim())
                })
            }
        }
        item {
            Text(
                "点输入框唤起键盘",
                fontSize = 11.sp,
                color = Flat.Muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { Spacer(Modifier.height(4.dp)) }
    }
}
