package com.shunji.app.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * 悬浮球本体：不依赖 Compose，绘制与触摸都在这一层完成，
 * 球体与贴边短条共用同一个窗口，切换形态只改窗口尺寸与绘制内容。
 */
class BallView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        fun onTap()
        fun onDragStart()
        fun onMove(dx: Float, dy: Float)
        fun onDragEnd()
    }

    enum class Mode { BALL, STRIP }

    var mode: Mode = Mode.BALL
        set(value) {
            field = value
            invalidate()
        }

    var ballSizePx: Int = dp(52)
    var touchWidthPx: Int = dp(28)
    var stripWidthPx: Int = dp(8)
    var side: String = "right"
    var isDark: Boolean = false
    var dimmed: Boolean = false

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var pressed = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("serif", Typeface.BOLD)
        textAlign = Paint.Align.LEFT
    }
    private val glyphBounds = Rect()
    private val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stripBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            MeasureSpec.getSize(heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mode == Mode.BALL) drawBall(canvas) else drawStrip(canvas)
    }

    private fun drawBall(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - dp(0.5f)
        val pressScale = if (pressed) 0.93f else 1f
        val r = radius * pressScale

        ballPaint.shader = RadialGradient(
            cx - r * 0.35f, cy - r * 0.4f, r * 1.6f,
            intArrayOf(0xFFF09073.toInt(), 0xFFC6533A.toInt(), 0xFF9E3B26.toInt()),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, ballPaint)
        ballPaint.shader = null

        ringPaint.color = 0x44FFF6E8
        canvas.drawCircle(cx, cy, r - dp(3.4f), ringPaint)

        glyphPaint.color = 0xFFFFF7EC.toInt()
        glyphPaint.textSize = r * 1.0f
        glyphPaint.getTextBounds("记", 0, 1, glyphBounds)
        // 用字形实际墨迹边界居中，避免衬线字体的左右留白与基线造成视觉偏心。
        val glyphX = cx - glyphBounds.exactCenterX()
        val glyphBaseline = cy - glyphBounds.exactCenterY()
        canvas.drawText("记", glyphX, glyphBaseline, glyphPaint)

        ringPaint.color = 0x40FFFFFF
        canvas.drawCircle(cx, cy, r - dp(1f), ringPaint)
    }

    private fun drawStrip(canvas: Canvas) {
        val w = stripWidthPx.toFloat()
        val h = height.toFloat()
        val left = if (side == "left") 0f else width - w
        val rect = RectF(left, dp(1f), left + w, h - dp(1f))
        val radius = w / 2f

        stripPaint.shader = LinearGradient(
            rect.left, 0f, rect.right, 0f,
            if (isDark) intArrayOf(0xCCF08D70.toInt(), 0x883A241D.toInt())
            else intArrayOf(0xD6C6533A.toInt(), 0x997F2F1F.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, radius, radius, stripPaint)
        stripPaint.shader = null

        stripBorder.color = if (isDark) 0x66F5EFE6.toInt() else 0x55FFF6E8.toInt()
        stripBorder.strokeWidth = dp(1f)
        canvas.drawRoundRect(rect, radius, radius, stripBorder)

        dotPaint.color = 0xCCFFF6E8.toInt()
        val cx = rect.centerX()
        val cy = rect.centerY()
        val gap = dp(5.2f)
        canvas.drawCircle(cx, cy - gap, dp(1.15f), dotPaint)
        canvas.drawCircle(cx, cy, dp(1.15f), dotPaint)
        canvas.drawCircle(cx, cy + gap, dp(1.15f), dotPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = true
                dragging = false
                downX = event.rawX
                downY = event.rawY
                lastX = event.rawX
                lastY = event.rawY
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - lastX
                val dy = event.rawY - lastY
                if (!dragging && hypot(event.rawX - downX, event.rawY - downY) > touchSlop) {
                    dragging = true
                    listener.onDragStart()
                }
                if (dragging) {
                    if (abs(dx) > 0.01f || abs(dy) > 0.01f) listener.onMove(dx, dy)
                }
                lastX = event.rawX
                lastY = event.rawY
                return true
            }

            MotionEvent.ACTION_UP -> {
                pressed = false
                invalidate()
                if (dragging) {
                    listener.onDragEnd()
                } else {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    performClick()
                }
                dragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                pressed = false
                if (dragging) listener.onDragEnd()
                dragging = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        listener.onTap()
        return true
    }

    private fun dp(value: Float): Float = value * density
    private fun dp(value: Int): Int = (value * density).toInt()
}
