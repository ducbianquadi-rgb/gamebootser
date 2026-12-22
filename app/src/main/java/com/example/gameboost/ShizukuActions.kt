package com.example.gameboost

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class AppRef(val pkg: String, val label: String)

/** Các thao tác cần quyền Shizuku. Trạng thái giữ ở đây để không mất khi đổi tab. */
object Actions {
    private val scope = MainScope()
    private val PKG = Regex("[A-Za-z0-9_.]+")

    /** App không bị buộc dừng: nhắn tin/gọi điện, để không lỡ thông báo. */
    private val KEEP = setOf(
        "com.zing.zalo", "com.facebook.orca", "com.facebook.mlite", "org.telegram.messenger",
        "com.whatsapp", "com.viber.voip", "com.discord", Shell.SHIZUKU_PKG,
        "com.dts.freefireth", "com.dts.freefiremax",
    )

    var busy by mutableStateOf<String?>(null)
        private set
    val log = mutableStateListOf<String>()
    var countdown by mutableStateOf(0)
        private set
    private var keepFile = ""

    var frozen by mutableStateOf<List<AppRef>>(emptyList())
        private set
    var userApps by mutableStateOf<List<AppRef>?>(null)
        private set

    private fun note(text: String) {
        log.add(0, text)
        while (log.size > 30) log.removeAt(log.size - 1)
    }

