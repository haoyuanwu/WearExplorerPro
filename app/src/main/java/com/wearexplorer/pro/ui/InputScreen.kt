package com.wearexplorer.pro.ui

import androidx.compose.material3.Icon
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                label = { Text("名称", fontSize = 12.sp) },
            )
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp)) {
                FlatChip("确定", accent = true, onClick = { if (value.isNotBlank()) onConfirm(value.trim()) })
                Spacer(Modifier.width(8.dp))
                FlatChip("取消", onClick = onBack)
            }
        }
        item {
            Text("提示：点击输入框唤起手表键盘", fontSize = 11.sp, color = Flat.Muted, modifier = Modifier.padding(start = 20.dp))
        }
        item { Spacer(Modifier.height(4.dp)) }
    }
}
