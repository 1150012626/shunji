# 瞬记 · 悬浮速记（Android 1.5.0）

以 **瞬记 1.4.2 源码**为基线的界面与悬浮窗优化版。记录、草稿、历史、详情、清单、图片、标签、星标、分享、导出等业务逻辑沿用 1.4.2，没有新增账号、联网或云同步。

- 发布包：[`dist/瞬记-1.5.0.apk`](dist/瞬记-1.5.0.apk)
- 校验和：[`dist/SHA256SUMS.txt`](dist/SHA256SUMS.txt)
- 版本：`1.5.0`（versionCode `2009`，同一 debug 证书，可直接覆盖 1.4.2–1.4.9 / 2.0.1）
- 包名：`com.shunji.app`
- 支持系统：Android 8.0（API 26）– Android 17（compileSdk / targetSdk 36）
- 数据：本机 SQLite + 应用私有附件目录，不联网、无账号、不云同步

## 1.5.0 更新内容：向系统声明为无障碍工具

- 真机日志（vivo V2419A / Android 17，1.4.9）显示 `startForeground` 成功，但系统仍在连接后 2–55 秒主动调用 `onUnbind()`，随后 `onDestroy()`；没有应用主动关闭或崩溃。说明目标 SDK 36 本身没有解决 OriginOS 回收无障碍服务的问题。
- Android 11（API 30）起，无障碍配置提供 `isAccessibilityTool` 属性。瞬记的悬浮速记用于减少操作步骤、辅助快速记录，1.5.0 在 `accessibility_service_config.xml` 中声明 `android:isAccessibilityTool="true"`，让 Android / OriginOS 将本服务识别为无障碍工具。不会因此申请读屏、读取窗口节点、截图或拦截按键的额外权限：`canRetrieveWindowContent="false"` 保持不变，`onAccessibilityEvent` 为空实现，`onKeyEvent` 恒返回 `false`。
- 该属性只影响系统对服务的分类和策略，不修改 1.4.2 的业务功能、1.4.3 的视觉、1.4.8 的窗口生命周期、`specialUse` 前台保活或无可见常驻通知的实现。
- 如果系统仍主动解绑，则说明 OriginOS 的后台策略高于该标识；请按官方声物记 README 的建议，在系统设置中为瞬记开启自启动、后台弹出/关联启动、锁屏显示，并将电池策略设为无限制。

## 1.4.9 更新内容：对齐声物记的 Android 16（API 36）目标平台

- 对照官方声物记 v1.7.0 APK：`compileSdkVersion=36`、`targetSdkVersion=36`；瞬记此前为兼容旧工程停留在 `compileSdk=34`、`targetSdk=34`。1.4.9 将两者统一升级到 `36`，不新增或减少任何权限、不改变 1.4.2 的业务功能与 1.4.8 的悬浮窗代码。
- 使用 Android 16（API 36）SDK 重新编译，并保留 `minSdk=26`，因此 Android 8.0 及以上设备仍可安装。Android 16 起系统对高版本目标应用强制启用边到边布局，瞬记本来已采用系统栏 inset 自适应布局；本次完成编译与 lint 校验，仍需真机确认外观。
- 说明：Android 17 的高级保护模式（AAPM）会禁用未声明为工具型的无障碍服务；官方声物记 v1.7.0 同样没有声明 `isAccessibilityTool="true"`，却能在该用户设备上稳定运行，因此本次优先复现两者之间已确认的目标平台差异，不将瞬记伪装成读屏工具。
- 若 1.4.9 在真机上仍被系统主动解绑，请继续用设置页“悬浮窗运行日志”记录最后的服务回调；在确认系统已开启 AAPM 前，不建议盲目声明工具型无障碍服务或在每次重连时重复创建窗口。

## 1.4.8 更新内容：按声物记的方式重做无障碍悬浮窗生命周期

