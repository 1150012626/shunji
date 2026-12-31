package com.shunji.app.service

import android.animation.ValueAnimator
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.app.KeyguardManager
import android.provider.Settings as AndroidSettings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.shunji.app.R
import com.shunji.app.data.Prefs
import com.shunji.app.data.Settings
import com.shunji.app.ui.OverlayNoteActivity
import com.shunji.app.util.TimeFmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.roundToInt

class FloatingService : AccessibilityService(), BallView.Listener {

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var audioManager: AudioManager
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var ballView: BallView? = null
    private var params: WindowManager.LayoutParams? = null
    private var currentMode = BallView.Mode.BALL
    private var currentSide = "right"
    private var anchorFraction = 0.72f
    private var sizePx = 0
    private var touchWidthPx = 0
    private var stripWidthPx = 0
    private var positionX = 0f
    private var positionY = 0f
    private var dragging = false
    private var atEdge = true
    private var pageVisible = false
    private var appVisible = false
    private var mediaHidden = false
    private var quietHidden = false
    private var suppressPrefsApply = false
    private var landscape = false
    private var mediaJob: Job? = null
    private var lowBattery = false
    private var initialized = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_LOW -> {
                    lowBattery = true
                    applyAlpha()
                }

                Intent.ACTION_BATTERY_OKAY -> {
                    lowBattery = false
                    applyAlpha()
                }

                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    updateVisibility()
                    if (shouldShow()) scheduleCollapse()
                    // 解锁过程中 power/isInteractive 状态可能滞后，延迟再核对几次。
                    handler.removeCallbacks(screenRestoreCheck)
                    handler.postDelayed(screenRestoreCheck, 300)
                    handler.postDelayed(screenRestoreCheck, 1000)
                    handler.postDelayed(screenRestoreCheck, 2500)
                }

                Intent.ACTION_SCREEN_OFF -> {
                    updateVisibility()
                }
            }
        }
    }

    private val shrinkRunnable = Runnable {
        if (!dragging && !pageVisible && ballView != null) collapse()
    }

    private val screenRestoreCheck = Runnable {
        updateVisibility()
        if (shouldShow() && currentMode == BallView.Mode.BALL && atEdge) scheduleCollapse()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 参照声物记：无障碍服务连接后立即原地升级为 specialUse 前台服务。
        // 系统回收后台进程的成本更高，避免无障碍服务被省电策略反复解绑/重绑。
        // 使用 IMPORTANCE_NONE 频道且应用不申请通知权限，通知栏不出现常驻通知。
        promoteToForeground()
        strengthenServiceInfo()
        if (initialized) return
        initialized = true
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        powerManager = getSystemService(POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        appVisible = appForeground
        try {
            ContextCompat.registerReceiver(
                this,
                batteryReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_BATTERY_LOW)
                    addAction(Intent.ACTION_BATTERY_OKAY)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_USER_PRESENT)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Throwable) {
        }
        setupFromPrefs(first = true)
        updateVisibility()
        observePrefs()
        observeMedia()
        OverlayGuardService.sync(this)
    }

    /**
     * 与声物记一致：部分 ROM 会忽略 XML 中的按键过滤标志，连接后再声明一次。
     * 这里只声明兼容能力，不读取窗口节点、不截图、不拦截按键；事件回调仍为空。
     */
    private fun strengthenServiceInfo() {
        try {
            serviceInfo = serviceInfo.apply {
                flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            }
        } catch (e: Throwable) {
            Log.w("ShunjiFloating", "更新无障碍服务能力声明失败", e)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    /** 仅声明了按键过滤能力用于系统兼容，不消费任何按键事件。 */
    override fun onKeyEvent(event: KeyEvent?): Boolean = false

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!initialized) return
        landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        setupFromPrefs(first = false)
        if (ballView != null) applyLayout()
        updateVisibility()
        if (currentMode == BallView.Mode.BALL && atEdge) scheduleCollapse()
    }

    override fun onDestroy() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        super.onDestroy()
        OverlayGuardService.sync(this)
        handler.removeCallbacks(shrinkRunnable)
        handler.removeCallbacks(screenRestoreCheck)
        mediaJob?.cancel()
        try { unregisterReceiver(batteryReceiver) } catch (_: Throwable) {
        }
        scope.cancel()
        if (::prefs.isInitialized) prefs.close()
        removeBall()
        if (instance === this) instance = null
        initialized = false
    }

    // ------------------------------------------------------------------ 设置

    private fun setupFromPrefs(first: Boolean) {
        val s = prefs.current
        if (first && s.collapseStyle == Settings.COLLAPSE_STRIP) {
            currentMode = BallView.Mode.STRIP
        }
        currentSide = s.ballSide
        anchorFraction = if (landscape) s.ballYLandscape else s.ballYPortrait
        sizePx = dp(s.ballSizeDp)
        touchWidthPx = dp(maxOf(28, (s.ballSizeDp * 0.56f).roundToInt()))
        stripWidthPx = dp(maxOf(7f, s.ballSizeDp * 8f / 52f))
        if (currentMode == BallView.Mode.BALL && first) {
            // 默认以球体出现，贴边后 1 秒收缩。
        }
        ballView?.apply {
            ballSizePx = sizePx
            touchWidthPx = this@FloatingService.touchWidthPx
            stripWidthPx = this@FloatingService.stripWidthPx
            side = currentSide
            isDark = useDarkStrip()
            invalidate()
        }
        if (ballView != null) applyAlpha()
    }

    private fun observePrefs() {
        scope.launch {
            prefs.state.collectLatest { s ->
                OverlayGuardService.sync(this@FloatingService)
                if (!s.ballEnabled || s.collapseStyle == Settings.COLLAPSE_HIDDEN) {
                    removeBall()
                    return@collectLatest
                }
                val signatureChanged = sizePx != dp(s.ballSizeDp)
                currentSide = s.ballSide
                anchorFraction = if (landscape) s.ballYLandscape else s.ballYPortrait
                setupFromPrefs(first = false)
                if (ballView != null && !dragging && !suppressPrefsApply) {
                    if (s.collapseStyle == Settings.COLLAPSE_HIDDEN) {
                        removeBall()
                    } else {
                        if (signatureChanged || currentMode == BallView.Mode.STRIP) {
                            applyLayout()
                        }
                        applyAlpha()
                        if (signatureChanged || atEdge) scheduleCollapse()
                    }
                }
                updateVisibility()
            }
        }
    }

    private fun observeMedia() {
        mediaJob = scope.launch {
            while (isActive) {
                delay(3000)
                val media = prefs.current.hideOnMedia && landscape && audioManager.isMusicActive
                val quiet = isQuietNow()
                var changed = false
                if (media != mediaHidden) {
                    mediaHidden = media
                    changed = true
                }
                if (quiet != quietHidden) {
                    quietHidden = quiet
                    changed = true
                }
                updateVisibility()
                if (changed && !mediaHidden && !quietHidden) scheduleCollapse()
            }
        }
    }

    private fun isQuietNow(): Boolean {
        val s = prefs.current
        if (!s.dndEnabled) return false
        val now = LocalTime.now()
        val minutes = now.hour * 60 + now.minute
        return TimeFmt.inQuietRange(s.dndStart, s.dndEnd, minutes)
    }

    private fun useDarkStrip(): Boolean {
        return when (prefs.current.theme) {
            Settings.THEME_DARK -> true
            Settings.THEME_LIGHT -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun shouldShow(): Boolean {
        if (!prefs.current.ballEnabled) return false
        // 只在熄屏时隐藏；不用 isKeyguardLocked 判断，部分 ROM 解锁后该状态会滞后，
        // 导致解锁后悬浮球不再出现。
        if (!powerManager.isInteractive) return false
        if (pageVisible || appVisible || mediaHidden || quietHidden) return false
        if (prefs.current.collapseStyle == Settings.COLLAPSE_HIDDEN) return false
        return true
    }

    private fun updateVisibility() {
        if (shouldShow()) {
            if (ballView == null) addBall()
        } else {
            removeBall()
        }
    }

    // ------------------------------------------------------------------ 窗口

    private fun addBall() {
        if (ballView != null) return
        val info = screenInfo()
        val h = sizePx
        val w = if (currentMode == BallView.Mode.BALL) sizePx else touchWidthPx
        atEdge = true
        val y = yFor(h, info)
        val x = if (currentSide == "left") 0 else info.width - w
        positionX = x.toFloat()
        positionY = y.toFloat()

        val view = BallView(this, this).apply {
            mode = currentMode
            ballSizePx = sizePx
            touchWidthPx = this@FloatingService.touchWidthPx
            stripWidthPx = this@FloatingService.stripWidthPx
            side = currentSide
            isDark = useDarkStrip()
            contentDescription = if (mode == BallView.Mode.BALL) "瞬记悬浮球" else "瞬记贴边入口"
        }
        val p = WindowManager.LayoutParams(
            w,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            title = "ShunjiBall"
        }
        ballView = view
        params = p
        try {
            wm.addView(view, p)
        } catch (t: Throwable) {
            ballView = null
            params = null
            return
        }
        applyAlpha()
        if (currentMode == BallView.Mode.BALL && prefs.current.collapseStyle != Settings.COLLAPSE_BALL) {
            scheduleCollapse()
        }
    }

    private fun removeBall() {
        val view = ballView ?: return
        handler.removeCallbacks(shrinkRunnable)
        try {
            wm.removeViewImmediate(view)
        } catch (_: Throwable) {
        }
        ballView = null
        params = null
    }

    private fun applyLayout() {
        val view = ballView ?: return
        val p = params ?: return
        val info = screenInfo()
        val w = if (currentMode == BallView.Mode.BALL) sizePx else touchWidthPx
        p.width = w
        p.height = sizePx
        val y = yFor(sizePx, info)
        val x = if (currentSide == "left") 0 else info.width - w
        p.x = x
        p.y = y
        positionX = x.toFloat()
        positionY = y.toFloat()
        atEdge = true
        view.mode = currentMode
        view.side = currentSide
        try {
            wm.updateViewLayout(view, p)
        } catch (_: Throwable) {
        }
    }

    private fun yFor(height: Int, info: ScreenInfo): Int {
        val available = (info.height - info.top - info.bottom - height).coerceAtLeast(1)
        return (info.top + available * anchorFraction).roundToInt()
    }

    private fun applyAlpha() {
        val view = ballView ?: return
        var target = when {
            currentMode == BallView.Mode.STRIP -> (0.62f * prefs.current.ballAlpha).coerceIn(0.3f, 0.72f)
            prefs.current.collapseStyle == Settings.COLLAPSE_BALL -> prefs.current.ballAlpha * 0.55f
            else -> prefs.current.ballAlpha
        }
        if (lowBattery) target *= 0.62f
        if (prefs.current.collapseStyle == Settings.COLLAPSE_BALL && currentMode == BallView.Mode.BALL && !atEdge) {
            target = prefs.current.ballAlpha
        }
        view.alpha = target.coerceIn(0.18f, 1f)
    }

    private fun scheduleCollapse() {
        handler.removeCallbacks(shrinkRunnable)
        if (prefs.current.collapseStyle == Settings.COLLAPSE_BALL) return
        if (currentMode == BallView.Mode.BALL && !atEdge) return
        handler.postDelayed(shrinkRunnable, 1000)
    }

    private fun collapse() {
        when (prefs.current.collapseStyle) {
            Settings.COLLAPSE_STRIP -> {
                if (currentMode == BallView.Mode.STRIP) {
                    applyAlpha()
                    return
                }
                currentMode = BallView.Mode.STRIP
                atEdge = true
                ballView?.mode = BallView.Mode.STRIP
                ballView?.contentDescription = "瞬记贴边入口"
                applyLayout()
                applyAlpha()
            }

            Settings.COLLAPSE_BALL -> applyAlpha()
            Settings.COLLAPSE_HIDDEN -> {
                removeBall()
            }
        }
    }

    private fun snapToEdge() {
        val view = ballView ?: return
        atEdge = true
        val p = params ?: return
        val info = screenInfo()
        val targetX = if (currentSide == "left") 0 else info.width - sizePx
        val animator = ValueAnimator.ofFloat(positionX, targetX.toFloat()).apply {
            duration = 190
            addUpdateListener { anim ->
                val value = anim.animatedValue as Float
                positionX = value
                p.x = value.roundToInt()
                try {
                    wm.updateViewLayout(view, p)
                } catch (_: Throwable) {
                }
            }
        }
        animator.start()
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        scheduleCollapse()
    }

    private fun persistPosition() {
        val info = screenInfo()
        val available = (info.height - info.top - info.bottom - sizePx).coerceAtLeast(1)
        val fraction = ((positionY - info.top) / available).coerceIn(0.08f, 0.92f)
        suppressPrefsApply = true
        prefs.setBallSide(currentSide, fraction, landscape)
        handler.postDelayed({ suppressPrefsApply = false }, 300)
    }

    // ------------------------------------------------------------------ 触摸

    override fun onTap() {
        // 三级交互：短条 -> 单击展开为悬浮球（只变形态）；再单击球才进入速记页。
        if (currentMode == BallView.Mode.STRIP) {
            handler.removeCallbacks(shrinkRunnable)
            currentMode = BallView.Mode.BALL
            atEdge = true
            ballView?.mode = BallView.Mode.BALL
            ballView?.contentDescription = "瞬记悬浮球"
            applyLayout()
            applyAlpha()
            scheduleCollapse()
            return
        }
        handler.removeCallbacks(shrinkRunnable)
        // 这里不预先隐藏悬浮球：由 OverlayNoteActivity.onStart 再隐藏。
        // 如果启动失败或被系统拦截，悬浮球保持可见，不会凭空消失。
        try {
            val intent = Intent(this, OverlayNoteActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            startActivity(intent)
        } catch (t: Throwable) {
            updateVisibility()
        }
    }

    override fun onDragStart() {
        dragging = true
        handler.removeCallbacks(shrinkRunnable)
    }

    override fun onMove(dx: Float, dy: Float) {
        val view = ballView ?: return
        val p = params ?: return
        val info = screenInfo()
        val w = if (currentMode == BallView.Mode.BALL) sizePx else touchWidthPx
        val minY = info.top
        val maxY = (info.height - info.bottom - sizePx).coerceAtLeast(minY)
        positionY = (positionY + dy).coerceIn(minY.toFloat(), maxY.toFloat())
        if (currentMode == BallView.Mode.BALL) {
            val minX = 0f
            val maxX = (info.width - w).coerceAtLeast(0).toFloat()
            positionX = (positionX + dx).coerceIn(minX, maxX)
            p.x = positionX.roundToInt()
        }
        p.y = positionY.roundToInt()
        try {
            wm.updateViewLayout(view, p)
        } catch (_: Throwable) {
        }
    }

    override fun onDragEnd() {
        dragging = false
        val info = screenInfo()
        if (currentMode == BallView.Mode.BALL) {
            val threshold = dp(24)
            when {
                positionX <= threshold -> {
                    currentSide = "left"
                    snapToEdge()
                }

                positionX + sizePx >= info.width - threshold -> {
                    currentSide = "right"
                    snapToEdge()
                }

                else -> {
                    atEdge = false
                    currentSide = if (positionX + sizePx / 2 < info.width / 2) "left" else "right"
                }
            }
        }
        persistPosition()
        if (currentMode == BallView.Mode.STRIP) {
            applyLayout()
        }
        applyAlpha()
    }

    private fun setAppVisibleInternal(visible: Boolean) {
        appVisible = visible
        updateVisibility()
        if (!visible && currentMode == BallView.Mode.BALL && atEdge) scheduleCollapse()
    }

    fun setPageVisible(visible: Boolean) {
        pageVisible = visible
        if (visible) {
            handler.removeCallbacks(shrinkRunnable)
            updateVisibility()
        } else {
            currentMode = BallView.Mode.BALL
            ballView?.mode = BallView.Mode.BALL
            updateVisibility()
            if (ballView != null) {
                applyLayout()
                applyAlpha()
                scheduleCollapse()
            }
        }
    }

    private fun screenInfo(): ScreenInfo {
        val extra = dp(24)
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val metrics = wm.currentWindowMetrics
                val bounds = metrics.bounds
                val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                ScreenInfo(
                    width = bounds.width(),
                    height = bounds.height(),
                    top = insets.top + extra,
                    bottom = insets.bottom + extra
                )
            } else {
                legacyScreenInfo(extra)
            }
        }.getOrElse { legacyScreenInfo(extra) }
    }

    private fun legacyScreenInfo(extra: Int): ScreenInfo {
        val dm = resources.displayMetrics
        val status = resourceSize("status_bar_height").takeIf { it > 0 } ?: dp(24)
        val nav = resourceSize("navigation_bar_height").takeIf { it > 0 } ?: dp(48)
        return ScreenInfo(dm.widthPixels, dm.heightPixels, status + extra, nav + extra)
    }

    private fun resourceSize(name: String): Int {
        val id = resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 0
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).roundToInt()

    private data class ScreenInfo(val width: Int, val height: Int, val top: Int, val bottom: Int)

    /**
     * 让系统绑定的无障碍服务获得前台服务资格，降低被国产 ROM 省电策略杀掉后
     * “无障碍权限突然消失、过一阵又被系统重绑”的概率。
     *
     * 这里与声物记的保活思路一致：调用 startForeground 时不走 startForegroundService，
     * 并在 Android 14+ 显式声明 FOREGROUND_SERVICE_TYPE_SPECIAL_USE。
     * 应用不声明、不申请 POST_NOTIFICATIONS，且频道为 IMPORTANCE_NONE，
     * 因此通知只作为系统要求的占位存在，不会出现在通知栏。
     * 整段 try/catch：保活失败也不能影响悬浮窗本身。
     */
    private fun promoteToForeground() {
        try {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        FOREGROUND_CHANNEL_ID,
                        "悬浮窗后台运行",
                        NotificationManager.IMPORTANCE_NONE
                    ).apply {
                        description = "无障碍悬浮窗保活通道（不显示在通知栏）"
                        setShowBadge(false)
                        enableVibration(false)
                        enableLights(false)
                        setSound(null, null)
                        lockscreenVisibility = Notification.VISIBILITY_SECRET
                    }
                )
                // 渠道缺失时系统会异步判定前台通知非法并杀进程，先建渠道再前台化。
                if (manager.getNotificationChannel(FOREGROUND_CHANNEL_ID) == null) return
            }
            val notification = Notification.Builder(this, FOREGROUND_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_empty)
                .setContentTitle("瞬记悬浮服务")
                .setContentText("后台悬浮窗运行中")
                .setOngoing(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            // 前台化失败不致命，悬浮层继续由系统绑定的无障碍服务承载。
            Log.w("ShunjiFloating", "无障碍服务前台化失败", e)
        }
    }

    companion object {
        private const val FOREGROUND_CHANNEL_ID = "floating_accessibility_runtime_v1"
        private const val FOREGROUND_NOTIFICATION_ID = 1002

        @Volatile
        private var instance: FloatingService? = null

        @Volatile
        private var appForeground = false

        fun setAppVisible(visible: Boolean) {
            appForeground = visible
            instance?.setAppVisibleInternal(visible)
        }

        fun onPageVisible(visible: Boolean) {
            instance?.setPageVisible(visible)
        }

        /**
         * 无障碍服务由系统绑定和回收，应用不能也不必启动或停止它。
         * 设置变化时只需让已绑定的实例立即刷新悬浮层。
         */
        fun sync(@Suppress("UNUSED_PARAMETER") context: Context) {
            OverlayGuardService.sync(context)
            instance?.let { service ->
                service.handler.post {
                    if (!service.initialized) return@post
                    service.setupFromPrefs(first = false)
                    service.updateVisibility()
                    if (service.currentMode == BallView.Mode.BALL && service.atEdge) {
                        service.scheduleCollapse()
                    }
                }
            }
        }

        fun isAccessibilityEnabled(context: Context): Boolean {
            val expected = ComponentName(context, FloatingService::class.java)
            val enabled = AndroidSettings.Secure.getString(
                context.contentResolver,
                AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabled.split(':').any { entry ->
                entry.isNotBlank() && ComponentName.unflattenFromString(entry.trim()) == expected
            }
        }

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Throwable) {
                context.startActivity(
                    Intent(AndroidSettings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
