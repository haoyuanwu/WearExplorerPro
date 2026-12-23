# Explorer Pro · WearOS 文件管理器

一款为**圆形表盘 Android 手表 / WearOS** 打造的原生文件管理器：Kotlin + Jetpack Compose + Material 3，纯本地运行，**不依赖 Google 服务（GMS / Wear Compose）**，在小米手表等国产安卓手表上也能稳定使用。

> 应用名：Explorer Pro · 包名：`dev.dworks.apps.anexplorer.pro` · 最低 Android 8.0（API 26）· 实测 240×240 圆屏

---

## 为什么做这个

- **避开 GMS 依赖**：官方 `androidx.wear.compose` 的滚动组件会间接引用 `com.google.wear.input`，没有 Google 服务的手表一启动就 `NoClassDefFoundError` 闪退。这里改用标准 Compose `LazyColumn` / `LazyVerticalGrid`，表冠滚动自己实现。
- **把圆屏用满**：四角天然会被裁掉。布局采用「宽卡片 + `CircleShape` 圆形裁切 + 内容内边距保护」——文字和按钮全部落在圆内安全区，卡片背景铺满可用宽度，静止和滚动时上下半圆都能利用起来。
- **为小屏重新设计交互**：表冠滚动、右侧短进度弧、左边缘右滑返回、紧凑列表密度。

---

## 功能特性

### 文件浏览与管理
- **首页**：存储容量卡片（已用百分比 / 可用 / 总量）、内部存储入口、6 大分类入口（下载 / 图片 / 音乐 / 视频 / 文档 / 安装包）、「手机传文件」入口。
- **两种显示方式**：经典列表（紧凑排版：文件夹直接显示 `空` 或 `N 个文件`，文件显示大小）与**三列缩略图网格**，右上角一键切换并自动记住选择。
- **缩略图**：图片用 `BitmapFactory` 采样解码，视频用 `ThumbnailUtils` 取帧，48 张 LruCache + 后台线程加载；文件夹 / 文档 / APK 显示类型图标。
- **排序**：名称 / 大小 ↓ / 大小 ↑ / 修改时间。
- **文件操作**：长按任意文件或文件夹弹出菜单——打开 / 重命名 / 复制 / 移动 / 删除；也可从详情页操作，支持新建目录。
- **文件详情**：完整路径、大小、修改时间。

### 预览与看图
- **图片全屏查看**：点击图片直接进入全屏 —— **左右滑动切换同目录的上一张 / 下一张图片**（相邻图片跟手滑入、回弹动画，顶部显示 `2 / 5` 页码，相邻图后台预加载）；首张图右滑返回列表；双指 1~5× 缩放、放大后拖动、双击 2.5× 切换、放大时单击复位、原尺寸单击退出。
- **音频播放**：mp3 / wav / m4a / ogg 内置播放器，带播放 / 暂停。
- **文本预览**：txt / md / json / xml / csv 等直接看内容。

### 手机传文件 + 网页文件管理（局域网）
- 手表内置一个轻量 HTTP 服务（端口 **8085**），手机与手表连同一 Wi-Fi 后，用手机浏览器打开手表屏幕显示的地址（如 `http://192.168.x.x:8085`），即可**上传文件、浏览并管理手表文件**，不经过云端、不需要登录。
- **网页端直接读取手表文件**：按目录浏览手表内部存储（Download / Pictures / Movies / Music / DCIM 等），点「查看」在浏览器内预览图片 / 视频 / 音频 / 文本 / PDF，点「↓」下载到手机；同时合并 MediaStore 索引，避免分区存储下漏文件。
- **网页端文件操作**：勾选文件或文件夹后可**复制到 / 移动到**指定目录（支持多选、新建目录、同名自动加 ` (1)` 后缀，目标目录不存在会自动创建），也可**新建文件夹**与两步确认**删除**（文件夹递归删除并同步清理媒体库）。
- **权限边界**：所有路径都被限制在内部存储（`/storage/emulated/0`）内，越界路径直接拒绝。
- **双向传输进度**：上传时手机网页端每个文件都有进度条、百分比、已传 / 总量与速度；手表端同步显示「正在接收」卡片（文件名、百分比、实时进度条），大文件也能看清进度。
- **按类型自动入库**：图片 / 视频 / 音频 / 其他文件通过 MediaStore 直接写入公共 `Pictures` / `Movies` / `Music` / `Download` 目录，传完立即可在首页「图片 / 视频 / 音乐 / 下载」分类里找到，不再是应用私有目录；同名文件自动重命名为 `name (1).ext`。
- 传输页直接列出**已接收文件**；点击接收到的 **APK 直接调起系统安装器**（首次会引导开启「允许安装未知应用」），图片 / 音频 / 文本同样可以点击预览。

