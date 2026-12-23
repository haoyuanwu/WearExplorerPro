package com.wearexplorer.pro

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import com.wearexplorer.pro.data.FileRepository
import com.wearexplorer.pro.data.TransferServer
import com.wearexplorer.pro.model.Category
import com.wearexplorer.pro.model.FileEntry
import com.wearexplorer.pro.model.SortMode
import com.wearexplorer.pro.ui.BrowserScreen
import com.wearexplorer.pro.ui.DetailScreen
import com.wearexplorer.pro.ui.HomeScreen
import com.wearexplorer.pro.ui.InputScreen
import com.wearexplorer.pro.ui.PermissionDialog
import com.wearexplorer.pro.ui.PreviewScreen
import com.wearexplorer.pro.ui.SelectTargetScreen
import com.wearexplorer.pro.ui.TransferScreen
import com.wearexplorer.pro.ui.FlatTheme
import com.wearexplorer.pro.ui.categoryTitle
import com.wearexplorer.pro.ui.isMedia

sealed interface Screen {
    data object Home : Screen
    data class Browser(val path: String, val category: Category? = null) : Screen
    data class Detail(val entry: FileEntry) : Screen
    data class Preview(val entry: FileEntry) : Screen
    data object Transfer : Screen
    data class Input(val title: String, val initial: String, val action: InputAction) : Screen
    data class Target(val entry: FileEntry, val move: Boolean) : Screen
    data class ConfirmDelete(val entry: FileEntry) : Screen
}

sealed interface InputAction {
    data class CreateDir(val parent: String) : InputAction
    data class Rename(val entry: FileEntry) : InputAction
}

class MainActivity : ComponentActivity() {

    companion object {
        /** Registered by the active list so the crown can scroll it via ACTION_SCROLL. */
        var crownScroll: ((Float) -> Unit)? = null
        /** Edge swipe-to-go-back, mirroring WatchStats' WristScroll gesture. */
        var onBackRequest: (() -> Unit)? = null
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            val d = event.getAxisValue(MotionEvent.AXIS_SCROLL).takeIf { it != 0f }
                ?: event.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (d != 0f) {
                val px = ViewConfiguration.get(this).scaledVerticalScrollFactor
                crownScroll?.invoke(-d * px)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestStoragePermissions()
        setContent { FlatTheme { App() } }
    }

    private fun requestStoragePermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            perms += listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        } else {
            perms += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /** Some watches (e.g. Xiaomi HyperOS Wear) strip the all-files-access page from Settings. */
    private fun hasAllFilesAccessSettingsPage(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val pkg = Uri.parse("package:$packageName")
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )
        return intents.any { it.resolveActivity(packageManager) != null }
    }

