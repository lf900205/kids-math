package com.lonecho.kidsmath.ui.keyboard

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.lonecho.kidsmath.R

/**
 * 屏幕数字键盘（4 列 × 4 行：1-9、0/⌫/确定）。不依赖系统键盘。
 * 布局：行 1 [1 2 3 ⌫]，行 2 [4 5 6 空]，行 3 [7 8 9 确定]，行 4 [0（占 2 格） 空 空]。
 * 自适应父容器高度：每行 weight=1，每键 height=match_parent。
 */
class NumberPad(
    private val container: LinearLayout,
    private val onDigit: (Char) -> Unit,
    private val onBackspace: () -> Unit,
    private val onConfirm: () -> Unit,
) {
    private val gap: Int = (container.resources.displayMetrics.density * 8).toInt()

    fun build() {
        container.removeAllViews()
        container.orientation = LinearLayout.VERTICAL
        val digits = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        )
        for ((ri, row) in digits.withIndex()) {
            val ll = LinearLayout(container.context)
            ll.orientation = LinearLayout.HORIZONTAL
            ll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            row.forEachIndexed { ci, label ->
                ll.addView(key(label, 34f) { onDigit(label[0]) }, cell(ci))
            }
            when (ri) {
                0 -> ll.addView(key("⌫", 34f) { onBackspace() }, cell(3))
                1 -> ll.addView(empty(), cell(3))
                else -> ll.addView(key("确定", 22f, accent = true) { onConfirm() }, cell(3))
            }
            if (ri > 0) (ll.layoutParams as LinearLayout.LayoutParams).topMargin = gap
            container.addView(ll)
        }
        // 底行：0 占 2 格 + 2 个空
        val ll = LinearLayout(container.context)
        ll.orientation = LinearLayout.HORIZONTAL
        ll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = gap }
        ll.addView(key("0", 34f) { onDigit('0') }, cell(0, span = 2))
        ll.addView(empty(), cell(2))
        ll.addView(empty(), cell(3))
        container.addView(ll)
    }

    private fun cell(col: Int, span: Int = 1): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, span.toFloat())
        lp.leftMargin = if (col > 0) gap else 0
        return lp
    }

    private fun empty(): View {
        val v = View(container.context)
        v.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        return v
    }

    private fun key(label: String, textSize: Float, accent: Boolean = false, onClick: () -> Unit): TextView {
        val tv = TextView(container.context)
        tv.text = label
        tv.textSize = textSize
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        tv.gravity = Gravity.CENTER
        tv.setTextColor(if (accent) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
        tv.setBackgroundResource(if (accent) R.drawable.bg_box_inverse else R.drawable.bg_box)
        tv.isClickable = true
        tv.isFocusable = true
        tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        tv.setOnClickListener { onClick() }
        return tv
    }
}
