package com.wearexplorer.pro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Small single-place prompt shown only after a file operation was actually rejected
 * for missing MANAGE_EXTERNAL_STORAGE. Many watches strip the settings page entirely,
 * so when that page is unavailable we show a copyable ADB command instead of a dead link.
 *
 * @param command multi-line ADB command to show/copy, or null when the system settings
 *                page exists and "去设置" can be offered.
 */
@Composable
fun PermissionDialog(
    detail: String?,
    command: String?,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopy: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.width(166.dp),
                color = Flat.Surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Flat.Border),
            ) {
                Column(
                    Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        detail?.takeIf { it.isNotBlank() } ?: "需要文件访问权限",
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Flat.Danger,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(3.dp))
                    if (command == null) {
                        Text(
                            "去系统设置开启「所有文件访问」即可继续",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            color = Flat.Muted,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Text(
                            "设置里没有该开关，复制命令到电脑 ADB 执行",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            color = Flat.Muted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onCopy),
                            color = Flat.SurfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Flat.Border),
                        ) {
                            Text(
                                command,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                                fontSize = 7.5.sp,
                                lineHeight = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Flat.Text,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (command == null) {
                            DialogButton("去设置", Modifier.weight(1f), primary = true, onClick = onOpenSettings)
                            DialogButton("关闭", Modifier.weight(1f), onClick = onDismiss)
                        } else {
                            DialogButton("复制命令", Modifier.weight(1f), primary = true, onClick = onCopy)
                            DialogButton("关闭", Modifier.weight(1f), onClick = onDismiss)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogButton(
    label: String,
    modifier: Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.height(34.dp).clickable(onClick = onClick),
        color = if (primary) Flat.Accent else Flat.SurfaceAlt,
        shape = RoundedCornerShape(17.dp),
        border = BorderStroke(1.dp, if (primary) Flat.Accent else Flat.Border),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (primary) Flat.Bg else Flat.Text,
                maxLines = 1,
            )
        }
    }
}
