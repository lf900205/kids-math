package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/** 草稿本：笔 / 手指自由写（纯黑白，墨水屏友好；不识别）。 */
class ScratchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val paint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    private val paths = ArrayList<Path>()
    private var current: Path? = null
    private var lastX = 0f
    private var lastY = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (p in paths) canvas.drawPath(p, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val p = Path()
                p.moveTo(event.x, event.y)
                paths.add(p)
                current = p
                lastX = event.x; lastY = event.y
                dirty(lastX, lastY, event.x, event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val p = current ?: return false
                var lx = lastX; var ly = lastY
                for (h in 0 until event.historySize) {
                    val hx = event.getHistoricalX(h); val hy = event.getHistoricalY(h)
                    p.lineTo(hx, hy)
                    dirty(lx, ly, hx, hy)
                    lx = hx; ly = hy
                }
                val x = event.x; val y = event.y
                p.lineTo(x, y)
                dirty(lx, ly, x, y)
                lastX = x; lastY = y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current?.lineTo(event.x, event.y)
                current = null
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 只刷新笔尖周围一小块（墨水屏局部刷新，比整块重绘跟手）。 */
    private fun dirty(x0: Float, y0: Float, x1: Float, y1: Float) {
        val pad = paint.strokeWidth + 2f
        val l = (minOf(x0, x1) - pad).toInt().coerceAtLeast(0)
        val t = (minOf(y0, y1) - pad).toInt().coerceAtLeast(0)
        val r = (maxOf(x0, x1) + pad).toInt().coerceAtMost(width)
        val b = (maxOf(y0, y1) + pad).toInt().coerceAtMost(height)
        if (r > l && b > t) invalidate(l, t, r, b) else invalidate()
    }

    fun clear() {
        paths.clear()
        current = null
        invalidate()
    }

    fun isEmpty(): Boolean = paths.isEmpty()

    /** 把当前笔迹导出成透明底位图（用于手指模式把大书写板笔迹缩略显示在括号里）。 */
    fun exportBitmap(): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (p in paths) c.drawPath(p, paint)
        return bmp
    }
}
