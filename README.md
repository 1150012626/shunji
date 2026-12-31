# 瞬 · 悬浮速记（Android 1.0.1）

**瞬**是一款独立的本地速记应用：以 **瞬记 1.4.2** 的完整功能为基线，界面改为参照 **声物记** 配色思路的晴空蓝、白色与蓝灰，保留霞鹜文楷正文，并把悬浮球、贴边短条和悬浮速记页接入基于声物记实践的无障碍悬浮层。

- 发布包：[`dist/瞬-1.0.1.apk`](dist/瞬-1.0.1.apk)（20,603,276 字节，SHA-256 `ee821163f0d007b4b190ac0ee555abeb1c4e6ca3ee07a7c75b6f1db6698dd04d`）
- 校验和：[`dist/SHA256SUMS.txt`](dist/SHA256SUMS.txt)
- 新包名：`com.shun.app`，可与旧「瞬记」并存
- 版本：`1.0.1`（versionCode `2`）
- 支持系统：Android 8.0（API 26）– Android 17（compileSdk / targetSdk 36）
- 架构：Kotlin + Jetpack Compose（Material 3），无 Flutter、无账号、无联网
- 字体：正文字体内置霞鹜文楷（LXGW WenKai），界面控件使用系统无衬线字体
- 数据：本机 SQLite + 应用私有附件目录

> 新包名意味着本应用与原「瞬记」是两个独立安装。旧版笔记不会自动搬到「瞬」。如需保留旧版数据，请先不要卸载旧版，并告诉我你需要的迁移方式；旧版 1.5.0 的源码与发布包仍保存在本仓库 Git 历史中。

## 功能

- **速记**：文字与清单两种模式；相册、拍照、粘贴图片；草稿自动保存与恢复；全屏输入；保存时自动整理列表。
- **标签**：工作、生活、感想、其他；可按标签筛选与修改。
- **清单**：每行一项，可勾选、添加、删除、缩进、上下移动、拖拽排序。
- **历史**：搜索、日期范围筛选、标签筛选、多选批量操作。
- **记录详情**：编辑正文/清单、改标签、增删图片、星标、置顶、复制、分享、删除。
- **导出**：导出 TXT、高清长图（自动分页），并写入 `下载/瞬`。
- **分享入口**：接收其他应用的文字、图片分享和划词文本。
- **外观**：浅色、深色、跟随系统；字号调节；晴空蓝/白/蓝灰配色；清爽卡片布局。
- **悬浮窗**：
  - 无障碍悬浮球，点按打开悬浮速记页；可拖动、贴边收缩成短条并自动回弹/展开。
  - 无声通道 + `specialUse` 前台保活；不声明、不申请通知权限，不在通知栏生成常驻通知。
  - 免打扰时隐藏；横屏且正在播放媒体时隐藏；息屏或进入「瞬」/悬浮速记页时自动让开。
  - 悬浮页为底部圆角卡片，蓝灰遮罩；在应用内没有常驻通知，也不需要「显示在其他应用上层」权限。

## 与旧版的关系

旧「瞬记」1.4.2 的业务功能、数据结构和导出格式全部沿用；布局与字体在 1.4.3 起持续精修。本仓库历史中的 1.5.0 曾反复调整旧包的无障碍保活策略，但仍会被部分 vivo 系统回收。**瞬 1.0.0 改为全新的应用标识与代码工程**，不再继承旧包的身份、通知频道或系统授权记录，便于重新授予无障碍权限。

声物记是 Flutter 应用，其 `VolumeKeyAccessibilityService` 通过 FlutterEngine 挂载独立的 `overlayMain` 页面，而且它只在音量键/快捷操作触发时才显示悬浮窗。本项目不直接嵌入 Flutter 引擎，而是把其关键机制移植到原生 Kotlin/Compose：

- `TYPE_ACCESSIBILITY_OVERLAY` 无障碍悬浮窗，无需 `SYSTEM_ALERT_WINDOW`；
- `onServiceConnected()` 中先以 `IMPORTANCE_NONE` 的静默频道调用 `startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)`，提升进程优先级；
- 声明 `typeAllMask`、`flagDefault|flagRequestFilterKeyEvents`、`canRequestFilterKeyEvents`、`canTakeScreenshot` 与 `isAccessibilityTool`；
- 声明 `canRetrieveWindowContent="true"`：Android 17 上非工具型无障碍可能被自动关闭，而部分 vivo / OriginOS 系统还会在退到后台时回收 `canRetrieveWindowContent="false"` 的服务。因此 1.0.1 对齐了声明，以尽量满足系统对后台无障碍服务的识别规则；
- 源码从不调用 `getWindows()`、`getRootInActiveWindow()`、`performGlobalAction()` 或截图 API，无障碍事件回调为空、按键回调恒为 `false`，不读取屏幕节点、不截图、不拦截按键；这里的“不读取”指应用代码的实际行为，不代表系统层面没有授予读取能力；
- 窗口使用 `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_NO_LIMITS | FLAG_LAYOUT_IN_SCREEN | FLAG_HARDWARE_ACCELERATED`，显示/隐藏只切换可见性，不反复创建窗口。

