# 瞬记（悬浮速记）APK

本仓库归档 **瞬记** Android 安装包。截图中的早期调试包名为「悬浮速记-0.4.3-debug.apk」，应用暂定名为「悬浮速记（暂定名）」；这里保存的是更新后的 **1.4.2** 安装包，应用显示名称为「瞬记」。

> 本仓库仅归档安装包，不包含应用源代码。应用及相关权利归原作者所有。

## 下载

- 安装包：[瞬记-1.4.2.apk](瞬记-1.4.2.apk)
- 版本：`1.4.2`（versionCode `7`）
- 包名：`com.shunji.app`
- 文件大小：`6,244,136` 字节（约 5.96 MiB）

### 校验和

```text
SHA-256: 5487ef46bc054329beba8dbe17b8c8cbf416a3982997d5ee1718ccebcdbe0c6a
```

在 PowerShell 中校验：

```powershell
Get-FileHash .\瞬记-1.4.2.apk -Algorithm SHA256
```

## 应用信息

| 项目 | 值 |
| --- | --- |
| 应用名称 | 瞬记（悬浮速记） |
| 包名 | `com.shunji.app` |
| 版本 | 1.4.2（versionCode 7） |
| 最低系统 | Android 8.0（API 26） |
| 目标系统 | Android 14（API 34） |
| 签名方案 | APK Signature Scheme v2（不含 v1、v3） |
| 签名证书 | 自签名调试证书 `CN=Android Debug, O=Android, C=US` |
| 证书 SHA-256 | `e5c1f5e28540680d6473020fddfec281d2372c416f93c662480783c209551292` |

> **签名说明：** 此安装包使用 Android 调试证书签名，并非应用商店或正式发布证书。它适合安装测试与归档；如系统已安装使用其他证书签名的版本，可能无法直接覆盖安装。

## 权限

- 发送通知（`POST_NOTIFICATIONS`）
- 显示在其他应用上层，即悬浮窗（`SYSTEM_ALERT_WINDOW`）
- 前台服务（`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`）
- 开机启动接收器（`RECEIVE_BOOT_COMPLETED`）
- 写入外部存储（`WRITE_EXTERNAL_STORAGE`，仅旧版 Android 生效）
- 系统生成的动态接收器权限（`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`）

## 安装

1. 下载 `瞬记-1.4.2.apk`，并用上面的 SHA-256 核对文件。
2. 在 Android 设备上允许浏览器或文件管理器“安装未知应用”。
3. 打开安装包完成安装；首次使用悬浮速记时，按提示授予悬浮窗、通知等权限。

## 来源

安装包由仓库所有者提供，原文件名为 `瞬记-1.4.2.apk`（1.4.2 版本）。本仓库未对安装包内容作任何修改。
