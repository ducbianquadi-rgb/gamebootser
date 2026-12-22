package com.example.gameboost

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun ShizukuScreen() {
    val ctx = LocalContext.current
    val state = Shell.state
    val ready = state == ShizukuState.READY && Actions.busy == null
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    confirm?.let { (text, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Xác nhận") },
            text = { Text(text) },
            confirmButton = { TextButton({ confirm = null; action() }) { Text("Làm") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Hủy") } },
        )
    }

    ConnectionCard(state)

    Actions.busy?.let {
        Section("Đang chạy: $it") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    }

    if (Actions.countdown > 0) {
        Section("Giữ độ phân giải mới?") {
            Text("Tự quay về sau ${Actions.countdown} giây.")
            Button({ Actions.keepResolution() }, Modifier.fillMaxWidth()) { Text("Giữ lại") }
        }
    }

    if (Actions.log.isNotEmpty()) {
        Section("Nhật ký") {
            Actions.log.take(8).forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            TextButton({ Actions.log.clear() }) { Text("Xóa nhật ký") }
        }
    }

    // ---------- Game Turbo ----------
    var game by remember { mutableStateOf(Actions.selectedGame(ctx)) }
    var picking by remember { mutableStateOf(false) }
    val apps = remember { Actions.installedApps(ctx) }
    val pkg = game

    Section("🚀 Game Turbo") {
        InfoRow("Game", apps.firstOrNull { it.pkg == pkg }?.label ?: "Chưa chọn")
        Box {
            Btn("Chọn game khác") { picking = true }
            DropdownMenu(picking, { picking = false }, Modifier.heightIn(max = 360.dp)) {
                apps.forEach { a ->
                    DropdownMenuItem(
                        text = { Text(a.label) },
                        onClick = { game = a.pkg; Actions.selectGame(ctx, a.pkg); picking = false },
                    )
                }
            }
        }
        Button(
            { confirm = "Buộc dừng app nền (giữ app nhắn tin phổ biến), giảm hiệu ứng, tắt tiết kiệm pin, bật Không làm phiền rồi mở game. App bị dừng sẽ không báo thông báo, báo thức cho tới khi mở lại." to { Actions.turbo(ctx, pkg!!) } },
            Modifier.fillMaxWidth().height(52.dp),
            enabled = ready && pkg != null,
        ) { Text("KÍCH HOẠT & MỞ GAME", fontWeight = FontWeight.Bold) }
    }

    if (pkg != null) {
        Section("🎮 Tinh chỉnh game") {
            if (Build.VERSION.SDK_INT >= 31) {
                Text("Chế độ hệ thống")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small("Hiệu năng", ready) { Actions.gameMode(pkg, "performance", "Hiệu năng") }
                    Small("Chuẩn", ready) { Actions.gameMode(pkg, "standard", "Tiêu chuẩn") }
                    Small("Tiết kiệm", ready) { Actions.gameMode(pkg, "battery", "Tiết kiệm") }
                }
                Text("Giảm độ phân giải render (đỡ nóng, FPS đều hơn)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small("Gốc", ready) { Actions.downscale(pkg, null) }
                    Small("0.8x", ready) { Actions.downscale(pkg, "0.8") }
                    Small("0.7x", ready) { Actions.downscale(pkg, "0.7") }
                }
                Hint("Tùy hãng máy và game, lệnh có thể được nhận nhưng không có tác dụng.")
            } else {
                Hint("Chế độ game hệ thống cần Android 12 trở lên.")
            }
            Full("Biên dịch sẵn game (tải nhanh hơn)", ready) { Actions.compile(pkg) }
        }
    }

    Section("🧹 Dọn sâu") {
        Hint("Buộc dừng app bạn cài và xóa cache mọi app. Lần mở sau của các app có thể chậm hơn một chút.")
        Full("Dọn sâu ngay", ready) {
            confirm = "Buộc dừng app nền và xóa cache? App bị dừng sẽ không báo thông báo cho tới khi mở lại." to { Actions.deepClean(ctx) }
        }
    }

    Section("📱 Màn hình") {
        Text("Độ phân giải toàn máy")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ok = ready && Actions.countdown == 0
            Small("90%", ok) { Actions.resolution(90) }
            Small("80%", ok) { Actions.resolution(80) }
            Small("70%", ok) { Actions.resolution(70) }
        }
        Full("Trả về độ phân giải gốc", ready) { Actions.resetScreen() }
        val max = DisplayTuner.maxHz(ctx).toInt()
        if (max > 61) Full("Khóa $max Hz (tốn pin hơn)", ready) { Actions.refreshRate(ctx, max) }
    }

    Section("🛠 Tiện ích") {
        Text("DNS riêng (đổi nhà phân giải tên miền, không làm giảm ping trong trận)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Small("Cloudflare", ready) { Actions.privateDns(ctx, "one.one.one.one") }
            Small("Google", ready) { Actions.privateDns(ctx, "dns.google") }
        }
        Text("Tốc độ con trỏ (chuột/bàn di, không đổi độ nhạy cảm ứng)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Small("Chuẩn", ready) { Actions.pointer(ctx, 0) }
            Small("Nhanh", ready) { Actions.pointer(ctx, 4) }
            Small("Tối đa", ready) { Actions.pointer(ctx, 7) }
        }
        Text("Không làm phiền")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Small("Bật", ready) { Actions.dnd(true) }
            Small("Tắt", ready) { Actions.dnd(false) }
        }
        Full("Xem app đang ngốn CPU", ready) { Actions.diagnose("CPU", "top -b -n 1 -m 8") }
        Full("Xem tình trạng pin", ready) { Actions.diagnose("Pin", "dumpsys battery") }
    }

    Section("❄ Đóng băng app") {
        Hint("Tắt hẳn app ít dùng để nó không chạy nền. Dữ liệu được giữ nguyên, app sẽ ẩn cho tới khi rã đông. Hãy rã đông trước khi gỡ Game Boost.")
        Full("Quét danh sách app", ready) { Actions.loadFreeze(ctx) }
        Actions.frozen.forEach { a ->
            AppRow("❄ ${a.label}", "Rã đông", ready) { Actions.setFrozen(ctx, a, false) }
        }
        Actions.userApps?.forEach { a ->
            AppRow(a.label, "Đóng băng", ready) {
                confirm = "Đóng băng ${a.label}? App sẽ biến mất khỏi màn hình chính (có thể mất vị trí biểu tượng)." to { Actions.setFrozen(ctx, a, true) }
            }
        }
    }

    Section("↩ Khôi phục") {
        Hint("Trả hiệu ứng, DNS, con trỏ, tần số quét, màn hình và chế độ game đang chọn về như trước. Không rã đông app.")
        Full("Khôi phục tất cả", ready) { Actions.restoreAll(ctx) }
    }
}

