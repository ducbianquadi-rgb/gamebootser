package com.example.gameboost

enum class Fingers(val label: String, val adj: Int) {
    TWO("2 ngón", 5), THREE("3 ngón", 0), FOUR("4 ngón", -3)
}

enum class Style(val label: String, val adj: Int) {
    RUSH("Đánh gần", 3), BALANCED("Cân bằng", 0), SNIPER("Bắn xa", -5)
}

data class Sens(val general: Int, val redDot: Int, val x2: Int, val x4: Int, val awm: Int, val freeLook: Int)

data class GfxAdvice(val graphics: String, val fps: String, val note: String)

/** Điểm xuất phát để bạn tự tinh chỉnh ±5. Chỉ là gợi ý, bạn tự nhập vào Cài đặt trong game. */
fun recommendSens(inches: Float, fingers: Fingers, style: Style): Sens {
    val base = when {
        inches < 6.0f -> 95
        inches < 6.7f -> 90
        else -> 85
    }
    val g = (base + fingers.adj + style.adj).coerceIn(30, 100)
    fun c(v: Int) = v.coerceIn(20, 100)
    return Sens(
        general = g,
        redDot = c(g - 5),
        x2 = c(g - 12),
        x4 = c(g - 20),
        awm = c(g - 30),
        freeLook = 60,
    )
}

fun recommendGraphics(ramMb: Long, hz: Float, cores: Int): GfxAdvice = when {
    ramMb < 2800 -> GfxAdvice(
        "Mượt", "Trung bình",
        "RAM thấp: ưu tiên ổn định. Tắt bóng/hiệu ứng nếu có, đóng hết app nền trước khi chơi."
    )
    ramMb < 4800 -> GfxAdvice(
        "Mượt", "Cao",
        "Cấu hình tầm trung thấp: giữ đồ họa Mượt để FPS đều, tránh nâng lên mà bị giật."
    )
    ramMb < 7000 -> GfxAdvice(
        "Tiêu chuẩn", "Cao",
        "Đủ cho đồ họa Tiêu chuẩn. Nếu máy nóng trên 42°C hãy hạ xuống Mượt."
    )
    else -> GfxAdvice(
        "Tiêu chuẩn hoặc cao hơn", "Mức FPS cao nhất máy cho phép",
        "Máy mạnh: có thể bật mức cao, nhưng theo dõi nhiệt độ vì nóng sẽ làm giảm xung."
    )
}.let {
    if (hz >= 90f) it.copy(note = it.note + " Màn hình ${hz.toInt()}Hz: bật tần số quét cao trong cài đặt màn hình để cảm giác mượt hơn.") else it
}
