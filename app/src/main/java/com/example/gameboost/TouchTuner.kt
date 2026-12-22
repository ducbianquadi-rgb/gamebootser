package com.example.gameboost

import android.content.Context
import android.provider.Settings

/** Chỉnh thời gian nhấn giữ (long press) của hệ thống: giá trị nhỏ hơn thì cảm ứng phản hồi nhanh hơn.
 *  Dùng chung quyền WRITE_SECURE_SETTINGS đã cấp qua adb. */
object TouchTuner {
    private const val KEY = "long_press_timeout" // mặc định 400ms

    fun current(ctx: Context): Int = Settings.Secure.getInt(ctx.contentResolver, KEY, 400)

    fun set(ctx: Context, ms: Int): Boolean = try {
        Settings.Secure.putInt(ctx.contentResolver, KEY, ms)
    } catch (e: SecurityException) {
        false
    }
}
