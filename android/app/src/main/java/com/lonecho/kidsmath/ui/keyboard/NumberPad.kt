package com.lonecho.kidsmath.ui.keyboard

import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.view.View
import android.view.ViewGroup
import com.lonecho.kidsmath.R
import kotlin.math.max

/**
 * 屏幕数字键盘（4 列 × 4 行：1-9、0、退格、确定）。不依赖系统键盘。
 * 墨水屏：无动画；按下 = 反白瞬时态。
 */
class NumberPad(
    private val container: LinearLayout,
    private val onDigit: (Char) -> Unit,
    private val onBackspace: () -> Unit,
    private val onConfirm: () -> Unit,
) {
    private val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )

    fun build() {
        container.removeAllViews()
        container.orientation = LinearLayout.VERTICAL
        val density = container.resources.displayMetrics.density
        val gap = (10 * density).toInt()

        for ((ri, row) in rows.withIndex()) {
            val ll = LinearLayout(container.context)
            ll.orientation = LinearLayout.HORIZONTAL
            ll.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            for ((ci, label) in row.withIndex()) {
                ll.addView(key(label, accent = false), weighted(ci, gap))
            }
            // 第 4 列：第 1 行退格，第 2 行空，第 3 行确定（跨两行不好做，放第 3 行）
            when (ri) {
                0 -> ll.addView(key("⌫", accent = false) { onBackspace() }, weighted(3, gap, left = gap))
                1 -> ll.addView(emptyCell(), weighted(3, gap, left = gap))
                else -> ll.addView(key("确定", accent = true, textSize = 20f) { onConfirm() }, weighted(3, gap, left = gap))
            }
            container.addView(ll)
        }
        // 第 4 行：0 占 3 格 + 空 1 格
        val ll = LinearLayout(container.context)
        ll.orientation = LinearLayout.HORIZONTAL
        ll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        ll.addView(key("0", accent = false), weighted(0, gap, span = 2))
        ll.addView(emptyCell(), weighted(2, gap, left = gap))
        ll.addView(emptyCell(), weighted(3, gap, left = gap))
        // 把第 4 行的 margin 也设上
        container.addView(ll)

        // 给每一行加上 marginTop（除第一行）
        for (i in 0 until container.childCount) {
            val v = container.getChildAt(i)
            val lp = v.layoutParams as LinearLayout.LayoutParams
            lp.topMargin = if (i == 0) 0 else gap
            v.layoutParams = lp
        }
    }

    private fun weighted(col: Int, gap: Int, left: Int = 0, span: Int = 0): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        lp.leftMargin = max(left, if (col > 0) gap else 0)
        return lp
    }

    private fun emptyCell(): View {
        val v = View(container.context)
        v.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        return v
    }

    private fun key(label: String, accent: Boolean, textSize: Float = 30f, onClick: (() -> Unit)? = null): TextView {
        val tv = TextView(container.context)
        tv.text = label
        tv.textSize = textSize
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        tv.gravity = Gravity.CENTER
        tv.setTextColor(if (accent) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
        tv.setBackgroundResource(if (accent) R.drawable.bg_box_inverse else R.drawable.bg_box)
        tv.isClickable = true
        tv.isFocusable = true
        val action = when (label) {
            "⌫" -> onClick
            else -> {
                val digit = label.firstOrNull()
                if (digit != null && digit.isDigit()) { { onDigit(digit) } } else onClick
            }
        }
        tv.setOnClickListener { action?.invoke() }
        return tv
    }
}
