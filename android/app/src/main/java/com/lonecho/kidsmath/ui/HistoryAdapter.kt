package com.lonecho.kidsmath.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.registry.Subjects
import com.lonecho.kidsmath.data.store.Attempt

class HistoryAdapter(private val items: List<Attempt>) : RecyclerView.Adapter<HistoryAdapter.VH>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_history, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val a = items[position]
        val topic = Subjects.topicByKey(a.topicKey)
        val title = topic?.title ?: Subjects.section(a.subjectId, a.sectionId)?.name ?: a.topicKey
        val stars = "★".repeat(a.stars) + "☆".repeat((3 - a.stars).coerceAtLeast(0))
        val m = a.durationSec / 60
        val s = a.durationSec % 60
        holder.line1.text = "$title  ${a.correct}/${a.total}  $stars  %02d:%02d".format(m, s)
        val sec = Subjects.section(a.subjectId, a.sectionId)?.name ?: ""
        val sub = Subjects.subject(a.subjectId)?.name ?: a.subjectId
        holder.line2.text = "${a.timeText} · $sub · $sec"
    }

    override fun getItemCount(): Int = items.size

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val line1: TextView = v.findViewById(R.id.i_line1)
        val line2: TextView = v.findViewById(R.id.i_line2)
    }
}
