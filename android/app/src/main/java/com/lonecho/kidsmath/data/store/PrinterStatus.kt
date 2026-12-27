package com.lonecho.kidsmath.data.store

import android.content.Context
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

/**
 * 打印机在线检测：给一个打印机 IP，尝试连 TCP 9100（RAW/JetDirect 打印端口）。
 * - 连上 = 打印机在线（只能证明同 Wi-Fi 下这台打印机开着且 9100 可达）
 * - 连不上 = 不在线 / 不在同一个 Wi-Fi / IP 变了
 *
 * IP 存在 SharedPreferences（用户自己填；家里那台爱普生 L3251 的 IP 等打印机上线后扫到再改默认值）。
 */
object PrinterStatus {
    private const val PREFS = "kids_math_printer"
    private const val KEY_IP = "printer_ip"
    const val DEFAULT_IP = ""
    private const val PORT = 9100
    private const val TIMEOUT_MS = 2500

    private val pool = Executors.newSingleThreadExecutor()

    fun getIp(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_IP, DEFAULT_IP) ?: DEFAULT_IP

    fun setIp(context: Context, ip: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_IP, ip.trim()).apply()
    }

    /** 后台探测，结果回调到主线程。 */
    fun probe(context: Context, callback: (online: Boolean, ip: String) -> Unit) {
        val ip = getIp(context)
        if (ip.isBlank()) {
            callback(false, ip)
            return
        }
        pool.execute {
            val ok = try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, PORT), TIMEOUT_MS)
                    true
                }
            } catch (e: Exception) {
                false
            }
            callback(ok, ip)
        }
    }
}
