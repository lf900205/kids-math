package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ReplacementSpan
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/**
 * 「括号里直接手写」的题目文本视图：
 * 模板里的「（##）」渲染成一个个小空格（蓝框）。
 *
 * - 带笔设备（电磁笔/stylus）：笔直接写在括号小格里（多个空各写各的）；
 * - 手指设备（普通平板/手机）：点某个括号 → 回调 [onBlankTap]，由外面弹出大书写板或数字键盘，
 *   填好的结果显示在这个括号里（[setTyped] 文字 / [setImage] 笔迹缩略图）。
 * - 点「看答案」时把正确答案填进对应格子。
 */
class InlineBlanksView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun dp(v: Int) = v * density

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(15.5f)
        color = Color.parseColor("#1F2328")
    }
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
        color = Color.parseColor("#2F6BFF")
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F2F6FF")
    }
    private val answerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(15.5f)
        color = Color.parseColor("#1F2328")
        isFakeBoldText = true
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
    }

    private var spannable: Spanned? = null
    private var answers: List<String> = emptyList()
    private var showAnswers = false
    private var layout: StaticLayout? = null
    private var layoutWidth = -1
    private val spans = ArrayList<BlankSpan>()
    private var strokeLists: ArrayList<MutableList<Path>> = ArrayList()
    private var typed: ArrayList<String> = ArrayList()
    private var images: ArrayList<Bitmap?> = ArrayList()
    private var boxes: ArrayList<RectF> = ArrayList()
    private var currentPath: Path? = null
    private var currentBlank = -1

    /** 手指点中某个括号时回调（blankIndex）；带笔设备不会触发。 */
    var onBlankTap: ((Int) -> Unit)? = null

    private inner class BlankSpan(val index: Int, val widthPx: Int) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = widthPx
        override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val r = RectF(x + dp(2), top + dp(2), x + widthPx - dp(2), bottom - dp(2))
            if (r.height() < dp(30)) r.bottom = r.top + dp(30)
            if (index in boxes.indices) boxes[index] = RectF(r)
            canvas.drawRoundRect(r, dp(6), dp(6), fillPaint)
            canvas.drawRoundRect(r, dp(6), dp(6), boxPaint)
            if (showAnswers) {
                drawCenteredText(canvas, r, answers.getOrNull(index) ?: "", answerPaint)
            } else if (index < typed.size && typed[index].isNotEmpty()) {
                drawCenteredText(canvas, r, typed[index], answerPaint)
            } else if (index < images.size && images[index] != null) {
                drawFittedImage(canvas, r, images[index]!!)
            } else {
                val paths = strokeLists.getOrNull(index)
                if (!paths.isNullOrEmpty()) {
                    canvas.save()
                    canvas.clipRect(r)
                    for (p in paths) canvas.drawPath(p, strokePaint)
                    canvas.restore()
                }
            }
        }
    }

    private fun drawCenteredText(canvas: Canvas, r: RectF, t: String, paint: TextPaint) {
        val tw = paint.measureText(t)
        val fm = paint.fontMetrics
        val baseline = r.centerY() - (fm.ascent + fm.descent) / 2
        canvas.drawText(t, r.centerX() - tw / 2, baseline, paint)
    }

    private fun drawFittedImage(canvas: Canvas, r: RectF, bmp: Bitmap) {
        if (bmp.width <= 0 || bmp.height <= 0) return
        val pad = dp(3)
        val availW = r.width() - pad * 2
        val availH = r.height() - pad * 2
        val scale = minOf(availW / bmp.width, availH / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val dst = RectF(r.centerX() - dw / 2, r.centerY() - dh / 2, r.centerX() + dw / 2, r.centerY() + dh / 2)
        canvas.drawBitmap(bmp, null, dst, null)
    }

    /** 设置内容：template 里的 （##） 是空；answers 按顺序对应每个空。 */
    fun setContent(template: String, answers: List<String>, showAnswers: Boolean) {
        this.answers = answers
        this.showAnswers = showAnswers
        val n = template.split("（##）").size - 1
        strokeLists = ArrayList<MutableList<Path>>().apply { repeat(max(0, n)) { add(ArrayList()) } }
        typed = ArrayList<String>().apply { repeat(max(0, n)) { add("") } }
        images = ArrayList<Bitmap?>().apply { repeat(max(0, n)) { add(null) } }
        boxes = ArrayList<RectF>().apply { repeat(max(0, n)) { add(RectF()) } }
        spans.clear()
        val sb = SpannableStringBuilder()
        val parts = template.split("（##）")
        val widthPx = dp(84).toInt()
        var idx = 0
        for (i in parts.indices) {
            sb.append(parts[i])
            if (i < parts.size - 1) {
                val start = sb.length
                sb.append("\u25A1")
                val span = BlankSpan(idx, widthPx)
                sb.setSpan(span, start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spans.add(span)
                idx++
            }
        }
        spannable = sb
        layout = null
        layoutWidth = -1
        requestLayout()
        invalidate()
    }

    fun setShowAnswers(show: Boolean) {
        showAnswers = show
        invalidate()
    }

    /** 手指设备：数字键盘输入的文字填进第 i 个空。 */
    fun setTyped(index: Int, text: String) {
        if (index !in typed.indices) return
        typed[index] = text
        images[index] = null
        strokeLists[index].clear()
        invalidate()
    }

    /** 手指设备：大书写板的笔迹缩略图填进第 i 个空。 */
    fun setImage(index: Int, bmp: Bitmap?) {
        if (index !in images.indices) return
        images[index] = bmp
        typed[index] = ""
        strokeLists[index].clear()
        invalidate()
    }

    private fun ensureLayout(widthPx: Int) {
        val sp = spannable ?: return
        if (layout != null && layoutWidth == widthPx) return
        layoutWidth = widthPx
        layout = StaticLayout.Builder.obtain(sp, 0, sp.length, textPaint, max(1, widthPx))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setLineSpacing(dp(22), 1f)
            .build()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val targetW = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) dp(320).toInt() else w
        ensureLayout(targetW - paddingLeft - paddingRight)
        val h = (layout?.height ?: 0) + paddingTop + paddingBottom
        setMeasuredDimension(targetW, resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureLayout(width - paddingLeft - paddingRight)
        canvas.save()
        canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())
        layout?.draw(canvas)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x - paddingLeft
        val y = event.y - paddingTop
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val i = boxes.indexOfFirst { it.contains(x, y) }
                if (i < 0) return false
                val tool = event.getToolType(0)
                if (tool == MotionEvent.TOOL_TYPE_FINGER) {
                    // 手指：不直接写，交给外面弹大书写板/键盘
                    onBlankTap?.invoke(i)
                    return true
                }
                currentBlank = i
                val p = Path()
                p.moveTo(x, y)
                strokeLists[i].add(p)
                currentPath = p
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val p = currentPath ?: return false
                p.lineTo(x, y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                currentPath?.lineTo(x, y)
                currentPath = null
                currentBlank = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
