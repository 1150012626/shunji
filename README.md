# 瞬记（悬浮速记）

一款离线优先的 Android 速记应用。2.0.1 是基于公开「声物记」的悬浮窗机制与清爽卡片风视觉，用原生 Kotlin + Jetpack Compose 重新实现的版本；无账号、无联网权限，记录只保存在本机。

> **关于版本来源**：本仓库最初只归档了 `瞬记-1.4.2.apk`，没有原始源码。2.0.0 是在原源码不可得的情况下，按照新的需求独立重制的版本，不是原 1.4.2 的代码增量更新；2.0.1 在 2.0.0 基础上补回了悬浮球贴边隐藏。重制方案和界面变化已由仓库维护者确认。

## 下载

| 版本 | 文件 | 大小 | 说明 |
| --- | --- | --- | --- |
| **2.0.1** | [`dist/瞬记-2.0.1.apk`](./dist/瞬记-2.0.1.apk) | 20,936,094 字节（约 19.97 MiB） | 原生重制版，补回悬浮球贴边隐藏 |
| 1.4.2 | [`瞬记-1.4.2.apk`](./瞬记-1.4.2.apk) | 6,244,136 字节（约 5.96 MiB） | 旧版原始 APK，仅作归档 |

2.0.1 的 SHA-256（与 [`dist/SHA256SUMS.txt`](./dist/SHA256SUMS.txt) 一致）：

```text
1c66fa1d3b876435353281a0989143873b10956e99d6ebf2e83a451f34aae8aa  瞬记-2.0.1.apk
```

## 2.0.1 更新重点

### 1. 悬浮球贴边隐藏（2.0.1 新增）

- 拖动悬浮球松手时，如果距离左、右屏幕边缘不超过 56dp，会自动吸附到较近的一侧；随后在 220ms 内滑出屏幕，只留下 22dp 宽、带「记」字的半透明窄边，垂直位置保持不变。
- 贴边后轻点窄边，悬浮球会在 180ms 内滑出并恢复完整圆球；再轻点一次才打开速记面板。按住窄边向外拖动，也可以直接拉出并继续移动。
- 在屏幕中间松手不会吸附，悬浮球留在原位。展开位置、停靠侧边和隐藏状态都会保存在本机偏好中；旋转屏幕或服务重启后会按当前屏幕重新计算坐标。
- 覆盖升级自 2.0.0 时，如果悬浮球原本停在屏幕边缘，会自动恢复为贴边隐藏状态。旧版的位置偏好仍然兼容。
- 停靠几何计算抽到 `util/FloatingDock.kt`，由 6 个单元测试覆盖阈值、左右侧选择、越界位置、露出宽度与展开坐标。

### 2. 悬浮速记：通知栏没有常驻通知

- 悬浮球由系统绑定的 `AccessibilityService` 承载，窗口类型是 `TYPE_ACCESSIBILITY_OVERLAY`，不依赖 `SYSTEM_ALERT_WINDOW` 的「显示在其他应用上层」权限。
- 服务只创建重要性为 `IMPORTANCE_NONE` 的隐藏渠道 `shunji_overlay_runtime`，不显示通知卡片、不响铃、不震动、不显示角标；同时按 Android 14+ 要求调用 `startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)` 保持前台优先级。
- 轻点悬浮球打开速记面板；按住拖动悬浮球可移动并记住位置，拖到左右边缘松手会自动贴边隐藏；点击遮罩、×、「收起」或按返回键即可关闭并恢复悬浮球。
- 面板内可直接选择分类、标记置顶、点「保存」写入本地 SQLite；首页通过 `revision` 状态流即时刷新。主界面和悬浮窗处于同一进程，共享同一份记录和草稿。
- 无障碍服务不读取窗口内容、不监听按键、不采集屏幕信息；无障碍配置中 `canRetrieveWindowContent=false`，`onAccessibilityEvent` 为空实现。

详细机制、与声物记的对照以及各厂商 ROM 的边界见 [`docs/悬浮窗实现.md`](./docs/悬浮窗实现.md)。

### 3. 整体排版：向声物记的清爽卡片风靠拢

