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
 * 手写板（草稿本 / 手写答题区）：手指或触控笔在区域里自由写，黑白墨水屏友好，无动画。
 * 不依赖任何识别模型——识别由 App 的 Handwriting 输入法或调用方处理；这里只负责「画」和「清空」。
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
    /** 笔迹变化回调（用于「写了就显示」等）。 */
    var onChanged: (() -> Unit)? = null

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
                onChanged?.invoke()
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                current?.lineTo(event.x, event.y)
                onChanged?.invoke()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current?.lineTo(event.x, event.y)
                current = null
                onChanged?.invoke()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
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
