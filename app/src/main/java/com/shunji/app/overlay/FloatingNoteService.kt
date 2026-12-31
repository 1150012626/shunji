package com.shunji.app.overlay

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import com.shunji.app.MainActivity
import com.shunji.app.R
import com.shunji.app.data.NoteCategories
import com.shunji.app.data.NoteRepository
import com.shunji.app.util.AppPrefs
import com.shunji.app.util.DockSide
import com.shunji.app.util.FloatingDockGeometry
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * 悬浮速记。
 *
 * 和声物记的悬浮窗一样，这里使用系统无障碍服务作为悬浮层宿主：
 * - 悬浮球与速记面板都是 TYPE_ACCESSIBILITY_OVERLAY 窗口，不需要 SYSTEM_ALERT_WINDOW；
 * - 前台保活使用 IMPORTANCE_NONE 的隐藏通知渠道，通知栏里不会出现常驻通知；
 * - 服务不读取无障碍事件内容，只借用无障碍服务的窗口能力。
 */
class FloatingNoteService : AccessibilityService() {

    private val windowManager: WindowManager by lazy {
        getSystemService(WINDOW_SERVICE) as WindowManager
    }
    private val repository: NoteRepository by lazy { NoteRepository.get(this) }

    private var serviceActive = false
    private var foregroundPromoted = false

    private var ballView: FrameLayout? = null
    private var ballLabel: TextView? = null
    private var ballParams: WindowManager.LayoutParams? = null
    private var ballAttached = false
    private var ballHidden = false
    private var ballDockSide: DockSide? = null
    private var ballAnimator: ValueAnimator? = null
    private var ballAnimationTargetX = 0

    private var panelView: FrameLayout? = null
    private var panelEdit: EditText? = null
    private var panelEditBox: ScrollView? = null
    private var panelSave: TextView? = null

    private var currentDraft: String = ""
    private var currentCategory: String = NoteCategories.first()
    private var currentPinned: Boolean = false
    private var wenKaiTypeface: Typeface? = null

    private val density: Float get() = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density
    private fun dpInt(value: Float): Int = dp(value).toInt().coerceAtLeast(1)