@Composable
private fun ConnectionCard(state: ShizukuState) {
    val ctx = LocalContext.current
    Section("Shizuku: ${state.label}") {
        when (state) {
            ShizukuState.READY -> {
                Hint(if (Shell.isRoot) "Đang chạy với quyền root." else "Đang chạy với quyền shell (ADB), không phải root.")
                Full("Tự cấp mọi quyền cho app (không cần máy tính)", Actions.busy == null) { Actions.grantAll(ctx) }
            }
            ShizukuState.NO_PERMISSION -> Full("Cấp quyền Shizuku", true) { Shell.requestPermission() }
            ShizukuState.CONNECTING -> LinearProgressIndicator(Modifier.fillMaxWidth())
            ShizukuState.NOT_RUNNING -> {
                Hint("Mở app Shizuku và bấm khởi động. Android 11 trở lên dùng được 'Gỡ lỗi không dây' ngay trên máy. Sau khi khởi động lại máy phải bật lại.")
                Full("Mở Shizuku", true) { Actions.launch(ctx, Shell.SHIZUKU_PKG) }
            }
            ShizukuState.NOT_INSTALLED -> {
                Hint("Cài Shizuku (miễn phí), khởi động nó, rồi quay lại đây.")
                Full("Trang tải Shizuku", true) {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
        TextButton({ Shell.refresh() }) { Text("Kiểm tra lại") }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Full(text: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.fillMaxWidth(), enabled = enabled) { Text(text) }
}

@Composable
private fun RowScope.Small(text: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.weight(1f), enabled = enabled, contentPadding = PaddingValues(4.dp)) {
        Text(text, maxLines = 1)
    }
}

@Composable
private fun AppRow(name: String, action: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), maxLines = 1)
        TextButton(onClick, enabled = enabled) { Text(action) }
    }
}
