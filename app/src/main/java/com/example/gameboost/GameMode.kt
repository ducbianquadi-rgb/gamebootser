package com.example.gameboost

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

object GameMode {
    private val GAME_PACKAGES = listOf("com.dts.freefireth", "com.dts.freefiremax")

    fun openSettings(ctx: Context, action: String, data: android.net.Uri? = null) {
        try {
            val i = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (data != null) i.data = data
            ctx.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(ctx, "Máy không hỗ trợ mở mục này", Toast.LENGTH_SHORT).show()
        }
    }

    fun dnd(ctx: Context) {
        try {
            ctx.startActivity(Intent("android.settings.ZEN_MODE_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            openSettings(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
    }
    fun batterySaver(ctx: Context) = openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS)
    fun display(ctx: Context) = openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS)
    fun developer(ctx: Context) = openSettings(ctx, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

    fun launchFreeFire(ctx: Context) {
        val intent = GAME_PACKAGES.firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }
        if (intent == null) {
            Toast.makeText(ctx, "Chưa cài Free Fire", Toast.LENGTH_SHORT).show()
            return
        }
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
