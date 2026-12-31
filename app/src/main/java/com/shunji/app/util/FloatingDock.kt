package com.shunji.app.util

/** 悬浮球可以停靠的屏幕侧边。 */
enum class DockSide { LEFT, RIGHT }

/**
 * 悬浮球贴边停靠的纯几何计算，放在 util 包中便于单元测试。
 * 所有参数均为像素，屏幕宽度为悬浮层可用的完整宽度。
 */
object FloatingDockGeometry {

    /**
     * 松手位置距某一侧足够近时返回较近的一侧；在屏幕中间松手则返回 null，保持悬浮球原位。
     */
    fun nearestSide(x: Int, screenWidth: Int, ballSize: Int, snapDistance: Int): DockSide? {
        if (screenWidth <= 0 || ballSize <= 0) return null
        val maxX = (screenWidth - ballSize).coerceAtLeast(0)
        val clampedX = x.coerceIn(0, maxX)
        val distanceToLeft = clampedX
        val distanceToRight = maxX - clampedX
        val nearestDistance = minOf(distanceToLeft, distanceToRight)
        return if (nearestDistance <= snapDistance.coerceAtLeast(0)) {
            if (distanceToLeft <= distanceToRight) DockSide.LEFT else DockSide.RIGHT
        } else {
            null
        }
    }

    /** 展开状态下停靠侧的 x 坐标，与屏幕边缘保留一点呼吸间距。 */
    fun expandedX(side: DockSide, screenWidth: Int, ballSize: Int, edgeMargin: Int): Int {
        val maxX = (screenWidth - ballSize).coerceAtLeast(0)
        val margin = edgeMargin.coerceIn(0, maxX / 2)
        return if (side == DockSide.LEFT) margin else maxX - margin
    }

    /**
     * 隐藏状态下窗口的 x 坐标。窗口仍保留完整球宽，只是大部分移出屏幕，仅露出 peekWidth 宽的边缘。
     * 左侧隐藏时 x 为负数，右侧隐藏时窗口右部越过屏幕右边界。
     */
    fun hiddenX(side: DockSide, screenWidth: Int, ballSize: Int, peekWidth: Int): Int {
        val peek = peekWidth.coerceIn(0, ballSize)
        return if (side == DockSide.LEFT) -(ballSize - peek) else screenWidth - peek
    }
}
