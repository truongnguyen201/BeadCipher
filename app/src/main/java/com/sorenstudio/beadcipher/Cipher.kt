package com.sorenstudio.beadcipher

import java.text.Normalizer
import kotlin.random.Random

/**
 * Bảng mã: 7 màu x 4 hình. Mỗi màu giữ 4 chữ liền nhau, hình cho biết chữ thứ mấy: tròn, vuông, hoa, tim.
 * Hạt vàng = cách chữ. Hạt bạc = bật/tắt chế độ số (A..I là 1..9, J là 0); gặp hạt vàng thì về lại chữ.
 */
object Cipher {
    const val GOLD = 26
    const val SILVER = 27
    const val PAD = 28
    const val HOOK = 29
    const val MAX_BEADS = 34

    /** Bỏ dấu tiếng Việt, viết hoa, bỏ ký tự ngoài A-Z 0-9; khoảng trắng gộp lại. */
    fun plain(s: String): String = Normalizer.normalize(s.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
        .uppercase(java.util.Locale.ROOT).map { if (it in 'A'..'Z' || it in '0'..'9' || it == ' ') it else if (it.category.code.startsWith("M")) '\u0000' else if (it.isWhitespace() || it in "-_/") ' ' else '\u0000' }
        .filter { it != '\u0000' }.joinToString("").replace(Regex(" +"), " ").trim()

    fun encode(plain: String): IntArray {
        val o = ArrayList<Int>(); var num = false
        for (c in plain) when {
            c == ' ' -> { o += GOLD; num = false }
            c in '0'..'9' -> { if (!num) { o += SILVER; num = true }; o += if (c == '0') 9 else c - '1' }
            else -> { if (num) { o += SILVER; num = false }; o += c - 'A' }
        }
        return o.toIntArray()
    }

    /** Chữ ứng với từng hạt; hạt bạc cho chuỗi rỗng. */
    fun letters(beads: IntArray): List<String> {
        var num = false
        return beads.map { b ->
            when (b) {
                GOLD -> { num = false; " " }
                SILVER -> { num = !num; "" }
                else -> if (num) (if (b == 9) "0" else "${b + 1}") else "${'A' + b}"
            }
        }
    }

    fun decode(beads: IntArray) = letters(beads).joinToString("")

    /** Cắt bớt cho vừa một chiếc vòng. */
    fun fits(s: String) = encode(plain(s)).size <= MAX_BEADS

    fun selfTest(): String? {
        val r = Random(1); val al = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789   "
        repeat(5000) { val s = plain(String(CharArray(1 + r.nextInt(24)) { al[r.nextInt(al.length)] })); if (decode(encode(s)) != s) return s }
        if (plain("Đường về nhà, 20h30!") != "DUONG VE NHA 20H30") return plain("Đường về nhà, 20h30!")
        return if (decode(encode("20H30 A1B2")) == "20H30 A1B2") null else "mix"
    }
}

/** Một chiếc vòng. order[k] = màu dùng cho nhóm chữ thứ k; vòng tự làm luôn dùng thứ tự chuẩn. */
class Bracelet(val text: String, val palette: Int, val charm: Int, val id: Long = 0, val order: IntArray = STANDARD, val daily: Boolean = false) {
    val beads = Cipher.encode(Cipher.plain(text))
    fun sprite(bead: Int) = if (bead < 26) order[bead / 4] * 4 + bead % 4 else bead + 2
    companion object { val STANDARD = intArrayOf(0, 1, 2, 3, 4, 5, 6) }
}
