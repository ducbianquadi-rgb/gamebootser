package com.example.gameboost

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.PowerManager
import android.os.Process
import android.os.storage.StorageManager
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppItem(val pkg: String, val label: String, val sizeMb: Long, val usedMin: Long)
data class BigFile(val uri: Uri, val name: String, val sizeMb: Long)

object Optimizer {
    private val PROTECTED = setOf("com.dts.freefireth", "com.dts.freefiremax")

    private fun launchables(ctx: Context) = ctx.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
    )

    /** Tắt tiến trình nền của các app người dùng (không đụng app hệ thống, launcher, game, chính app này). */
    fun cleanBackground(ctx: Context): Int {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val home = ctx.packageManager
            .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName
        var n = 0
        for (ri in launchables(ctx)) {
            val pkg = ri.activityInfo.packageName
            val isSystem = (ri.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (pkg == ctx.packageName || pkg == home || pkg in PROTECTED || isSystem) continue
            am.killBackgroundProcesses(pkg)
            n++
        }
        return n
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Top app chiếm nhiều dung lượng nhất, kèm thời gian dùng trong 24h. */
    suspend fun heavyApps(ctx: Context): List<AppItem> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val ssm = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val end = System.currentTimeMillis()
        val used = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 86_400_000L, end)
            .groupBy { it.packageName }
            .mapValues { e -> e.value.sumOf { it.totalTimeInForeground } / 60_000L }
        launchables(ctx).map { it.activityInfo.packageName }.distinct()
            .filter { it != ctx.packageName }
            .map { pkg ->
                val size = try {
                    val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle())
                    (st.appBytes + st.dataBytes + st.cacheBytes) / 1_048_576L
                } catch (e: Exception) { 0L }
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) { pkg }
                AppItem(pkg, label, size, used[pkg] ?: 0L)
            }
            .sortedByDescending { it.sizeMb }
            .take(12)
    }

    /** 15 ảnh/video lớn nhất trong máy. */
    suspend fun largeFiles(ctx: Context): List<BigFile> = withContext(Dispatchers.IO) {
        val out = mutableListOf<BigFile>()
        val typeImage = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
        val typeVideo = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
        val cursor = ctx.contentResolver.query(
            MediaStore.Files.getContentUri("external"),
            arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.MEDIA_TYPE,
            ),
            MediaStore.Files.FileColumns.MEDIA_TYPE + " IN (?, ?)",
            arrayOf(typeImage.toString(), typeVideo.toString()),
            MediaStore.Files.FileColumns.SIZE + " DESC",
        )
        if (cursor != null) {
            cursor.use { c ->
                while (c.moveToNext() && out.size < 15) {
                    val id = c.getLong(0)
                    val base = if (c.getInt(3) == typeVideo)
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val name = c.getString(1) ?: "(không tên)"
                    out.add(BigFile(ContentUris.withAppendedId(base, id), name, c.getLong(2) / 1_048_576L))
                }
            }
        }
        out.toList()
    }

    /** Điểm hiệu năng 0–100 dựa trên những thứ thật sự ảnh hưởng độ mượt. */
    fun score(ctx: Context, s: SystemStats, animScale: Float): Int {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        var penalty = 0f
        val ramPct = s.ramFreeMb * 100f / s.ramTotalMb
        if (ramPct < 40f) penalty += minOf(30f, 40f - ramPct)
        val stoPct = s.storageFreeGb * 100f / s.storageTotalGb
        if (stoPct < 15f) penalty += minOf(20f, (15f - stoPct) * 2f)
        if (s.batteryTempC > 36f) penalty += minOf(25f, (s.batteryTempC - 36f) * 3f)
        if (pm.isPowerSaveMode) penalty += 10f
        if (animScale >= 1f) penalty += 5f
        if (s.batteryPct < 20 && !s.charging) penalty += 10f
        return (100f - penalty).toInt().coerceIn(0, 100)
    }

    /** Liệt kê các nguyên nhân có thể làm máy giật và cách xử lý. */
    fun diagnose(ctx: Context, s: SystemStats, info: DeviceInfo, animScale: Float): List<String> {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val tips = mutableListOf<String>()
        if (s.ramFreeMb.toFloat() / s.ramTotalMb < 0.2f)
            tips.add("RAM trống dưới 20%: dùng 'Dọn RAM nhanh' ở tab Dọn trước khi chơi.")
        if (s.storageFreeGb / s.storageTotalGb < 0.1f)
            tips.add("Bộ nhớ gần đầy: xóa file lớn hoặc app ít dùng ở tab Dọn.")
        if (s.batteryTempC >= 40f)
            tips.add("Máy đang nóng (%.1f°C): nghỉ hoặc tản nhiệt, máy nóng sẽ bị giảm xung.".format(s.batteryTempC))
        if (pm.isPowerSaveMode)
            tips.add("Tiết kiệm pin đang bật: tắt đi để CPU chạy đủ xung.")
        if (animScale >= 1f)
            tips.add("Hiệu ứng đang ở 1x: giảm xuống 0.5x để thao tác nhanh hơn.")
        val maxHz = DisplayTuner.maxHz(ctx)
        if (info.refreshHz + 1f < maxHz)
            tips.add("Màn hình hỗ trợ ${maxHz.toInt()}Hz nhưng đang ở ${info.refreshHz.toInt()}Hz: bật tần số quét cao.")
        if (s.batteryPct < 20 && !s.charging)
            tips.add("Pin dưới 20%: nhiều máy giảm hiệu năng khi pin yếu.")
        return tips
    }
}
