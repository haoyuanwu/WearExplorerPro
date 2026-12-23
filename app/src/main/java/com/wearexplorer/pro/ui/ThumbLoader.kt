package com.wearexplorer.pro.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.provider.MediaStore
import androidx.collection.LruCache
import com.wearexplorer.pro.model.FileEntry
import java.io.File

/** Lightweight, in-memory thumbnail cache for the 3-column grid view. */
object ThumbLoader {
    private val cache = object : LruCache<String, Bitmap>(48) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(path: String): Bitmap? = synchronized(this) { cache.get(path) }

    fun load(entry: FileEntry): Bitmap? {
        get(entry.path)?.let { return it }
        if (entry.isDir) return null
        val bmp = when (entry.extension) {
            "png", "jpg", "jpeg", "webp", "bmp", "gif" -> decodeSampled(entry.path)
            "mp4", "mkv", "webm", "3gp", "avi" -> runCatching {
                ThumbnailUtils.createVideoThumbnail(entry.path, MediaStore.Images.Thumbnails.MICRO_KIND)
            }.getOrNull()
            else -> null
        } ?: return null
        synchronized(this) { cache.put(entry.path, bmp) }
        return bmp
    }

    private fun decodeSampled(path: String): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val target = 160
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / sample > target) sample *= 2
        val decode = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return runCatching { BitmapFactory.decodeFile(path, decode) }.getOrNull()
    }
}
