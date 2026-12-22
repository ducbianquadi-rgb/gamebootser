package com.example.gameboost

import kotlin.system.exitProcess

/** Chạy trong tiến trình riêng do Shizuku tạo, mang quyền shell (ADB) hoặc root. */
class ShellService : IShellService.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    /** Trả về "mã thoát\nnội dung". */
    override fun exec(cmd: String): String = try {
        val p = ProcessBuilder("sh", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        "${p.waitFor()}\n${out.trim()}"
    } catch (e: Exception) {
        "1\n${e.message}"
    }
}
