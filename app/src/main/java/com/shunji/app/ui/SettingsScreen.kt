package com.shunji.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.shunji.app.R
import com.shunji.app.data.NoteStore
import com.shunji.app.data.Settings
import com.shunji.app.service.FloatingService
import com.shunji.app.util.TimeFmt

@Composable
fun SettingsScreen(
    store: NoteStore,
    onBack: () -> Unit,
    onExportAll: () -> Unit,
    onClearAll: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val palette = LocalShunji.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by store.prefs.state.collectAsState()
    var canDrawOverlay by remember { mutableStateOf(AndroidSettings.canDrawOverlays(context)) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showDndDialog by remember { mutableStateOf(false) }
    var alphaLocal by remember(settings.ballAlpha) { mutableStateOf(settings.ballAlpha) }
    val total by store.total.collectAsState()

    val notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlay = AndroidSettings.canDrawOverlays(context)
                if (settings.ballEnabled && canDrawOverlay) FloatingService.sync(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().background(palette.paper)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopIconButton(R.drawable.ic_back, "返回速记", onBack)
            Spacer(Modifier.width(8.dp))
            Text(
                "设置",
                color = palette.ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Spacer(Modifier.weight(1f))
            Text("瞬记 1.4.3", color = palette.inkSoft, fontSize = 12.5.sp)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 40.dp)
        ) {
            SettingGroup(title = "外观") {
                SettingChoiceRow(
                    title = "主题",
                    options = listOf(
                        "跟随系统" to Settings.THEME_SYSTEM,
                        "浅色" to Settings.THEME_LIGHT,
                        "深色" to Settings.THEME_DARK,
                    ),
                    selected = settings.theme,
                    onSelect = { store.prefs.setTheme(it) },
                )
                SettingChoiceRow(
                    title = "字号",
                    options = listOf("小" to "0.9", "标准" to "1.0", "大" to "1.15"),
                    selected = settings.fontScale.toString(),
                    onSelect = { store.prefs.setFontScale(it.toFloat()) },
                )
                SettingChoiceRow(
                    title = "长图宽度",
                    options = listOf("1080px" to "1080", "750px" to "750"),
                    selected = settings.longImageWidth.toString(),
                    onSelect = { store.prefs.setLongImageWidth(it.toInt()) },
                    last = true,
                )
            }

            SettingGroup(title = "悬浮球") {
                SettingSwitchRow(
                    title = "常驻悬浮球",
                    subtitle = if (canDrawOverlay) "贴边后 1 秒收缩成短条，点击打开速记页" else "尚未获得悬浮窗权限，桌面图标仍可用",
                    checked = settings.ballEnabled,
                    onCheckedChange = { enabled ->
                        store.prefs.setBallEnabled(enabled)
                        if (enabled && !AndroidSettings.canDrawOverlays(context)) {
                            FloatingService.openOverlaySettings(context)
                            onMessage("授权后悬浮球会自动出现")
                        } else {
                            FloatingService.sync(context)
                            onMessage(if (enabled) "悬浮球已开启，回到桌面即可看到" else "悬浮球已关闭")
                        }
                    },
                )
                SettingRow(
                    title = "悬浮窗权限",
                    subtitle = if (canDrawOverlay) "已开启，可在其他应用之上显示" else "未开启，无法显示悬浮球",
                    trailing = {
                        TextButton(onClick = { FloatingService.openOverlaySettings(context) }) {
                            Text(if (canDrawOverlay) "管理" else "去授权", color = palette.accent, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        }
                    },
                )
                SettingRow(
                    title = "后台保活",
                    subtitle = "被系统清理时，请在系统设置允许自启动、关闭省电限制",
                    trailing = {
                        TextButton(onClick = { openAppSettings(context) }) {
                            Text("系统设置", color = palette.inkSoft, fontSize = 13.sp)
                        }
                    },
                )
                SettingChoiceRow(
                    title = "球体大小",
                    options = listOf("小" to "44", "中" to "52", "大" to "58"),
                    selected = settings.ballSizeDp.toString(),
                    onSelect = { store.prefs.setBallSizeDp(it.toInt()) },
                )
                SliderRow(
                    title = "不透明度",
                    value = alphaLocal,
                    valueLabel = "${(alphaLocal * 100).toInt()}%",
                    onValueChange = { alphaLocal = it },
                    onValueChangeFinished = {
                        store.prefs.setBallAlpha(alphaLocal)
                        FloatingService.sync(context)
                    },
                )
                SettingChoiceRow(
                    title = "吸附后形态",
                    options = listOf(
                        "短条" to Settings.COLLAPSE_STRIP,
                        "半透明球" to Settings.COLLAPSE_BALL,
                        "完全隐藏" to Settings.COLLAPSE_HIDDEN,
                    ),
                    selected = settings.collapseStyle,
                    onSelect = {
                        store.prefs.setCollapseStyle(it)
                        FloatingService.sync(context)
                        onMessage(
                            when (it) {
                                Settings.COLLAPSE_HIDDEN -> "悬浮入口已完全隐藏，可从桌面图标进入"
                                else -> "已改为${if (it == Settings.COLLAPSE_STRIP) "贴边短条" else "半透明球"}，回到桌面即可看到"
                            }
                        )
                    },
                )
                if (settings.collapseStyle == Settings.COLLAPSE_HIDDEN) {
                    Text(
                        "完全隐藏后贴边入口不再显示，请从桌面图标进入速记；可在系统设置中随时改回短条。",
                        color = palette.accent,
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(horizontal = 17.dp, vertical = 10.dp),
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.line.copy(alpha = 0.75f)))
                }
                SettingSwitchRow(
                    title = "视频 / 游戏时隐藏",
                    subtitle = "横屏且检测到媒体播放时自动收起，退出后回到原位置",
                    checked = settings.hideOnMedia,
                    onCheckedChange = { store.prefs.setHideOnMedia(it) },
                    last = true,
                )
            }

            SettingGroup(title = "记录") {
                SettingChoiceRow(
                    title = "最近记录条数",
                    options = listOf("3" to "3", "5" to "5", "10" to "10"),
                    selected = settings.recentCount.toString(),
                    onSelect = { store.prefs.setRecentCount(it.toInt()) },
                )
                SettingSwitchRow(
                    title = "复制时附带时间与标签",
                    subtitle = "默认只复制正文，保持原始换行",
                    checked = settings.includeMetaOnCopy,
                    onCheckedChange = { store.prefs.setIncludeMetaOnCopy(it) },
                    last = true,
                )
            }

            SettingGroup(title = "免打扰") {
                SettingSwitchRow(
                    title = "免打扰时段",
                    subtitle = "时段内隐藏悬浮球，速记页和桌面图标不受影响",
                    checked = settings.dndEnabled,
                    onCheckedChange = { store.prefs.setDndEnabled(it) },
                )
                SettingRow(
                    title = "时间范围",
                    subtitle = "${TimeFmt.formatMinutes(settings.dndStart)} — ${TimeFmt.formatMinutes(settings.dndEnd)}",
                    enabled = settings.dndEnabled,
                    onClick = { if (settings.dndEnabled) showDndDialog = true },
                    trailing = {
                        Text(
                            "调整",
                            color = if (settings.dndEnabled) palette.accent else palette.inkSoft.copy(alpha = 0.4f),
                            fontSize = 13.5.sp
                        )
                    },
                    last = true,
                )
            }

            SettingGroup(title = "数据") {
                SettingRow(
                    title = "导出全部记录",
                    subtitle = "生成 UTF-8 文本文件，写入下载目录",
                    onClick = {
                        if (total == 0) onMessage("还没有记录可导出") else onExportAll()
                    },
                    trailing = {
                        ShunjiIcon(R.drawable.ic_download, null, size = 20.dp, tint = palette.inkSoft)
                    },
                )
                SettingRow(
                    title = "清空全部数据",
                    subtitle = "记录、草稿与图片都会删除，且不可恢复",
                    onClick = onClearAll,
                    trailing = {
                        Text("清空", color = palette.accent, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    },
                    danger = true,
                )
                SettingRow(
                    title = "记录数量",
                    subtitle = "当前共 $total 条，附件保存在应用私有目录",
                    trailing = {},
                    last = true,
                )
            }

            SettingGroup(title = "权限与隐私") {
                SettingRow(
                    title = "通知权限",
                    subtitle = if (notificationsGranted) "已授权；前台服务通知已隐藏，不在通知栏常驻" else "未授权；悬浮球与记录不受影响",
                    trailing = {
                        if (!notificationsGranted) {
                            TextButton(onClick = { openNotificationSettings(context) }) {
                                Text("去设置", color = palette.accent, fontSize = 13.5.sp)
                            }
                        } else {
                            Text("已开启", color = palette.sage, fontSize = 12.5.sp)
                        }
                    },
                )
                SettingRow(
                    title = "权限说明与隐私",
                    subtitle = "所有内容只保存在本机，不上传、不统计",
                    onClick = { showPrivacy = true },
                    trailing = {
                        ShunjiIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = palette.inkSoft)
                    },
                    last = true,
                )
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "瞬记 · 悬浮速记 1.4.3\n无需账号，不做云同步",
                color = palette.inkSoft.copy(alpha = 0.7f),
                fontSize = 12.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("权限与隐私") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "瞬记不申请联网权限，正文、标签与图片只写入本机数据库和应用私有目录；没有账号体系、没有云同步，也不做使用统计。",
                        color = palette.inkSoft,
                        fontSize = 15.sp,
                        lineHeight = 24.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "悬浮窗：展示悬浮球入口，可在系统设置随时关闭。\n" +
                            "通知：前台服务通知已设为隐藏频道，不显示在通知栏，也不含记录正文。\n" +
                            "相册 / 相机：只在添加图片时读取所选内容。\n" +
                            "下载目录：导出 txt 或长图时写入「下载/瞬记」。",
                        color = palette.inkSoft,
                        fontSize = 15.sp,
                        lineHeight = 24.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "卸载前请先在设置中导出备份；清空数据不可恢复。",
                        color = palette.accent,
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacy = false }) {
                    Text("知道了", color = palette.accent)
                }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
        )
    }

    if (showDndDialog) {
        var start by remember { mutableStateOf(settings.dndStart) }
        var end by remember { mutableStateOf(settings.dndEnd) }
        AlertDialog(
            onDismissRequest = { showDndDialog = false },
            title = { Text("免打扰时段") },
            text = {
                Column {
                    Text(
                        "时段内悬浮球与贴边短条会隐藏，到点自动恢复。",
                        color = palette.inkSoft,
                        fontSize = 14.5.sp,
                        lineHeight = 23.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    TimeStepRow(
                        label = "开始",
                        minutes = start,
                        onMinus = { start = (start - 30 + 1440) % 1440 },
                        onPlus = { start = (start + 30) % 1440 },
                    )
                    Spacer(Modifier.height(10.dp))
                    TimeStepRow(
                        label = "结束",
                        minutes = end,
                        onMinus = { end = (end - 30 + 1440) % 1440 },
                        onPlus = { end = (end + 30) % 1440 },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    store.prefs.setDndRange(start, end)
                    showDndDialog = false
                }) { Text("保存", color = palette.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showDndDialog = false }) { Text("取消", color = palette.inkSoft) }
            },
            containerColor = palette.surface,
            titleContentColor = palette.ink,
        )
    }
}