- 全新 Material 3 视觉：暖纸底色、陶土色主色、低饱和辅助色、细分隔线、大圆角卡片与更舒展的留白；深色主题使用暖炭底色而不是纯黑。
- 首页：品牌区、可展开搜索、悬浮速记状态与开启入口、可折叠速记输入卡片、分类筛选、两列瀑布流卡片；底部为首页 / 设置两个入口。
- 编辑器：底部面板内修改正文、分类与置顶，支持自动清单（`- ` / `[] `）、删除确认；支持自动保存草稿、字数统计。
- 卡片：显示分类色标、置顶标记、时间、正文预览与清单完成度；可点击置顶/取消置顶，长按或菜单进入编辑/删除。
- 设置：悬浮速记开关与状态、跟随系统/浅色/深色、字体预览、本机记录数、许可与来源说明。
- 支持系统分享文本到瞬记，以及读取剪贴板文本给出「带入」建议（Android 10+ 需应用在前台且系统允许读取剪贴板）。

### 4. 记录文字字体：仅正文使用霞鹜文楷

- 笔记正文、卡片预览与悬浮速记输入框使用内置的 **霞鹜文楷屏幕阅读版**（`LXGWWenKaiMonoGBScreen.ttf`，来源为声物记仓库 `assets/` 下的同一字体，SIL OFL 1.1 许可）。
- 标题、按钮、分类、时间、设置项等界面文字保持清晰的无衬线系统字体，兼顾美观与可读性。
- 字体文件与许可一并打包，许可全文位于 [`app/src/main/assets/licenses/OFL-LXGWWenKai.txt`](./app/src/main/assets/licenses/OFL-LXGWWenKai.txt)。

### 5. 其他功能

- 本地 SQLite 记录：新建、编辑、删除、置顶、分类、搜索、清单勾选；首次启动写入一条欢迎示例。
- 记录操作全部在本地完成；应用不声明 `INTERNET` 权限，没有账号、统计、广告或远程同步。
- 内置 9 个单元测试（清单解析 3 个、贴边几何 6 个），发布构建通过 Android Lint `lintVitalRelease`。

## 安装与首次使用

1. 把 [`dist/瞬记-2.0.1.apk`](./dist/瞬记-2.0.1.apk) 传到 Android 8.0（API 26）或更高版本的手机，允许浏览器/文件管理器「安装未知应用」后安装。
2. 打开瞬记。首页顶部的「开启悬浮速记」卡片或「设置 → 悬浮速记」会跳转到系统无障碍设置；在 **已下载的服务 / 已安装的应用 → 瞬记 · 悬浮速记** 打开开关并确认系统提示。
3. 返回瞬记，首页状态变为「已开启」，悬浮球会贴在右侧边缘显示为带「记」字的窄条。轻点窄条展开完整圆球，再轻点打开速记面板；关闭面板后记录会出现在首页。
4. 如果系统提示授予通知权限，可以允许也可以拒绝：应用不会向通知栏发送可见常驻通知，该权限只与前台服务声明相关。

### 从 2.0.0 升级

- 2.0.1 与 2.0.0 使用同一调试证书，可直接覆盖安装，本地记录、主题与悬浮球位置都会保留。

### 从 1.4.2 升级：必须先备份

- 旧版 1.4.2 与新版的签名证书不同，Android 会拒绝覆盖安装。请先在旧版中把需要保留的内容导出/分享备份，再卸载旧版并安装 2.0.1。
- 新版的数据库为独立的 `shunji_notes.db`，**不会读取或导入旧版的私有数据**；卸载旧版会清除旧版本地记录。
- 新版证书指纹见下方「构建与验证」。

## 权限与隐私

| 项目 | 说明 |
| --- | --- |
| `BIND_ACCESSIBILITY_SERVICE`（服务自身声明） | 用户手动开启后，系统绑定悬浮速记服务；仅用于创建无障碍悬浮窗及保活，不读取窗口内容或输入。 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 隐藏通知渠道 + 特殊用途前台服务，避免可见常驻通知，同时保持服务优先级。 |
| `POST_NOTIFICATIONS` | 仅为前台服务声明；应用不发送可见通知。 |
| 网络 | 未声明 `INTERNET`，无法联网；记录保存在应用私有数据库 `shunji_notes.db` 与私有偏好设置中。 |
| 备份 | 清单允许系统备份；是否上传到厂商/系统云备份由手机系统设置决定，可在系统备份设置中关闭。 |

应用不声明 `SYSTEM_ALERT_WINDOW`（悬浮窗权限）或开机自启权限。不同厂商 ROM 可能在「正在运行的应用 / 电池」页面显示特殊用途前台服务记录，这是系统管理界面，不是通知栏常驻通知。

## 工程结构

