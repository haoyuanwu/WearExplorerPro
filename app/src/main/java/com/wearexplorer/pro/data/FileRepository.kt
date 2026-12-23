package com.wearexplorer.pro.data

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.wearexplorer.pro.model.Category
import com.wearexplorer.pro.model.FileEntry
import com.wearexplorer.pro.model.SortMode
import com.wearexplorer.pro.model.StorageInfo
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileRepository {

    val rootPath: String
        get() = Environment.getExternalStorageDirectory().absolutePath

    fun fileOf(path: String): File = File(path)

    fun storageInfo(): StorageInfo = try {
        val stat = StatFs(rootPath)
        StorageInfo(stat.blockCountLong * stat.blockSizeLong, stat.availableBlocksLong * stat.blockSizeLong)
    } catch (_: Exception) {
        StorageInfo(0, 0)
    }

    fun listDir(path: String, sort: SortMode): List<FileEntry> {
        val dir = File(path)
        val files = dir.listFiles() ?: return emptyList()
        val entries = files.map { f ->
            val dir = f.isDirectory
            FileEntry(
                name = f.name,
                path = f.absolutePath,
                isDir = dir,
                size = if (dir) 0L else f.length(),
                lastModified = f.lastModified(),
                childCount = if (dir) (f.listFiles()?.size ?: 0) else -1,
            )
        }
        return when (sort) {
            SortMode.NAME -> entries.sortedWith(compareBy<FileEntry> { !it.isDir }.thenBy { it.name.lowercase(Locale.ROOT) })
            SortMode.SIZE_DESC -> entries.sortedWith(compareByDescending<FileEntry> { it.isDir }.thenByDescending { it.size })
            SortMode.SIZE_ASC -> entries.sortedWith(compareBy<FileEntry> { !it.isDir }.thenBy { it.size })
            SortMode.DATE -> entries.sortedByDescending { it.lastModified }
        }
    }

    fun createDir(parent: String, name: String): Result<FileEntry> = runCatching {
        val dir = File(parent, name)
        if (!dir.exists() && !dir.mkdirs()) error("无法创建目录：无权限")
        FileEntry(name, dir.absolutePath, true, lastModified = System.currentTimeMillis())
    }

    fun rename(entry: FileEntry, newName: String): Result<FileEntry> = runCatching {
        val src = File(entry.path)
        val dst = File(src.parentFile, newName)
        if (!src.renameTo(dst)) error("重命名失败：无权限或名称无效")
        FileEntry(newName, dst.absolutePath, dst.isDirectory, if (dst.isDirectory) 0 else dst.length(), dst.lastModified())
    }

    fun delete(entry: FileEntry): Result<Unit> = runCatching {
        val f = File(entry.path)
        if (!deleteRecursive(f)) error("删除失败：可能无权限")
    }

    private fun deleteRecursive(f: File): Boolean {
        if (f.isDirectory) f.listFiles()?.forEach { deleteRecursive(it) }
        return !f.exists() || f.delete()
    }

    fun copy(entry: FileEntry, destDir: String): Result<FileEntry> = runCatching {
        val src = File(entry.path)
        val dst = File(destDir, uniqueName(destDir, entry.name))
        if (src.isDirectory) {
            copyDir(src, dst)
        } else {
            FileInputStream(src).use { input -> FileOutputStream(dst).use { output -> input.copyTo(output) } }
        }
        FileEntry(dst.name, dst.absolutePath, dst.isDirectory, if (dst.isDirectory) 0 else dst.length(), dst.lastModified())
    }

    fun move(entry: FileEntry, destDir: String): Result<FileEntry> = runCatching {
        val src = File(entry.path)
        val dst = File(destDir, uniqueName(destDir, entry.name))
        if (!src.renameTo(dst)) error("移动失败：无权限或目标不可写")
        FileEntry(dst.name, dst.absolutePath, dst.isDirectory, if (dst.isDirectory) 0 else dst.length(), dst.lastModified())
    }

    private fun uniqueName(dir: String, name: String): String {
        val f = File(dir, name)
        if (!f.exists()) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (File(dir, "$base($i)$ext").exists()) i++
        return "$base($i)$ext"
    }

    private fun copyDir(src: File, dst: File) {
        dst.mkdirs()
        src.listFiles()?.forEach { child ->
            val target = File(dst, child.name)
            if (child.isDirectory) copyDir(child, target)
            else FileInputStream(child).use { i -> FileOutputStream(target).use { o -> i.copyTo(o) } }
        }
    }

    fun categoryEntries(context: Context, category: Category): List<FileEntry> = runCatching {
        val resolver = context.contentResolver
        val entries = mutableListOf<FileEntry>()
        when (category) {
            Category.DOWNLOADS -> {
                val uri = MediaStore.Files.getContentUri("external")
                val sel = "${MediaStore.MediaColumns.DATA} LIKE ?"
                val args = arrayOf("%/Download/%")
                resolver.query(uri, null, sel, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                    val iName = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val iSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val iDate = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val iPath = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val iId = c.getColumnIndex(MediaStore.MediaColumns._ID)
                    while (c.moveToNext()) {
                        val name = if (iName >= 0) c.getString(iName) else continue
                        val path = if (iPath >= 0) c.getString(iPath) else "$rootPath/Download/$name"
                        val id = if (iId >= 0) c.getLong(iId) else continue
                        entries += FileEntry(
                            name = name,
                            path = path,
                            size = if (iSize >= 0) c.getLong(iSize) else 0L,
                            lastModified = if (iDate >= 0) c.getLong(iDate) * 1000 else 0L,
                            uri = ContentUris.withAppendedId(uri, id),
                        )
                    }
                }
            }
            Category.IMAGES, Category.AUDIO, Category.VIDEO -> {
                val collection = when (category) {
                    Category.IMAGES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    Category.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    else -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                resolver.query(collection, null, null, null, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                    val iName = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val iSize = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val iDate = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val iPath = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val iId = c.getColumnIndex(MediaStore.MediaColumns._ID)
                    while (c.moveToNext()) {
                        val name = if (iName >= 0) c.getString(iName) else continue
                        val path = if (iPath >= 0) c.getString(iPath) else "$rootPath/$name"
                        val id = if (iId >= 0) c.getLong(iId) else continue
                        entries += FileEntry(
                            name = name,
                            path = path,
                            size = if (iSize >= 0) c.getLong(iSize) else 0L,
                            lastModified = if (iDate >= 0) c.getLong(iDate) * 1000 else 0L,
                            uri = ContentUris.withAppendedId(collection, id),
                        )
                    }
                }
            }
            Category.DOCUMENTS, Category.APK -> {
                val mime = if (category == Category.APK) "application/vnd.android.package-archive" else null
                val sel = if (category == Category.APK) "${MediaStore.MediaColumns.MIME_TYPE}=?" else null
                val args = if (category == Category.APK) arrayOf(mime) else null
                resolver.query(MediaStore.Files.getContentUri("external"),
                    arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED),
                    sel, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(1) ?: continue
                        val isApk = name.endsWith(".apk", ignoreCase = true)
                        val isDoc = name.endsWith(".pdf", true) || name.endsWith(".txt", true) ||
                            name.endsWith(".doc", true) || name.endsWith(".docx", true) ||
                            name.endsWith(".xls", true) || name.endsWith(".xlsx", true) || name.endsWith(".md", true)
                        if ((category == Category.APK && !isApk) || (category == Category.DOCUMENTS && !isDoc)) continue
                        val id = c.getLong(0)
                        entries += FileEntry(
                            name = name,
                            path = c.getString(2) ?: "$rootPath/Download/$name",
                            size = c.getLong(3),
                            lastModified = c.getLong(4) * 1000,
                            uri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id),
                        )
                    }
                }
            }
        }
        entries
    }.getOrDefault(emptyList())

    fun formatDate(ts: Long): String = if (ts <= 0) "—" else
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
}
