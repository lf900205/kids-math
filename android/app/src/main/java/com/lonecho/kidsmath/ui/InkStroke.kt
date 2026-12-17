package com.lonecho.kidsmath.ui

import android.graphics.Path
import android.graphics.PointF

/** 一笔笔迹（点序列 + 对应 Path），用于绘制和橡皮擦局部擦除。 */
class InkStroke {
    val points = ArrayList<PointF>()
    val path = Path()

    fun add(x: Float, y: Float) {
        points.add(PointF(x, y))
        if (points.size == 1) path.moveTo(x, y) else path.lineTo(x, y)
    }

    fun rebuildPath() {
        path.reset()
        if (points.isEmpty()) return
        val p0 = points[0]
        path.moveTo(p0.x, p0.y)
        if (points.size == 1) {
            path.lineTo(p0.x + 0.01f, p0.y)
        } else {
            for (i in 1 until points.size) path.lineTo(points[i].x, points[i].y)
        }
    }

    companion object {
        /** 用橡皮（圆心 x,y 半径 r）擦除；把落进半径内的点去掉、剩下的拆成多笔。返回是否有变化。 */
        fun eraseIn(strokes: MutableList<InkStroke>, x: Float, y: Float, radius: Float): Boolean {
            var changed = false
            val r2 = radius * radius
            val out = ArrayList<InkStroke>()
            for (s in strokes) {
                var hit = false
                for (p in s.points) {
                    val dx = p.x - x; val dy = p.y - y
                    if (dx * dx + dy * dy <= r2) { hit = true; break }
                }
                if (!hit) { out.add(s); continue }
                changed = true
                var cur: InkStroke? = null
                for (p in s.points) {
                    val dx = p.x - x; val dy = p.y - y
                    if (dx * dx + dy * dy <= r2) {
                        cur = null
                    } else {
                        if (cur == null) { cur = InkStroke(); out.add(cur) }
                        cur.add(p.x, p.y)
                    }
                }
            }
            if (changed) {
                strokes.clear()
                strokes.addAll(out)
            }
            return changed
        }
    }
}