    private fun overlayPrefs() = getSharedPreferences(OVERLAY_PREFS, Context.MODE_PRIVATE)

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceActive = true
        promoteToHiddenForeground()
        attachBall()
    }

    /** 只负责把服务声明为前台服务，通知渠道本身是 IMPORTANCE_NONE，不会在通知栏出现。 */
    private fun promoteToHiddenForeground() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "悬浮速记运行状态",
                NotificationManager.IMPORTANCE_NONE
            ).apply {
                description = "仅用于系统要求的前台服务，渠道已设为隐藏，不会在通知栏显示常驻通知。"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("瞬记悬浮速记")
            .setContentText("悬浮球正在待命")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        val result = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
        foregroundPromoted = result.isSuccess
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        cancelBallAnimation(snapToTarget = true)
        if (panelView != null) {
            // 旋转或深浅色切换时保留草稿，重新铺设浮层配色。
            closePanel(restoreBall = false, resetDraft = false)
            openPanel()
        } else {
            ballParams?.let { params ->
                clampBallParams(params)
                if (ballAttached) {
                    runCatching { windowManager.updateViewLayout(ballView, params) }
                }
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        serviceActive = false
        teardownOverlay()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        serviceActive = false
        teardownOverlay()
        super.onDestroy()
    }

    private fun teardownOverlay() {
        cancelBallAnimation(snapToTarget = false)
        closePanel(restoreBall = false, resetDraft = true)
        if (ballAttached) {
            runCatching { windowManager.removeViewImmediate(ballView) }
        }
        ballAttached = false
        ballView = null
        ballLabel = null
        ballParams = null
        ballHidden = false
        ballDockSide = null
        if (foregroundPromoted) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            foregroundPromoted = false
        }
    }

    // ---------------------------------------------------------------------
    // 悬浮球
    // ---------------------------------------------------------------------

    private fun attachBall() {
        if (!serviceActive || ballAttached) return
        val palette = readPalette()
        val view = ballView ?: buildBallView(palette).also { ballView = it }
        val params = ballParams ?: buildBallParams().also { ballParams = it }
        clampBallParams(params)
        applyBallAppearance(palette)
        runCatching { windowManager.addView(view, params) }
            .onSuccess { ballAttached = true }
    }

    private fun screenBounds(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds
        } else {
            Rect(0, 0, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        }
    }

    private fun buildBallParams(): WindowManager.LayoutParams {
        val size = dpInt(BALL_SIZE_DP)
        val bounds = screenBounds()
        val prefs = overlayPrefs()
        val defaultX = FloatingDockGeometry.expandedX(
            DockSide.RIGHT,
            bounds.width(),
            size,
            dpInt(EDGE_REST_MARGIN_DP)
        )
        val defaultY = max(0, (bounds.height() * 0.63f).toInt())
        val savedX = prefs.getInt(KEY_BALL_X, defaultX)
        val savedY = prefs.getInt(KEY_BALL_Y, defaultY)
        val savedHidden = prefs.getBoolean(KEY_BALL_HIDDEN, false)
        if (savedHidden) {
            ballHidden = true
            ballDockSide = parseDockSide(prefs.getString(KEY_BALL_SIDE, null))
        } else {
            ballHidden = false
            ballDockSide = null
            if (!prefs.contains(KEY_BALL_HIDDEN)) {
                // 旧版本只保存了坐标。升级后若球原本就在屏幕边缘，直接恢复贴边隐藏。
                val maxX = max(0, bounds.width() - size)
                val side = FloatingDockGeometry.nearestSide(
                    savedX.coerceIn(0, maxX),
                    bounds.width(),
                    size,
                    dpInt(EDGE_SNAP_DISTANCE_DP)
                )
                if (side != null) {
                    ballHidden = true
                    ballDockSide = side
                }
            }
        }
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
        clampBallParams(params)
        return params
    }

    private fun clampBallParams(params: WindowManager.LayoutParams) {
        val size = if (params.width > 0) params.width else dpInt(BALL_SIZE_DP)
        val bounds = screenBounds()
        if (ballHidden) {
            val side = ballDockSide ?: DockSide.RIGHT.also { ballDockSide = it }
            params.x = FloatingDockGeometry.hiddenX(
                side,
                bounds.width(),
                size,
                dpInt(BALL_PEEK_WIDTH_DP)
            )
        } else {
            params.x = params.x.coerceIn(0, max(0, bounds.width() - size))
        }
        params.y = params.y.coerceIn(0, max(0, bounds.height() - size))
    }

    private fun parseDockSide(raw: String?): DockSide =
        if (raw == DockSide.LEFT.name) DockSide.LEFT else DockSide.RIGHT

    private fun saveBallPosition(
        params: WindowManager.LayoutParams,
        logicalX: Int = params.x
    ) {
        val editor = overlayPrefs().edit()
            .putInt(KEY_BALL_X, logicalX)
            .putInt(KEY_BALL_Y, params.y)
            .putBoolean(KEY_BALL_HIDDEN, ballHidden)
        val side = ballDockSide
        if (ballHidden && side != null) {
            editor.putString(KEY_BALL_SIDE, side.name)
        } else {
            editor.remove(KEY_BALL_SIDE)
        }
        editor.apply()
    }

    /** 贴边时缩小文字并把字贴近屏幕可见的一侧；展开时恢复完整的「记」字圆球。 */
    private fun applyBallAppearance(palette: OverlayPalette = readPalette()) {
        val ball = ballView ?: return
        val label = ballLabel ?: return
        val side = ballDockSide
        if (ballHidden && side != null) {
            ball.alpha = 0.82f
            label.textSize = 15f
            label.gravity = Gravity.CENTER_VERTICAL or
                if (side == DockSide.LEFT) Gravity.END else Gravity.START
            val innerPadding = dpInt(3f)
            if (side == DockSide.LEFT) {
                label.setPadding(0, 0, innerPadding, 0)
            } else {
                label.setPadding(innerPadding, 0, 0, 0)
            }
            ball.contentDescription = "瞬记悬浮速记已贴边隐藏，轻点展开，按住可拖动"
        } else {
            ball.alpha = 1f
            label.textSize = 23f
            label.gravity = Gravity.CENTER
            label.setPadding(0, 0, 0, 0)
            ball.contentDescription = "瞬记悬浮速记，轻点打开速记面板，按住可拖动"
        }
        ball.invalidate()
    }

    private fun animateBallToX(targetX: Int, durationMs: Long) {
        cancelBallAnimation(snapToTarget = true)
        val params = ballParams ?: return
        val view = ballView ?: return
        ballAnimationTargetX = targetX
        if (!ballAttached || params.x == targetX) {
            params.x = targetX
            if (ballAttached) {
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            return
        }
        val startX = params.x
        val animator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            addUpdateListener { animation ->
                params.x = animation.animatedValue as Int
                if (ballAttached) {
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (ballAnimator === animation) {
                        ballAnimator = null
                        params.x = targetX
                        if (ballAttached) {
                            runCatching { windowManager.updateViewLayout(view, params) }
                        }
                    }
                }
            })
        }
        ballAnimator = animator
        animator.start()
    }

    private fun cancelBallAnimation(snapToTarget: Boolean) {
        val animator = ballAnimator ?: return
        ballAnimator = null
        animator.removeAllUpdateListeners()
        animator.removeAllListeners()
        animator.cancel()
        if (snapToTarget) {
            ballParams?.let { params ->
                params.x = ballAnimationTargetX
                if (ballAttached) {
                    runCatching { windowManager.updateViewLayout(ballView, params) }
                }
            }
        }
    }

    /** 松手时靠近左右边缘：记录展开位置，滑出屏幕只保留一条可再次拉出的「记」字窄边。 */
    private fun dockBallToSide(side: DockSide) {
        val params = ballParams ?: return
        val bounds = screenBounds()
        val size = dpInt(BALL_SIZE_DP)
        val logicalX = FloatingDockGeometry.expandedX(
            side,
            bounds.width(),
            size,
            dpInt(EDGE_REST_MARGIN_DP)
        )
        ballHidden = true
        ballDockSide = side
        saveBallPosition(params, logicalX)
        applyBallAppearance()
        val targetX = FloatingDockGeometry.hiddenX(
            side,
            bounds.width(),
            size,
            dpInt(BALL_PEEK_WIDTH_DP)
        )
        animateBallToX(targetX, 220L)
    }

    /** 轻点贴边隐藏的窄条：先滑出恢复完整悬浮球，不会直接打开速记面板。 */
    private fun revealBall() {
        if (!ballHidden) return
        val side = ballDockSide ?: return
        val params = ballParams ?: return
        val bounds = screenBounds()
        val size = dpInt(BALL_SIZE_DP)
        val targetX = FloatingDockGeometry.expandedX(
            side,
            bounds.width(),
            size,
            dpInt(EDGE_REST_MARGIN_DP)
        )
        ballHidden = false
        ballDockSide = null
        applyBallAppearance()
        saveBallPosition(params, targetX)
        animateBallToX(targetX, 180L)
    }

    private fun buildBallView(palette: OverlayPalette): FrameLayout {
        val size = dpInt(BALL_SIZE_DP)
        val ball = FrameLayout(this).apply {
            elevation = dp(11f)
            contentDescription = "瞬记悬浮速记，轻点打开速记面板，按住可拖动"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(palette.primaryLight, palette.primary)
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dpInt(1.2f), withAlpha(Color.WHITE, 0x66))
            }
            setOnClickListener {
                if (ballHidden) revealBall() else openPanel()
            }
        }
        val label = TextView(this).apply {
            text = "记"
            textSize = 23f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(Color.WHITE)
            typeface = Typeface.create(wenKai(), Typeface.BOLD)
        }
        ballLabel = label
        ball.addView(
            label,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        ball.setOnTouchListener { view, event ->
            val params = ballParams ?: return@setOnTouchListener false
            if (event.actionMasked == MotionEvent.ACTION_DOWN && ballAnimator != null) {
                return@setOnTouchListener true
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    view.animate().cancel()
                    view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(80L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                        dragging = true
                        view.animate().cancel()
                        view.scaleX = 1f
                        view.scaleY = 1f
                        if (ballHidden) {
                            // 从贴边窄条向外拖动：先恢复完整圆球，再把后续位移交给拖动逻辑。
                            val side = ballDockSide
                            ballHidden = false
                            ballDockSide = null
                            if (side != null) {
                                params.x = FloatingDockGeometry.expandedX(
                                    side,
                                    screenBounds().width(),
                                    dpInt(BALL_SIZE_DP),
                                    dpInt(EDGE_REST_MARGIN_DP)
                                )
                            }
                            applyBallAppearance()
                            startX = params.x
                            startY = params.y
                            downRawX = event.rawX
                            downRawY = event.rawY
                        }
                    }
                    if (dragging) {
                        params.x = startX + (event.rawX - downRawX).toInt()
                        params.y = startY + (event.rawY - downRawY).toInt()
                        clampBallParams(params)
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(100L).start()
                    if (dragging) {
                        clampBallParams(params)
                        runCatching { windowManager.updateViewLayout(view, params) }
                        val bounds = screenBounds()
                        val side = FloatingDockGeometry.nearestSide(
                            params.x,
                            bounds.width(),
                            dpInt(BALL_SIZE_DP),
                            dpInt(EDGE_SNAP_DISTANCE_DP)
                        )
                        if (side != null) {
                            dockBallToSide(side)
                        } else {
                            ballHidden = false
                            ballDockSide = null
                            applyBallAppearance()
                            saveBallPosition(params)
                        }
                    } else if (ballHidden) {
                        revealBall()
                    } else {
                        view.performClick()
                    }
                    dragging = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(100L).start()
                    if (dragging) {
                        clampBallParams(params)
                        runCatching { windowManager.updateViewLayout(view, params) }
                        saveBallPosition(params)
                    }
                    dragging = false
                    true
                }
                else -> false
            }
        }
        return ball
    }

    // ---------------------------------------------------------------------
    // 速记面板
    // ---------------------------------------------------------------------

    private fun openPanel() {
        if (!serviceActive || panelView != null) return
        cancelBallAnimation(snapToTarget = true)
        if (ballAttached) {
            ballView?.animate()?.cancel()
            runCatching { windowManager.removeViewImmediate(ballView) }
            ballAttached = false
        }
        val palette = readPalette()
        val root = OverlayRoot(this).apply {
            setBackgroundColor(palette.scrim)
            clipChildren = false
            isClickable = true
            setOnClickListener { closePanel() }
        }

        val wrapper = FrameLayout(this)
        root.addView(
            wrapper,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            )
        )

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpInt(18f), dpInt(17f), dpInt(18f), dpInt(15f))
            background = roundedFill(palette.surface, 28f, palette.cardBorder, 1f)
            elevation = dp(20f)
            isClickable = true
            setOnClickListener { }
        }
        wrapper.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dpInt(14f), 0, dpInt(14f), dpInt(10f))
            }
        )

        // 标题栏
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val badge = TextView(this).apply {
            text = "记"
            textSize = 20f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.primary)
            typeface = Typeface.create(wenKai(), Typeface.BOLD)
            background = roundedFill(palette.accentSoft, 13f)
        }
        header.addView(badge, LinearLayout.LayoutParams(dpInt(40f), dpInt(40f)))
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpInt(11f), 0, dpInt(6f), 0)
        }
        titles.addView(TextView(this).apply {
            text = "速记一下"
            textSize = 19f
            includeFontPadding = false
            setTextColor(palette.textPrimary)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })
        titles.addView(TextView(this).apply {
            text = "让此刻的念头，轻轻停在这里"
            textSize = 11f
            includeFontPadding = false
            setTextColor(palette.textMuted)
            typeface = Typeface.SANS_SERIF
            setPadding(0, dpInt(5f), 0, 0)
        })
        header.addView(
            titles,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { weight = 1f }
        )
        val close = TextView(this).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.textSecondary)
            typeface = Typeface.SANS_SERIF
            background = roundedFill(palette.surfaceAlt, 19f)
            contentDescription = "关闭速记"
            isClickable = true
            setOnClickListener { closePanel() }
        }
        header.addView(close, LinearLayout.LayoutParams(dpInt(38f), dpInt(38f)))
        card.addView(header)
        card.addView(SpaceView(dpInt(13f)))

        val editorBox = ScrollView(this).apply {
            isFillViewport = true
            background = roundedFill(palette.surfaceAlt, 19f, palette.outline, 1f)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val edit = EditText(this).apply {
            background = null
            setPadding(dpInt(15f), dpInt(14f), dpInt(15f), dpInt(14f))
            setTextColor(palette.textPrimary)
            setHintTextColor(withAlpha(palette.textMuted, 0xCC))
            hint = "想到什么，先写下来…"
            textSize = 18f
            typeface = wenKai()
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setSingleLine(false)
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            setLineSpacing(dp(5f), 1f)
            setHorizontallyScrolling(false)
            isFocusableInTouchMode = true
            isVerticalScrollBarEnabled = true
            if (currentDraft.isNotEmpty()) {
                setText(currentDraft)
                setSelection(currentDraft.length)
            }
        }
        editorBox.addView(
            edit,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        card.addView(editorBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpInt(166f)))
        // 避免未使用字段警告，同时便于将来按配置调整输入区高度。
        panelEditBox = editorBox
        card.addView(TextView(this).apply {
            text = "记录正文 · 霞鹜文楷"
            textSize = 10.5f
            includeFontPadding = false
            setTextColor(palette.textMuted)
            typeface = Typeface.SANS_SERIF
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dpInt(6f)
            leftMargin = dpInt(3f)
        })
        card.addView(SpaceView(dpInt(8f)))

        // 分类
        if (currentCategory !in NoteCategories) currentCategory = NoteCategories.first()
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = mutableListOf<Pair<String, TextView>>()
        NoteCategories.forEach { category ->
            val chip = TextView(this).apply {
                text = category
                textSize = 12f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(dpInt(14f), dpInt(8f), dpInt(14f), dpInt(8f))
                setOnClickListener {
                    currentCategory = category
                    paintChips(chips, palette)
                }
            }
            chips += category to chip
            chipRow.addView(
                chip,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { rightMargin = dpInt(8f) }
            )
        }
        paintChips(chips, palette)
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(chipRow)
        }
        card.addView(
            chipScroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dpInt(10f) }
        )

        // 底部操作
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pinChip = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dpInt(12f), dpInt(8f), dpInt(12f), dpInt(8f))
            isClickable = true
            setOnClickListener {
                currentPinned = !currentPinned
                paintPinChip(this, palette)
            }
        }
        paintPinChip(pinChip, palette)
        footer.addView(
            pinChip,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        footer.addView(
            SpaceView(0),
            LinearLayout.LayoutParams(0, 1, 1f)
        )
        val cancel = TextView(this).apply {
            text = "收起"
            textSize = 13f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.textSecondary)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            setPadding(dpInt(11f), dpInt(10f), dpInt(11f), dpInt(10f))
            isClickable = true
            setOnClickListener { closePanel() }
        }
        footer.addView(
            cancel,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        val save = TextView(this).apply {
            text = "记下来"
            textSize = 13.5f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.onPrimary)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(dpInt(18f), dpInt(11f), dpInt(18f), dpInt(11f))
            background = roundedFill(palette.primary, 16f)
            elevation = dp(2f)
            isClickable = true
            setOnClickListener { saveDraft(edit.text?.toString().orEmpty()) }
        }
        footer.addView(
            save,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { leftMargin = dpInt(4f) }
        )
        card.addView(
            footer,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dpInt(12f) }
        )

        fun refreshSave(enabled: Boolean) {
            save.isEnabled = enabled
            save.isClickable = enabled
            save.alpha = if (enabled) 1f else 0.42f
        }
        refreshSave(edit.text?.toString()?.isNotBlank() == true)
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentDraft = s?.toString().orEmpty()
                refreshSave(currentDraft.isNotBlank())
            }
        })

        // 键盘弹出时把键盘高度让出来；同时避开底部手势条 / 导航栏。
        root.setOnApplyWindowInsetsListener { _, insets ->
            val imeBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.ime()).bottom
            } else {
                0
            }
            val barsBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(WindowInsets.Type.systemBars()).bottom
            } else {
                insets.systemWindowInsetBottom
            }
            val bottomGap = max(imeBottom, barsBottom) + dpInt(8f)
            val lp = wrapper.layoutParams as FrameLayout.LayoutParams
            if (lp.bottomMargin != bottomGap) {
                lp.bottomMargin = bottomGap
                wrapper.layoutParams = lp
            }
            insets
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val added = runCatching { windowManager.addView(root, params) }
        if (added.isFailure) {
            currentDraft = ""
            attachBall()
            return
        }
        panelView = root
        panelEdit = edit
        panelSave = save
        card.alpha = 0f
        card.translationY = dp(30f)
        root.requestApplyInsets()
        root.post {
            card.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(190L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            edit.requestFocus()
            edit.setSelection(edit.text?.length ?: 0)
            root.postDelayed({
                if (panelEdit === edit) {
                    edit.requestFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
                }
            }, 120L)
        }
    }

    private fun paintChips(chips: List<Pair<String, TextView>>, palette: OverlayPalette) {
        chips.forEach { (category, chip) ->
            val selected = category == currentCategory
            chip.isSelected = selected
            chip.background = if (selected) {
                roundedFill(palette.accentSoft, 18f, palette.primary, 1.3f)
            } else {
                roundedFill(palette.background, 18f, palette.outline, 1f)
            }
            chip.setTextColor(if (selected) palette.primary else palette.textSecondary)
            chip.typeface = Typeface.create(
                Typeface.SANS_SERIF,
                if (selected) Typeface.BOLD else Typeface.NORMAL
            )
        }
    }

    private fun paintPinChip(chip: TextView, palette: OverlayPalette) {
        chip.text = if (currentPinned) "★ 已置顶" else "☆ 置顶"
        chip.isSelected = currentPinned
        chip.background = if (currentPinned) {
            roundedFill(palette.accentSoft, 17f, palette.primary, 1.2f)
        } else {
            roundedFill(palette.background, 17f, palette.outline, 1f)
        }
        chip.setTextColor(if (currentPinned) palette.primary else palette.textSecondary)
        chip.typeface = Typeface.create(
            Typeface.SANS_SERIF,
            if (currentPinned) Typeface.BOLD else Typeface.NORMAL
        )
    }

    private fun saveDraft(raw: String) {
        val content = raw.trim()
        if (content.isEmpty()) return
        val category = currentCategory.ifBlank { NoteCategories.first() }
        val addedId = runCatching {
            repository.addNote(content = content, category = category, pinned = currentPinned)
        }.getOrNull()
        if (addedId != null) {
            Toast.makeText(this, "已记入瞬记", Toast.LENGTH_SHORT).show()
            closePanel()
        } else {
            Toast.makeText(this, "保存失败，请再试一次", Toast.LENGTH_SHORT).show()
        }
    }

    private fun closePanel(restoreBall: Boolean = true, resetDraft: Boolean = true) {
        val root = panelView
        if (root != null) {
            panelEdit?.let { edit ->
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(edit.windowToken, 0)
                edit.clearFocus()
            }
            runCatching { windowManager.removeViewImmediate(root) }
        }
        panelView = null
        panelEdit = null
        panelEditBox = null
        panelSave = null
        if (resetDraft) {
            currentDraft = ""
            currentCategory = NoteCategories.first()
            currentPinned = false
        }
        if (restoreBall && serviceActive) {
            attachBall()
        }
    }

    private fun wenKai(): Typeface {
        wenKaiTypeface?.let { return it }
        val loaded = runCatching {
            ResourcesCompat.getFont(this, R.font.lxgw_wenkai)
        }.getOrNull()
        val resolved = loaded ?: Typeface.SERIF
        wenKaiTypeface = resolved
        return resolved
    }

    private fun roundedFill(
        color: Int,
        radiusDp: Float,
        strokeColor: Int? = null,
        strokeDp: Float = 1f
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp)
            setColor(color)
            if (strokeColor != null) setStroke(dpInt(strokeDp), strokeColor)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
    }

    private fun SpaceView(height: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, height)
        }
    }

    private fun readPalette(): OverlayPalette {
        val dark = AppPrefs.isDark(this)
        return if (dark) DARK_PALETTE else LIGHT_PALETTE
    }

    /** 面板窗口在 dispatchKeyEvent 中优先处理返回键：先收起悬浮速记，而不是退出下面的应用。 */
    private inner class OverlayRoot(context: Context) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) {
                    closePanel()
                }
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    companion object {
        private const val OVERLAY_PREFS = "shunji_overlay"
        private const val KEY_BALL_X = "ball_x"
        private const val KEY_BALL_Y = "ball_y"
        private const val KEY_BALL_SIDE = "ball_dock_side"
        private const val KEY_BALL_HIDDEN = "ball_hidden"
        private const val BALL_SIZE_DP = 56f
        private const val BALL_PEEK_WIDTH_DP = 22f
        private const val EDGE_SNAP_DISTANCE_DP = 56f
        private const val EDGE_REST_MARGIN_DP = 6f
        private const val NOTIFICATION_ID = 9528
        private const val CHANNEL_ID = "shunji_overlay_runtime"

        /**
         * 判定方法与声物记读取系统无障碍开关一致：只看系统安全设置里是否启用了本服务，
         * 不依赖静态布尔值，因此从系统设置返回时能立刻显示正确状态。
         */
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, FloatingNoteService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            while (splitter.hasNext()) {
                val name = splitter.next()
                val component = ComponentName.unflattenFromString(name) ?: continue
                if (component == expected) return true
            }
            return false
        }
    }
}

