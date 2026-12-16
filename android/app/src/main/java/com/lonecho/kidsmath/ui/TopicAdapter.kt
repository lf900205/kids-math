package com.lonecho.kidsmath.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.model.Topic

/** 首页题型网格 adapter。 */
class TopicAdapter(
    private var items: List<Topic>,
    private val onClick: (Topic) -> Unit,
) : RecyclerView.Adapter<TopicAdapter.VH>() {

    fun submit(newItems: List<Topic>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_topic, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val t = items[position]
        holder.emoji.text = t.emoji
        holder.title.text = t.title
        holder.sub.text = t.subtitle
        holder.itemView.setOnClickListener { onClick(t) }
    }

    override fun getItemCount(): Int = items.size

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val emoji: TextView = v.findViewById(R.id.t_emoji)
        val title: TextView = v.findViewById(R.id.t_title)
        val sub: TextView = v.findViewById(R.id.t_sub)
    }
}
