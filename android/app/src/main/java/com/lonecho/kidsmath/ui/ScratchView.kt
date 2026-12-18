package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * 草稿本 / 空白书写区：笔 / 手指自由写（不识别）。
 *
 * 墨水屏手写延迟优化（关键，勿回退）：
 * - 笔迹直接画进一张位图，MOVE 时只画新增的一小段，每帧耗时与笔画长度无关；
 * - 每次 MOVE 只 postInvalidateOnAnimation 重绘笔尖附近一小块，一帧最多一次；
 * - ACTION_DOWN 时 requestUnbufferedDispatch，让笔事件立刻送达；
 * - 支持电磁笔橡皮擦（TOOL_TYPE_ERASER / 笔身侧键）局部擦除。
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
        isAntiAlias = false
    }
    private val strokes = ArrayList<InkStroke>()
    private var ink: Bitmap? = null
    private var inkCanvas: Canvas? = null
    private var erasing = false
    private var lastX = 0f
    private var lastY = 0f
    private val eraseRadius = 14f * density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildInk()
    }

    private fun rebuildInk() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        ink?.recycle()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        for (s in strokes) c.drawPath(s.path, paint)
        ink = b
        inkCanvas = c
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val b = ink ?: return
        if (!b.isRecycled) canvas.drawBitmap(b, 0f, 0f, null)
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
                requestUnbufferedDispatch(event)
                parent?.requestDisallowInterceptTouchEvent(true)
                if (isEraser(event)) {
                    erasing = true
                    eraseAt(x, y)
                    lastX = x; lastY = y
                    return true
                }
                erasing = false
                val c = inkCanvas
                if (c == null) { rebuildInk(); if (inkCanvas == null) return false }
                val s = InkStroke()
                s.add(x, y)
                strokes.add(s)
                inkCanvas?.drawPoint(x, y, paint)
                lastX = x; lastY = y
                invalidateArea(x, y, x, y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (erasing) {
                    for (h in 0 until event.historySize) eraseAt(event.getHistoricalX(h), event.getHistoricalY(h))
                    eraseAt(x, y)
                    lastX = x; lastY = y
                    return true
                }
                val c = inkCanvas ?: return false
                val s = strokes.lastOrNull() ?: return false
                var lx = lastX
                var ly = lastY
                var minL = Float.MAX_VALUE
                var minT = Float.MAX_VALUE
                var maxR = -Float.MAX_VALUE
                var maxB = -Float.MAX_VALUE
                for (h in 0 until event.historySize) {
                    val hx = event.getHistoricalX(h)
                    val hy = event.getHistoricalY(h)
                    if (Math.hypot((hx - lx).toDouble(), (hy - ly).toDouble()) < 1.0) continue
                    s.add(hx, hy)
                    c.drawLine(lx, ly, hx, hy, paint)
                    if (hx < minL) minL = hx
                    if (hx > maxR) maxR = hx
                    if (hy < minT) minT = hy
                    if (hy > maxB) maxB = hy
                    lx = hx; ly = hy
                }
                if (Math.hypot((x - lx).toDouble(), (y - ly).toDouble()) >= 1.0) {
                    s.add(x, y)
                    c.drawLine(lx, ly, x, y, paint)
                    if (x < minL) minL = x
                    if (x > maxR) maxR = x
                    if (y < minT) minT = y
                    if (y > maxB) maxB = y
                }
                lastX = x; lastY = y
                if (maxR >= minL) invalidateArea(minL, minT, maxR, maxB) else invalidateArea(x, y, x, y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                erasing = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidateArea(x, y, x, y)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun eraseAt(x: Float, y: Float) {
        if (InkStroke.eraseIn(strokes, x, y, eraseRadius)) {
            // 擦除后整张位图重画（擦除是低频操作，不影响书写流畅度）
            rebuildInk()
            invalidate()
        }
    }

    private fun invalidateArea(l: Float, t: Float, r: Float, b: Float) {
        val pad = paint.strokeWidth + 2f
        val il = (minOf(l, r) - pad).toInt().coerceAtLeast(0)
        val it = (minOf(t, b) - pad).toInt().coerceAtLeast(0)
        val ir = (maxOf(l, r) + pad).toInt().coerceAtMost(width)
        val ib = (maxOf(t, b) + pad).toInt().coerceAtMost(height)
        if (ir > il && ib > it) postInvalidateOnAnimation(il, it, ir, ib) else postInvalidateOnAnimation()
    }

    fun clear() {
        strokes.clear()
        inkCanvas?.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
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
