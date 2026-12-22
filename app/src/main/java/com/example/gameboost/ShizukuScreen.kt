package com.example.gameboost

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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

    // ---------- Ứng dụng cần buff ----------
    val apps = remember { Actions.installedApps(ctx) }
    var buff by remember { mutableStateOf(Actions.buffList(ctx)) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val pkg = selected?.takeIf { it in buff } ?: buff.firstOrNull()
    fun nameOf(p: String) = apps.firstOrNull { it.pkg == p }?.label ?: p
    fun update(list: List<String>) {
        buff = list
        Actions.saveBuffList(ctx, list)
    }

    if (adding) {
        AddAppDialog(
            apps.filter { it.pkg !in buff && it.pkg != Shell.SHIZUKU_PKG },
            onPick = { update(buff + it); selected = it },
            onClose = { adding = false },
        )
    }

    Section("🚀 Ứng dụng cần buff (${buff.size})") {
        Btn("+ Thêm ứng dụng") { adding = true }
        if (buff.isEmpty()) Hint("Chưa có app nào. Bấm thêm để chọn game hoặc ứng dụng muốn buff.")
        buff.forEach { p ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = p == pkg, onClick = { selected = p })
                Text(nameOf(p), Modifier.weight(1f).clickable { selected = p }, maxLines = 1)
                TextButton({
                    if (state == ShizukuState.READY) {
                        confirm = "Buff ${nameOf(p)}: buộc dừng app nền (giữ app trong danh sách và app nhắn tin phổ biến), giảm hiệu ứng, tắt tiết kiệm pin, bật Không làm phiền rồi mở. App bị dừng sẽ không báo thông báo, báo thức cho tới khi mở lại." to { Actions.turbo(ctx, p) }
                    } else {
                        // không có Shizuku: chỉ dọn nền kiểu thường rồi mở
                        Optimizer.cleanBackground(ctx)
                        Actions.launch(ctx, p)
                    }
                }, enabled = Actions.busy == null) { Text("BUFF", fontWeight = FontWeight.Bold) }
                TextButton({ update(buff - p) }) { Text("✕") }
            }
        }
        if (state != ShizukuState.READY) Hint("Chưa kết nối Shizuku: nút BUFF chỉ dọn nền cơ bản rồi mở app.")
    }

    if (pkg != null) {
        Section("🎮 Tinh chỉnh: ${nameOf(pkg)}") {
            if (Build.VERSION.SDK_INT >= 31) {
                Text("Chế độ hệ thống")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small("Hiệu năng", ready) { Actions.gameMode(ctx, pkg, "performance", "Hiệu năng") }
                    Small("Chuẩn", ready) { Actions.gameMode(ctx, pkg, "standard", "Tiêu chuẩn") }
                    Small("Tiết kiệm", ready) { Actions.gameMode(ctx, pkg, "battery", "Tiết kiệm") }
                }
                Text("Giảm độ phân giải render (đỡ nóng, FPS đều hơn)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Small("Gốc", ready) { Actions.downscale(ctx, pkg, null) }
                    Small("0.8x", ready) { Actions.downscale(ctx, pkg, "0.8") }
                    Small("0.7x", ready) { Actions.downscale(ctx, pkg, "0.7") }
                }
                Hint("Tùy hãng máy và game, lệnh có thể được nhận nhưng không có tác dụng.")
            } else {
                Hint("Chế độ game hệ thống cần Android 12 trở lên.")
            }
            Full("Biên dịch sẵn (mở nhanh hơn)", ready) { Actions.compile(pkg) }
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
        Hint("Trả hiệu ứng, DNS, con trỏ, tần số quét, màn hình và chế độ của các app đã buff về như trước. Không rã đông app.")
        Full("Khôi phục tất cả", ready) { Actions.restoreAll(ctx) }
    }
}

@Composable
private fun AddAppDialog(apps: List<AppRef>, onPick: (String) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var added by remember { mutableStateOf(setOf<String>()) }
    val shown = apps.filter { it.pkg !in added && it.label.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Thêm ứng dụng") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Tìm tên app") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.pkg }) { a ->
                        AppRow(a.label, "Thêm", true) {
                            added = added + a.pkg
                            onPick(a.pkg)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Xong") } },
    )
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