**注意**：声物记的悬浮窗是按需显示，而本应用为了「点开就能写」需要一直保留入口球。因此即便沿用其机制，系统对长期显示悬浮层的服务仍可能执行更严格的后台策略，无法承诺在所有厂商系统上达到声物记按键面板的同等稳定性。建议同时按设置页的「保活指南」开启自启动、允许后台弹出/关联启动、锁定最近任务、关闭电池优化，并在锁屏与后台弹出权限中放行「瞬」。

## 无障碍权限

1. 首次启动按引导完成欢迎页；在「设置 → 无障碍 → 已下载的应用（或已安装的服务）」中找到 **瞬悬浮窗** 并开启。
2. 回到桌面即可看到蓝色圆形悬浮球；点按打开悬浮速记页，拖动可移动，松手靠近屏幕左右边缘会自动收成短条，轻点或向外拖动展开。
3. 桌面图标和分享入口不依赖无障碍，未开启时仍可正常记录。
4. 若系统显示“受限设置”，请在系统应用信息页允许后重新开启。部分系统会定期清理后台无障碍服务；这不是应用在关闭开关，运行日志可在应用「设置 → 悬浮窗运行日志」查看。

## 权限与隐私

- 默认不申请 `INTERNET`，正文、标签、清单与图片只保存在本机。
- `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`：仅用于无障碍服务进程保活。
- 不申请 `POST_NOTIFICATIONS`，没有可见的前台服务通知或常驻通知。
- 不申请 `SYSTEM_ALERT_WINDOW`；悬浮层来自无障碍服务窗口类型。
- 无障碍服务为兼容后台存活声明了窗口内容读取、截图和按键过滤能力；源码不调用读屏/截图/拦截 API，不采集输入或上传，相关说明也显示在首次引导与设置页隐私说明中。
- `WRITE_EXTERNAL_STORAGE` 仅在 Android 9 及以下用于导出；Android 10+ 使用 MediaStore 写入 `下载/瞬`。
- 相机/相册均通过系统选择器，无需存储或相机静态权限。

## 构建

```powershell
$env:JAVA_HOME = 'D:\tools\jdk17\jdk-17.0.21.1+2'
$env:ANDROID_HOME = 'D:\tools\android-sdk'
D:\tools\gradle-8.14\bin\gradle.bat :app:assembleRelease :app:lintDebug
```

产物：`app/build/outputs/apk/release/app-release.apk`，发布副本在 `dist/瞬-1.0.1.apk`。Release 使用 debug 证书签名，便于直接安装；新包名无需覆盖旧版。`local.properties` 不入库，请按本机 SDK 路径配置。

## 版本记录

- 1.0.1：针对真机日志中“前台保活成功但数秒内被系统解绑”的现象，将无障碍配置改为 `canRetrieveWindowContent="true"`，并在解绑日志中记录系统开关状态；功能、界面与业务数据不变，覆盖安装 1.0.0 即可。
- 1.0.0：基于瞬记 1.4.2 的独立新包，蓝白灰界面、霞鹜文楷正文、无障碍悬浮窗与静默保活。

## 源码结构

- `app/src/main/java/com/shun/app/data`：SQLite、笔记、清单、标签、设置与草稿。
- `app/src/main/java/com/shun/app/ui`：主页、速记输入卡、历史、详情、全屏编辑、设置、欢迎页、主题。
- `app/src/main/java/com/shun/app/service`：无障碍悬浮服务与自绘悬浮球。
- `app/src/main/java/com/shun/app/export`、`util`：TXT/长图导出、分享、图片与时间工具。
- `app/src/main/res/font/lxgw_wenkai.ttf`：霞鹜文楷，SIL Open Font License 1.1，许可全文见 `licenses/OFL-LXGWWenKai.txt` 和 `app/src/main/assets/licenses/OFL-LXGWWenKai.txt`。
- `app/src/main/res/xml/accessibility_service_config.xml`：无障碍服务能力声明。
- `app/src/main/AndroidManifest.xml`：权限、服务与分享入口。

声物记（`fantasyao/shengwuji`）仅作为悬浮窗生命周期与蓝灰配色的参考；本项目不包含其 Flutter 代码或素材。本项目为个人工具，与声物记作者及 vivo 官方无关。
