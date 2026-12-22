package com.example.gameboost

import android.content.Context
import android.provider.Settings

/** Chỉnh tốc độ animation hệ thống (giống mục trong Tùy chọn nhà phát triển).
 *  Cần cấp quyền 1 lần qua adb:
 *  adb shell pm grant com.example.gameboost android.permission.WRITE_SECURE_SETTINGS */
object AnimationTuner {
    private val KEYS = listOf(
        Settings.Global.WINDOW_ANIMATION_SCALE,
        Settings.Global.TRANSITION_ANIMATION_SCALE,
        Settings.Global.ANIMATOR_DURATION_SCALE,
    )

    fun current(ctx: Context): Float =
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.WINDOW_ANIMATION_SCALE, 1f)

    /** scale: 0f = tắt, 0.5f = nhanh, 1f = mặc định. Trả về true nếu thành công. */
    fun set(ctx: Context, scale: Float): Boolean = try {
        KEYS.forEach { Settings.Global.putFloat(ctx.contentResolver, it, scale) }
        true
    } catch (e: SecurityException) {
        false
    }
}
