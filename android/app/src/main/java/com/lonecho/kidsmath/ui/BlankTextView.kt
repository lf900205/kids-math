package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.TextPaint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/**
 * 题目文字 + 「括号里直接手写」的视图（自己排版，无蓝框）。
 *
 * 墨水屏手写延迟优化（关键，勿回退）：
 * 1. 每个括号的笔迹画进它自己的小位图（ink layer）：MOVE 时只把「新增的那一小段」画进位图，
 *    每帧耗时与笔画已写多长无关（旧实现每帧重画整条 Path，越写越卡、写完才一次性显示）。
 * 2. 每次 MOVE 只 postInvalidateOnAnimation 请求重绘笔尖附近一小块，一帧最多一次，不会堆积。
 * 3. ACTION_DOWN 时 requestUnbufferedDispatch：让系统把笔的事件立刻送来，不按帧合并。
 * 4. 笔迹画笔关抗锯齿（墨水屏上更快更锐利）。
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
        textSize = dp(17f)
        color = Color.parseColor("#1F2328")
    }
    private val answerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(17f)
        color = Color.parseColor("#1F2328")
        isFakeBoldText = true
    }
    private val strokePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.4f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.BLACK
        isAntiAlias = false
    }
    private val eraseRadius = dp(14f)
    private val blankWidth = dp(92f)
    private val lineHeight = dp(46f)

    private sealed class Tok {
        data class Txt(val s: String, val w: Float) : Tok()
        data class Blank(val index: Int, val w: Float) : Tok()
        data class Space(val w: Float) : Tok()
        object Newline : Tok()
    }

    private class Placed(val tok: Tok, val x: Float, val line: Int)

    private val placed = ArrayList<Placed>()
    private var tokens: List<Tok> = emptyList()
    private var totalHeight = 0
    private var lastWidth = -1
    private var blankFull = ArrayList<RectF>()
    private var blankInner = ArrayList<RectF>()
    private var strokeLists: ArrayList<MutableList<InkStroke>> = ArrayList()
    private var inkBmps: ArrayList<Bitmap?> = ArrayList()
    private var inkCanvases: ArrayList<Canvas?> = ArrayList()
    private var typed: ArrayList<String> = ArrayList()
    private var images: ArrayList<Bitmap?> = ArrayList()
    private var answers: List<String> = emptyList()
    private var showAnswers = false
    private var currentStroke: InkStroke? = null
    private var currentInk: Canvas? = null
    private var currentBlank = -1
    private var erasing = false
    private var lastX = 0f
    private var lastY = 0f

    /** 手指点中某个括号时回调（blankIndex）。 */
    var onBlankTap: ((Int) -> Unit)? = null

    fun setContent(template: String, answers: List<String>, showAnswers: Boolean) {
        this.answers = answers
        this.showAnswers = showAnswers
        val n = max(0, template.split("（##）").size - 1)
        recycleInk()
        strokeLists = ArrayList<MutableList<InkStroke>>().apply { repeat(n) { add(ArrayList()) } }
        inkBmps = ArrayList<Bitmap?>().apply { repeat(n) { add(null) } }
        inkCanvases = ArrayList<Canvas?>().apply { repeat(n) { add(null) } }
        typed = ArrayList<String>().apply { repeat(n) { add("") } }
        images = ArrayList<Bitmap?>().apply { repeat(n) { add(null) } }
        blankFull = ArrayList<RectF>().apply { repeat(n) { add(RectF()) } }
        blankInner = ArrayList<RectF>().apply { repeat(n) { add(RectF()) } }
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
        clearInk(index)
        invalidate()
    }

    fun setImage(index: Int, bmp: Bitmap?) {
        if (index !in images.indices) return
        images[index] = bmp
        typed[index] = ""
        strokeLists[index].clear()
        clearInk(index)
        invalidate()
    }

    private fun recycleInk() {
        for (b in inkBmps) b?.recycle()
        inkBmps = ArrayList()
        inkCanvases = ArrayList()
    }

    private fun clearInk(index: Int) {
        val b = inkBmps.getOrNull(index) ?: return
        if (b.isRecycled) { inkBmps[index] = null; inkCanvases[index] = null; return }
        inkCanvases.getOrNull(index)?.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
    }

    /** 取（必要时创建）某个括号的笔迹位图；尺寸跟括号内框一致。 */
    private fun ensureInk(index: Int, inner: RectF): Canvas? {
        if (index !in inkBmps.indices) return null
        val w = inner.width().toInt()
        val h = inner.height().toInt()
        if (w <= 0 || h <= 0) return null
        val old = inkBmps[index]
        if (old != null && !old.isRecycled && old.width == w && old.height == h) {
            return inkCanvases[index]
        }
        old?.recycle()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (s in strokeLists.getOrNull(index).orEmpty()) c.drawPath(s.path, strokePaint)
        inkBmps[index] = bmp
        inkCanvases[index] = c
        return c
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
                out.add(Tok.Blank(blankIdx++, blankWidth))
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
                        blankInner[t.index] = RectF(x + parenW + dp(1), top + dp(3), x + t.w - parenW - dp(1), top + lineHeight - dp(3))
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
        val clip = Rect()
        canvas.getClipBounds(clip)
        val clipTop = clip.top - paddingTop
        val clipBottom = clip.bottom - paddingTop
        for (p in placed) {
            val top = p.line * lineHeight
            if (top + lineHeight < clipTop || top > clipBottom) continue
            val baseY = top + baselineOffset
            when (val t = p.tok) {
                is Tok.Txt -> canvas.drawText(t.s, p.x, baseY, textPaint)
                is Tok.Space -> {}
                is Tok.Newline -> {}
                is Tok.Blank -> {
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
                        var bmp = inkBmps.getOrNull(t.index)
                        if (bmp != null && !bmp.isRecycled &&
                            (bmp.width != inner.width().toInt() || bmp.height != inner.height().toInt())
                        ) {
                            bmp = null
                            ensureInk(t.index, inner)
                            bmp = inkBmps.getOrNull(t.index)
                        }
                        if (bmp != null && !bmp.isRecycled) canvas.drawBitmap(bmp, null, inner, null)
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

    /** 只请求重绘一小块（一帧最多一次，由系统合并）。 */
    private fun invalidateArea(l: Float, t: Float, r: Float, b: Float) {
        val pad = strokePaint.strokeWidth + 2f
        val il = (minOf(l, r) - pad + paddingLeft).toInt().coerceAtLeast(0)
        val it = (minOf(t, b) - pad + paddingTop).toInt().coerceAtLeast(0)
        val ir = (maxOf(l, r) + pad + paddingLeft).toInt().coerceAtMost(width)
        val ib = (maxOf(t, b) + pad + paddingTop).toInt().coerceAtMost(height)
        if (ir > il && ib > it) postInvalidateOnAnimation(il, it, ir, ib)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x - paddingLeft
        val y = event.y - paddingTop
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                if (isEraser(event)) {
                    erasing = true
                    eraseAt(x, y)
                    lastX = x; lastY = y
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                val i = blankInner.indexOfFirst { it.contains(x, y) }
                if (i < 0) return false
                if (event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER) {
                    onBlankTap?.invoke(i)
                    return true
                }
                erasing = false
                val inner = blankInner[i]
                val ink = ensureInk(i, inner) ?: return false
                val s = InkStroke()
                s.add(x, y)
                strokeLists[i].add(s)
                currentStroke = s
                currentBlank = i
                currentInk = ink
                ink.drawPoint(x - inner.left, y - inner.top, strokePaint)
                lastX = x; lastY = y
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidateArea(x, y, x, y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (erasing) {
                    for (h in 0 until event.historySize) {
                        eraseAt(event.getHistoricalX(h) - paddingLeft, event.getHistoricalY(h) - paddingTop)
                    }
                    eraseAt(x, y)
                    lastX = x; lastY = y
                    return true
                }
                val s = currentStroke ?: return false
                val ink = currentInk ?: return false
                val inner = blankInner.getOrNull(currentBlank) ?: return false
                var lx = lastX
                var ly = lastY
                var minL = Float.MAX_VALUE
                var minT = Float.MAX_VALUE
                var maxR = -Float.MAX_VALUE
                var maxB = -Float.MAX_VALUE
                for (h in 0 until event.historySize) {
                    val hx = event.getHistoricalX(h) - paddingLeft
                    val hy = event.getHistoricalY(h) - paddingTop
                    if (Math.hypot((hx - lx).toDouble(), (hy - ly).toDouble()) < 1.0) continue
                    s.add(hx, hy)
                    ink.drawLine(lx - inner.left, ly - inner.top, hx - inner.left, hy - inner.top, strokePaint)
                    if (hx < minL) minL = hx
                    if (hx > maxR) maxR = hx
                    if (hy < minT) minT = hy
                    if (hy > maxB) maxB = hy
                    lx = hx; ly = hy
                }
                if (Math.hypot((x - lx).toDouble(), (y - ly).toDouble()) >= 1.0) {
                    s.add(x, y)
                    ink.drawLine(lx - inner.left, ly - inner.top, x - inner.left, y - inner.top, strokePaint)
                    if (x < minL) minL = x
                    if (x > maxR) maxR = x
                    if (y < minT) minT = y
                    if (y > maxB) maxB = y
                }
                lastX = x; lastY = y
                if (maxR >= minL) {
                    invalidateArea(minL, minT, maxR, maxB)
                } else {
                    invalidateArea(x, y, x, y)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                erasing = false
                currentStroke = null
                currentInk = null
                currentBlank = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidateArea(x, y, x, y)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun eraseAt(x: Float, y: Float) {
        for (i in strokeLists.indices) {
            val list = strokeLists[i]
            if (InkStroke.eraseIn(list, x, y, eraseRadius)) {
                // 有变化：重建这个括号的笔迹位图
                val inner = blankInner.getOrNull(i) ?: continue
                val bmp = inkBmps.getOrNull(i)
                if (bmp != null && !bmp.isRecycled) {
                    val c = inkCanvases.getOrNull(i)
                    if (c != null) {
                        c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                        for (s in list) c.drawPath(s.path, strokePaint)
                    }
                }
                invalidateArea(inner.left, inner.top, inner.right, inner.bottom)
            }
        }
    }
}
