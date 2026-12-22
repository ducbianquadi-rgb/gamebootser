package com.example.gameboost

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// ---------------- TAB 1: MÁY ----------------
@Composable
fun DeviceScreen(ui: UiState, s: SystemStats, info: DeviceInfo) {
    val ctx = LocalContext.current

    val problems = Optimizer.diagnose(ctx, s, info, ui.animScale)
    Section(if (problems.isEmpty()) "Chẩn đoán: máy đang ổn ✓" else "Chẩn đoán: ${problems.size} điều có thể gây giật") {
        problems.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
    }

    Section("Tình trạng máy") {
        val ramUsed = 1f - s.ramFreeMb.toFloat() / s.ramTotalMb
        val stoUsed = 1f - s.storageFreeGb / s.storageTotalGb
        InfoRow("Pin", "${s.batteryPct}%" + if (s.charging) " (đang sạc)" else "")
        InfoRow("Nhiệt độ pin", "%.1f °C".format(s.batteryTempC))
        InfoRow("Trạng thái nhiệt", s.thermal)
        InfoRow("RAM trống", "${s.ramFreeMb} / ${s.ramTotalMb} MB")
        LinearProgressIndicator(progress = { ramUsed }, modifier = Modifier.fillMaxWidth())
        InfoRow("Bộ nhớ trống", "%.1f / %.1f GB".format(s.storageFreeGb, s.storageTotalGb))
        LinearProgressIndicator(progress = { stoUsed }, modifier = Modifier.fillMaxWidth())
        if (s.batteryTempC >= 42f)
            Text("⚠ Máy đang nóng, hãy nghỉ hoặc tản nhiệt để tránh giảm FPS.", color = MaterialTheme.colorScheme.error)
        if (s.storageFreeGb / s.storageTotalGb < 0.1f)
            Text("⚠ Bộ nhớ trống dưới 10%, nên dọn bớt file.", color = MaterialTheme.colorScheme.error)
    }

    Section("Thông tin máy") {
        InfoRow("Máy", info.model)
        InfoRow("Số nhân CPU", "${info.cores}")
        InfoRow("Tần số quét", "${info.refreshHz.toInt()} Hz")
        InfoRow("Màn hình", "%.1f inch".format(info.screenInches))
    }

    Section("Tần số quét màn hình") {
        val maxHz = DisplayTuner.maxHz(ctx)
        InfoRow("Đang dùng / tối đa", "${info.refreshHz.toInt()} / ${maxHz.toInt()} Hz")
        if (maxHz > 61f) {
            if (!DisplayTuner.canWrite(ctx)) {
                Text("Cần cấp quyền 'Sửa đổi cài đặt hệ thống' để ép tần số quét cao.", style = MaterialTheme.typography.bodySmall)
                Btn("Cấp quyền") { ctx.startActivity(DisplayTuner.grantIntent(ctx)) }
            } else {
                Btn("Ép dùng ${maxHz.toInt()} Hz") {
                    ui.refreshMsg = if (DisplayTuner.force(ctx, maxHz))
                        "Đã gửi lệnh. Nếu màn hình không đổi, máy của bạn không hỗ trợ cách này, hãy dùng nút bên dưới."
                    else "Máy không cho phép thay đổi."
                }
                Btn("Khôi phục như cũ") {
                    ui.refreshMsg = if (DisplayTuner.restore(ctx)) "Đã khôi phục." else "Không khôi phục được."
                }
            }
            Btn("Mở cài đặt màn hình") { GameMode.display(ctx) }
            if (ui.refreshMsg.isNotEmpty()) Text(ui.refreshMsg, style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Màn hình máy chỉ hỗ trợ 60Hz.", style = MaterialTheme.typography.bodySmall)
        }
    }

    Section("Tăng tốc hiệu ứng (cảm giác mượt hơn)") {
        fun apply(v: Float) {
            if (AnimationTuner.set(ctx, v)) {
                ui.animScale = v
                ui.animMsg = "Đã áp dụng. Thoát ra màn hình chính để thấy rõ."
            } else {
                ui.animMsg = "Chưa có quyền. Làm theo hướng dẫn bên dưới (chỉ cần 1 lần)."
            }
        }
        InfoRow("Tốc độ animation hiện tại", if (ui.animScale == 0f) "Tắt" else "${ui.animScale}x")
        Btn("Nhanh 0.5x (khuyên dùng)") { apply(0.5f) }
        Btn("Tắt hiệu ứng (nhanh nhất)") { apply(0f) }
        Btn("Mặc định 1x") { apply(1f) }
        if (ui.animMsg.isNotEmpty()) Text(ui.animMsg, style = MaterialTheme.typography.bodySmall)
        Text(
            "Cấp quyền 1 lần: bật Gỡ lỗi USB, cắm máy tính rồi chạy:\n" +
                "adb shell pm grant com.example.gameboost android.permission.WRITE_SECURE_SETTINGS",
            style = MaterialTheme.typography.bodySmall,
        )
        Text("Lưu ý: chỉ làm giao diện hệ thống nhanh hơn, không tăng FPS trong game.", style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------- TAB 2: GAME ----------------
private val CHECKLIST = listOf(
    "Đã bật Không làm phiền",
    "Đã tắt Tiết kiệm pin",
    "Đã vuốt tắt các app nền không cần thiết",
    "Đã dọn bớt bộ nhớ nếu gần đầy",
    "Kết nối mạng ổn định (ưu tiên Wi-Fi 5GHz gần router)",
    "Màn hình sạch, tay khô để thao tác chính xác",
    "Đã kiểm tra HUD và độ nhạy quen tay",
)

@Composable
fun GameScreen(ui: UiState, s: SystemStats, info: DeviceInfo, now: Long) {
    val ctx = LocalContext.current
    val net = SystemMonitor.networkType(ctx)

    Section("Vào game nhanh") {
        Text("Dọn RAM nền, tăng tốc hiệu ứng và cảm ứng (nếu đã cấp quyền adb), rồi mở Free Fire.", style = MaterialTheme.typography.bodySmall)
        Button({
            val n = Optimizer.cleanBackground(ctx)
            val a = AnimationTuner.set(ctx, 0.5f)
            val t = TouchTuner.set(ctx, 300)
            if (a) ui.animScale = 0.5f
            if (t) ui.touchMs = 300
            ui.prepMsg = "Đã dọn $n app nền" +
                if (a && t) ", đã tăng tốc hiệu ứng và cảm ứng." else ". Chưa cấp quyền adb nên chưa chỉnh hiệu ứng/cảm ứng."
            GameMode.launchFreeFire(ctx)
        }, Modifier.fillMaxWidth()) { Text("Chuẩn bị & mở Free Fire") }
        OutlinedButton({
            val a = AnimationTuner.set(ctx, 1f)
            val t = TouchTuner.set(ctx, 400)
            if (a) ui.animScale = 1f
            if (t) ui.touchMs = 400
            ui.prepMsg = if (a && t) "Đã khôi phục hiệu ứng và cảm ứng về mặc định." else "Chưa có quyền để khôi phục."
        }, Modifier.fillMaxWidth()) { Text("Khôi phục mặc định sau khi chơi") }
        if (ui.prepMsg.isNotEmpty()) Text(ui.prepMsg, style = MaterialTheme.typography.bodySmall)
    }

    // Điểm sẵn sàng tự động
    val auto = listOf(
        "Nhiệt độ pin dưới 40°C" to (s.batteryTempC < 40f),
        "RAM trống trên 20%" to (s.ramFreeMb.toFloat() / s.ramTotalMb > 0.2f),
        "Bộ nhớ trống trên 10%" to (s.storageFreeGb / s.storageTotalGb > 0.1f),
        "Pin trên 30% hoặc đang sạc" to (s.batteryPct > 30 || s.charging),
        "Có kết nối mạng ($net)" to (net != "Không có mạng"),
    )
    Section("Máy đã sẵn sàng chưa? ${auto.count { it.second }}/${auto.size}") {
        auto.forEach { (text, ok) ->
            Text(
                (if (ok) "✓ " else "✗ ") + text,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }

    // Phiên chơi
    Section("Phiên chơi") {
        val start = ui.sessionStart
        if (start == null) {
            Text("Bấm bắt đầu để theo dõi thời gian chơi và nhận nhắc nghỉ khi máy nóng.", style = MaterialTheme.typography.bodySmall)
            Button({ ui.sessionStart = SystemClock.elapsedRealtime() }, Modifier.fillMaxWidth()) { Text("Bắt đầu phiên chơi") }
        } else {
            val sec = (now - start) / 1000
            InfoRow("Thời gian chơi", "%02d:%02d".format(sec / 60, sec % 60))
            InfoRow("Nhiệt độ pin", "%.1f °C".format(s.batteryTempC))
            if (sec >= 3600)
                Text("⏰ Bạn đã chơi hơn 1 giờ. Nghỉ 5–10 phút cho mắt, tay và máy nguội bớt.", color = MaterialTheme.colorScheme.error)
            if (s.batteryTempC >= 42f)
                Text("🔥 Máy đang nóng, FPS có thể tụt. Nghỉ một lát hoặc hạ đồ họa.", color = MaterialTheme.colorScheme.error)
            OutlinedButton({ ui.sessionStart = null }, Modifier.fillMaxWidth()) { Text("Kết thúc phiên") }
        }
    }

    // Gợi ý đồ họa
    val gfx = recommendGraphics(info.ramTotalMb, info.refreshHz, info.cores)
    Section("Gợi ý đồ họa cho máy bạn") {
        InfoRow("Đồ họa", gfx.graphics)
        InfoRow("FPS", gfx.fps)
        Text(gfx.note, style = MaterialTheme.typography.bodySmall)
        Text("Đây là gợi ý theo cấu hình; bạn tự chỉnh trong Cài đặt của game.", style = MaterialTheme.typography.bodySmall)
    }

    // Checklist
    Section("Checklist trước trận (${ui.checks.count { it }}/${CHECKLIST.size})") {
        CHECKLIST.forEachIndexed { i, text ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = ui.checks[i], onCheckedChange = { ui.checks[i] = it })
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        OutlinedButton({ for (i in ui.checks.indices) ui.checks[i] = false }, Modifier.fillMaxWidth()) { Text("Đặt lại checklist") }
    }

    // Mở nhanh cài đặt
    Section("Mở nhanh cài đặt") {
        Btn("Không làm phiền") { GameMode.dnd(ctx) }
        Btn("Tiết kiệm pin (nên tắt)") { GameMode.batterySaver(ctx) }
        Btn("Màn hình / tần số quét") { GameMode.display(ctx) }
        Btn("Tùy chọn nhà phát triển") { GameMode.developer(ctx) }
        Button({ GameMode.launchFreeFire(ctx) }, Modifier.fillMaxWidth()) { Text("Mở Free Fire") }
    }
}

// ---------------- TAB 3: ĐỘ NHẠY ----------------
@Composable
fun SensScreen(ui: UiState, info: DeviceInfo) {
    val sens = recommendSens(info.screenInches, ui.fingers, ui.style)

    Section("Thông tin của bạn") {
        InfoRow("Kích thước màn hình", "%.1f inch".format(info.screenInches))
        Text("Kiểu cầm máy", style = MaterialTheme.typography.labelLarge)
        Choice(Fingers.values().toList(), ui.fingers, { it.label }) { ui.fingers = it }
        Text("Lối chơi", style = MaterialTheme.typography.labelLarge)
        Choice(Style.values().toList(), ui.style, { it.label }) { ui.style = it }
    }

    Section("Độ nhạy gợi ý") {
        InfoRow("Tổng quan", "${sens.general}")
        InfoRow("Red Dot", "${sens.redDot}")
        InfoRow("Ống ngắm 2x", "${sens.x2}")
        InfoRow("Ống ngắm 4x", "${sens.x4}")
        InfoRow("AWM", "${sens.awm}")
        InfoRow("Nhìn tự do", "${sens.freeLook}")
    }

    Section("Cách tinh chỉnh") {
        Text("• Đây chỉ là điểm xuất phát. Hãy vào Phòng tập, thử rồi tăng/giảm mỗi lần 3–5.", style = MaterialTheme.typography.bodyMedium)
        Text("• Kéo tâm từ thân lên đầu mà bị vọt qua đầu: giảm nhạy. Kéo không tới: tăng nhạy.", style = MaterialTheme.typography.bodyMedium)
        Text("• Chỉ đổi một thông số mỗi lần và chơi vài trận để cảm nhận trước khi đổi tiếp.", style = MaterialTheme.typography.bodyMedium)
        Text("• Bạn tự nhập số vào Cài đặt > Độ nhạy trong game. App không can thiệp vào game.", style = MaterialTheme.typography.bodyMedium)
    }

    TouchSection(ui)
}

@Composable
private fun TouchSection(ui: UiState) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { ui.touchMs = TouchTuner.current(ctx) }

    Section("Tăng nhạy cảm ứng màn hình") {
        fun apply(ms: Int) {
            if (TouchTuner.set(ctx, ms)) {
                ui.touchMs = ms
                ui.touchMsg = "Đã áp dụng: thời gian nhấn giữ $ms ms."
            } else {
                ui.touchMsg = "Chưa có quyền. Cấp quyền 1 lần ở tab Máy (lệnh adb), rồi thử lại."
            }
        }
        InfoRow("Thời gian nhấn giữ hiện tại", "${ui.touchMs} ms")
        Btn("Rất nhanh 200 ms") { apply(200) }
        Btn("Nhanh 300 ms (khuyên dùng)") { apply(300) }
        Btn("Mặc định 400 ms") { apply(400) }
        if (ui.touchMsg.isNotEmpty()) Text(ui.touchMsg, style = MaterialTheme.typography.bodySmall)
        Text("Giá trị càng nhỏ thì hệ thống nhận ra thao tác giữ càng sớm. Đặt quá thấp có thể khiến bạn lỡ kích hoạt khi chạm.", style = MaterialTheme.typography.bodySmall)
    }

    Section("Kiểm tra cảm ứng đa điểm") {
        Text("Đặt nhiều ngón lên khung bên dưới để xem máy nhận tối đa bao nhiêu điểm chạm cùng lúc.", style = MaterialTheme.typography.bodySmall)
        TouchPad(ui)
        InfoRow("Số ngón tối đa đã nhận", "${ui.maxTouches}")
        OutlinedButton({ ui.maxTouches = 0 }, Modifier.fillMaxWidth()) { Text("Đặt lại") }
        Text("Chơi 3–4 ngón cần máy nhận ít nhất 4 điểm chạm. Nếu ngón bị mất khi chạm thêm, hãy lau màn hình hoặc kiểm tra miếng dán.", style = MaterialTheme.typography.bodySmall)
    }

    Section("Cài đặt riêng của hãng máy") {
        Text("• Samsung: Cài đặt > Màn hình > Độ nhạy cảm ứng (bật để dùng khi có miếng dán).", style = MaterialTheme.typography.bodyMedium)
        Text("• Xiaomi/Redmi/POCO: bật Game Turbo, trong mục Hiệu năng chỉnh các thông số cảm ứng nếu có.", style = MaterialTheme.typography.bodyMedium)
        Text("• Realme/OPPO/Vivo: tìm 'Chế độ game' hoặc 'Tối ưu cảm ứng' trong cài đặt.", style = MaterialTheme.typography.bodyMedium)
        Text("• Mọi máy: lau sạch màn hình, tay khô, dùng miếng dán cường lực mỏng. Miếng dán dày hoặc bẩn làm cảm ứng kém hơn bất kỳ cài đặt nào.", style = MaterialTheme.typography.bodyMedium)
        Btn("Mở cài đặt màn hình") { GameMode.display(ctx) }
    }
}

@Composable
private fun TouchPad(ui: UiState) {
    var points by remember { mutableStateOf(listOf<Offset>()) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val down = e.changes.filter { it.pressed }
                        points = down.map { it.position }
                        if (down.size > ui.maxTouches) ui.maxTouches = down.size
                        e.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            points.forEach { drawCircle(Color.Cyan, radius = 44f, center = it) }
        }
        Text("Đang chạm: ${points.size}", Modifier.padding(8.dp))
    }
}


// ---------------- TAB 4: MẠNG ----------------
private val HOSTS = listOf("1.1.1.1", "8.8.8.8", "google.com")

@Composable
fun NetScreen(ui: UiState, scope: CoroutineScope) {
    val ctx = LocalContext.current
    val net = SystemMonitor.networkType(ctx)

    Section("Kiểm tra mạng") {
        InfoRow("Loại kết nối", net)
        Text("Máy chủ để đo", style = MaterialTheme.typography.labelLarge)
        Choice(HOSTS, ui.host, { it }) { ui.host = it }
        Button(
            onClick = {
                scope.launch {
                    ui.pinging = true
                    try {
                        val r = SystemMonitor.pingStats(ui.host)
                        ui.ping = r
                        ui.pingMsg = if (r == null) "Không đo được. Kiểm tra kết nối mạng." else ""
                    } finally {
                        ui.pinging = false
                    }
                }
            },
            enabled = !ui.pinging,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (ui.pinging) "Đang đo..." else "Đo ping (6 lần)") }
        if (ui.pingMsg.isNotEmpty()) Text(ui.pingMsg, color = MaterialTheme.colorScheme.error)
    }

    ui.ping?.let { r ->
        Section("Kết quả") {
            InfoRow("Ping trung bình", "${r.avg} ms")
            InfoRow("Thấp nhất / cao nhất", "${r.min} / ${r.max} ms")
            InfoRow("Jitter (dao động)", "${r.jitter} ms")
            InfoRow("Mất gói", "${r.lossPct}%")
            val quality = when {
                r.avg < 50 -> "Rất tốt"
                r.avg < 80 -> "Tốt"
                r.avg < 120 -> "Tạm được"
                else -> "Kém"
            }
            Text("Đánh giá: $quality", style = MaterialTheme.typography.titleSmall)
            if (r.jitter > 30) Text("⚠ Mạng dao động nhiều, dễ bị giật/lag đột ngột.", color = MaterialTheme.colorScheme.error)
            if (r.lossPct > 0) Text("⚠ Có mất gói tin, thử đổi sang Wi-Fi 5GHz hoặc lại gần router.", color = MaterialTheme.colorScheme.error)
            Text("Lưu ý: đây là ping tới máy chủ thử nghiệm, không phải server Free Fire, nhưng phản ánh chất lượng đường truyền của bạn.", style = MaterialTheme.typography.bodySmall)
        }
    }

    Section("Mẹo cải thiện mạng") {
        Text("• Dùng Wi-Fi 5GHz, ngồi gần router, tránh nhiều thiết bị cùng tải nặng.", style = MaterialTheme.typography.bodyMedium)
        Text("• Tắt tải xuống/cập nhật app nền trong lúc chơi.", style = MaterialTheme.typography.bodyMedium)
        Text("• Nếu dùng 4G/5G, đứng chỗ sóng mạnh, tránh vừa chơi vừa phát wifi.", style = MaterialTheme.typography.bodyMedium)
        Text("• Khởi động lại router khi ping tăng bất thường.", style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------- TAB 5: MẸO ----------------
@Composable
fun TipsScreen() {
    val groups = listOf(
        "Luyện tâm (hợp lệ, không cần công cụ)" to listOf(
            "Đặt tâm ở độ cao đầu khi di chuyển, để chỉ cần kéo ngang thay vì kéo lên.",
            "Mỗi ngày dành 10 phút ở Phòng tập: bắn bia di động, tập kéo tâm lên đầu ở nhiều khoảng cách.",
            "Học kiểm soát giật: bắn từng loạt ngắn thay vì giữ cò.",
            "Tập nhìn bản đồ nhỏ và vị trí địch thường xuyên, nhiều khi thắng nhờ vị trí hơn là nhờ tâm.",
        ),
        "Cài đặt HUD" to listOf(
            "Đặt nút bắn ở vị trí ngón cái thoải mái, kích thước vừa phải, không che tầm nhìn.",
            "Nếu chơi 3–4 ngón, đặt thêm nút bắn thứ hai ở cạnh trái để vừa bắn vừa di chuyển.",
            "Giữ HUD giống nhau giữa các lần chơi để tạo thói quen.",
        ),
        "Giữ máy luôn ổn định" to listOf(
            "Không vừa sạc vừa chơi nếu máy nóng; dùng quạt tản nhiệt nếu có.",
            "Giữ bộ nhớ trống trên 15% và cập nhật game, hệ điều hành đầy đủ.",
            "Khởi động lại máy định kỳ để giải phóng bộ nhớ.",
            "Tăng tốc hiệu ứng ở tab Máy để thao tác hệ thống nhanh hơn.",
        ),
        "Nghỉ ngơi" to listOf(
            "Cứ 45–60 phút nghỉ vài phút. Tay mỏi và mắt mỏi làm tâm tệ hơn bất kỳ cài đặt nào.",
        ),
    )
    groups.forEach { (title, items) ->
        Section(title) {
            items.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