### 圆屏交互
- **表冠滚动**：Activity 层 `onGenericMotionEvent`（`AXIS_SCROLL` / `AXIS_VSCROLL`）与 Compose `onRotaryScrollEvent` 双通道支持。
- **右侧短进度弧**：50° 极短弧线，亮段随滚动进度推进，不遮挡内容。
- **边缘右滑返回**：从屏幕左侧 30% 区域内向右滑超过 22% 屏宽即返回上一页；首页右滑不会误退出；系统返回键同样生效。
- **全屏裁切 + 内容保护**：列表 / 网格按表盘圆形裁切，上下用 `contentPadding` 留出静止安全区，滚动时内容顺圆弧自然流入流出。
- **大触控目标**：删除确认页居中布局（取消 / 删除两个 46dp 高的大按钮落在圆屏最宽处）；长按菜单改为两列 + 通栏删除的 38dp 高磁贴；详情页、输入页统一使用 `FlatButton` 大按钮，列表小 Chip 与标题栏图标按钮同步放大，避免圆屏边缘按不到。

---

## 兼容性

| 项目 | 说明 |
| --- | --- |
| Android | 8.0（API 26）及以上 |
| 屏幕 | 圆形小屏，240×240 实测 |
| 依赖 | 无 GMS、无 Wear Compose、无 Google 输入库 |

> 实测设备：小米手表（Android 15，240×240 圆形屏，无 Google 服务）。
>
> **分区存储提示**：Android 11+ 上，其他应用写入 `/sdcard/Download` 等目录的非媒体文件（如 APK）可能不会出现在文件列表；推荐用「手机传文件」把 APK 发送到手表（会写入公共目录并登记到媒体库），再在传输页直接点击安装。

---

## 安装