    private fun openAllFilesAccessSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val pkg = Uri.parse("package:$packageName")
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )
        for (intent in candidates) {
            if (runCatching { startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    private fun adbGrantCommand(): String =
        "adb shell appops set\n$packageName\nMANAGE_EXTERNAL_STORAGE allow"

    private fun copyAdbGrantCommand() {
        runCatching {
            getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText("ADB command", "adb shell appops set $packageName MANAGE_EXTERNAL_STORAGE allow"))
        }
        toast("已复制，到电脑终端执行一次即可")
    }

    private fun looksLikePermissionError(message: String): Boolean {
        val m = message.lowercase()
        return m.contains("权限") || m.contains("permission denied") ||
            m.contains("eacces") || m.contains("access denied") || m.contains("operation not permitted")
    }

    private fun openFile(entry: FileEntry) {
        if (entry.extension == "apk") {
            installApk(entry)
        } else {
            toast("暂不支持直接打开该格式")
        }
    }

    private fun installApk(entry: FileEntry) {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("请允许安装未知应用")
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                )
            }.onFailure {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                    )
                }.onFailure { toast("无法打开安装权限设置") }
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", java.io.File(entry.path))
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }.onFailure { toast("无法打开安装包") }
    }

    fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun App() {
        var screen by remember { mutableStateOf<Screen>(Screen.Home) }
        var stack by remember { mutableStateOf(listOf<Screen>()) }
        var sortMode by remember { mutableStateOf(SortMode.NAME) }
        val prefs = remember { getSharedPreferences("wear_explorer", MODE_PRIVATE) }
        var gridView by remember { mutableStateOf(prefs.getBoolean("grid_view", false)) }
        var revision by remember { mutableIntStateOf(0) }
        val server = remember { TransferServer.get(this) }
        var transferStatus by remember { mutableStateOf(server.statusText) }
        DisposableEffect(server) {
            server.listener = { status -> runOnUiThread { transferStatus = status } }
            onDispose { server.listener = null }
        }
        val receivedFiles by server.received.collectAsState()
        val transferProgress by server.progress.collectAsState()

        // Any newly received (or migrated) file should refresh the open category/list.
        LaunchedEffect(receivedFiles) {
            if (receivedFiles.isNotEmpty()) revision++
        }

        fun navigate(target: Screen) {
            stack = stack + screen
            screen = target
        }
        fun back() {
            if (stack.isNotEmpty()) {
                screen = stack.last()
                stack = stack.dropLast(1)
            } else screen = Screen.Home
        }
        fun refresh() { revision++ }

        var permissionIssue by remember { mutableStateOf<String?>(null) }

        /** Only when the OS actually rejects a write do we prompt for all-files access. */
        fun notifyFailure(message: String) {
            if (!hasAllFilesAccess() && looksLikePermissionError(message)) permissionIssue = message
            else toast(message)
        }

        fun openEntry(entry: FileEntry) {
            if (entry.isDir) navigate(Screen.Browser(entry.path))
            else if (isMedia(entry.name) && entry.extension != "apk") navigate(Screen.Preview(entry))
            else navigate(Screen.Detail(entry))
        }

        fun performAction(entry: FileEntry, action: com.wearexplorer.pro.ui.FileAction) {
            when (action) {
                com.wearexplorer.pro.ui.FileAction.OPEN -> openEntry(entry)
                com.wearexplorer.pro.ui.FileAction.RENAME -> navigate(Screen.Input("重命名", entry.name, InputAction.Rename(entry)))
                com.wearexplorer.pro.ui.FileAction.COPY -> navigate(Screen.Target(entry, false))
                com.wearexplorer.pro.ui.FileAction.MOVE -> navigate(Screen.Target(entry, true))
                com.wearexplorer.pro.ui.FileAction.DELETE -> navigate(Screen.ConfirmDelete(entry))
            }
        }

        val backAction = rememberUpdatedState {
            if (stack.isNotEmpty()) back()
            else if (screen != Screen.Home) screen = Screen.Home
            else finish()
        }
        DisposableEffect(Unit) {
            val cb = object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = backAction.value()
            }
            onBackPressedDispatcher.addCallback(cb)
            MainActivity.onBackRequest = {
                if (stack.isNotEmpty() || screen != Screen.Home) backAction.value()
            }
            onDispose {
                cb.remove()
                MainActivity.onBackRequest = null
            }
        }

        when (val s = screen) {
            Screen.Home -> HomeScreen(
                storage = FileRepository.storageInfo(),
                onOpenRoot = { navigate(Screen.Browser(FileRepository.rootPath)) },
                onCategory = { navigate(Screen.Browser(FileRepository.rootPath, it)) },
                onTransfer = {
                    if (!server.isRunning) server.start()
                    transferStatus = server.address()
                    navigate(Screen.Transfer)
                },
            )

            is Screen.Browser -> {
                val entries = remember(s.path, s.category, sortMode, revision) {
                    if (s.category != null) {
                        FileRepository.categoryEntries(this@MainActivity, s.category)
                    } else {
                        FileRepository.listDir(s.path, sortMode)
                    }
                }
                val title = s.category?.let { categoryTitle(it) }
                    ?: if (s.path == FileRepository.rootPath) "内部存储"
                    else s.path.substringAfterLast('/').ifBlank { "内部存储" }
                BrowserScreen(
                    title = title,
                    entries = entries,
                    sortMode = sortMode,
                    canCreateDir = s.category == null,
                    gridView = gridView,
                    onToggleView = {
                        gridView = !gridView
                        prefs.edit().putBoolean("grid_view", gridView).apply()
                    },
                    onBack = { back() },
                    onEntry = { entry -> openEntry(entry) },
                    onFileAction = { entry, action -> performAction(entry, action) },
                    onSort = {
                        val modes = SortMode.entries
                        sortMode = modes[(modes.indexOf(sortMode) + 1) % modes.size]
                    },
                    onCreateDir = {
                        navigate(Screen.Input("新建目录", "", InputAction.CreateDir(s.path)))
                    },
                )
            }

            is Screen.Detail -> DetailScreen(
                entry = s.entry,
                onBack = { back() },
                onOpen = {
                    if (s.entry.isDir) navigate(Screen.Browser(s.entry.path))
                    else if (isMedia(s.entry.name)) navigate(Screen.Preview(s.entry))
                    else openFile(s.entry)
                },
                onRename = {
                    navigate(Screen.Input("重命名", s.entry.name, InputAction.Rename(s.entry)))
                },
                onCopy = { navigate(Screen.Target(s.entry, false)) },
                onMove = { navigate(Screen.Target(s.entry, true)) },
                onDelete = { navigate(Screen.ConfirmDelete(s.entry)) },
            )

            is Screen.Preview -> PreviewScreen(s.entry, onBack = { back() })

            Screen.Transfer -> TransferScreen(
                address = server.address(),
                status = transferStatus,
                running = server.isRunning,
                progress = transferProgress,
                received = receivedFiles,
                onOpenReceived = { entry ->
                    if (entry.extension == "apk") openFile(entry) else openEntry(entry)
                },
                onToggle = {
                    if (server.isRunning) server.stop().also { transferStatus = "已关闭" }
                    else server.start().also { transferStatus = server.address() }
                },
                onBack = { back() },
            )

            is Screen.Input -> InputScreen(
                title = s.title,
                initial = s.initial,
                onBack = { back() },
                onConfirm = { name ->
                    val result = when (val a = s.action) {
                        is InputAction.CreateDir -> FileRepository.createDir(a.parent, name)
                        is InputAction.Rename -> FileRepository.rename(a.entry, name)
                    }
                    result.onSuccess { toast("完成：$name"); refresh(); back() }
                        .onFailure { notifyFailure(it.message ?: "操作失败") }
                },
            )

            is Screen.Target -> {
                val root = FileRepository.rootPath
                val targets = listOf(
                    "内部存储" to root,
                    "下载" to "$root/Download",
                    "音乐" to "$root/Music",
                    "接收目录" to server.receivedDir.absolutePath,
                    "当前父目录" to (java.io.File(s.entry.path).parent ?: root),
                ).distinctBy { it.second }
                SelectTargetScreen(targets, onBack = { back() }) { dest ->
                    val result = if (s.move) FileRepository.move(s.entry, dest) else FileRepository.copy(s.entry, dest)
                    result.onSuccess { toast(if (s.move) "已移动" else "已复制"); refresh(); back(); back() }
                        .onFailure { notifyFailure(it.message ?: "操作失败") }
                }
            }

            is Screen.ConfirmDelete -> com.wearexplorer.pro.ui.ConfirmDeleteScreen(
                name = s.entry.name,
                isDir = s.entry.isDir,
                onCancel = { back() },
                onConfirm = {
                    FileRepository.delete(s.entry)
                        .onSuccess { toast("已删除"); refresh(); back(); back() }
                        .onFailure { notifyFailure(it.message ?: "删除失败") }
                },
            )
        }

        permissionIssue?.let { detail ->
            val page = remember { hasAllFilesAccessSettingsPage() }
            PermissionDialog(
                detail = detail,
                command = if (page) null else adbGrantCommand(),
                onDismiss = { permissionIssue = null },
                onOpenSettings = {
                    permissionIssue = null
                    if (!openAllFilesAccessSettings()) toast("系统设置里没有该页面")
                },
                onCopy = {
                    copyAdbGrantCommand()
                    permissionIssue = null
                },
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}
