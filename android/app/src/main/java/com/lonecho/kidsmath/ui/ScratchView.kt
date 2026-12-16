package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * 手写答题板 / 草稿本：手指或触控笔直接写，黑白墨水屏友好，无动画。
 *
 * 画笔抬起（一笔写完）时回调 [onStrokeEnd]，带这一笔的包围盒与位图（用于内置离线数字识别）。
 * 笔画保存在 [paths]；[clear] 清空。
 */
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
    private var curLeft = 0f; private var curTop = 0f; private var curRight = 0f; private var curBottom = 0f

    /** 一笔写完（手指抬起）时的回调：参数 = 这一笔的包围盒（view 坐标）与这 1 位数字的小图（白底黑字）。 */
    var onStrokeEnd: ((RectF, Bitmap) -> Unit)? = null
    /** 笔迹变化回调。 */
    var onChanged: (() -> Unit)? = null
    /** 是否允许手写（自定义名字，避免和 View.setEnabled 冲突）。 */
    var writable: Boolean = true

    var strokeWidthDp: Float = 3f
        set(value) {
            field = value
            paint.strokeWidth = value * resources.displayMetrics.density
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (p in paths) canvas.drawPath(p, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!writable) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val p = Path()
                p.moveTo(event.x, event.y)
                paths.add(p)
                current = p
                curLeft = event.x; curRight = event.x; curTop = event.y; curBottom = event.y
                onChanged?.invoke()
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                current?.lineTo(event.x, event.y)
                if (event.x < curLeft) curLeft = event.x
                if (event.x > curRight) curRight = event.x
                if (event.y < curTop) curTop = event.y
                if (event.y > curBottom) curBottom = event.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current?.lineTo(event.x, event.y)
                if (event.x < curLeft) curLeft = event.x
                if (event.x > curRight) curRight = event.x
                if (event.y < curTop) curTop = event.y
                if (event.y > curBottom) curBottom = event.y
                current = null
                val box = RectF(curLeft, curTop, curRight, curBottom)
                val bmp = renderStrokeBitmap(box)
                onStrokeEnd?.invoke(box, bmp)
                onChanged?.invoke()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 把当前笔画（或整板）渲染成白底黑字小图，送离线识别。 */
    private fun renderStrokeBitmap(box: RectF): Bitmap {
        val pad = 6f
        val w = maxOf(1, (box.right - box.left + pad * 2).toInt())
        val h = maxOf(1, (box.bottom - box.top + pad * 2).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint().apply {
            color = Color.BLACK; style = Paint.Style.STROKE
            strokeWidth = paint.strokeWidth
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; isAntiAlias = true
        }
        // 只画当前这一笔：current 已置 null，所以用 paths 最后一个
        val last = paths.lastOrNull()
        if (last != null) {
            c.save()
            c.translate(pad - box.left, pad - box.top)
            c.drawPath(last, p)
            c.restore()
        }
        return bmp
    }

    /** 清空。 */
    fun clear() {
        paths.clear()
        current = null
        onChanged?.invoke()
        invalidate()
    }

    fun isEmpty(): Boolean = paths.isEmpty()
}