private fun openAppSettings(context: android.content.Context) {
    val intent = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(android.net.Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openNotificationSettings(context: android.content.Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.parse("package:${context.packageName}"))
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@Composable
private fun SettingGroup(title: String, content: @Composable () -> Unit) {
    val palette = LocalShunji.current
    Text(
        title,
        modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 9.dp),
        color = palette.inkSoft,
        fontSize = 13.sp,
        letterSpacing = 1.2.sp,
        fontWeight = FontWeight.SemiBold,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = palette.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, palette.line.copy(alpha = 0.72f)),
        shadowElevation = 1.dp,
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
    last: Boolean = false,
) {
    val palette = LocalShunji.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
                .padding(horizontal = 17.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = when {
                        danger -> palette.accent
                        !enabled -> palette.inkSoft.copy(alpha = 0.55f)
                        else -> palette.ink
                    },
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, color = palette.inkSoft, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            trailing()
        }
        if (!last) {
            Box(
                Modifier
                    .padding(start = 17.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.line.copy(alpha = 0.68f))
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    last: Boolean = false,
) {
    val palette = LocalShunji.current
    SettingRow(
        title = title,
        subtitle = subtitle,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = palette.paper,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.inkSoft,
                    uncheckedTrackColor = palette.paperDeep,
                    uncheckedBorderColor = palette.line,
                ),
            )
        },
        last = last,
    )
}

