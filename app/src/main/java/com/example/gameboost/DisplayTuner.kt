package com.example.gameboost

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager

/** Ép tần số quét cao. Hoạt động trên một số máy (Pixel, Android thuần, vài hãng); máy khác có thể bỏ qua. */
object DisplayTuner {
    private const val PREFS = "gb_prefs"

    @Suppress("DEPRECATION")
    fun maxHz(ctx: Context): Float {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return wm.defaultDisplay.supportedModes.maxOf { it.refreshRate }
    }

    fun canWrite(ctx: Context) = Settings.System.canWrite(ctx)

    fun grantIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun force(ctx: Context, hz: Float): Boolean {
        if (!canWrite(ctx)) return false
        val cr = ctx.contentResolver
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return try {
            if (!p.contains("min")) {
                p.edit()
                    .putFloat("min", Settings.System.getFloat(cr, "min_refresh_rate", 0f))
                    .putFloat("peak", Settings.System.getFloat(cr, "peak_refresh_rate", 0f))
                    .apply()
            }
            Settings.System.putFloat(cr, "min_refresh_rate", hz) &&
                Settings.System.putFloat(cr, "peak_refresh_rate", hz)
        } catch (e: Exception) { false }
    }

    fun restore(ctx: Context): Boolean {
        if (!canWrite(ctx)) return false
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.contains("min")) return true
        return try {
            val cr = ctx.contentResolver
            val ok = Settings.System.putFloat(cr, "min_refresh_rate", p.getFloat("min", 0f)) &&
                Settings.System.putFloat(cr, "peak_refresh_rate", p.getFloat("peak", 0f))
            p.edit().clear().apply()
            ok
        } catch (e: Exception) { false }
    }
}
