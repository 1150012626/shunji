package com.shun.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.shun.app.service.FloatingService
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
    onFinish: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    val palette = LocalShunji.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var overlayGranted by remember { mutableStateOf(FloatingService.isAccessibilityEnabled(context)) }
    var overlayAttempted by rememberSaveable { mutableStateOf(false) }
    var notificationHint by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = FloatingService.isAccessibilityEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.paper)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 14.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SealMark(size = 32.dp, fontSize = 17)
            Spacer(Modifier.width(11.dp))
            Column {
                Text(
                    "瞬",
                    color = palette.ink,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Text("悬浮速记", color = palette.inkSoft, fontSize = 12.sp, letterSpacing = 0.8.sp)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onFinish) {
                Text("跳过", color = palette.inkSoft, fontSize = 14.5.sp)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when (page) {
                        0 -> FloatingIllustration()
                        1 -> OverlayIllustration()
                        else -> WriteIllustration()
                    }
                }
                Spacer(Modifier.height(14.dp))
                when (page) {
                    0 -> {
                        Text(
                            "把记录入口\n压到一次点击",
                            color = palette.ink,
                            fontSize = 30.sp,
                            lineHeight = 41.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                    "开启无障碍悬浮窗后，一枚悬浮球常驻桌面，点开就能写。贴边后收成短条，随时点得回来；在瞬应用内它会自动让开，回到桌面即可看到。",
                            color = palette.inkSoft,
                            fontSize = 15.5.sp,
                            lineHeight = 26.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    1 -> {
                        Text(
                            "一边写，\n一边看得见上文",
                            color = palette.ink,
                            fontSize = 30.sp,
                            lineHeight = 41.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "速记页上半屏输入，下半屏就是最近记录。保存后立刻出现在第一位，不用退出确认。",
                            color = palette.inkSoft,
                            fontSize = 15.5.sp,
                            lineHeight = 26.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    else -> {
                        Text(
                            "先写下第一条",
                            color = palette.ink,
                            fontSize = 30.sp,
                            lineHeight = 41.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "输入即草稿，返回、锁屏、杀进程都不会丢。数据只留在这台手机里，不需要账号。",
                            color = palette.inkSoft,
                            fontSize = 15.5.sp,
                            lineHeight = 26.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(Modifier.height(26.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .size(width = if (index == pagerState.currentPage) 26.dp else 7.dp, height = 7.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == pagerState.currentPage) palette.accent
                            else palette.inkSoft.copy(alpha = 0.25f)
                        )
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        if (pagerState.currentPage == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (overlayGranted) palette.sage else palette.accent)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        overlayGranted -> "无障碍服务已开启，悬浮球随时可用"
                        overlayAttempted -> "尚未开启：可以继续使用桌面图标，稍后在设置里再开"
                        else -> "不开启也能从桌面图标记录，不会反复弹窗"
                    },
                    color = palette.inkSoft,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Button(
            onClick = {
                when {
                    pagerState.currentPage == 0 && !overlayGranted && !overlayAttempted -> {
                        overlayAttempted = true
                        onOpenAccessibilitySettings()
                    }

                    pagerState.currentPage < 2 -> scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }

                    else -> onFinish()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .height(56.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.ink,
                contentColor = palette.paper
            ),
        ) {
            Text(
                when {
                    pagerState.currentPage == 0 && !overlayGranted && !overlayAttempted -> "去开启无障碍服务"
                    pagerState.currentPage < 2 -> "下一步"
                    else -> "开始记录"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(10.dp))
        TextButton(
            onClick = {
                if (pagerState.currentPage > 0) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                } else {
                    notificationHint = !notificationHint
                }
            }
        ) {
            Text(
                if (pagerState.currentPage > 0) "上一步" else "为什么需要无障碍",
                color = palette.inkSoft,
                fontSize = 14.sp
            )
        }
        if (notificationHint) {
            Text(
                "悬浮球和悬浮速记由系统的无障碍服务承载，并由系统以前台方式保活；不申请通知权限、不收集输入，也不会在通知中心留下任何常驻通知。为兼容 vivo / OriginOS 的后台规则，服务声明了窗口内容读取等能力，但源码从不调用读屏、截图或按键拦截 API。不开启时仍可正常使用桌面图标记录。",
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
                color = palette.inkSoft,
                fontSize = 13.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun FloatingIllustration() {
    val palette = LocalShunji.current
    Canvas(Modifier.size(width = 250.dp, height = 260.dp)) {
        val w = size.width
        val h = size.height
        val phoneLeft = w * 0.16f
        val phoneTop = h * 0.04f
        val phoneW = w * 0.58f
        val phoneH = h * 0.88f
        drawRoundRect(
            color = palette.surface,
            topLeft = Offset(phoneLeft, phoneTop),
            size = Size(phoneW, phoneH),
            cornerRadius = CornerRadius(26.dp.toPx()),
        )
        drawRoundRect(
            color = palette.line,
            topLeft = Offset(phoneLeft, phoneTop),
            size = Size(phoneW, phoneH),
            cornerRadius = CornerRadius(26.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
        )
        drawRoundRect(
            color = palette.paperDeep,
            topLeft = Offset(phoneLeft + 14.dp.toPx(), phoneTop + 54.dp.toPx()),
            size = Size(phoneW - 28.dp.toPx(), 26.dp.toPx()),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        listOf(0.34f, 0.43f, 0.52f, 0.61f).forEachIndexed { i, p ->
            drawRoundRect(
                color = if (i == 0) palette.sage.copy(alpha = 0.45f) else palette.line,
                topLeft = Offset(phoneLeft + 16.dp.toPx(), phoneTop + phoneH * p),
                size = Size(phoneW - 32.dp.toPx() - i * 10.dp.toPx(), 8.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
        }
        val cx = phoneLeft + phoneW + 42.dp.toPx()
        val cy = phoneTop + phoneH * 0.62f
        drawCircle(color = palette.accent.copy(alpha = 0.12f), radius = 34.dp.toPx(), center = Offset(cx, cy))
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF8FD1FF), Color(0xFF4296D9), Color(0xFF1E669F)),
                center = Offset(cx - 7.dp.toPx(), cy - 9.dp.toPx()),
                radius = 42.dp.toPx(),
            ),
            radius = 26.dp.toPx(),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = palette.paper.copy(alpha = 0.55f),
            radius = 20.dp.toPx(),
            center = Offset(cx, cy),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
        )
        drawContext.canvas.nativeCanvas.apply {
            val paint = android.graphics.Paint().apply {
                color = 0xFFFFFFFF.toInt()
                textSize = 27.dp.toPx()
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
            }
            drawText("瞬", cx, cy + 9.dp.toPx(), paint)
        }
        drawRoundRect(
            color = palette.accent.copy(alpha = 0.55f),
            topLeft = Offset(w * 0.84f, cy + 58.dp.toPx()),
            size = Size(8.dp.toPx(), 48.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        drawCircle(color = palette.accent, radius = 3.dp.toPx(), center = Offset(w * 0.95f, h * 0.12f))
    }
}

@Composable
private fun OverlayIllustration() {
    val palette = LocalShunji.current
    Box(
        Modifier
            .size(width = 250.dp, height = 260.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(palette.paperDeep)
    ) {
        Column(Modifier.padding(18.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .padding(vertical = 6.dp)
                        .fillMaxWidth(0.82f)
                        .height(9.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.inkSoft.copy(alpha = 0.14f))
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.9f)
                        .height(188.dp)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(palette.surface)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealMark(size = 22.dp, fontSize = 11)
                Spacer(Modifier.width(7.dp))
                Text("速记", color = palette.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .width(50.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.accent)
                ) {
                    Text(
                        "记下",
                        color = palette.paper,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.paperDeep)
            ) {
                Text(
                    "想到什么，先写下来",
                    color = palette.inkSoft,
                    fontFamily = WenKaiFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(11.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("最近记录", color = palette.inkSoft, fontSize = 11.5.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium)
            repeat(2) {
                Row(
                    Modifier
                        .padding(top = 7.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.6f))
                    )
                    Spacer(Modifier.width(9.dp))
                    Box(
                        Modifier
                            .height(8.dp)
                            .fillMaxWidth(0.7f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.line)
                    )
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.accent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "瞬",
                color = palette.paper,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        }
    }
}

@Composable
private fun WriteIllustration() {
    val palette = LocalShunji.current
    Box(
        Modifier
            .size(width = 250.dp, height = 260.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(palette.surface)
    ) {
        Column(Modifier.padding(start = 30.dp, top = 36.dp, end = 26.dp)) {
            Text(
                "今天要记住的三件事",
                color = palette.ink,
                fontFamily = WenKaiFontFamily,
                fontSize = 19.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(14.dp))
            listOf(0.92f, 0.78f, 0.86f, 0.5f).forEachIndexed { index, fraction ->
                Box(
                    Modifier
                        .padding(vertical = 7.dp)
                        .fillMaxWidth(fraction)
                        .height(2.dp)
                        .background(
                            if (index == 3) palette.accent.copy(alpha = 0.5f)
                            else palette.line
                        )
                )
            }
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.accentSoft)
                ) {
                    Text(
                        "未完成\n草稿",
                        color = palette.accent,
                        fontFamily = WenKaiFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier
                    .height(34.dp)
                    .width(82.dp)
                    .clip(RoundedCornerShape(17.dp))
                        .background(palette.accent)
                ) {
                    Text(
                        "记下",
                        color = palette.paper,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
        Text(
            "自动保存",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(22.dp),
            color = palette.inkSoft,
            fontSize = 12.sp
        )
    }
}
