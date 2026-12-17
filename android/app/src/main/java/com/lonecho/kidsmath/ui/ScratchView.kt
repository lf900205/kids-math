package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * 草稿本 / 空白书写区：笔 / 手指自由写（不识别）。
 * - 笔迹局部刷新（只重绘笔尖附近一小块）；
 * - 支持电磁笔橡皮擦（MotionEvent.TOOL_TYPE_ERASER，或笔身侧键）——擦掉经过的笔迹。
 */
class ScratchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private val paint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    private val strokes = ArrayList<InkStroke>()
    private var current: InkStroke? = null
    private var erasing = false
    private var lastX = 0f
    private var lastY = 0f
    private val eraseRadius = 14f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (s in strokes) canvas.drawPath(s.path, paint)
    }

    private fun isEraser(event: MotionEvent): Boolean {
        val tool = event.getToolType(0)
        if (tool == MotionEvent.TOOL_TYPE_ERASER) return true
        if (tool == MotionEvent.TOOL_TYPE_STYLUS) {
            val btn = event.getButtonState()
            if ((btn and MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) return true
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                if (isEraser(event)) {
                    erasing = true
                    eraseAt(x, y)
                    lastX = x; lastY = y
                    return true
                }
                erasing = false
                val s = InkStroke()
                s.add(x, y)
                strokes.add(s)
                current = s
                lastX = x; lastY = y
                dirtyBox(x, y, x, y, paint.strokeWidth + 2f)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (erasing) {
                    for (h in 0 until event.historySize) eraseAt(event.getHistoricalX(h), event.getHistoricalY(h))
                    eraseAt(x, y)
                    lastX = x; lastY = y
                    return true
                }
                val s = current ?: return false
                var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
                var lx = lastX; var ly = lastY
                for (h in 0 until event.historySize) {
                    val hx = event.getHistoricalX(h); val hy = event.getHistoricalY(h)
                    if (Math.hypot((hx - lx).toDouble(), (hy - ly).toDouble()) < 1.2) continue
                    s.add(hx, hy)
                    if (hx < l) l = hx; if (hx > r) r = hx
                    if (hy < t) t = hy; if (hy > b) b = hy
                    lx = hx; ly = hy
                }
                if (Math.hypot((x - lx).toDouble(), (y - ly).toDouble()) >= 1.2) {
                    s.add(x, y)
                    if (x < l) l = x; if (x > r) r = x
                    if (y < t) t = y; if (y > b) b = y
                }
                lastX = x; lastY = y
                if (r >= l) dirtyBox(l, t, r, b, paint.strokeWidth + 2f)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!erasing) current?.add(x, y)
                erasing = false
                current = null
                parent?.requestDisallowInterceptTouchEvent(false)
                dirtyBox(lastX, lastY, x, y, paint.strokeWidth + 2f)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun eraseAt(x: Float, y: Float) {
        if (InkStroke.eraseIn(strokes, x, y, eraseRadius)) {
            dirtyBox(x - eraseRadius, y - eraseRadius, x + eraseRadius, y + eraseRadius, 4f * density)
        }
    }

    private fun dirtyBox(l: Float, t: Float, r: Float, b: Float, pad: Float) {
        val il = (l - pad).toInt().coerceAtLeast(0)
        val it = (t - pad).toInt().coerceAtLeast(0)
        val ir = (r + pad).toInt().coerceAtMost(width)
        val ib = (b + pad).toInt().coerceAtMost(height)
        if (ir > il && ib > it) invalidate(il, it, ir, ib) else invalidate()
    }

    fun clear() {
        strokes.clear()
        current = null
        invalidate()
    }

    fun isEmpty(): Boolean = strokes.isEmpty()

    /** 导出透明底笔迹位图（手指模式缩略显示在括号里）。 */
    fun exportBitmap(): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (s in strokes) c.drawPath(s.path, paint)
        return bmp
    }
}
