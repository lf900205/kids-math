package com.lonecho.kidsmath.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.store.History
import java.io.File
import java.io.FileOutputStream

class HistoryActivity : AppCompatActivity() {

    private lateinit var history: History

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)
        history = History(this)

        val list = findViewById<RecyclerView>(R.id.h_list)
        list.layoutManager = LinearLayoutManager(this)

        val items = history.all()
        findViewById<View>(R.id.h_empty).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        list.adapter = HistoryAdapter(items)

        findViewById<View>(R.id.h_clear).setOnClickListener {
            if (items.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("清空练习记录？")
                .setMessage("最近 ${items.size} 条记录会被删除，不可恢复。")
                .setPositiveButton("清空") { _, _ ->
                    history.clear()
                    finish()
                }
                .setNegativeButton("取消", null)
                .show()
        }

        findViewById<View>(R.id.h_share).setOnClickListener {
            shareList(list)
        }
    }

    /** 把最近记录画成一张图，通过系统分享发给家长（v1 兜底方案）。 */
    private fun shareList(list: RecyclerView) {
        try {
            val items = history.all()
            if (items.isEmpty()) {
                Toast.makeText(this, "还没有记录", Toast.LENGTH_SHORT).show()
                return
            }
            val height = minOf(items.size, 10) * 120 + 120
            val bmp = Bitmap.createBitmap(900, height, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.WHITE)
            val p = android.graphics.Paint().apply { color = Color.BLACK; textSize = 40f; isAntiAlias = true }
            c.drawText("学习一下 · 最近练习记录", 40f, 70f, p)
            p.textSize = 32f
            items.take(10).forEachIndexed { i, a ->
                val y = 150f + i * 120f
                c.drawText("${a.timeText}  ${a.topicKey}  ${a.correct}/${a.total}  ${"★".repeat(a.stars)}", 40f, y, p)
            }
            val dir = File(cacheDir, "share"); dir.mkdirs()
            val f = File(dir, "history.png")
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "发送给家长"))
        } catch (e: Exception) {
            Toast.makeText(this, "分享失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