private data class OverlayPalette(
    val primaryLight: Int,
    val primary: Int,
    val onPrimary: Int,
    val background: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val accentSoft: Int,
    val cardBorder: Int,
    val outline: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val scrim: Int
)

private val LIGHT_PALETTE = OverlayPalette(
    primaryLight = 0xFFC96F48.toInt(),
    primary = 0xFFB85C38.toInt(),
    onPrimary = 0xFFFFFFFF.toInt(),
    background = 0xFFF7F2E8.toInt(),
    surface = 0xFFFFFEFB.toInt(),
    surfaceAlt = 0xFFF2EADF.toInt(),
    accentSoft = 0xFFFBEDE4.toInt(),
    cardBorder = 0xFFECE3D5.toInt(),
    outline = 0xFFD8C8B3.toInt(),
    textPrimary = 0xFF2C2520.toInt(),
    textSecondary = 0xFF63584F.toInt(),
    textMuted = 0xFF8E8277.toInt(),
    scrim = 0x731A1410
)

private val DARK_PALETTE = OverlayPalette(
    primaryLight = 0xFFF0AE8B.toInt(),
    primary = 0xFFE59A72.toInt(),
    onPrimary = 0xFF2A1309.toInt(),
    background = 0xFF17120F.toInt(),
    surface = 0xFF211B17.toInt(),
    surfaceAlt = 0xFF2A231D.toInt(),
    accentSoft = 0xFF36251C.toInt(),
    cardBorder = 0xFF372D25.toInt(),
    outline = 0xFF4B3D32.toInt(),
    textPrimary = 0xFFF5ECE1.toInt(),
    textSecondary = 0xFFC8B8A6.toInt(),
    textMuted = 0xFF988A7B.toInt(),
    scrim = 0xA6000000.toInt()
)