- 逐项对照了公开仓库 `fantasyao/shengwuji`（声物记）的 `VolumeKeyAccessibilityService.kt` 与 manifest 后，把瞬记的悬浮窗生命周期改成同样的模式：**窗口在 `onServiceConnected()` 时创建一次**；应用进入前台、打开速记页、息屏、媒体播放或免打扰时只把窗口设为 `View.GONE`，恢复时设回 `View.VISIBLE`，不再反复 `removeViewImmediate` / `addView`。窗口令牌在整个无障碍服务会话中保持不变。
- `onServiceConnected()` 先以 `IMPORTANCE_NONE` 频道原地调用 `startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` 提升进程优先级，再创建窗口；前台服务资格失败时仅记日志，不新建第二个服务，也不调用 `startForegroundService`。
- 窗口标志对齐声物记：`FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_NO_LIMITS | FLAG_LAYOUT_IN_SCREEN | FLAG_HARDWARE_ACCELERATED`，窗口类型仍是 `TYPE_ACCESSIBILITY_OVERLAY`；点击、拖动、贴边 24dp、190ms 回弹、1 秒收缩、短条、免打扰、横屏媒体隐藏等 1.4.2 交互逻辑保持不变。
- 纠正 1.4.7 的错误对齐：声物记实际声明的是 `canRetrieveWindowContent="false"`。瞬记 1.4.8 改回 `false`；保留 `typeAllMask`、`flagDefault|flagRequestFilterKeyEvents`、`canRequestFilterKeyEvents="true"`、`canTakeScreenshot="true"`，但事件回调为空且 `onKeyEvent` 恒为 `false`，不读取窗口节点、不截图、不拦截或消费按键。
- 删除 1.4.7 引入的 `OverlayGuardService`、`WRITE_SECURE_SETTINGS` 权限、ADB 授权弹窗和设置项；应用不再申请任何系统级写设置权限。旧版遗留的 `guardEnabled` 键不再读取。
- 新增本机“悬浮窗运行日志”（`files/floating_runtime.log`）：记录设备与系统版本、服务 `onCreate` / `onServiceConnected` / `onInterrupt` / `onUnbind` / `onRebind` / `onTaskRemoved` / `onDestroy`、前台化结果、无障碍能力、应用与悬浮页可见性、媒体/免打扰变化、窗口 `addView` / `updateViewLayout` / 显隐的失败原因和异常。只保留最近 300 行、超过 96KB 自动压缩，不记录笔记正文、标签或图片，不联网。设置 → 悬浮球 → “悬浮窗运行日志”可查看、刷新、复制；掉线后保留日志供排查。
- 保持 1.4.2 的数据和全部业务功能不变，保持 1.4.3 的布局字体、1.4.5 的布局/球体修复和 1.4.6 的 `specialUse` 前台保活。

> 说明：这是把声物记当前公开源码中的实现方式直接移植到瞬记的无障碍 `AccessibilityService` 悬浮窗，不等同于修改手机系统对瞬记的权限策略。若 vivo 仍回收进程或清空无障碍开关，运行日志会记录到哪一步；1.4.8 及以后的诊断与保活清单可在设置页查看。未连接真机，实际稳定性仍需安装后验证。

## 1.4.7 历史更新：对齐无障碍声明与已移除的 ADB 守护

- 1.4.7 曾尝试用更宽的声明和可选的 `WRITE_SECURE_SETTINGS` 守护来降低掉线概率；实际对照声物记源码后发现其 `canRetrieveWindowContent` 为 `false`，且守护并未解决问题，因此 1.4.8 已完整移除守护、相关权限和授权命令，并纠正能力声明。保留此记录仅用于说明版本历史。

## 1.4.6 更新内容：无障碍服务前台保活，减少“权限自己消失”的掉线

