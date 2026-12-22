package com.example.gameboost

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class ShizukuState(val label: String) {
    NOT_INSTALLED("Chưa cài Shizuku"),
    NOT_RUNNING("Shizuku chưa chạy"),
    NO_PERMISSION("Chưa cấp quyền"),
    CONNECTING("Đang kết nối..."),
    READY("Sẵn sàng"),
}

data class ShellResult(val code: Int, val out: String) {
    val ok get() = code == 0 && !out.contains("Exception") && !out.startsWith("Error")
}

/** Cầu nối tới Shizuku. */
object Shell {
    private const val REQUEST = 1001
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    var state by mutableStateOf(ShizukuState.NOT_RUNNING)
        private set
    var isRoot by mutableStateOf(false)
        private set

    @Volatile private var service: IShellService? = null
    private var started = false
    private lateinit var app: Context

    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(app.packageName, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .version(1)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IShellService.Stub.asInterface(binder)
                state = ShizukuState.READY
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            refresh()
        }
    }

    fun start(ctx: Context) {
        app = ctx.applicationContext
        if (!started) {
            started = true
            Shizuku.addBinderReceivedListenerSticky { refresh() }
            Shizuku.addBinderDeadListener {
                service = null
                refresh()
            }
            Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        }
        refresh()
    }

    fun refresh() {
        try {
            if (!Shizuku.pingBinder()) {
                service = null
                val installed = try {
                    app.packageManager.getPackageInfo(SHIZUKU_PKG, 0)
                    true
                } catch (e: PackageManager.NameNotFoundException) {
                    false
                }
                state = if (installed) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                state = ShizukuState.NO_PERMISSION
                return
            }
            isRoot = Shizuku.getUid() == 0
            if (service != null) {
                state = ShizukuState.READY
                return
            }
            state = ShizukuState.CONNECTING
            Shizuku.bindUserService(args, connection)
        } catch (e: Exception) {
            state = ShizukuState.NOT_RUNNING
        }
    }

    fun requestPermission() {
        try {
            Shizuku.requestPermission(REQUEST)
        } catch (e: Exception) {
            refresh()
        }
    }

    suspend fun run(cmd: String): ShellResult = withContext(Dispatchers.IO) {
        val s = service ?: return@withContext ShellResult(1, "Error: chưa kết nối Shizuku")
        try {
            val raw = s.exec(cmd)
            ShellResult(raw.substringBefore('\n').toIntOrNull() ?: 1, raw.substringAfter('\n', ""))
        } catch (e: Exception) {
            ShellResult(1, "Error: ${e.message}")
        }
    }
}
