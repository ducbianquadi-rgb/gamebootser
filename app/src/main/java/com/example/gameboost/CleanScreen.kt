package com.example.gameboost

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MEDIA_PERMS: Array<String> =
    if (Build.VERSION.SDK_INT >= 33)
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

private val ADB_CMDS = listOf(
    "Cấp quyền cho app (làm 1 lần)" to
        "adb shell pm grant com.example.gameboost android.permission.WRITE_SECURE_SETTINGS",
    "Biên dịch lại app để mở nhanh hơn (mất vài phút)" to
        "adb shell cmd package compile -m speed-profile -a",
    "Xóa cache của tất cả app" to
        "adb shell pm trim-caches 999G",
)

@Composable
fun CleanScreen(ui: UiState, scope: CoroutineScope, now: Long) {
    val ctx = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val tick = now // buộc cập nhật lại để nhận trạng thái quyền mới

    // ---------- Dọn RAM ----------
    Section("Dọn RAM nhanh") {
        Text(
            "Tắt tiến trình nền của các app bạn cài (không đụng app hệ thống và Free Fire). " +
                "Hiệu quả rõ nhất trên máy RAM thấp; app vừa dùng gần đây có thể phải tải lại khi mở.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(
            enabled = !ui.cleaning,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    ui.cleaning = true
                    try {
                        val before = SystemMonitor.read(ctx).ramFreeMb
                        val n = Optimizer.cleanBackground(ctx)
                        delay(1500)
                        val after = SystemMonitor.read(ctx).ramFreeMb
                        ui.ramMsg = "Đã dọn $n app nền. RAM trống: $before MB → $after MB"
                    } finally {
                        ui.cleaning = false
                    }
                }
            },
        ) { Text(if (ui.cleaning) "Đang dọn..." else "Dọn RAM ngay") }
        if (ui.ramMsg.isNotEmpty()) Text(ui.ramMsg, style = MaterialTheme.typography.titleSmall)
    }

    // ---------- App nặng ----------
    Section("Ứng dụng chiếm nhiều bộ nhớ") {
        if (!Optimizer.hasUsageAccess(ctx)) {
            Text("Cần cấp quyền 'Truy cập dữ liệu sử dụng' để xem dung lượng và thời gian dùng của từng app.", style = MaterialTheme.typography.bodySmall)
            Btn("Cấp quyền") { GameMode.openSettings(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        } else {
            Button(
                enabled = !ui.appsLoading,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    scope.launch {
                        ui.appsLoading = true
                        try { ui.apps = Optimizer.heavyApps(ctx) } finally { ui.appsLoading = false }
                    }
                },
            ) { Text(if (ui.appsLoading) "Đang quét..." else "Quét ứng dụng") }
            val list = ui.apps
            if (list != null) {
                list.forEach { a ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.label, maxLines = 1)
                            Text("${a.sizeMb} MB • dùng ${a.usedMin} phút/24h", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton({
                            GameMode.openSettings(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                        }) { Text("Quản lý") }
                    }
                }
                Text("Bấm 'Quản lý' để buộc dừng, xóa cache hoặc gỡ app ít dùng.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    // ---------- File lớn ----------
    fun scan() {
        scope.launch {
            ui.filesLoading = true
            try { ui.files = Optimizer.largeFiles(ctx) } finally { ui.filesLoading = false }
        }
    }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { scan() }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { scan() }
    fun granted() = MEDIA_PERMS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
    fun delete(uri: Uri) {
        if (Build.VERSION.SDK_INT >= 30) {
            val pi = MediaStore.createDeleteRequest(ctx.contentResolver, listOf(uri))
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            ui.filesMsg = "Android dưới 11: hãy xóa bằng ứng dụng Thư viện hoặc Quản lý file."
        }
    }

    Section("Ảnh và video lớn nhất") {
        Text("Tìm 15 ảnh/video nặng nhất để bạn chọn xóa hoặc chuyển lên đám mây. Hệ thống sẽ hỏi xác nhận trước khi xóa, và file bị xóa không khôi phục được.", style = MaterialTheme.typography.bodySmall)
        Button(
            enabled = !ui.filesLoading,
            modifier = Modifier.fillMaxWidth(),
            onClick = { if (granted()) scan() else permLauncher.launch(MEDIA_PERMS) },
        ) { Text(if (ui.filesLoading) "Đang quét..." else "Quét file lớn") }
        val files = ui.files
        if (files != null) {
            if (files.isEmpty()) Text("Không tìm thấy file nào hoặc chưa cấp quyền.")
            files.forEach { f ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, maxLines = 1)
                        Text("${f.sizeMb} MB", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton({ delete(f.uri) }) { Text("Xóa") }
                }
            }
        }
        if (ui.filesMsg.isNotEmpty()) Text(ui.filesMsg, color = MaterialTheme.colorScheme.error)
    }

    // ---------- Bộ nhớ hệ thống ----------
    Section("Giải phóng bộ nhớ hệ thống") {
        Btn("Mở trình giải phóng dung lượng") {
            try {
                ctx.startActivity(Intent(StorageManager.ACTION_MANAGE_STORAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                GameMode.openSettings(ctx, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            }
        }
        Btn("Xem dung lượng theo loại") { GameMode.openSettings(ctx, Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
    }

    // ---------- ADB ----------
    Section("Tối ưu sâu qua ADB (tùy chọn)") {
        Text("Chạy từ máy tính khi đã bật Gỡ lỗi USB. Bấm để sao chép lệnh.", style = MaterialTheme.typography.bodySmall)
        ADB_CMDS.forEach { (desc, cmd) ->
            Text(desc, style = MaterialTheme.typography.labelLarge)
            Text(cmd, style = MaterialTheme.typography.bodySmall)
            OutlinedButton({
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("adb", cmd))
                Toast.makeText(ctx, "Đã sao chép lệnh", Toast.LENGTH_SHORT).show()
            }, Modifier.fillMaxWidth()) { Text("Sao chép") }
        }
    }
}