- 参考声物记的无障碍保活方式：`FloatingService.onServiceConnected()` 在服务连接成功后立即调用 `startForeground`，把系统绑定的无障碍服务原地升级为 `specialUse` 前台服务，降低系统省电回收进程导致的无障碍解绑；过一阵系统重绑服务、悬浮球又自己出现的问题由此改善。
- `AndroidManifest.xml` 增加 `FOREGROUND_SERVICE` 和 `FOREGROUND_SERVICE_SPECIAL_USE` 权限，服务声明 `android:foregroundServiceType="specialUse"` 和 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE=floating_note_overlay`；Android 14+ 显式传入 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`。
- 前台通知只作为系统占位：使用独立的 `IMPORTANCE_NONE` 频道 `floating_accessibility_runtime_v1`，并且**不声明、不申请 `POST_NOTIFICATIONS`**。系统不会在通知栏显示常驻条目，也不再申请 `SYSTEM_ALERT_WINDOW`。
- 保活逻辑整段 `try/catch`，失败时仅放弃前台资格，不影响系统绑定的无障碍悬浮窗；`onDestroy` 主动撤销前台状态。
- 不改数据库、记录、悬浮窗交互和 1.4.2 业务功能；如机型仍会清理后台，可在系统设置中允许自启动并关闭对瞬记的省电限制。

## 1.4.5 更新内容：修复遮挡、双把手与悬浮球边界

- 删除悬浮速记卡片外层重复绘制的顶部把手，只保留输入页自带的单条横杠与下滑收起手势。
- 标签选择与首页/历史页标签筛选改为自动换行，大字号下不再把“其他”等标签截断在屏幕右侧。
- 输入卡底部工具区取消固定 42dp 高度：相册/拍照/粘贴可自动换行，“每行一条 · 保存后可勾选”和草稿状态移到独立一行并允许完整换行；工具栏、字数与保存按钮均不再被裁切。
- 悬浮球移除越出窗口边界的投影，圆形本体、内环与描边全部绘制在窗口内，恢复完整圆形；文字“记”按字形实际墨迹边界在圆心精确居中，并保留按压缩放与点击/拖动反馈。
- 业务逻辑、数据库、记录操作、贴边短条、无障碍悬浮层与无通知实现均沿用 1.4.4，没有新增权限或功能改动。

## 1.4.4 更新内容：通知中心彻底不再常驻

- 悬浮窗从“前台服务 + 悬浮窗权限（SYSTEM_ALERT_WINDOW / TYPE_APPLICATION_OVERLAY）”迁移为系统托管的 **无障碍服务 + 无障碍悬浮层（AccessibilityService / TYPE_ACCESSIBILITY_OVERLAY）**，实现方式与声物记的无障碍悬浮层一致。
- 不再调用 `startForeground`，不再创建任何通知频道，也不再申请 `POST_NOTIFICATIONS`。应用自身不会在通知栏留下常驻通知。
- 不再申请 `SYSTEM_ALERT_WINDOW`，不再使用“显示在其他应用的上层”窗口类型；系统那条“‘瞬记’正在其他应用的上层…”提示随之消失。
- 删除旧的前台服务保活、开机广播接收器和相关权限。升级后首次启动会尝试取消旧通知 `1001` 并删除 `floating_entry`、`floating_entry_silent_v2` 两个旧频道。
- 首次使用改为在系统设置中手动开启无障碍服务 **“瞬记悬浮窗”**。它只负责显示悬浮球和悬浮速记窗口，不读取屏幕节点或屏幕内容，不采集输入；无障碍事件回调为空实现。
- **升级提示**：从 1.4.3 或更早版本覆盖安装后，需要到系统设置的无障碍列表里手动开启一次“瞬记悬浮窗”。不开启时桌面图标和所有记录功能仍然可用，应用只提示一次，不反复弹窗。Android 13 及以上若开关为灰色，请先在系统应用信息右上角允许“受限设置”，再回到无障碍中开启。
- 系统设置路径通常为：**设置 → 无障碍 / 辅助功能 / 快捷与辅助 → 已下载的应用 → 瞬记悬浮窗**（不同厂商名称略有差异）。

## 1.4.3 起保留的布局与字体优化

### 整体布局