```text
app/src/main/java/com/shunji/app/
  MainActivity.kt              入口、分享文本接收、主题切换
  data/Note.kt                 记录模型
  data/NoteRepository.kt       SQLite + 状态流单例
  util/Checklist.kt            清单解析/统计
  util/AppPrefs.kt             主题偏好
  util/FloatingDock.kt         悬浮球贴边停靠几何计算
  overlay/FloatingNoteService.kt  无障碍服务、悬浮球、速记面板
  ui/HomeScreen.kt             首页、搜索筛选、编辑器、卡片
  ui/SettingsScreen.kt         设置页
  ui/theme/Theme.kt            Material 3 配色、霞鹜文楷字体、排版令牌
app/src/test/java/...          清单解析、贴边几何单元测试
app/src/main/assets/           霞鹜文楷字体与 OFL 许可
docs/悬浮窗实现.md             悬浮窗原理、权限与数据兼容说明
dist/                          已签名可安装 APK 与校验文件
```

## 构建与验证

环境：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0、Gradle 8.14（仓库带 Wrapper）。本项目在 Windows 上构建。

```powershell
# 调试包
.\gradlew.bat assembleDebug
# 单元测试
.\gradlew.bat testDebugUnitTest
# 发布包（当前 release 使用调试证书签名，仅用于侧载测试）
.\gradlew.bat assembleRelease
```

- 在 Windows 中文路径下如果 `testDebugUnitTest` 报 `ClassNotFoundException`，这是 Gradle 测试 worker 的 `@argfile` 编码问题：可先用 `subst S: "项目所在盘符\目录"` 映射一个英文盘符，再在 `S:\shunji` 下运行测试。
- `gradle.properties` 已加入 `android.overridePathCheck=true`，便于在包含中文的路径直接构建。
- 已执行的验证（2026-12-31）：`assembleDebug` 成功；`testDebugUnitTest` 9/9 通过（含贴边几何 6/6）；`assembleRelease` 成功且 `lintVitalRelease` 通过；`apksigner verify` 通过；APK 内容与哈希复查一致。
- 当前构建环境没有连接 Android 真机或模拟器，贴边隐藏的拖动、动画、屏幕旋转与系统手势冲突只完成了编译和几何单元测试，未做真机点击验证；发布前建议在目标厂商机型上实际确认。

### 2.0.1 签名信息

- 包名：`com.shunji.app`；版本：`2.0.1`（versionCode `2001`）；minSdk `26`，targetSdk `35`。
- 证书主体：`C=US, O=Android, CN=Android Debug`（构建机调试证书）。
- 证书 SHA-256：`5847a586fb2e2ecfce6668c28c120f5631c77562276dd7c5ddec2a346dab4088`。
- 签名方案：APK Signature Scheme v2；`v1`、`v3` 未启用。
- 旧版 1.4.2 证书同为 Android Debug 主体，但证书 SHA-256 为 `e5c1f5e28540680d6473020fddfec281d2372c416f93c662480783c209551292`，两者不同。
- 发布包目前使用调试证书，**不适合直接上架应用商店**；如需上架，请自行配置正式发布签名并重新构建。

## 与原版 1.4.2 的差异与限制

- 2.0.x 是独立重制版本，不含旧版源码，也不支持读取旧版私有数据库；旧数据需在卸载前自行导出。
- 当前版本聚焦速记、分类、置顶、搜索、清单、主题、悬浮速记与设置。旧版 APK 中可能包含的一些历史扩展能力（例如长图导出、附件相关能力）未在本次重制中完整复刻。
- 悬浮窗不显示通知卡片的能力依赖无障碍服务与 `IMPORTANCE_NONE` 隐藏渠道，与声物记的做法一致；不同厂商 ROM 对前台服务的任务管理器展示可能有差异，但正常情况不会在通知栏出现常驻通知。无障碍服务被用户或系统关闭后悬浮球会消失，重新开启即可。
- 本仓库未提供自动化 UI 测试或真机测试环境。

## 许可与致谢

- 本项目代码：Apache License 2.0，全文见 [`LICENSE`](./LICENSE)。
- 悬浮窗机制的参考对象：[`fantasyao/shengwuji`](https://github.com/fantasyao/shengwuji)（Apache-2.0）；本仓库只参考其实现思路与视觉方向，未复制其业务代码。详见 [`NOTICE`](./NOTICE)。
- 字体：霞鹜文楷屏幕阅读版（LXGW WenKai Mono GB Screen），SIL Open Font License 1.1；许可见 [`app/src/main/assets/licenses/OFL-LXGWWenKai.txt`](./app/src/main/assets/licenses/OFL-LXGWWenKai.txt)。
- 使用 AndroidX、Kotlin、Jetpack Compose、Material Components 等开源项目，许可见 [`NOTICE`](./NOTICE)。