1. 到 [Releases](https://github.com/haoyuanwu/WearExplorerPro/releases/latest) 下载 `ExplorerPro-WearOS.apk`；
2. 或通过电脑安装：
   ```bash
   adb install -r ExplorerPro-WearOS.apk
   ```
3. 应用完全离线可用；首次在手表上点击 APK 安装时，按系统提示打开「允许安装未知应用」开关。

---

## 手机传文件怎么用

1. 手表与手机连接**同一 Wi-Fi**；
2. 手表打开 Explorer Pro →「手机传文件」（进入页面即自动开启服务），屏幕会显示地址，例如 `http://192.168.1.101:8085`；
3. 手机浏览器打开该地址，点击「选择文件」发送，页面和手表上都会显示实时传输进度；
4. 文件会按类型自动保存到手表公共目录，传完后在首页对应分类（图片 / 视频 / 音乐 / 下载）或传输页「已接收文件」里都能找到：
   - 点 **APK** → 调起系统安装器（首次先允许未知来源）；
   - 点 图片 / 音频 / 文本 → 预览；
5. 同一网页下半部分就是**手表文件管理器**：
   - 点文件夹进入，点「↑ 上级」返回；点文件「查看」用浏览器预览，「↓」下载到手机；
   - 勾选文件 / 文件夹 →「复制到」/「移动到」，填目标目录（如 `Download`、`Pictures/相册`，根目录用 `.`），同名自动改名，目标不存在会自动创建；
   - 「新建文件夹」创建目录；「删除」需再点一次「确认删除 N 项」才会执行；
6. 服务用完可在手表传输页点「关闭服务」。

---

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_AUDIO` | Android 13+ 读取图片、视频、音频分类 |
| `READ_EXTERNAL_STORAGE`（≤ API 32）/ `WRITE_EXTERNAL_STORAGE`（≤ API 28） | 旧版本读取存储 |
| `MANAGE_EXTERNAL_STORAGE`（所有文件访问） | Android 11+ 在存储根目录等受限位置新建、重命名、复制、移动、删除文件（非强制门槛，仅系统实际拒绝写入时才需要） |
| `REQUEST_INSTALL_PACKAGES` | 安装 APK |
| `INTERNET` / `ACCESS_WIFI_STATE` | 局域网传文件、获取本机 Wi-Fi IP |
| `POST_NOTIFICATIONS` | 通知 |
| `WAKE_LOCK` | 传输时保持唤醒 |

**关于「所有文件访问」**：应用不做前置校验、首页也不放横幅。所有新建 / 重命名 / 复制 / 移动 / 删除操作直接执行，能写就写（`Download`、`Pictures` 等公共目录无需该权限即可创建和上传）；只有当系统真正拒绝写入时，才在同一处弹出一个紧凑提示框——系统有「所有文件访问」设置页时提供「去设置」按钮，没有该页面时（如小米 HyperOS Wear）直接显示可复制的 ADB 命令：
`adb shell appops set dev.dworks.apps.anexplorer.pro MANAGE_EXTERNAL_STORAGE allow`

所有功能均在本地完成，**不收集、不上传任何数据**。

---

## 构建

环境要求：JDK 17、Android SDK（compileSdk 36）、Gradle 9.5.1、Kotlin 2.4.x + Compose BOM 2026.03。

```bash
# 指向本机 Android SDK（或设置 ANDROID_HOME 环境变量）
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew assembleRelease
```

> 仓库内的 release 构建默认使用本机 debug keystore 签名；正式分发请替换 `app/build.gradle.kts` 里的 `signingConfigs`。

产物：`app/build/outputs/apk/release/app-release.apk`

---

## 项目结构

```
app/src/main/java/com/wearexplorer/pro/
├── MainActivity.kt          # 单 Activity + Compose 页面栈、表冠/返回手势分发、文件操作、APK 安装
├── model/
│   └── FileEntry.kt         # 文件模型、排序/分类枚举、容量格式化
├── data/
│   ├── FileRepository.kt    # 目录读取、分类查询、新建/重命名/复制/移动/删除
│   └── TransferServer.kt    # 内置 HTTP 上传服务（端口 8085）
└── ui/
    ├── Theme.kt             # 扁平深色主题
    ├── Components.kt        # FlatList（圆形裁切/进度弧/表冠/侧滑返回）、FlatCard 等通用组件
    ├── FlatGrid.kt          # 三列缩略图网格与 FileThumbTile
    ├── ThumbLoader.kt       # 缩略图解码与 LruCache
    ├── HomeScreen.kt        # 首页
    ├── BrowserScreen.kt     # 目录/分类浏览（双视图 + 长按菜单）
    ├── DetailScreen.kt      # 文件详情与操作
    ├── PreviewScreen.kt     # 音频播放 / 文本预览（图片转全屏查看）
    ├── FullImageScreen.kt   # 图片全屏查看（左右滑动切换同目录图片、缩放/拖动/手势）
    ├── InputScreen.kt       # 新建目录 / 重命名输入
    ├── TransferScreen.kt    # 手机传文件页（服务开关、状态、已接收文件）
    ├── FileActionSheet.kt   # 长按操作菜单（两列大磁贴）
    └── ConfirmDeleteScreen.kt # 删除确认页（居中 + 大按钮）
```

---

## 已知限制

- 删除为直接删除，无回收站；
- 「手机传文件」为局域网明文 HTTP，**无认证，网页端可浏览、下载、复制、移动、删除手表内部存储文件**，仅建议在可信 Wi-Fi 下短时使用，用完请关闭服务；
- 受 Android 分区存储限制，通过网页向手表写入文件时：`Download` 可存任意文件，`Pictures` / `Movies` / `Music` 只能存对应类型的图片 / 视频 / 音频（向这些目录复制其他类型会提示失败）；复制 / 移动文件夹或大文件时无进度条，完成后列表自动刷新；
- 视频缩略图与音频播放依赖手表的系统解码能力；
- 分区存储限制下，非本应用创建的非媒体文件可能无法在文件浏览中看到（见上方提示，用传输功能可绕过）。

---

## 致谢

- 产品形态与包名沿用 / 参考 [AnExplorer](https://github.com/DWorkS/AnExplorer)（作者 Hari Krishna Dulipudi，Apache-2.0）；界面与交互基于 Jetpack Compose 重新实现。
- 表冠滚动与圆形安全区方案参考了 [WatchStats](https://github.com/haoyuanwu/WatchStats) 的实践。

## License

[Apache License 2.0](LICENSE)