- 采用更清爽的暖白卡片风格：统一 22–26dp 圆角、轻描边与低阴影，增大卡片内边距、列表间距和可点击区域。
- 速记首页、历史页、记录详情、全屏输入、设置页、引导页重新调整字号层级与留白；页标题统一到 20–22sp，辅助信息提升到 12–14sp，减少原来大量 9–11sp 的小字。
- 输入卡去除仿信纸装饰，改为干净的白色圆角卡片；速记、图片、清单三种模式的分段控件、标签胶囊、字数提示、最近记录行同步优化。
- 清单条目行高由 52dp 提升到 58dp，增大勾选圈、拖动把手和输入字号，保留原有长按拖动排序、缩进、增删逻辑。
- 选择模式底部操作栏、导出面板、弹窗和图片工具按钮统一到新的字号与触控规格。

### 字体

- 内置霞鹜文楷屏幕阅读版（文件 `lxgw_wenkai.ttf`，字体族 `LXGWWenKaiMonoGBScreen`）。
- **仅笔记正文和卡片记录内容**使用霞鹜文楷：包括首页输入框、详情正文、清单条目、全屏输入、最近记录预览、图片文字导出等。
- 标题、按钮、标签、时间、设置项等界面文字保持清晰的无衬线字体；字号设置仍可叠加 Android 系统字体缩放。
- 字体遵循 SIL Open Font License 1.1，许可全文见 [`licenses/OFL-LXGWWenKai.txt`](licenses/OFL-LXGWWenKai.txt)。

### 悬浮窗外形

- 悬浮球重绘为柔光陶朱渐变，1.4.5 起不使用会超出窗口的投影，圆形轮廓完整；“记”按墨迹边界居中。贴边短条与明暗主题适配，三档点击、拖动、吸附、收缩状态机完全保留 1.4.2 行为。
- 悬浮速记卡片使用更圆润的顶部圆角、暖色渐变遮罩、细描边、单条顶部抓手和更柔和的阴影；点击球打开悬浮页时仍会隐藏主界面悬浮球，退出后恢复。
- 1.4.4 只替换承载悬浮窗的系统机制，未改动以上触摸、贴边、免打扰、媒体隐藏等业务逻辑。

## 安装与首次使用

1. 安装 [`dist/瞬记-1.5.0.apk`](dist/瞬记-1.5.0.apk)。
2. 首次打开是 3 步引导；首页会引导前往系统无障碍设置，在“已下载的应用”中开启 **瞬记悬浮窗**。
3. 未开启无障碍也能用桌面图标；应用只在本次会话提示一次，不反复弹窗。
4. 应用不声明、不申请通知权限，也不申请悬浮窗权限；无障碍服务的前台保活使用不可见占位通知，不会在通知栏留下常驻条目。
5. 若系统仍无故关闭无障碍开关或悬浮球被微信、QQ 等应用顶掉，可在设置页查看“vivo / OriginOS 保活清单”，并打开“悬浮窗运行日志”查看服务是否收到 `onUnbind`、窗口被谁隐藏或服务被重启；日志可一键复制反馈。

## 原有功能（1.4.2 基线，保持不变）

| 需求 | 实现 |
| --- | --- |
| 悬浮球 | 可拖动；距左右边缘 ≤24dp 松手吸附；190ms 回弹；1 秒后收成贴边短条；短条可点、可上下拖；吸附侧与纵向位置按横竖屏分别记忆 |
| 桌面图标 | 独立 Launcher 入口，无悬浮入口也可用 |
| 速记页 | 顶部栏 + 输入区 + 最近记录；纯文本保留换行缩进；点「记下」或返回保存 |
| 自动草稿 | 输入停顿 2 秒写草稿；返回/切后台/关闭页面同步写草稿；重进可恢复；草稿不进列表 |
| 最近记录 | 默认 5 条（可调 3/5/10），每页 +10；点击详情编辑；左滑删除 + 5 秒撤销；新记录高亮 |
| 历史与检索 | 按日分组；200ms 防抖搜索正文/标签/来源；关键词高亮；全部/今天/近 7 天/近 30 天筛选；标签筛选与搜索空态 |
| 系统分享 | `ACTION_SEND` 文本、单图/多图，`ACTION_PROCESS_TEXT` 选词；预填可编辑并记录来源应用 |
| 多选与导出 | 批量复制、分享、星标、删除；导出 txt 与 1080/750px 长图；旧到新排序、每条带时间戳 |
| 设置 | 主题、字号、球大小、透明度、吸附形态、最近条数、免打扰、横屏媒体隐藏、复制元信息、导出全部、清空数据、权限说明 |
| 清单 | 输入区「清单」模式；详情内勾选、缩进、长按拖动排序、增删条目；完成度显示 |
| 图片 | 相册多选、拍照、剪贴板粘贴；长边压缩到 1600px；详情预览、删除；分享与长图包含图片 |
| 标签与星标 | 固定四个标签「工作 / 生活 / 感想 / 其他」，每条最多一个；首页与历史页按标签筛选；搜索匹配标签；星标、置顶 |

