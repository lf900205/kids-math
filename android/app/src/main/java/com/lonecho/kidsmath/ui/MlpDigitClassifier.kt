package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * 内置离线手写数字识别（MNIST 同款前馈神经网络，纯 Kotlin 推理，不需要联网）。
 *
 * 模型文件：assets/digit_mlp.bin（见 tools/train_mnist.py 生成）
 * 布局（小端）：magic "KMN1" | hidden:int32 | W1[hidden*784] float32 | b1[hidden] | W2[10*hidden] float32 | b2[10]
 *
 * 输入：一张 28x28 灰度（白底黑字）位图；输出：0-9 置信度。
 */
class MlpDigitClassifier(private val context: Context) {

    private var hidden = 0
    private var w1: FloatArray = FloatArray(0)
    private var b1: FloatArray = FloatArray(0)
    private var w2: FloatArray = FloatArray(0)
    private var b2: FloatArray = FloatArray(0)
    private var loaded = false

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        return try {
            context.assets.open("digit_mlp.bin").use { input ->
                val dis = DataInputStream(input)
                val magic = ByteArray(4); dis.readFully(magic)
                val buf = dis.readBytes()
                val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
                hidden = bb.int
                w1 = FloatArray(hidden * 784) { bb.float }
                b1 = FloatArray(hidden) { bb.float }
                w2 = FloatArray(10 * hidden) { bb.float }
                b2 = FloatArray(10) { bb.float }
                loaded = true
                true
            }
        } catch (e: Exception) {
            loaded = false
            false
        }
    }

    /** 识别一个单笔画位图（28x28）：返回置信度最高的数字（0-9）和置信度（0-1）。 */
    fun classify(bitmap: Bitmap): Pair<Int, Float> {
        if (!ensureLoaded()) return -1 to 0f
        val data = toMagnitude(bitmap)
        val logits = FloatArray(10)
        // 第一层：hidden
        val h = FloatArray(hidden)
        for (i in 0 until hidden) {
            var sum = b1[i]
            val off = i * 784
            for (j in 0 until 784) sum += w1[off + j] * data[j]
            h[i] = max(0f, sum) // ReLU
        }
        // 第二层：10
        for (c in 0 until 10) {
            var sum = b2[c]
            val off = c * hidden
            for (i in 0 until hidden) sum += w2[off + i] * h[i]
            logits[c] = sum
        }
        // softmax
        var mx = logits[0]
        for (v in logits) mx = max(mx, v)
        var sum = 0f
        val prob = FloatArray(10)
        for (i in 0 until 10) { prob[i] = exp((logits[i] - mx).toDouble()).toFloat(); sum += prob[i] }
        var best = 0
        for (i in 1 until 10) if (prob[i] > prob[best]) best = i
        return best to (prob[best] / sum)
    }

    /** 把位图（MNIST 风格白底黑字）转成 784 维特征：像 LeNet 一样先归一化到 20x20 再居中、用质心居中。 */
    private fun toMagnitude(bmp: Bitmap): FloatArray {
        // 统计非空像素，剪切出 bounding box（只取黑字）
        var minX = bmp.width; var minY = bmp.height; var maxX = -1; var maxY = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val v = Color.red(bmp.getPixel(x, y))
            if (v < 128) {
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
        }
        val out = FloatArray(784)
        if (maxX < 0) return out
        val bw = maxX - minX + 1; val bh = maxY - minY + 1
        // 缩放到 20x20 保持宽高比
        val scale = 20f / max(bw, bh)
        val nw = max(1, (bw * scale).toInt()); val nh = max(1, (bh * scale).toInt())
        val offX = (28 - nw) / 2; val offY = (28 - nh) / 2
        // 用采样计算每个目标像素是否黑（最近邻）
        for (ty in 0 until nh) for (tx in 0 until nw) {
            val sx = minX + ((tx + 0.5f) * bw / nw).toInt().coerceIn(0, bw - 1)
            val sy = minY + ((ty + 0.5f) * bh / nh).toInt().coerceIn(0, bh - 1)
            val v = Color.red(bmp.getPixel(sx, sy))
            if (v < 128) out[(offY + ty) * 28 + (offX + tx)] = 1f
        }
        return out
    }
}
