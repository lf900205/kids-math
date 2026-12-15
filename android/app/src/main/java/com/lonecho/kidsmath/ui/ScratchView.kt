package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * 草稿本：手指/触控笔在空白区域自由画线，用于竖式计算、画图打草稿。
 * 纯黑白（墨水屏友好），不做平滑动画。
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
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val p = Path()
                p.moveTo(event.x, event.y)
                paths.add(p)
                current = p
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                current?.lineTo(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current?.lineTo(event.x, event.y)
                current = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 清空草稿。 */
    fun clear() {
        paths.clear()
        current = null
        invalidate()
    }

    fun isEmpty(): Boolean = paths.isEmpty()
}
