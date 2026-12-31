package com.shunji.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shunji.app.BuildConfig
import com.shunji.app.data.NoteRepository
import com.shunji.app.overlay.FloatingNoteService
import com.shunji.app.ui.theme.AppTheme
import com.shunji.app.ui.theme.NoteBodyStyle
import com.shunji.app.ui.theme.WenKaiFontFamily
import com.shunji.app.util.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    repository: NoteRepository,
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    onBack: () -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val revision by repository.revision.collectAsState()
    val notes by produceState(initialValue = emptyList<com.shunji.app.data.Note>(), key1 = revision) {
        value = withContext(Dispatchers.IO) { repository.listNotes() }
    }
    var overlayEnabled by remember { mutableStateOf(FloatingNoteService.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayEnabled = FloatingNoteService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = colors.textPrimary
                    )
                }
                Column {
                    Text(
                        text = "设置",
                        color = colors.textPrimary,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp
                    )
                    Text(
                        text = "让瞬记更顺手，也更安静",
                        color = colors.textMuted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionLabel("悬浮速记")
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(
                                    if (overlayEnabled) colors.success else colors.warning,
                                    CircleShape
                                )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (overlayEnabled) "已开启 · 悬浮球正在待命" else "未开启",
                            color = colors.textPrimary,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    FeatureLine("轻点「记」悬浮球打开速记卡片；拖到屏幕左右边缘松手会自动吸附并隐藏成窄条，轻点窄条即可展开。")
                    FeatureLine("记录正文使用霞鹜文楷，保存后会立即出现在主页卡片流。")
                    FeatureLine("和声物记一样，悬浮层来自系统无障碍服务，不使用通知栏常驻通知。")
                    FeatureLine("瞬记不会读取屏幕上的文字、图片或其他应用的内容。")
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        )
                    ) {
                        Text(
                            text = if (overlayEnabled) "管理悬浮窗权限" else "去无障碍设置开启悬浮速记",
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    if (!overlayEnabled) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "在系统列表中找到「瞬记 · 悬浮速记」并打开即可，返回后悬浮球会出现。",
                            color = colors.textMuted,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                SectionLabel("外观")
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeChoice(
                            label = "跟随系统",
                            selected = themeMode == AppPrefs.THEME_SYSTEM,
                            onClick = { onThemeModeChange(AppPrefs.THEME_SYSTEM) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeChoice(
                            label = "浅色",
                            selected = themeMode == AppPrefs.THEME_LIGHT,
                            onClick = { onThemeModeChange(AppPrefs.THEME_LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeChoice(
                            label = "深色",
                            selected = themeMode == AppPrefs.THEME_DARK,
                            onClick = { onThemeModeChange(AppPrefs.THEME_DARK) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "暖纸底色配清爽卡片，悬浮速记会跟随这里的深浅色选择。",
                        color = colors.textMuted,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp
                    )
                }

                SectionLabel("记录字体")
                SettingsCard {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = colors.background,
                        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.7f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = "把灵感轻轻放下，\n让每一刻都有迹可循。",
                                style = NoteBodyStyle.copy(
                                    fontSize = 19.sp,
                                    lineHeight = 31.sp,
                                    color = colors.textPrimary
                                )
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(colors.primary, CircleShape)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "霞鹜文楷 · LXGW WenKai",
                                    color = colors.textMuted,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "只有笔记正文、卡片内容以及悬浮输入框使用霞鹜文楷；标题、按钮、时间等界面文字保持清晰的无衬线字体。",
                        color = colors.textSecondary,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }

                SectionLabel("本机记录")
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${notes.size} 条记录",
                                color = colors.textPrimary,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "全部保存在这台手机的本地数据库里，不会上传到网络。",
                                color = colors.textMuted,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 11.5.sp,
                                lineHeight = 18.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(colors.accentSoft, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "记",
                                color = colors.primary,
                                fontFamily = WenKaiFontFamily,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                SectionLabel("关于与许可")
                SettingsCard {
                    Text(
                        text = "瞬记 ${BuildConfig.VERSION_NAME} · 原生重建版",
                        color = colors.textPrimary,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    FeatureLine("界面布局与无通知悬浮窗机制参考开源项目「声物记」（Apache-2.0）。")
                    FeatureLine("内置字体霞鹜文楷采用 SIL Open Font License 1.1，许可文本已随应用打包。")
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/1150012626/shunji")
                                    )
                                )
                            }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "github.com/1150012626/shunji",
                            color = colors.primary,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Text(
                    text = "用一句话，留住一个念头。",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    color = colors.textMuted.copy(alpha = 0.8f),
                    fontFamily = WenKaiFontFamily,
                    fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = AppTheme.colors
    Text(
        text = text,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        color = colors.textSecondary,
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        letterSpacing = 1.sp
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(17.dp),
            content = content
        )
    }
}

@Composable
private fun FeatureLine(text: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .background(colors.primary, CircleShape)
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = colors.textSecondary,
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.5.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun ThemeChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.accentSoft else colors.background,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.primary else colors.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = label,
                color = if (selected) colors.primary else colors.textSecondary,
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.5.sp
            )
        }
    }
}