## 工程结构

```text
shunji/
  app/src/main/java/com/shunji/app/
    data/        NoteDb（SQLite）、NoteStore、Prefs、Checklist、Categories、模型
    export/      txt 写入、长图分页绘制、系统分享
    service/     AccessibilityService 悬浮入口、BallView
    ui/          速记/历史/详情/设置/引导/全屏输入、主题、悬浮页
    util/        时间、图片压缩与 EXIF、悬浮窗本机运行日志
  app/src/main/res/
    font/        霞鹜文楷字体
    xml/         无障碍服务声明
    ...          图标、颜色、主题、FileProvider、备份规则
  licenses/      OFL 字体许可
  dist/          已签名 APK 与 SHA-256
```

## 构建

本机使用 JDK 17、Gradle 8.14、Android SDK（compileSdk 36）：

```powershell
$env:JAVA_HOME = 'D:\tools\jdk17\jdk-17.0.21.1+2'
$env:ANDROID_HOME = 'D:\tools\android-sdk'
& 'D:\tools\gradle-8.14\bin\gradle.bat' :app:assembleRelease :app:lintDebug --console=plain
```

产物：`app/build/outputs/apk/release/app-release.apk`（使用本机 debug 证书签名，可直接安装；如需上架应用商店请替换为正式签名）。`local.properties`、`.gradle`、`build` 等本机文件不入库。

## 实现说明与边界

