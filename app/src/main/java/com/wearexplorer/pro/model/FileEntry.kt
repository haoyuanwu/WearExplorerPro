package com.wearexplorer.pro.model

import android.net.Uri

enum class SortMode(val label: String) {
    NAME("名称"),
    SIZE_DESC("大小 ↓"),
    SIZE_ASC("大小 ↑"),
    DATE("时间")
}

enum class Category(val label: String) {
    DOWNLOADS("下载"),
    IMAGES("图片"),
    AUDIO("音乐"),
    VIDEO("视频"),
    DOCUMENTS("文档"),
    APK("安装包")
}

data class FileEntry(
    val name: String,
    val path: String,
    val isDir: Boolean = false,
    val size: Long = 0L,
    val lastModified: Long = 0L,
    val mime: String? = null,
    val uri: Uri? = null,
    // Direct children count for directories; -1 means unknown / not a directory.
    val childCount: Int = -1,
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()
}

data class StorageInfo(
    val totalBytes: Long,
    val freeBytes: Long,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
    val usedPercent: Float get() = if (totalBytes <= 0) 0f else usedBytes.toFloat() / totalBytes.toFloat()
}

fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) {
        v /= 1024
        i++
    }
    return if (i == 0) "${v.toLong()} ${units[i]}" else String.format("%.1f %s", v, units[i])
}
