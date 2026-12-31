package com.shunji.app.service

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.app.KeyguardManager
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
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

class FloatingService : Service(), BallView.Listener {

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

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        powerManager = getSystemService(POWER_SERVICE) as PowerManager
        keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        appVisible = appForeground
        startForeground(NOTIFICATION_ID, buildNotification())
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_REFRESH -> {
                setupFromPrefs(first = false)
                updateVisibility()
            }

            else -> {
                setupFromPrefs(first = false)
                updateVisibility()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        setupFromPrefs(first = false)
        if (ballView != null) applyLayout()
        updateVisibility()
        if (currentMode == BallView.Mode.BALL && atEdge) scheduleCollapse()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(shrinkRunnable)
        handler.removeCallbacks(screenRestoreCheck)
        mediaJob?.cancel()
        try { unregisterReceiver(batteryReceiver) } catch (_: Throwable) {
        }
        scope.cancel()
        prefs.close()
        removeBall()
        if (instance === this) instance = null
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
                if (!s.ballEnabled || s.collapseStyle == Settings.COLLAPSE_HIDDEN) {
                    stopSelf()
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
        if (!AndroidSettings.canDrawOverlays(this)) return false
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
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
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

    // ------------------------------------------------------------------ 通知

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_floating),
                NotificationManager.IMPORTANCE_NONE
            ).apply {
                description = getString(R.string.channel_desc)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
                enableLights(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            // 1.4.2 使用旧的低重要性频道；Android 不支持修改已创建频道的级别，
            // 因此改用全新的隐藏频道，并移除旧频道，避免通知栏出现常驻条目。
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            manager.createNotificationChannel(channel)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_empty)
            .setContentTitle("瞬记悬浮入口")
            .setContentText("后台悬浮通道（已隐藏）")
            .setOngoing(true)
            .setShowWhen(false)
            .setLocalOnly(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .build()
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

    companion object {
        private const val CHANNEL_ID = "floating_entry_silent_v2"
        private const val LEGACY_CHANNEL_ID = "floating_entry"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.shunji.app.action.STOP_FLOATING"
        const val ACTION_REFRESH = "com.shunji.app.action.REFRESH_FLOATING"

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

        fun sync(context: Context) {
            val prefs = Prefs(context)
            val canDraw = AndroidSettings.canDrawOverlays(context)
            if (prefs.current.onboarded &&
                prefs.current.ballEnabled &&
                canDraw &&
                prefs.current.collapseStyle != Settings.COLLAPSE_HIDDEN
            ) {
                try {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, FloatingService::class.java)
                    )
                } catch (_: Throwable) {
                }
            } else {
                context.stopService(Intent(context, FloatingService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingService::class.java))
        }

        fun openOverlaySettings(context: Context) {
            val intent = Intent(
                AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Throwable) {
                context.startActivity(
                    Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