- `FloatingService` 是系统绑定的 `AccessibilityService`，悬浮球窗口类型为 `TYPE_ACCESSIBILITY_OVERLAY`，窗口标志为 `FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_NO_LIMITS | FLAG_LAYOUT_IN_SCREEN | FLAG_HARDWARE_ACCELERATED`。窗口窗口只在 `onServiceConnected()` 中创建一次，之后仅切换 `View.VISIBLE` / `View.GONE`（与声物记一致），贴边、短条、动画、点击打开速记页沿用 1.4.2 状态机。应用从不使用 `startForegroundService` 启动任何服务；系统绑定后，服务在 `onServiceConnected` 中原地调用 `startForeground` 获得 `specialUse` 前台资格，以降低被省电策略回收后掉线的概率。在设置里关闭悬浮球或“完全隐藏”只会把窗口设为不可见，服务本身仍由系统管理，重新开启时复用原窗口。
- 无障碍声明与声物记实际文件对齐：`typeAllMask`、`flagDefault|flagRequestFilterKeyEvents`、`canRequestFilterKeyEvents="true"`、`canTakeScreenshot="true"`，且 `canRetrieveWindowContent="false"`。`onAccessibilityEvent` 为空实现，`onKeyEvent` 恒返回 `false`，没有读取窗口节点、截图或拦截按键的代码；关闭无障碍服务或卸载应用后悬浮层立即消失。1.4.8 不使用 `WRITE_SECURE_SETTINGS` 或任何 ADB 授权。
- 保活前台通知使用 `IMPORTANCE_NONE` 频道，且应用刻意不声明 `POST_NOTIFICATIONS` 权限，系统不会把它显示为通知栏常驻条目。若之前版本曾手动授予过通知权限，建议在系统通知设置中关闭瞬记的通知权限；本版本不会再次申请。
- 悬浮窗运行日志：`app` 私有目录的 `floating_runtime.log`，只记录服务连接/解绑、可见性切换原因、窗口操作失败、前台化结果和异常文本；不记录笔记内容、不上传。`OverlayTraceLog.read/clear`供设置页查看，日志自动截断为最近 300 行。若系统直接杀死整个进程，进程内的日志会停在最后一次写入，这本身也能帮助判断是系统解绑还是静默杀进程。
- 速记页仍为全屏半透明 Activity 承载，确保各厂商输入法都能在速记页弹键盘；1.4.4 中它由无障碍服务打开，不再依赖系统悬浮窗权限。
- 视频/游戏隐藏只在横屏且检测到媒体播放时生效；无音频的全屏游戏可能不会自动隐藏，可在设置关闭。
- 贴边短条触控热区比视觉宽度更宽，便于点击；系统侧滑返回在短条覆盖的局部区域可能被悬浮窗优先接收。
- 导出写入 `下载/瞬记`；Android 8–9 首次导出会申请存储权限，拒绝时退回应用专属目录。
- 图片附件存应用私有目录，卸载即清除；设置内提供导出全部文本作为带走数据的入口，不提供导入恢复（与 1.4.2 基线一致）。
- 本次发布完成编译、lint 与 APK 签名校验；未连接真机。1.5.0 显式声明为无障碍工具以适配系统策略，但 vivo / OriginOS 的后台管控仍可能主动回收无障碍服务；实际效果需要安装后在真机上验证。若仍掉线，请用设置页“悬浮窗运行日志”确认最后的生命周期事件再反馈。

## 历史说明

- 1.5.0：按 Android 无障碍工具规范添加 `isAccessibilityTool="true"`，让系统将真实提供悬浮速记功能的服务识别为工具型无障碍服务；业务、权限与窗口代码不变。
- 1.4.9：`compileSdk` / `targetSdk` 从 34 升级到 36，与官方声物记 v1.7.0 的目标平台一致；业务、权限与悬浮窗实现不变。
- 1.4.8：直接移植声物记的无障碍悬浮窗生命周期（连接时控建窗口、之后仅切换可见性），保留 `specialUse` 前台保活；纠正读屏能力声明为 `false`，移除 ADB 守护和 `WRITE_SECURE_SETTINGS`；新增悬浮窗本机运行日志与保活清单。
- 1.4.7：尝试对齐无障碍能力并加入可选 ADB 守护，但误将 `canRetrieveWindowContent` 声明为 `true`，守护未能解决掉线，已被 1.4.8 取代。
- 1.4.6：无障碍服务增加 `specialUse` 前台保活（参考声物记），使用 `IMPORTANCE_NONE` 频道且不申请通知权限，以降低系统回收导致的无障碍掉线；业务逻辑不变。
- 1.4.5：修复悬浮页顶部双横杠、标签/筛选/工具栏文字遮挡，以及悬浮球被越界阴影裁切和标识偏心；不改1.4.2业务逻辑。
- 1.4.4：彻底移除前台服务通知与悬浮窗权限，改用无障碍悬浮层；保留 1.4.2 业务功能和 1.4.3 的布局、字体、悬浮窗外形。
- 1.4.3：布局与字体优化、悬浮窗外形重绘；尝试用 `IMPORTANCE_NONE` 隐藏前台服务通知，但在部分厂商系统上仍会在通知中心显示，因此由 1.4.4 取代。
- 1.4.2：导出全部按时间先后（旧到新）排列；「复制纯文本」每条带时间戳；.txt 与长图同样按时间先后排列。
- 1.4.1：修复锁屏解锁后悬浮球不再出现的问题；屏幕点亮/解锁后多次核对并补回悬浮球。
- 1.4.0：三级交互（短条单击展开为球、再单击进速记页）；修复悬浮球后台消失问题。