@Composable
private fun SettingChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    last: Boolean = false,
) {
    val palette = LocalShunji.current
    Column {
        Column(Modifier.padding(start = 17.dp, end = 17.dp, top = 16.dp, bottom = 15.dp)) {
            Text(title, color = palette.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(11.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (label, value) ->
                    val active = selected == value ||
                        (title == "字号" && runCatching { selected.toFloat() == value.toFloat() }.getOrDefault(false))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelect(value) },
                        shape = RoundedCornerShape(50),
                        color = if (active) palette.ink else Color.Transparent,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (active) palette.ink else palette.line.copy(alpha = 0.85f)
                        ),
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                            color = if (active) palette.paper else palette.inkSoft,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
        if (!last) {
            Box(
                Modifier
                    .padding(start = 17.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.line.copy(alpha = 0.68f))
            )
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val palette = LocalShunji.current
    Column(Modifier.padding(start = 17.dp, end = 17.dp, top = 15.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = palette.ink, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(valueLabel, color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0.3f..1f,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.line,
            ),
        )
    }
}

@Composable
private fun TimeStepRow(
    label: String,
    minutes: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val palette = LocalShunji.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.inkSoft, fontSize = 15.sp, modifier = Modifier.width(56.dp))
        StepButton("−", onMinus)
        Text(
            TimeFmt.formatMinutes(minutes),
            color = palette.ink,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        StepButton("+", onPlus)
    }
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    val palette = LocalShunji.current
    Surface(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = palette.paperDeep,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, color = palette.ink, fontSize = 21.sp)
        }
    }
}
