package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/**
 * 题目文字 + 「括号里直接手写」的视图（自己排版，不用蓝框）：
 * 模板里「（##）」渲染成跟题目同字号的「（      ）」——括号里就是可写的地方。
 * - 带笔设备：笔直接写在括号里；
 * - 手指设备：点括号 → 回调 [onBlankTap]，外面弹手写板/数字键盘，结果填回括号；
 * - 「看答案」：把答案写进括号。
 */
class BlankTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun dp(v: Int) = v * density

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(15f)
        color = Color.parseColor("#1F2328")
    }
    private val answerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(15f)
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

    private sealed class Tok {
        data class Txt(val s: String, val w: Float) : Tok()
        data class Blank(val index: Int, val w: Float) : Tok()
        data class Space(val w: Float) : Tok()
        object Newline : Tok()
    }

    private class Placed(val tok: Tok, val x: Float, val line: Int)

    private val placed = ArrayList<Placed>()
    private var tokens: List<Tok> = emptyList()
    private var lineHeight = dp(32)
    private var totalHeight = 0
    private var lastWidth = -1
    private val blankFull = ArrayList<RectF>()
    private val blankInner = ArrayList<RectF>()
    private val strokeLists = ArrayList<MutableList<Path>>()
    private var typed: ArrayList<String> = ArrayList()
    private var images: ArrayList<Bitmap?> = ArrayList()
    private var answers: List<String> = emptyList()
    private var showAnswers = false
    private var currentPath: Path? = null
    private var lastX = 0f
    private var lastY = 0f
    private val blankW: Float get() = dp(58f)

    /** 手指点中某个括号时回调（blankIndex）。 */
    var onBlankTap: ((Int) -> Unit)? = null

    fun setContent(template: String, answers: List<String>, showAnswers: Boolean) {
        this.answers = answers
        this.showAnswers = showAnswers
        val n = template.split("（##）").size - 1
        strokeLists.clear(); repeat(max(0, n)) { strokeLists.add(ArrayList()) }
        typed = ArrayList<String>().apply { repeat(max(0, n)) { add("") } }
        images = ArrayList<Bitmap?>().apply { repeat(max(0, n)) { add(null) } }
        blankFull.clear(); repeat(max(0, n)) { blankFull.add(RectF()) }
        blankInner.clear(); repeat(max(0, n)) { blankInner.add(RectF()) }
        tokens = tokenize(template)
        lastWidth = -1
        placed.clear()
        requestLayout()
        invalidate()
    }

    fun setShowAnswers(show: Boolean) {
        showAnswers = show
        invalidate()
    }

    fun setTyped(index: Int, text: String) {
        if (index !in typed.indices) return
        typed[index] = text
        images[index] = null
        strokeLists[index].clear()
        invalidate()
    }

    fun setImage(index: Int, bmp: Bitmap?) {
        if (index !in images.indices) return
        images[index] = bmp
        typed[index] = ""
        strokeLists[index].clear()
        invalidate()
    }

    private fun tokenize(template: String): List<Tok> {
        val out = ArrayList<Tok>()
        val sb = StringBuilder()
        fun flush() {
            if (sb.isNotEmpty()) {
                val s = sb.toString()
                out.add(Tok.Txt(s, textPaint.measureText(s)))
                sb.setLength(0)
            }
        }
        val blankTok = "（##）"
        var i = 0
        var blankIdx = 0
        while (i < template.length) {
            if (template.startsWith(blankTok, i)) {
                flush()
                out.add(Tok.Blank(blankIdx++, blankW))
                i += blankTok.length
                continue
            }
            val c = template[i]
            when {
                c == '\n' -> { flush(); out.add(Tok.Newline); i++ }
                c == ' ' || c == '　' -> { flush(); out.add(Tok.Space(textPaint.measureText(" "))); i++ }
                c.code < 128 && c.isLetterOrDigit() -> { sb.append(c); i++ }
                else -> { flush(); out.add(Tok.Txt(c.toString(), textPaint.measureText(c.toString()))); i++ }
            }
        }
        flush()
        return out
    }

    private fun doLayout(maxW: Int) {
        if (lastWidth == maxW && placed.isNotEmpty()) return
        lastWidth = maxW
        placed.clear()
        val limit = maxOf(maxW, dp(120).toInt()).toFloat()
        var x = 0f
        var line = 0
        for (t in tokens) {
            when (t) {
                is Tok.Newline -> { x = 0f; line++ }
                is Tok.Space -> { if (x > 0f) x += t.w }
                is Tok.Txt -> {
                    // 标点不放行首
                    val isPunct = t.s.length == 1 && "，。；：、？！）】》”".contains(t.s)
                    if (x + t.w > limit && x > 0f && !isPunct) { line++; x = 0f }
                    placed.add(Placed(t, x, line))
                    x += t.w
                }
                is Tok.Blank -> {
                    if (x + t.w > limit && x > 0f) { line++; x = 0f }
                    placed.add(Placed(t, x, line))
                    val top = line * lineHeight
                    if (t.index in blankFull.indices) blankFull[t.index] = RectF(x, top, x + t.w, top + lineHeight)
                    val parenW = textPaint.measureText("（")
                    if (t.index in blankInner.indices) {
                        blankInner[t.index] = RectF(x + parenW + dp(1), top + dp(2), x + t.w - parenW - dp(1), top + lineHeight - dp(2))
                    }
                    x += t.w
                }
            }
        }
        totalHeight = (line + 1) * lineHeight.toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val targetW = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) dp(320).toInt() else w
        doLayout(targetW - paddingLeft - paddingRight)
        setMeasuredDimension(targetW, resolveSize(totalHeight + paddingTop + paddingBottom, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        doLayout(width - paddingLeft - paddingRight)
        canvas.save()
        canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())
        val fm = textPaint.fontMetrics
        val baselineOffset = (lineHeight - (fm.descent - fm.ascent)) / 2f - fm.ascent
        val parenL = "（"
        val parenR = "）"
        for (p in placed) {
            val top = p.line * lineHeight
            val baseY = top + baselineOffset
            when (val t = p.tok) {
                is Tok.Txt -> canvas.drawText(t.s, p.x, baseY, textPaint)
                is Tok.Space -> {}
                is Tok.Newline -> {}
                is Tok.Blank -> {
                    // 括号和题目同字号
                    canvas.drawText(parenL, p.x, baseY, textPaint)
                    val rw = textPaint.measureText(parenR)
                    canvas.drawText(parenR, p.x + t.w - rw, baseY, textPaint)
                    val inner = blankInner.getOrNull(t.index) ?: continue
                    if (showAnswers) {
                        drawCentered(canvas, inner, answers.getOrNull(t.index) ?: "")
                    } else if (t.index < typed.size && typed[t.index].isNotEmpty()) {
                        drawCentered(canvas, inner, typed[t.index])
                    } else if (t.index < images.size && images[t.index] != null) {
                        drawFitted(canvas, inner, images[t.index]!!)
                    } else {
                        val paths = strokeLists.getOrNull(t.index)
                        if (!paths.isNullOrEmpty()) {
                            canvas.save()
                            canvas.clipRect(inner)
                            for (path in paths) canvas.drawPath(path, strokePaint)
                            canvas.restore()
                        }
                    }
                }
            }
        }
        canvas.restore()
    }

    private fun drawCentered(canvas: Canvas, r: RectF, t: String) {
        val tw = answerPaint.measureText(t)
        val fm = answerPaint.fontMetrics
        val baseline = r.centerY() - (fm.ascent + fm.descent) / 2
        canvas.drawText(t, r.centerX() - tw / 2, baseline, answerPaint)
    }

    private fun drawFitted(canvas: Canvas, r: RectF, bmp: Bitmap) {
        if (bmp.width <= 0 || bmp.height <= 0) return
        val pad = dp(2)
        val availW = r.width() - pad * 2
        val availH = r.height() - pad * 2
        val scale = minOf(availW / bmp.width, availH / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val dst = RectF(r.centerX() - dw / 2, r.centerY() - dh / 2, r.centerX() + dw / 2, r.centerY() + dh / 2)
        canvas.drawBitmap(bmp, null, dst, null)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x - paddingLeft
        val y = event.y - paddingTop
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val i = blankInner.indexOfFirst { it.contains(x, y) }
                if (i < 0) return false
                val tool = event.getToolType(0)
                if (tool == MotionEvent.TOOL_TYPE_FINGER) {
                    onBlankTap?.invoke(i)
                    return true
                }
                val p = Path()
                p.moveTo(x, y)
                strokeLists[i].add(p)
                currentPath = p
                lastX = x; lastY = y
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidateBlank(i)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val p = currentPath ?: return false
                val i = blankIndexOfPath(p)
                var lastHistX = lastX; var lastHistY = lastY
                for (h in 0 until event.historySize) {
                    val hx = event.getHistoricalX(h) - paddingLeft
                    val hy = event.getHistoricalY(h) - paddingTop
                    p.lineTo(hx, hy)
                    dirtyRect(i, lastHistX, lastHistY, hx, hy)
                    lastHistX = hx; lastHistY = hy
                }
                p.lineTo(x, y)
                dirtyRect(i, lastHistX, lastHistY, x, y)
                lastX = x; lastY = y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                currentPath?.lineTo(x, y)
                currentPath = null
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun blankIndexOfPath(p: Path): Int {
        for (i in strokeLists.indices) if (strokeLists[i].contains(p)) return i
        return -1
    }

    private fun dirtyRect(blankIdx: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
        val pad = dp(6)
        val l = minOf(x0, x1) - pad; val r = maxOf(x0, x1) + pad
        val t = minOf(y0, y1) - pad; val b = maxOf(y0, y1) + pad
        invalidate(
            (l + paddingLeft).toInt().coerceAtLeast(0),
            (t + paddingTop).toInt().coerceAtLeast(0),
            (r + paddingLeft).toInt(),
            (b + paddingTop).toInt()
        )
    }

    private fun invalidateBlank(i: Int) {
        val r = blankInner.getOrNull(i) ?: run { invalidate(); return }
        invalidate(
            (r.left + paddingLeft).toInt().coerceAtLeast(0),
            (r.top + paddingTop).toInt().coerceAtLeast(0),
            (r.right + paddingLeft).toInt(),
            (r.bottom + paddingTop).toInt()
        )
    }
}