    fun task(name: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = name
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                note("✗ $name: ${e.message}")
            } finally {
                busy = null
            }
        }
    }

    private suspend fun step(label: String, cmd: String): Boolean {
        val r = Shell.run(cmd)
        note(if (r.ok) "✓ $label" else "✗ $label: ${r.out.lineSequence().firstOrNull().orEmpty().take(140)}")
        return r.ok
    }

    // ---------- Sao lưu để khôi phục đúng giá trị cũ ----------
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("gb_shizuku", Context.MODE_PRIVATE)

    private suspend fun put(ctx: Context, ns: String, key: String, value: String, label: String): Boolean {
        val p = prefs(ctx)
        val id = "set|$ns|$key"
        if (!p.contains(id)) {
            val old = Shell.run("settings get $ns $key")
            if (!old.ok) {
                note("✗ $label: không đọc được giá trị cũ")
                return false
            }
            p.edit().putString(id, old.out).apply()
        }
        return step(label, "settings put $ns $key $value")
    }

    // ---------- Danh sách ứng dụng cần buff ----------
    fun buffList(ctx: Context): List<String> {
        val saved = prefs(ctx).getString("buff", null)
        val list = saved?.split(',')
            ?: listOf("com.dts.freefireth", "com.dts.freefiremax")
        // bỏ app đã bị gỡ
        return list.filter { it.isNotEmpty() && ctx.packageManager.getLaunchIntentForPackage(it) != null }
    }

    fun saveBuffList(ctx: Context, list: List<String>) =
        prefs(ctx).edit().putString("buff", list.joinToString(",")).apply()

    /** Ghi nhớ app đã chỉnh chế độ để "Khôi phục tất cả" trả lại, kể cả khi đã xóa khỏi danh sách. */
    private fun remember(ctx: Context, pkg: String) {
        val p = prefs(ctx)
        p.edit().putStringSet("tuned", p.getStringSet("tuned", emptySet()).orEmpty() + pkg).apply()
    }

    fun installedApps(ctx: Context): List<AppRef> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { AppRef(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun launch(ctx: Context, pkg: String) {
        ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---------- Quyền ----------
    fun grantAll(ctx: Context) = task("Cấp quyền") {
        val me = ctx.packageName
        step("Quyền chỉnh cài đặt bảo mật", "pm grant $me android.permission.WRITE_SECURE_SETTINGS")
        step("Quyền xem dữ liệu sử dụng", "appops set $me GET_USAGE_STATS allow")
        step("Quyền sửa cài đặt hệ thống", "appops set $me WRITE_SETTINGS allow")
    }

    // ---------- Dọn ----------
    private suspend fun protectedPackages(ctx: Context): Set<String> {
        val keep = KEEP.toMutableSet()
        keep.add(ctx.packageName)
        keep.addAll(buffList(ctx))
        ctx.packageManager
            .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            ?.activityInfo?.packageName?.let { keep.add(it) }
        // bàn phím và dịch vụ trợ năng đang bật
        listOf("default_input_method", "enabled_input_methods", "enabled_accessibility_services").forEach { key ->
            Shell.run("settings get secure $key").out.split(':')
                .forEach { keep.add(it.substringBefore('/')) }
        }
        return keep
    }

    private suspend fun packages(flags: String): List<String> =
        Shell.run("pm list packages $flags").out.lines()
            .map { it.removePrefix("package:").trim() }
            .filter { PKG.matches(it) }

    private suspend fun forceStopBackground(ctx: Context) {
        val keep = protectedPackages(ctx)
        val targets = packages("-3 --user 0").filter { it !in keep }
        if (targets.isEmpty()) {
            note("✓ Không có app nào cần dừng")
            return
        }
        step("Buộc dừng ${targets.size} app", targets.joinToString("; ") { "am force-stop $it" })
    }

    fun deepClean(ctx: Context) = task("Dọn sâu") {
        val before = SystemMonitor.read(ctx).ramFreeMb
        forceStopBackground(ctx)
        step("Xóa cache toàn bộ app", "pm trim-caches 999G")
        delay(1500)
        note("RAM trống: $before → ${SystemMonitor.read(ctx).ramFreeMb} MB")
    }

    // ---------- Game ----------
    fun turbo(ctx: Context, pkg: String) = task("Turbo") {
        if (!PKG.matches(pkg)) return@task
        forceStopBackground(ctx)
        put(ctx, "global", "window_animation_scale", "0.5", "Hiệu ứng cửa sổ 0.5x")
        put(ctx, "global", "transition_animation_scale", "0.5", "Hiệu ứng chuyển cảnh 0.5x")
        put(ctx, "global", "animator_duration_scale", "0.5", "Thời lượng animator 0.5x")
        step("Tắt tiết kiệm pin", "cmd power set-mode 0")
        if (Build.VERSION.SDK_INT >= 31) {
            remember(ctx, pkg)
            step("Chế độ game Hiệu năng", "cmd game mode performance $pkg")
        }
        step("Bật Không làm phiền", "cmd notification set_dnd priority")
        launch(ctx, pkg)
    }

    fun gameMode(ctx: Context, pkg: String, mode: String, label: String) = task(label) {
        if (!PKG.matches(pkg)) return@task
        remember(ctx, pkg)
        step("Chế độ $label", "cmd game mode $mode $pkg")
    }

    /** scale = null: trả về độ phân giải gốc của game. Game phải mở lại mới nhận. */
    fun downscale(ctx: Context, pkg: String, scale: String?) = task("Độ phân giải game") {
        if (!PKG.matches(pkg)) return@task
        remember(ctx, pkg)
        val cmd = when {
            Build.VERSION.SDK_INT >= 33 -> if (scale == null) "cmd game reset $pkg" else "cmd game set --downscale $scale $pkg"
            else -> "cmd game downscale ${scale ?: "disable"} $pkg"
        }
        if (step(if (scale == null) "Game chạy độ phân giải gốc" else "Game render ở ${scale}x", cmd))
            step("Đóng game để áp dụng khi mở lại", "am force-stop $pkg")
    }

    fun compile(pkg: String) = task("Biên dịch (vài phút)") {
        if (PKG.matches(pkg)) step("Biên dịch sẵn để mở/tải nhanh hơn", "cmd package compile -m speed -f $pkg")
    }

    // ---------- Màn hình ----------
    /** Đổi độ phân giải; tự hoàn tác sau 15 giây nếu không bấm Giữ lại. */
    fun resolution(percent: Int) = task("Độ phân giải") {
        val size = Shell.run("wm size").out
        val dens = Shell.run("wm density").out
        val phys = Regex("Physical size: (\\d+)x(\\d+)").find(size)
        val pd = Regex("Physical density: (\\d+)").find(dens)?.groupValues?.get(1)?.toInt()
        if (phys == null || pd == null) {
            note("✗ Không đọc được thông số màn hình")
            return@task
        }
        val w = phys.groupValues[1].toInt() * percent / 100 / 2 * 2
        val h = phys.groupValues[2].toInt() * percent / 100 / 2 * 2
        val oldSize = Regex("Override size: (\\d+x\\d+)").find(size)?.groupValues?.get(1) ?: "reset"
        val oldDens = Regex("Override density: (\\d+)").find(dens)?.groupValues?.get(1) ?: "reset"
        keepFile = "/data/local/tmp/gb_keep_${System.currentTimeMillis()}"
        // hẹn hoàn tác chạy phía shell để vẫn chạy kể cả khi app bị đóng
        val armed = Shell.run(
            "(sleep 15; [ -f $keepFile ] || { wm size $oldSize; wm density $oldDens; }; rm -f $keepFile) >/dev/null 2>&1 &"
        )
        if (!armed.ok) {
            note("✗ Không hẹn được hoàn tác nên không đổi màn hình")
            return@task
        }
        if (step("Độ phân giải $percent% (${w}x$h)", "wm size ${w}x$h && wm density ${pd * percent / 100}")) {
            scope.launch {
                for (i in 15 downTo 1) {
                    if (keepFile.isEmpty()) break
                    countdown = i
                    delay(1000)
                }
                countdown = 0
            }
        }
    }

    fun keepResolution() {
        val f = keepFile
        keepFile = ""
        countdown = 0
        scope.launch { step("Đã giữ độ phân giải mới", "touch $f") }
    }

    fun resetScreen() = task("Màn hình gốc") {
        step("Trả màn hình về gốc", "wm size reset && wm density reset")
    }

    fun refreshRate(ctx: Context, hz: Int) = task("Tần số quét") {
        put(ctx, "system", "peak_refresh_rate", "$hz.0", "Tần số quét tối đa $hz Hz")
        put(ctx, "system", "min_refresh_rate", "$hz.0", "Tần số quét tối thiểu $hz Hz")
    }

    // ---------- Tiện ích ----------
    fun privateDns(ctx: Context, host: String) = task("DNS") {
        put(ctx, "global", "private_dns_specifier", host, "Máy chủ DNS $host")
        put(ctx, "global", "private_dns_mode", "hostname", "Bật DNS riêng")
    }

    fun pointer(ctx: Context, speed: Int) = task("Con trỏ") {
        put(ctx, "system", "pointer_speed", "$speed", "Tốc độ con trỏ $speed")
    }

    fun dnd(on: Boolean) = task("Không làm phiền") {
        step(if (on) "Bật Không làm phiền" else "Tắt Không làm phiền", "cmd notification set_dnd ${if (on) "priority" else "off"}")
    }

    fun diagnose(label: String, cmd: String) = task(label) {
        note("$label:\n" + Shell.run(cmd).out.take(2500))
    }

    fun restoreAll(ctx: Context) = task("Khôi phục") {
        val p = prefs(ctx)
        p.all.keys.filter { it.startsWith("set|") }.forEach { id ->
            val (_, ns, key) = id.split('|')
            val old = p.getString(id, "null").orEmpty()
            val cmd = if (old == "null" || old.isEmpty()) "settings delete $ns $key"
            else "settings put $ns $key '${old.replace("'", "")}'"
            if (step("Khôi phục $key", cmd)) p.edit().remove(id).apply()
        }
        step("Trả màn hình về gốc", "wm size reset && wm density reset")
        step("Tắt Không làm phiền", "cmd notification set_dnd off")
        if (Build.VERSION.SDK_INT >= 31) {
            p.getStringSet("tuned", emptySet()).orEmpty().filter { PKG.matches(it) }.forEach {
                step("Chế độ chuẩn: $it", "cmd game mode standard $it")
                step(
                    "Độ phân giải gốc: $it",
                    if (Build.VERSION.SDK_INT >= 33) "cmd game reset $it" else "cmd game downscale disable $it",
                )
            }
        }
    }

    // ---------- Đóng băng app ----------
    private suspend fun reloadFreeze(ctx: Context) {
        val off = packages("-3 -d --user 0").toSet()
        val keep = protectedPackages(ctx)
        val pm = ctx.packageManager
        val all = packages("-3 --user 0").map { pkg ->
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
            AppRef(pkg, label)
        }.sortedBy { it.label.lowercase() }
        frozen = all.filter { it.pkg in off }
        userApps = all.filter { it.pkg !in off && it.pkg !in keep }
    }

    fun loadFreeze(ctx: Context) = task("Quét app") { reloadFreeze(ctx) }

    fun setFrozen(ctx: Context, app: AppRef, freeze: Boolean) = task(if (freeze) "Đóng băng" else "Rã đông") {
        if (!PKG.matches(app.pkg)) return@task
        step(
            (if (freeze) "Đóng băng " else "Rã đông ") + app.label,
            if (freeze) "pm disable-user --user 0 ${app.pkg}" else "pm enable ${app.pkg}",
        )
        reloadFreeze(ctx)
    }
}
