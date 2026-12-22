package com.example.gameboost

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.WindowManager
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class SystemStats(
    val batteryPct: Int,
    val batteryTempC: Float,
    val charging: Boolean,
    val ramFreeMb: Long,
    val ramTotalMb: Long,
    val storageFreeGb: Float,
    val storageTotalGb: Float,
    val thermal: String,
)

data class DeviceInfo(
    val model: String,
    val cores: Int,
    val refreshHz: Float,
    val screenInches: Float,
    val ramTotalMb: Long,
)

data class PingResult(val avg: Long, val min: Long, val max: Long, val jitter: Long, val lossPct: Int)

object SystemMonitor {
    @Suppress("DEPRECATION")
    fun deviceInfo(ctx: Context): DeviceInfo {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels / dm.xdpi
        val h = dm.heightPixels / dm.ydpi
        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return DeviceInfo(
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            cores = Runtime.getRuntime().availableProcessors(),
            refreshHz = wm.defaultDisplay.refreshRate,
            screenInches = sqrt(w * w + h * h),
            ramTotalMb = mi.totalMem / 1048576,
        )
    }

    fun networkType(ctx: Context): String {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return "Không có mạng"
        val caps = cm.getNetworkCapabilities(net) ?: return "Không có mạng"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dữ liệu di động"
            else -> "Mạng khác"
        }
    }

    /** Đo nhiều lần để ra ping trung bình, jitter (độ dao động) và tỉ lệ mất gói. */
    suspend fun pingStats(host: String, count: Int = 6): PingResult? {
        val samples = mutableListOf<Long>()
        repeat(count) {
            ping(host)?.let { samples.add(it) }
            delay(250)
        }
        if (samples.isEmpty()) return null
        val jitter = if (samples.size > 1)
            samples.zipWithNext { a, b -> abs(a - b) }.average().toLong() else 0L
        return PingResult(
            avg = samples.average().toLong(),
            min = samples.min(),
            max = samples.max(),
            jitter = jitter,
            lossPct = (count - samples.size) * 100 / count,
        )
    }

    fun read(ctx: Context): SystemStats {
        val bat = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val temp = (bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val status = bat?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)

        val fs = StatFs(Environment.getDataDirectory().path)
        val gb = 1024f * 1024f * 1024f

        return SystemStats(
            batteryPct = level * 100 / scale,
            batteryTempC = temp,
            charging = charging,
            ramFreeMb = mi.availMem / 1048576,
            ramTotalMb = mi.totalMem / 1048576,
            storageFreeGb = fs.availableBytes / gb,
            storageTotalGb = fs.totalBytes / gb,
            thermal = thermalLabel(ctx),
        )
    }

    private fun thermalLabel(ctx: Context): String {
        if (Build.VERSION.SDK_INT < 29) return "Không hỗ trợ"
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return when (pm.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "Bình thường"
            PowerManager.THERMAL_STATUS_LIGHT -> "Hơi ấm"
            PowerManager.THERMAL_STATUS_MODERATE -> "Nóng vừa (có thể giảm xung)"
            PowerManager.THERMAL_STATUS_SEVERE -> "Rất nóng!"
            else -> "Quá nhiệt!"
        }
    }

    /** Đo độ trễ TCP (ms) tới host:443. Trả về null nếu lỗi. */
    suspend fun ping(host: String, port: Int = 443): Long? = withContext(Dispatchers.IO) {
        try {
            val t0 = System.nanoTime()
            Socket().use { it.connect(InetSocketAddress(host, port), 3000) }
            (System.nanoTime() - t0) / 1_000_000
        } catch (e: Exception) { null }
    }
}
