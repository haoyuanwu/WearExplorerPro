package com.wearexplorer.pro.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.wearexplorer.pro.model.FileEntry
import com.wearexplorer.pro.model.formatSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Live progress of an incoming upload, exposed to the watch UI. */
data class TransferProgress(
    val name: String,
    val total: Long,
    val done: Long,
) {
    val fraction: Float
        get() = if (total <= 0L) 0f else (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

/**
 * Minimal local HTTP receiver: phone browser -> watch over the same Wi-Fi.
 * No cloud, no account, no Google Play Services required.
 *
 * Received files are published into MediaStore (Pictures / Movies / Music / Download)
 * so they show up immediately in the in-app categories and the system gallery/files app.
 */
class TransferServer private constructor(context: Context) {
    private val appContext = context.applicationContext
    private var server: ServerSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    @Volatile
    var listener: ((String) -> Unit)? = null

    @Volatile
    var statusText: String = "未开启"
        private set

    private fun emitStatus(text: String) {
        statusText = text
        listener?.invoke(text)
    }

    private val _progress = MutableStateFlow<TransferProgress?>(null)
    val progress: StateFlow<TransferProgress?> = _progress

    private val _received = MutableStateFlow<List<FileEntry>>(emptyList())
    val received: StateFlow<List<FileEntry>> = _received

    /** Legacy private folder, kept as fallback when MediaStore is unavailable. */
    val receivedDir: File
        get() = File(appContext.getExternalFilesDir(null), "Received").apply { mkdirs() }

    val isRunning: Boolean get() = server?.isClosed == false

    init {
        // Move files received by older builds out of the private folder so they become visible.
        scope.launch { migrateLegacy() }
    }

    fun address(): String {
        val ip = localIp() ?: "127.0.0.1"
        return "http://$ip:8085"
    }

    fun start() {
        if (isRunning) return
        scope.launch {
            try {
                val sock = ServerSocket(8085)
                server = sock
                emitStatus("已开启\n${address()}")
                while (!sock.isClosed) {
                    val client = try { sock.accept() } catch (_: Exception) { break }
                    scope.launch { handle(client) }
                }
            } catch (e: Exception) {
                _progress.value = null
                emitStatus("启动失败：${e.message}")
            }
        }
    }

    fun stop() {
        try { server?.close() } catch (_: Exception) {}
        server = null
        _progress.value = null
        emitStatus("已关闭")
    }

    // ---------------------------------------------------------------- HTTP

    private fun handle(client: java.net.Socket) {
        client.soTimeout = 60_000
        client.use { socket ->
            val input = socket.getInputStream()
            val out = socket.getOutputStream()
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val target = parts[1]

            var contentLength = 0L
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toLongOrNull() ?: 0L
                }
            }

            val route = target.substringBefore('?')
            val query = parseQuery(target.substringAfter('?', ""))

            when {
                method == "GET" && (route == "/" || route == "/index.html") -> {
                    val html = PAGE.replace("{{DIR}}", "图片 / 视频 / 音乐 / 下载（按类型自动归类）")
                    val bytes = html.toByteArray(StandardCharsets.UTF_8)
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(bytes)
                    out.flush()
                }

                method == "GET" && route == "/api/list" -> serveList(out, query["path"])

                method == "GET" && route == "/api/file" -> serveFile(out, query)

                method == "POST" && route == "/upload" -> {
                    val name = sanitizeName(query["name"].orEmpty())
                    if (name.isBlank()) {
                        respondJson(out, 400, false, message = "缺少文件名")
                        return
                    }
                    if (contentLength <= 0L) {
                        respondJson(out, 411, false, message = "缺少文件大小")
                        return
                    }
                    receiveUpload(input, out, name, contentLength)
                }

                method == "POST" && route == "/api/op" -> {
                    val body = runCatching { readBody(input, contentLength) }.getOrNull()
                    if (body == null) {
                        sendError(out, 400, "请求体无效")
                        return
                    }
                    handleOp(out, body)
                }

                else -> {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                }
            }
        }
    }

    private fun receiveUpload(input: InputStream, out: OutputStream, name: String, length: Long) {
        _progress.value = TransferProgress(name, length, 0L)
        val result = runCatching { saveStream(input, name, length, report = true) }
        val pair = result.getOrNull()
        _progress.value = null
        if (pair == null) {
            val msg = result.exceptionOrNull()?.message ?: "写入失败"
            emitStatus("接收失败\n$name\n$msg")
            runCatching { respondJson(out, 500, false, message = msg, name = name) }
            return
        }
        val (entry, label) = pair
        _received.value = listOf(entry) + _received.value.filterNot { it.path == entry.path }
        emitStatus("已接收\n${entry.name}\n${formatSize(entry.size)} → ${label}")
        runCatching {
            respondJson(
                out, 200, true,
                name = entry.name,
                saved = label,
                path = entry.path,
                size = entry.size,
            )
        }
    }

    /**
     * Streams the request body into its public destination. Returns the saved entry
     * plus a human readable folder label. Throws on failure (e.g. connection dropped).
     */
    private fun saveStream(input: InputStream, name: String, total: Long, report: Boolean): Pair<FileEntry, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val target = mediaTarget(name)
            val resolver = appContext.contentResolver
            val displayName = uniqueDisplayName(resolver, target, name)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name))
                put(MediaStore.MediaColumns.RELATIVE_PATH, target.relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = runCatching { resolver.insert(target.collection, values) }.getOrNull()
            if (uri != null) {
                val write = runCatching {
                    val os = resolver.openOutputStream(uri, "w") ?: error("无法打开输出流")
                    os.use { pump(input, it, name, total, report) }
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
                if (write.isSuccess) {
                    return querySaved(uri, target, displayName, total) to target.label
                }
                runCatching { resolver.delete(uri, null, null) }
                throw write.exceptionOrNull() ?: IllegalStateException("写入失败")
            }
        }
        // Android 9 and below: write public folder directly (WRITE_EXTERNAL_STORAGE declared).
        // Fallback on Android 10+: private Received folder.
        val (dir, label) = legacyDir(name)
        val dst = File(dir, uniqueFile(dir, name))
        FileOutputStream(dst).use { pump(input, it, name, total, report) }
        MediaScannerConnection.scanFile(appContext, arrayOf(dst.absolutePath), arrayOf(mimeOf(name)), null)
        return FileEntry(dst.name, dst.absolutePath, false, dst.length(), dst.lastModified()) to label
    }

    private fun pump(
        input: InputStream,
        output: OutputStream,
        name: String,
        total: Long,
        report: Boolean,
    ): Long {
        val buf = ByteArray(64 * 1024)
        var done = 0L
        var remaining = if (total > 0L) total else Long.MAX_VALUE
        var lastEmit = 0L
        while (remaining > 0L) {
            val want = minOf(buf.size.toLong(), remaining).toInt()
            val read = input.read(buf, 0, want)
            if (read < 0) break
            output.write(buf, 0, read)
            done += read
            remaining -= read
            if (report) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastEmit >= 80L) {
                    _progress.value = TransferProgress(name, total, done)
                    lastEmit = now
                }
            }
        }
        if (report) _progress.value = TransferProgress(name, total, done)
        return done
    }

    // ------------------------------------------------------- MediaStore publish

    private data class MediaTarget(val collection: Uri, val relativePath: String, val label: String)

    private fun mediaTarget(name: String): MediaTarget {
        val mime = mimeOf(name)
        return when {
            mime.startsWith("image/") -> MediaTarget(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_PICTURES + "/",
                "图片",
            )
            mime.startsWith("video/") -> MediaTarget(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_MOVIES + "/",
                "视频",
            )
            mime.startsWith("audio/") -> MediaTarget(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_MUSIC + "/",
                "音乐",
            )
            else -> MediaTarget(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_DOWNLOADS + "/",
                "下载",
            )
        }
    }

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext == "apk") return "application/vnd.android.package-archive"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun uniqueDisplayName(resolver: ContentResolver, target: MediaTarget, name: String): String {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var candidate = name
        var i = 0
        while (i < 200 && existsInMediaStore(resolver, target, candidate)) {
            i++
            candidate = "$base ($i)$ext"
        }
        return candidate
    }

    private fun existsInMediaStore(resolver: ContentResolver, target: MediaTarget, name: String): Boolean {
        return runCatching {
            val sel = "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?"
            resolver.query(target.collection, arrayOf(MediaStore.MediaColumns._ID), sel, arrayOf(target.relativePath, name), null)
                ?.use { c -> c.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    private fun querySaved(uri: Uri, target: MediaTarget, fallbackName: String, fallbackSize: Long): FileEntry {
        runCatching {
            val proj = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
            )
            appContext.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0) ?: fallbackName
                    val p = c.getString(1)?.takeIf { it.startsWith("/") }
                        ?: File(Environment.getExternalStorageDirectory(), target.relativePath + n).absolutePath
                    val s = if (c.isNull(2)) fallbackSize else c.getLong(2)
                    val d = if (c.isNull(3)) System.currentTimeMillis() else c.getLong(3) * 1000L
                    return FileEntry(n, p, false, s, d, mimeOf(n), uri)
                }
            }
        }
        val fallbackPath = File(Environment.getExternalStorageDirectory(), target.relativePath + fallbackName).absolutePath
        return FileEntry(fallbackName, fallbackPath, false, fallbackSize, System.currentTimeMillis(), mimeOf(fallbackName), uri)
    }

    /** Move files from the old private Received folder into public collections. */
    private fun migrateLegacy() {
        val files = runCatching { receivedDir.listFiles()?.filter { it.isFile } }.getOrNull() ?: return
        if (files.isEmpty()) return
        val migrated = mutableListOf<FileEntry>()
        for (f in files) {
            val r = runCatching {
                FileInputStream(f).use { input -> saveStream(input, f.name, f.length(), report = false) }
            }.getOrNull()
            if (r != null) {
                f.delete()
                migrated += r.first
            }
        }
        val leftover = runCatching { receivedDir.listFiles()?.filter { it.isFile } }.getOrNull()
            ?.map { f -> FileEntry(f.name, f.absolutePath, false, f.length(), f.lastModified()) }
            ?.sortedByDescending { it.lastModified }
            ?: emptyList()
        val merged = migrated + leftover
        if (merged.isNotEmpty()) {
            _received.value = merged + _received.value
        }
        if (migrated.isNotEmpty()) {
            emitStatus("已把 ${migrated.size} 个旧文件移入分类目录")
        }
    }

    private fun legacyDir(name: String): Pair<File, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return receivedDir to "应用接收目录"
        }
        val target = mediaTarget(name)
        val dir = Environment.getExternalStoragePublicDirectory(target.relativePath.trimEnd('/'))
        if (!dir.exists()) dir.mkdirs()
        return dir to target.label
    }

    private fun uniqueFile(dir: File, name: String): String {
        if (!File(dir, name).exists()) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (File(dir, "$base ($i)$ext").exists()) i++
        return "$base ($i)$ext"
    }

    private fun sanitizeName(raw: String): String =
        raw.substringAfterLast('/').substringAfterLast('\\')
            .trim()
            .take(180)

    // ------------------------------------------------------- web file manager

    private data class StorageEntry(
        val name: String,
        val path: String,
        val isDir: Boolean,
        val size: Long,
        val mtime: Long,
    )

    private val rootDir: File by lazy {
        runCatching { Environment.getExternalStorageDirectory().canonicalFile }
            .getOrElse { Environment.getExternalStorageDirectory() }
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (kv in raw.split('&')) {
            if (kv.isEmpty()) continue
            runCatching {
                val k = URLDecoder.decode(kv.substringBefore('='), "UTF-8")
                val v = URLDecoder.decode(kv.substringAfter('=', ""), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    private fun readBody(input: InputStream, length: Long): ByteArray? {
        if (length <= 0L || length > 1_048_576L) return null
        val buf = ByteArray(length.toInt())
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) break
            off += n
        }
        return if (off == buf.size) buf else buf.copyOf(off)
    }

    private fun canonicalOf(f: File): String = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)

    /** Resolves a web-supplied path and refuses anything outside shared storage. */
    private fun resolvePath(raw: String?): File {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return rootDir
        val base = if (trimmed.startsWith("/")) File(trimmed) else File(rootDir, trimmed)
        val canonical = runCatching { base.canonicalFile }.getOrElse { File(base.absolutePath) }
        val root = rootDir.path
        if (canonical.path != root && !canonical.path.startsWith("$root/")) {
            error("只能访问手表内部存储")
        }
        return canonical
    }

    private fun mediaUriFor(path: String): Uri? = runCatching {
        val collection = MediaStore.Files.getContentUri("external")
        appContext.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DATA}=?",
            arrayOf(path),
            null,
        )?.use { c ->
            if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null
        }
    }.getOrNull()

    private fun existsAt(path: String): Boolean = File(path).exists() || mediaUriFor(path) != null

    private fun listEntries(dir: File): List<StorageEntry> {
        val dirPath = canonicalOf(dir)
        val prefix = dirPath.trimEnd('/') + "/"
        val map = LinkedHashMap<String, StorageEntry>()
        runCatching {
            dir.listFiles()?.forEach { f ->
                map[f.name] = StorageEntry(
                    name = f.name,
                    path = f.absolutePath,
                    isDir = f.isDirectory,
                    size = if (f.isDirectory) 0L else f.length(),
                    mtime = f.lastModified(),
                )
            }
        }
        // MediaStore rows visible to this app may include items File API cannot see.
        runCatching {
            appContext.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATA,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                ),
                "${MediaStore.MediaColumns.DATA} LIKE ?",
                arrayOf("$prefix%"),
                null,
            )?.use { c ->
                var guard = 0
                while (c.moveToNext() && guard < 5000) {
                    val data = c.getString(1) ?: continue
                    if (!data.startsWith(prefix)) continue
                    val rest = data.substring(prefix.length)
                    if (rest.isEmpty()) continue
                    guard++
                    val slash = rest.indexOf('/')
                    if (slash >= 0) {
                        val folder = rest.substring(0, slash)
                        if (folder.isNotEmpty() && !map.containsKey(folder)) {
                            map[folder] = StorageEntry(folder, "$prefix$folder", true, 0L, 0L)
                        }
                    } else if (!map.containsKey(rest)) {
                        map[rest] = StorageEntry(
                            name = rest,
                            path = data,
                            isDir = false,
                            size = if (c.isNull(2)) 0L else c.getLong(2),
                            mtime = if (c.isNull(3)) 0L else c.getLong(3) * 1000L,
                        )
                    }
                }
            }
        }
        return map.values.sortedWith(compareBy<StorageEntry> { !it.isDir }.thenBy { it.name.lowercase() })
    }

    private fun serveList(out: OutputStream, rawPath: String?) {
        try {
            val dir = resolvePath(rawPath)
            if (!dir.exists() || !dir.isDirectory) error("目录不存在")
            val entries = listEntries(dir)
            val arr = JSONArray()
            for (e in entries) {
                arr.put(
                    JSONObject()
                        .put("name", e.name)
                        .put("path", e.path)
                        .put("dir", e.isDir)
                        .put("size", e.size)
                        .put("mtime", e.mtime)
                )
            }
            val dirPath = canonicalOf(dir)
            val parent = if (dirPath == rootDir.path) JSONObject.NULL else dir.parentFile?.absolutePath ?: JSONObject.NULL
            val json = JSONObject()
                .put("ok", true)
                .put("root", rootDir.path)
                .put("path", dirPath)
                .put("parent", parent)
                .put("entries", arr)
            sendJson(out, 200, json)
        } catch (e: Exception) {
            sendError(out, 400, e.message ?: "读取目录失败")
        }
    }

    private fun openForRead(f: File): Pair<InputStream, Long> {
        if (f.exists() && f.isFile && f.canRead()) {
            return FileInputStream(f) to f.length()
        }
        val uri = mediaUriFor(canonicalOf(f)) ?: error("文件不存在或无权读取")
        val resolver = appContext.contentResolver
        val size = runCatching {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        val stream = resolver.openInputStream(uri) ?: error("无法打开文件")
        return stream to size
    }

    private fun serveFile(out: OutputStream, params: Map<String, String>) {
        try {
            val f = resolvePath(params["path"])
            if (!f.exists() && mediaUriFor(canonicalOf(f)) == null) error("文件不存在")
            if (f.isDirectory) error("不能直接下载文件夹")
            val (stream, size) = openForRead(f)
            val mime = mimeOf(f.name)
            val inline = mime.startsWith("image/") || mime.startsWith("video/") ||
                mime.startsWith("audio/") || mime.startsWith("text/") || mime == "application/pdf"
            val attachment = params["download"] == "1" || !inline
            val asciiName = f.name.map { ch -> if (ch.code in 32..126 && ch != '"' && ch != '\\') ch else '_' }.joinToString("")
            val encodedName = URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
            val head = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: ").append(mime).append("\r\n")
                if (size >= 0L) append("Content-Length: ").append(size).append("\r\n")
                append("Content-Disposition: ").append(if (attachment) "attachment" else "inline")
                append("; filename=\"").append(asciiName).append("\"; filename*=UTF-8''").append(encodedName).append("\r\n")
                append("Cache-Control: no-store\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(head.toByteArray(StandardCharsets.UTF_8))
            stream.use { ins ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = runCatching { ins.read(buf) }.getOrNull() ?: break
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
            }
            out.flush()
        } catch (e: Exception) {
            runCatching { sendError(out, 404, e.message ?: "读取文件失败") }
        }
    }

    private fun handleOp(out: OutputStream, body: ByteArray) {
        try {
            val json = JSONObject(String(body, StandardCharsets.UTF_8))
            val action = json.optString("action")
            val paths = mutableListOf<String>()
            json.optJSONArray("paths")?.let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { paths += it }
            }
            val dest = json.optString("dest")
            val results = JSONArray()
            var allOk = true
            fun finish(ok: Boolean, src: String, dst: String, message: String) {
                if (!ok) allOk = false
                results.put(JSONObject().put("ok", ok).put("src", src).put("dst", dst).put("message", message))
            }
            when (action) {
                "mkdir" -> {
                    val raw = paths.firstOrNull() ?: dest
                    try {
                        val dir = resolvePath(raw)
                        if (dir.exists()) error("文件夹已存在")
                        if (!dir.mkdirs() && !dir.isDirectory) error("无法创建文件夹：可能无权限")
                        finish(true, "", dir.absolutePath, "已创建 ${dir.name}")
                    } catch (e: Exception) {
                        finish(false, raw, "", e.message ?: "创建失败")
                    }
                }
                "delete" -> for (p in paths) {
                    try {
                        val dst = deletePath(p)
                        finish(true, p, dst, "已删除")
                    } catch (e: Exception) {
                        finish(false, p, "", e.message ?: "删除失败")
                    }
                }
                "copy" -> for (p in paths) {
                    try {
                        val dst = copyEntry(p, dest)
                        finish(true, p, dst, "已复制")
                    } catch (e: Exception) {
                        finish(false, p, "", e.message ?: "复制失败")
                    }
                }
                "move" -> for (p in paths) {
                    try {
                        val dst = moveEntry(p, dest)
                        finish(true, p, dst, "已移动")
                    } catch (e: Exception) {
                        finish(false, p, "", e.message ?: "移动失败")
                    }
                }
                else -> error("未知操作：$action")
            }
            sendJson(out, 200, JSONObject().put("ok", allOk).put("results", results))
        } catch (e: Exception) {
            sendError(out, 400, e.message ?: "操作失败")
        }
    }

    private fun deleteMediaRows(f: File): Int =
        deleteMediaRowsAt(canonicalOf(f), f.exists() && f.isDirectory)

    /**
     * Removes MediaStore rows under [path]. On Android 10+ MediaProvider owns the files:
     * deleting a row also removes the underlying file, so only call this after a copy or rename.
     */
    private fun deleteMediaRowsAt(path: String, isDir: Boolean): Int = runCatching {
        val resolver = appContext.contentResolver
        val collection = MediaStore.Files.getContentUri("external")
        if (isDir) {
            val prefix = path.trimEnd('/') + "/"
            resolver.delete(collection, "${MediaStore.MediaColumns.DATA} LIKE ? OR ${MediaStore.MediaColumns.DATA}=?", arrayOf("$prefix%", path))
        } else {
            resolver.delete(collection, "${MediaStore.MediaColumns.DATA}=?", arrayOf(path))
        }
    }.getOrDefault(0)

    private fun deleteTree(f: File): Boolean {
        if (f.isDirectory) {
            runCatching { f.listFiles()?.forEach { deleteTree(it) } }
        }
        return !f.exists() || f.delete()
    }

    private fun deletePath(raw: String): String {
        val f = resolvePath(raw)
        if (canonicalOf(f) == rootDir.path) error("不能删除根目录")
        val existedInFile = f.exists()
        val removedMedia = deleteMediaRows(f)
        if (existedInFile) {
            if (!deleteTree(f)) {
                // Directory entries might remain only in MediaStore; verify.
                if (f.exists()) error("删除失败：可能无权限")
            }
        } else if (removedMedia == 0) {
            error("文件不存在")
        }
        return ""
    }

    private fun collectionFor(relDir: String, mime: String): Uri? {
        val d = relDir.uppercase()
        return when {
            d.startsWith("DOWNLOAD/") -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            mime.startsWith("image/") && (d.startsWith("PICTURES/") || d.startsWith("DCIM/")) ->
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            mime.startsWith("video/") && (d.startsWith("MOVIES/") || d.startsWith("DCIM/") || d.startsWith("PICTURES/")) ->
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            mime.startsWith("audio/") && (d.startsWith("MUSIC/") || d.startsWith("AUDIO/") || d.startsWith("RECORDINGS/")) ->
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            else -> null
        }
    }

    /** Writes [input] into [target] (a new file), preferring MediaStore for public folders. */
    private fun writeNewFile(target: File, input: InputStream) {
        val resolver = appContext.contentResolver
        val mime = mimeOf(target.name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rel = canonicalOf(target).removePrefix(rootDir.path + "/")
            val relDir = rel.substringBeforeLast('/', "") .let { if (it.isEmpty()) "" else "$it/" }
            val collection = collectionFor(relDir, mime)
            if (collection != null) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, target.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = runCatching { resolver.insert(collection, values) }.getOrNull()
                if (uri != null) {
                    val write = runCatching {
                        val os = resolver.openOutputStream(uri, "w") ?: error("无法打开输出流")
                        os.use { input.copyTo(it, 64 * 1024) }
                        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                    }
                    if (write.isSuccess) return
                    runCatching { resolver.delete(uri, null, null) }
                    throw write.exceptionOrNull() ?: IllegalStateException("写入失败")
                }
            }
        }
        // Direct write: works on Android 9 and for app-owned folders.
        target.parentFile?.let { if (!it.exists() && !it.mkdirs()) error("无法创建目录：${it.name}") }
        val ok = runCatching {
            FileOutputStream(target).use { input.copyTo(it, 64 * 1024) }
        }
        if (ok.isFailure) {
            runCatching { if (target.exists()) target.delete() }
            error("无法写入该目录：分区存储下 Download 可存任意文件，Pictures / Movies / Music 仅支持对应的图片 / 视频 / 音频")
        }
        MediaScannerConnection.scanFile(appContext, arrayOf(target.absolutePath), arrayOf(mime), null)
    }

    private fun copyFileTo(src: File, target: File) {
        val (input, _) = openForRead(src)
        input.use { writeNewFile(target, it) }
    }

    private fun copyDirTo(src: File, target: File) {
        if (!target.exists() && !target.mkdirs() && !target.isDirectory) {
            error("无法创建目录：${target.name}")
        }
        val children = src.listFiles()
        if (children == null) {
            if (!src.exists()) error("源文件夹不存在或无权读取")
            return
        }
        for (child in children) {
            val dst = File(target, child.name)
            if (child.isDirectory) copyDirTo(child, dst) else copyFileTo(child, dst)
        }
    }

    private fun uniqueTarget(destDir: File, name: String, isDir: Boolean): File {
        if (!existsAt(File(destDir, name).absolutePath)) return File(destDir, name)
        val dot = name.lastIndexOf('.')
        val base = if (isDir || dot <= 0) name else name.substring(0, dot)
        val ext = if (isDir || dot <= 0) "" else name.substring(dot)
        var i = 1
        while (i < 500) {
            val candidate = File(destDir, "$base ($i)$ext")
            if (!existsAt(candidate.absolutePath)) return candidate
            i++
        }
        error("目标目录中同名文件过多")
    }

    private fun copyEntry(srcRaw: String, destRaw: String): String {
        val src = resolvePath(srcRaw)
        if (destRaw.isBlank()) error("缺少目标目录")
        val destDir = resolvePath(destRaw)
        if (!destDir.exists()) {
            if (!destDir.mkdirs() && !destDir.isDirectory) error("目标目录不存在且无法创建：$destRaw")
        } else if (!destDir.isDirectory) {
            error("目标不是文件夹")
        }
        if (!src.exists() && mediaUriFor(canonicalOf(src)) == null) error("源文件不存在")
        if (src.isDirectory) {
            val srcPath = canonicalOf(src)
            val destPath = canonicalOf(destDir)
            if (destPath == srcPath || destPath.startsWith("$srcPath/")) error("不能复制到自身或子目录")
            val target = uniqueTarget(destDir, src.name, true)
            try {
                copyDirTo(src, target)
            } catch (e: Exception) {
                runCatching { deleteTree(target) }
                throw e
            }
            return target.absolutePath
        }
        val target = uniqueTarget(destDir, src.name, false)
        copyFileTo(src, target)
        return target.absolutePath
    }

    private fun rescanTree(f: File) {
        if (!f.exists()) return
        val files = mutableListOf<String>()
        fun walk(node: File) {
            if (files.size >= 300) return
            if (node.isDirectory) node.listFiles()?.forEach { walk(it) }
            else files += node.absolutePath
        }
        runCatching { walk(f) }
        if (files.isNotEmpty()) {
            runCatching { MediaScannerConnection.scanFile(appContext, files.toTypedArray(), null, null) }
        }
    }

    private fun moveEntry(srcRaw: String, destRaw: String): String {
        val src = resolvePath(srcRaw)
        if (destRaw.isBlank()) error("缺少目标目录")
        val destDir = resolvePath(destRaw)
        if (!destDir.exists()) {
            if (!destDir.mkdirs() && !destDir.isDirectory) error("目标目录不存在且无法创建：$destRaw")
        } else if (!destDir.isDirectory) {
            error("目标不是文件夹")
        }
        if (!src.exists()) error("源文件不存在")
        val srcPath = canonicalOf(src)
        val destPath = canonicalOf(destDir)
        if (src.isDirectory && (destPath == srcPath || destPath.startsWith("$srcPath/"))) {
            error("不能移动到自身或子目录")
        }
        val srcWasDir = src.isDirectory
        val target = uniqueTarget(destDir, src.name, srcWasDir)
        if (canonicalOf(target) == srcPath) error("源和目标相同")
        if (src.parentFile?.let { canonicalOf(it) } == destPath) error("文件已在目标目录中")

        // Rename first: deleting the MediaStore row first would make MediaProvider remove the file itself.
        val renamed = runCatching { src.renameTo(target) }.getOrDefault(false)
        if (renamed) {
            runCatching { rescanTree(target) }
            runCatching { deleteMediaRowsAt(srcPath, srcWasDir) }
            return canonicalOf(target)
        }
        // Scoped storage can block rename across folders: fall back to copy + delete.
        val copied = copyEntry(srcRaw, destRaw)
        try {
            deletePath(srcRaw)
        } catch (_: Exception) {
            // The copy already succeeded; surface a partial warning via destination.
        }
        return copied
    }

    private fun sendJson(out: OutputStream, code: Int, body: JSONObject) {
        val reason = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            404 -> "Not Found"
            500 -> "Internal Server Error"
            else -> "Error"
        }
        val bytes = body.toString().toByteArray(StandardCharsets.UTF_8)
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        runCatching {
            out.write(head.toByteArray())
            out.write(bytes)
            out.flush()
        }
    }

    private fun sendError(out: OutputStream, code: Int, message: String) {
        sendJson(out, code, JSONObject().put("ok", false).put("message", message))
    }

    // ------------------------------------------------------------- responses

    private fun respondJson(
        out: OutputStream,
        code: Int,
        ok: Boolean,
        name: String = "",
        saved: String = "",
        path: String = "",
        size: Long = 0L,
        message: String = "",
    ) {
        val reason = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            411 -> "Length Required"
            else -> "Error"
        }
        val json = buildString {
            append("{\"ok\":").append(ok)
            append(",\"name\":\"").append(esc(name)).append('"')
            append(",\"saved\":\"").append(esc(saved)).append('"')
            append(",\"path\":\"").append(esc(path)).append('"')
            append(",\"size\":").append(size)
            append(",\"message\":\"").append(esc(message)).append('"')
            append('}')
        }
        val body = json.toByteArray(StandardCharsets.UTF_8)
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        runCatching {
            out.write(head.toByteArray())
            out.write(body)
            out.flush()
        }
    }

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        val b = ByteArray(1)
        while (input.read(b) != -1) {
            if (b[0] == '\n'.code.toByte()) {
                if (sb.isNotEmpty() && sb.last() == '\r') sb.deleteCharAt(sb.length - 1)
                return sb.toString()
            }
            sb.append(b[0].toInt().toChar())
            if (sb.length > 8192) return null
        }
        return if (sb.isEmpty()) null else sb.toString()
    }

    private fun localIp(): String? {
        try {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val ip = wm?.connectionInfo?.ipAddress ?: 0
            if (ip != 0) {
                val a = ip and 0xFF
                val b = (ip shr 8) and 0xFF
                val c = (ip shr 16) and 0xFF
                val d = (ip shr 24) and 0xFF
                if (a != 0 && a != 127) return "$a.$b.$c.$d"
            }
        } catch (_: Exception) {}
        return NetworkInterface.getNetworkInterfaces()?.toList()
            ?.flatMap { it.inetAddresses.toList() }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
    }

    companion object {
        @Volatile
        private var instance: TransferServer? = null

        fun get(context: Context): TransferServer = instance ?: synchronized(this) {
            instance ?: TransferServer(context.applicationContext).also { instance = it }
        }

        private val PAGE = """
<!doctype html>
<html lang="zh">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Explorer Pro · 手表文件管理</title>
<style>
*{box-sizing:border-box}
body{font-family:system-ui,-apple-system,"PingFang SC","Microsoft YaHei",sans-serif;background:#0f1115;color:#f2f5f7;margin:0;padding:20px 14px 48px;-webkit-tap-highlight-color:transparent}
.wrap{max-width:480px;margin:0 auto}
h1{font-size:22px;color:#4fe3c1;margin:0 0 4px;text-align:center}
.lead{color:#8d9aae;font-size:13px;text-align:center;margin:0 0 14px}
.card{background:#141920;border:1px solid #222b36;border-radius:16px;padding:14px;margin-top:14px}
.ct{font-size:15px;font-weight:700;color:#e9f1f4}
.tip{font-size:12px;color:#7d8b9e;line-height:1.6;margin:6px 0 10px}
.pick{display:block;background:#1b2028;border:1px solid #4fe3c1;color:#4fe3c1;padding:13px;border-radius:12px;margin:0;font-weight:600;text-align:center;cursor:pointer;font-size:14px}
.pick:active{transform:scale(.99)}
.pick input{display:none}
#uploads{display:flex;flex-direction:column;gap:8px;margin-top:10px}
.item{background:#171c24;border:1px solid #242c38;border-radius:12px;padding:10px 12px}
.item.ok{border-color:#4fe3c1}
.item.err{border-color:#ff6b6b}
.row{display:flex;justify-content:space-between;gap:10px;font-size:13px;margin-bottom:6px}
.fname{overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-weight:600}
.pct{color:#4fe3c1;flex:none;font-variant-numeric:tabular-nums}
.bar{height:7px;border-radius:4px;background:#26303c;overflow:hidden;margin-bottom:6px}
.bar i{display:block;height:100%;width:0;border-radius:4px;background:linear-gradient(90deg,#2bb89b,#4fe3c1);transition:width .15s linear}
.sub{font-size:12px;color:#8d9aae;word-break:break-all}
.item.ok .sub{color:#4fe3c1}
.item.err .sub{color:#ff8a8a}
.head{display:flex;align-items:center;justify-content:space-between;gap:10px}
.btn{appearance:none;background:#1d2530;border:1px solid #2d3a49;color:#dbe7ee;border-radius:10px;padding:8px 10px;font-size:13px;font-weight:600;cursor:pointer;white-space:nowrap}
.btn:active{transform:scale(.97)}
.btn:disabled{opacity:.38;cursor:default}
.btn.primary{background:#1f6f5f;border-color:#4fe3c1;color:#eafff9}
.btn.danger{background:#3a1d22;border-color:#8a3a45;color:#ffb3b8}
.btn.ghost{background:transparent}
.pathbar{display:flex;align-items:center;gap:8px;margin:12px 0 8px;font-size:12px;color:#9fb0c2;background:#10151b;border:1px solid #1f2833;border-radius:10px;padding:6px 8px}
#pathLabel{overflow:hidden;text-overflow:ellipsis;white-space:nowrap;flex:1;color:#cfdbe6}
.ops{display:flex;flex-wrap:wrap;align-items:center;gap:6px;margin-bottom:4px}
.selall{display:flex;align-items:center;gap:5px;font-size:12px;color:#9fb0c2;padding:0 4px;cursor:pointer}
.selall input{width:16px;height:16px;accent-color:#4fe3c1}
#files{margin-top:8px;display:flex;flex-direction:column;gap:6px}
.frow{display:flex;align-items:center;gap:9px;background:#171c24;border:1px solid #232c37;border-radius:11px;padding:9px 10px;cursor:pointer}
.frow.on{border-color:#4fe3c1;background:#18262a}
.frow .cb{width:17px;height:17px;flex:none;accent-color:#4fe3c1;margin:0}
.fic{flex:none;font-size:19px;width:24px;text-align:center}
.finfo{flex:1;min-width:0}
.finfo .fname{font-size:13px;font-weight:600;color:#eef5f8;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.fname.link{color:#8ff0dc}
.fmeta{font-size:11px;color:#7d8b9e;margin-top:2px}
.frow .dl{flex:none;color:#4fe3c1;font-size:12px;text-decoration:none;padding:5px 7px;border:1px solid #2c4a46;border-radius:8px;background:#16211f;white-space:nowrap}
.empty{color:#6f7d90;font-size:13px;text-align:center;padding:22px 0}
.foot{font-size:11px;color:#5f6c7d;text-align:center;margin-top:16px;line-height:1.6}
.toast{position:fixed;left:50%;bottom:18px;transform:translateX(-50%) translateY(16px);max-width:90vw;background:#1f6f5f;color:#f0fffb;padding:9px 14px;border-radius:20px;font-size:13px;opacity:0;pointer-events:none;transition:.2s;z-index:60;box-shadow:0 6px 20px rgba(0,0,0,.4)}
.toast.show{opacity:1;transform:translateX(-50%)}
.toast.err{background:#6a2630;color:#ffe3e5}
.modal{position:fixed;inset:0;background:rgba(0,0,0,.62);display:none;align-items:flex-end;justify-content:center;z-index:50;padding:14px}
.modal.show{display:flex}
.sheet{background:#161c24;border:1px solid #2a3542;border-radius:18px;padding:16px;width:100%;max-width:480px}
.input{width:100%;margin:12px 0 10px;background:#0f141a;border:1px solid #2c3948;border-radius:10px;color:#eef5f8;padding:11px 12px;font-size:16px;outline:none}
.input:focus{border-color:#4fe3c1}
.chips{display:flex;flex-wrap:wrap;gap:6px;margin-bottom:12px}
.chips.hide{display:none}
.chip{background:#1d2530;border:1px solid #2d3a49;color:#b9c8d6;border-radius:16px;padding:6px 11px;font-size:12px;cursor:pointer}
.chip:active{background:#243040}
.acts{display:flex;justify-content:flex-end;gap:8px}
</style>
<div class="wrap">
  <h1>Explorer Pro</h1>
  <p class="lead">手机浏览器直接管理手表文件 · 同一 Wi-Fi 局域网</p>

  <section class="card">
    <div class="ct">上传到手表</div>
    <p class="tip">保存位置：{{DIR}}；可多选，实时进度</p>
    <label class="pick" id="pickLabel">选择文件（可多选）<input id="f" type="file" multiple onchange="sendAll(this.files)"></label>
    <div id="uploads"></div>
  </section>

  <section class="card">
    <div class="head">
      <div class="ct">手表文件</div>
      <button class="btn ghost" onclick="reload()">刷新</button>
    </div>
    <div class="pathbar">
      <button class="btn ghost" id="up" onclick="goUp()">↑ 上级</button>
      <span id="pathLabel">加载中…</span>
    </div>
    <div class="ops">
      <label class="selall"><input type="checkbox" id="all" onchange="toggleAll(this.checked)">全选</label>
      <button class="btn" id="copyBtn" onclick="askDest('copy')">复制到</button>
      <button class="btn" id="moveBtn" onclick="askDest('move')">移动到</button>
      <button class="btn" onclick="newFolder()">新建文件夹</button>
      <button class="btn danger" id="delBtn" onclick="onDelete()">删除</button>
    </div>
    <div id="files"></div>
  </section>

  <p class="foot">所有操作仅在本地 Wi-Fi 内进行，请勿在不可信网络中开启服务。</p>
</div>

<div id="modal" class="modal">
  <div class="sheet">
    <div class="ct" id="mTitle">复制到…</div>
    <input id="mDest" class="input" placeholder="目标目录，如 Download、Pictures/相册（根目录填 .）" autocomplete="off" spellcheck="false">
    <div class="chips" id="mChips">
      <button class="chip" onclick="setDest('Download')">下载</button>
      <button class="chip" onclick="setDest('Pictures')">图片</button>
      <button class="chip" onclick="setDest('Movies')">视频</button>
      <button class="chip" onclick="setDest('Music')">音乐</button>
      <button class="chip" onclick="setDest(curRel()||'.')">当前目录</button>
    </div>
    <div class="acts">
      <button class="btn ghost" onclick="closeModal()">取消</button>
      <button class="btn primary" id="mOk">确定</button>
    </div>
  </div>
</div>

<script>
function Q(id){return document.getElementById(id)}
function enc(s){return encodeURIComponent(s)}
function fmt(n){if(n<1024)return n+' B';if(n<1048576)return (n/1024).toFixed(1)+' KB';if(n<1073741824)return (n/1048576).toFixed(1)+' MB';return (n/1073741824).toFixed(2)+' GB';}
function pad(n){return n<10?'0'+n:''+n}
function fmtTime(ms){if(!ms)return '';var d=new Date(ms);return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate())+' '+pad(d.getHours())+':'+pad(d.getMinutes());}
function toast(msg,err){var t=Q('toastEl');if(!t){t=document.createElement('div');t.id='toastEl';t.className='toast';document.body.appendChild(t);}t.textContent=msg;t.className='toast show'+(err?' err':'');clearTimeout(t._t);t._t=setTimeout(function(){t.className='toast'},3800);}

/* ---------------- upload ---------------- */
var busy=false;
async function sendAll(files){
  if(busy||!files||!files.length)return;
  busy=true;
  var label=Q('pickLabel');label.style.display='none';
  var list=Q('uploads');
  for(const file of files){
    var item=document.createElement('div');item.className='item';
    item.innerHTML='<div class="row"><span class="fname"></span><span class="pct">0%</span></div><div class="bar"><i></i></div><div class="sub">准备发送…</div>';
    item.querySelector('.fname').textContent=file.name;
    list.appendChild(item);
    var bar=item.querySelector('.bar i'),pct=item.querySelector('.pct'),sub=item.querySelector('.sub');
    var t0=performance.now();
    try{
      var res=await new Promise(function(resolve,reject){
        var xhr=new XMLHttpRequest();
        xhr.open('POST','/upload?name='+enc(file.name));
        xhr.upload.onprogress=function(e){
          var total=e.lengthComputable?e.total:file.size;
          if(!total)return;
          var p=Math.max(0,Math.min(100,Math.round(e.loaded/total*100)));
          bar.style.width=p+'%';pct.textContent=p+'%';
          var sec=Math.max(0.2,(performance.now()-t0)/1000);
          sub.textContent=fmt(e.loaded)+' / '+fmt(total)+' · '+(e.loaded/1048576/sec).toFixed(2)+' MB/s';
        };
        xhr.onload=function(){
          try{resolve(JSON.parse(xhr.responseText));}
          catch(_){resolve({ok:xhr.status===200,message:'HTTP '+xhr.status});}
        };
        xhr.onerror=function(){reject(new Error('网络连接失败，请确认同一 Wi-Fi'));};
        xhr.ontimeout=function(){reject(new Error('请求超时'));};
        xhr.send(file);
      });
      if(res&&res.ok){
        bar.style.width='100%';pct.textContent='100%';
        item.className='item ok';
        sub.textContent='✓ 已保存到「'+res.saved+'」'+(res.name&&res.name!==file.name?'（重名已改为 '+res.name+'）':'');
      }else{
        item.className='item err';
        sub.textContent='发送失败：'+((res&&res.message)||'未知错误');
      }
    }catch(err){
      item.className='item err';
      sub.textContent='发送失败：'+(err&&err.message?err.message:'未知错误');
    }
  }
  busy=false;
  label.style.display='block';
  Q('f').value='';
  reload();
}

/* ---------------- file manager ---------------- */
var root='',cur='',curData=null,shown=[];
var selected={};
var delArmed=false,delTimer=null;
var modalMode='dest',pendingAction='copy';

function trimSlash(p){while(p.length>1&&p.endsWith('/'))p=p.slice(0,-1);return p}
function rel(p){return p===root?'':trimSlash(p.slice(root.length+1))}
function curRel(){return rel(cur)}
function joinCur(name){return trimSlash(cur)+'/'+name}
function selectedPaths(){return Object.keys(selected)}

function apiList(path){
  return fetch('/api/list?path='+enc(path||'')).then(function(r){return r.json()}).then(function(j){
    if(!j.ok)throw new Error(j.message||'读取失败');
    root=j.root;cur=j.path;curData=j;
    selected={};delArmed=false;
    Q('pathLabel').textContent=j.path===j.root?'内部存储':'内部存储 / '+rel(j.path).split('/').join(' / ');
    Q('up').disabled=!j.parent || j.path===j.root;
    renderEntries(j.entries||[]);
  });
}
function reload(){return apiList(cur).catch(function(e){toast(e.message,true)})}
function goUp(){if(curData&&curData.parent&&cur!==root){apiList(curData.parent).catch(function(e){toast(e.message,true)})}}

function iconOf(e){
  if(e.dir)return '📁';
  var ext=(e.name.split('.').pop()||'').toLowerCase();
  if(['png','jpg','jpeg','gif','webp','bmp','heic'].indexOf(ext)>=0)return '🖼️';
  if(['mp4','mkv','mov','avi','webm','3gp'].indexOf(ext)>=0)return '🎬';
  if(['mp3','wav','flac','m4a','ogg','aac'].indexOf(ext)>=0)return '🎵';
  if(ext==='apk')return '📦';
  if(['txt','md','json','xml','csv','log','pdf','doc','docx','xls','xlsx'].indexOf(ext)>=0)return '📄';
  return '📎';
}

function renderEntries(list){
  shown=list;
  var box=Q('files');box.innerHTML='';
  Q('all').checked=false;
  if(!list.length){
    var d=document.createElement('div');d.className='empty';d.textContent='这个文件夹是空的';box.appendChild(d);
    syncUI();return;
  }
  list.forEach(function(e){
    var row=document.createElement('div');row.className='frow';
    var cb=document.createElement('input');cb.type='checkbox';cb.className='cb';
    cb.addEventListener('change',function(){
      if(cb.checked)selected[e.path]=true;else delete selected[e.path];
      row.classList.toggle('on',cb.checked);
      syncUI();
    });
    cb.addEventListener('click',function(ev){ev.stopPropagation()});
    var ic=document.createElement('span');ic.className='fic';ic.textContent=iconOf(e);
    var info=document.createElement('div');info.className='finfo';
    var nm=document.createElement('div');nm.className='fname';nm.textContent=e.name;
    var meta=document.createElement('div');meta.className='fmeta';
    meta.textContent=e.dir?'文件夹':fmt(e.size)+(e.mtime?' · '+fmtTime(e.mtime):'');
    info.appendChild(nm);info.appendChild(meta);
    row.appendChild(cb);row.appendChild(ic);row.appendChild(info);
    if(e.dir){
      nm.classList.add('link');
      row.addEventListener('click',function(ev){
        if(ev.target===cb)return;
        apiList(e.path).catch(function(err){toast(err.message,true)});
      });
    }else{
      var open=document.createElement('a');open.className='dl';open.textContent='查看';
      open.href='/api/file?path='+enc(e.path);open.target='_blank';open.rel='noopener';
      open.addEventListener('click',function(ev){ev.stopPropagation()});
      var dl=document.createElement('a');dl.className='dl';dl.textContent='↓';dl.title='下载';
      dl.href='/api/file?path='+enc(e.path)+'&download=1';
      dl.addEventListener('click',function(ev){ev.stopPropagation()});
      row.appendChild(open);row.appendChild(dl);
    }
    box.appendChild(row);
  });
  syncUI();
}

function syncUI(){
  var n=selectedPaths().length;
  Q('copyBtn').disabled=n===0;
  Q('moveBtn').disabled=n===0;
  Q('delBtn').disabled=n===0&&!delArmed;
  Q('delBtn').textContent=delArmed?('确认删除 '+n+' 项'):'删除';
  var total=shown.length,cnt=0;
  shown.forEach(function(e){if(selected[e.path])cnt++});
  Q('all').checked=total>0&&cnt===total;
  Q('all').indeterminate=cnt>0&&cnt<total;
}

function toggleAll(on){
  selected={};
  var cbs=document.querySelectorAll('#files .frow .cb');
  for(var i=0;i<cbs.length&&i<shown.length;i++){
    cbs[i].checked=on;
    cbs[i].parentNode.classList.toggle('on',on);
    if(on)selected[shown[i].path]=true;
  }
  syncUI();
}

function onDelete(){
  var n=selectedPaths().length;
  if(!n)return;
  if(!delArmed){
    delArmed=true;syncUI();
    clearTimeout(delTimer);
    delTimer=setTimeout(function(){delArmed=false;syncUI()},4000);
    return;
  }
  clearTimeout(delTimer);delArmed=false;
  var paths=selectedPaths();
  runOp({action:'delete',paths:paths},'已删除 '+paths.length+' 项');
}

function runOp(payload,okMsg){
  toast('处理中…');
  return fetch('/api/op',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload)})
    .then(function(r){return r.json()})
    .then(function(j){
      if(!j.results||!j.results.length)throw new Error(j.message||'操作失败');
      var bad=j.results.filter(function(x){return !x.ok});
      if(bad.length){
        var b=bad[0],nm=(b.src||'').split('/').pop();
        toast(bad.length+' 项失败：'+(nm?nm+' ':'')+(b.message||'未知错误'),true);
      }else{
        toast(okMsg);
      }
      return reload();
    }).catch(function(e){toast(e.message||'操作失败',true)});
}

function openModal(mode){
  modalMode=mode;
  Q('mChips').classList.toggle('hide',mode!=='dest');
  if(mode==='dest'){
    Q('mDest').placeholder='目标目录，如 Download 或 Pictures/相册';
    Q('mDest').value=localStorage.getItem('lastDest')||'Download';
  }else{
    Q('mDest').placeholder='文件夹名称';
    Q('mDest').value='新建文件夹';
  }
  Q('modal').classList.add('show');
  setTimeout(function(){Q('mDest').focus();Q('mDest').select()},60);
}
function askDest(action){
  if(!selectedPaths().length){toast('请先勾选文件或文件夹',true);return;}
  pendingAction=action;
  Q('mTitle').textContent=action==='copy'?'复制到…':'移动到…';
  openModal('dest');
}
function newFolder(){
  Q('mTitle').textContent='新建文件夹';
  openModal('folder');
}
function setDest(v){Q('mDest').value=v;}
function closeModal(){Q('modal').classList.remove('show');}

Q('mOk').addEventListener('click',function(){
  var v=Q('mDest').value.trim();
  if(!v){toast('请输入内容',true);return;}
  if(modalMode==='folder'){
    if(/[\/\\]/.test(v)){toast('文件夹名称不能包含斜杠',true);return;}
    closeModal();
    runOp({action:'mkdir',paths:[joinCur(v)]},'已创建文件夹 '+v);
    return;
  }
  localStorage.setItem('lastDest',v);
  closeModal();
  var paths=selectedPaths();
  var act=pendingAction;
  runOp({action:act,paths:paths,dest:v},(act==='copy'?'已复制 ':'已移动 ')+paths.length+' 项到 '+v);
});
Q('mDest').addEventListener('keydown',function(e){if(e.key==='Enter')Q('mOk').click()});
Q('modal').addEventListener('click',function(e){if(e.target===Q('modal'))closeModal()});

reload();
</script>
</html>
""".trimIndent()
    }
}
