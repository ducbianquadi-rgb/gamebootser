package com.example.gameboost

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(ui: UiState, s: SystemStats, info: DeviceInfo, scope: CoroutineScope) {
    val ctx = LocalContext.current
    val score = Optimizer.score(ctx, s, ui.animScale)
    val ringColor = when {
        score >= 80 -> Neon
        score >= 55 -> Amber
        else -> Danger
    }
    val label = when {
        score >= 80 -> "Máy đã sẵn sàng"
        score >= 55 -> "Có thể mượt hơn"
        else -> "Cần tối ưu ngay"
    }
    val progress by animateFloatAsState(targetValue = score / 100f, animationSpec = tween(900), label = "score")

    // ---- Vòng điểm ----
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 18.dp.toPx()
                    val sz = Size(size.width - stroke, size.height - stroke)
                    val tl = Offset(stroke / 2f, stroke / 2f)
                    drawArc(
                        color = Color(0x22FFFFFF), startAngle = -90f, sweepAngle = 360f, useCenter = false,
                        topLeft = tl, size = sz, style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = ringColor, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                        topLeft = tl, size = sz, style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$score", fontSize = 54.sp, fontWeight = FontWeight.Bold, color = ringColor)
                    Text("điểm hiệu năng", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ringColor)
            BigButton("⚡ TỐI ƯU NGAY", ui.optBusy) {
                scope.launch {
                    ui.optBusy = true
                    try {
                        val before = SystemMonitor.read(ctx)
                        val scoreB = Optimizer.score(ctx, before, ui.animScale)
                        val steps = mutableListOf<String>()

                        val n = Optimizer.cleanBackground(ctx)
                        steps.add("✓ Đã dọn $n app chạy nền")

                        if (AnimationTuner.set(ctx, 0.5f)) {
                            ui.animScale = 0.5f
                            steps.add("✓ Tăng tốc hiệu ứng hệ thống (0.5x)")
                        } else steps.add("⚠ Bỏ qua hiệu ứng: chưa cấp quyền adb")

                        if (TouchTuner.set(ctx, 300)) {
                            ui.touchMs = 300
                            steps.add("✓ Tăng nhạy cảm ứng (300 ms)")
                        } else steps.add("⚠ Bỏ qua cảm ứng: chưa cấp quyền adb")

                        val maxHz = DisplayTuner.maxHz(ctx)
                        if (maxHz > 61f) {
                            if (DisplayTuner.force(ctx, maxHz)) steps.add("✓ Yêu cầu tần số quét ${maxHz.toInt()} Hz")
                            else steps.add("⚠ Bỏ qua tần số quét: cần cấp quyền ở tab Máy")
                        }

                        delay(1500)
                        val after = SystemMonitor.read(ctx)
                        steps.add("RAM trống: ${before.ramFreeMb} → ${after.ramFreeMb} MB")
                        ui.scoreBefore = scoreB
                        ui.scoreAfter = Optimizer.score(ctx, after, ui.animScale)
                        ui.optReport = steps
                    } finally {
                        ui.optBusy = false
                    }
                }
            }
        }
    }

    // ---- Kết quả ----
    if (ui.optReport.isNotEmpty()) {
        Section("Kết quả tối ưu") {
            InfoRow("Điểm hiệu năng", "${ui.scoreBefore} → ${ui.scoreAfter}")
            ui.optReport.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                "Hiệu quả rõ nhất trên máy RAM thấp hoặc đang nhiều app nền. Máy mạnh thì điểm tăng ít vì vốn đã ổn.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // ---- Thông số nhanh ----
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile("Nhiệt độ", "%.1f °C".format(s.batteryTempC), Modifier.weight(1f))
        StatTile("Pin", "${s.batteryPct}%" + if (s.charging) " ⚡" else "", Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatTile("RAM trống", "${s.ramFreeMb} MB", Modifier.weight(1f))
        StatTile("Bộ nhớ trống", "%.1f GB".format(s.storageFreeGb), Modifier.weight(1f))
    }

    // ---- Đồ thị nhiệt độ ----
    Section("Nhiệt độ pin theo thời gian") {
        Sparkline(ui.tempHistory, if (s.batteryTempC >= 42f) Danger else Neon)
        Text(
            if (s.batteryTempC >= 42f) "Máy đang nóng: nghỉ hoặc tản nhiệt để tránh bị giảm xung."
            else "Nhiệt độ ổn. Máy nóng quá 42°C thường bắt đầu giảm hiệu năng.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // ---- Chẩn đoán ----
    val problems = Optimizer.diagnose(ctx, s, info, ui.animScale)
    if (problems.isNotEmpty()) {
        Section("Điều đang làm máy giật (${problems.size})") {
            problems.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }

    // ---- Vào game / khôi phục ----
    Section("Vào game") {
        Button({ GameMode.launchFreeFire(ctx) }, Modifier.fillMaxWidth()) { Text("Mở Free Fire") }
        OutlinedButton({
            val a = AnimationTuner.set(ctx, 1f)
            val t = TouchTuner.set(ctx, 400)
            val d = DisplayTuner.restore(ctx)
            if (a) ui.animScale = 1f
            if (t) ui.touchMs = 400
            ui.optReport = listOf(
                if (a && t) "Đã khôi phục hiệu ứng và cảm ứng về mặc định." else "Chưa có quyền adb nên chưa khôi phục hiệu ứng/cảm ứng.",
                if (d) "Đã khôi phục tần số quét." else "Không khôi phục được tần số quét.",
            )
        }, Modifier.fillMaxWidth()) { Text("Khôi phục cài đặt mặc định") }
    }
}

@Composable
private fun BigButton(text: String, busy: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(Neon, Cyan)))
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (busy) "Đang tối ưu..." else text,
            color = Color(0xFF00281E),
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
    }
}

@Composable
private fun Sparkline(values: List<Float>, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(80.dp)) {
        if (values.size < 2) return@Canvas
        val mn = values.min()
        val mx = maxOf(values.max(), mn + 1f)
        val stepX = size.width / (values.size - 1)
        for (i in 0 until values.size - 1) {
            val y1 = size.height - (values[i] - mn) / (mx - mn) * size.height
            val y2 = size.height - (values[i + 1] - mn) / (mx - mn) * size.height
            drawLine(color, Offset(i * stepX, y1), Offset((i + 1) * stepX, y2), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }
}
