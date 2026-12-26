package com.sorenstudio.beadcipher

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Dựng ảnh hạt thủy tinh, hạt kim loại và charm bằng tính sáng từng điểm. Sprite: 0..27 màu x hình, 28 vàng, 29 bạc, 30 đệm, 31 khoen charm. */
object Glass {
    const val S = 120
    private val hex = arrayOf(
        intArrayOf(0xE3263F, 0xFF8414, 0xFFCB1F, 0x2BB04E, 0x128FE6, 0x7E45DB, 0xFF74B1),
        intArrayOf(0x1B3C9F, 0x0FB3C2, 0x86E2BB, 0xFF6650, 0xEDBE66, 0x7A5CCB, 0xF9AFC4),
        intArrayOf(0x257A40, 0xA4CB2B, 0xF7D62F, 0xE85A2C, 0xC02A6B, 0x8E68D8, 0x5FB9EC),
        intArrayOf(0x1F9E78, 0xB72C28, 0xDE8C14, 0x2349A6, 0xF39CB2, 0x2FC2CB, 0x7B42B2))
    val palettes get() = hex.size
    fun color(palette: Int, i: Int) = 0xFF000000.toInt() or hex[palette][i]
    fun spriteColor(palette: Int, s: Int) = if (s < 28) color(palette, s / 4) else when (s) { 28, 31 -> 0xFFE0A02A.toInt(); 29 -> 0xFFA9B7C2.toInt(); else -> 0xFFB9DDDC.toInt() }

    // Ảnh hạt dựng sẵn nằm trong assets/beads; muốn đổi cách tính sáng thì sửa make() rồi chạy tools/bake.sh
    private lateinit var assets: android.content.res.AssetManager
    fun open(c: android.content.Context) { assets = c.applicationContext.assets }
    private val cache = arrayOfNulls<Array<Bitmap>>(hex.size)
    private fun cut(name: String, n: Int): Array<Bitmap> { val a = assets.open("beads/$name.webp").use { android.graphics.BitmapFactory.decodeStream(it)!! }; return Array(n) { Bitmap.createBitmap(a, it % 8 * S, it / 8 * S, S, S) } }
    fun beads(p: Int): Array<Bitmap> = cache[p] ?: synchronized(this) { cache[p] ?: cut("p$p", 32).also { cache[p] = it } }
    private val rest by lazy { cut("rest", 6) }
    val charms: List<Bitmap> by lazy { rest.take(5) }
    val shine: Bitmap by lazy { rest[5] }

    /** Dựng lại toàn bộ ảnh hạt ra thư mục, chỉ dùng lúc phát triển. */
    fun bake(dir: java.io.File) {
        dir.mkdirs(); fun sheet(name: String, l: List<Bitmap>) { val b = Bitmap.createBitmap(8 * S, (l.size + 7) / 8 * S, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); l.forEachIndexed { i, x -> c.drawBitmap(x, (i % 8 * S).toFloat(), (i / 8 * S).toFloat(), null) }; java.io.File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        for (p in hex.indices) sheet("p$p", (0..31).map { make(p, it) }); sheet("rest", (0..4).map { metal(10 + it, true) } + makeShine())
    }
    private fun make(p: Int, s: Int): Bitmap =
        when { s < 28 -> glass(s % 4, hex[p][s / 4], if (p == 3) .55f else 0f, .96f, s); s == 28 || s == 31 -> metal(0, true); s == 29 -> metal(1, false); else -> glass(0, 0xDDF3F2, 0f, .62f, 30) }
    private val shadows = HashMap<Int, Bitmap>()
    /** Ánh màu hắt xuống tường: viền tối, giữa sáng màu của thủy tinh. */
    @Synchronized fun shadow(color: Int): Bitmap = shadows.getOrPut(color) {
        val n = 48; val px = IntArray(n * n)
        for (j in 0 until n) for (i in 0 until n) { val x = (i + .5f) / n * 2 - 1; val y = (j + .5f) / n * 2 - 1; val r = sqrt(x * x + y * y)
            val a = (.42f * smooth(1f, .25f, r)); val hot = smooth(.62f, 0f, sqrt((x - .16f).pow(2) + (y - .2f).pow(2)))
            fun q(s: Int) = ((((color shr s) and 255) * (.52f + .62f * hot)).toInt() + (40 * hot).toInt()).coerceIn(0, 255)
            px[i + j * n] = ((a * 255).toInt() shl 24) or (q(16) shl 16) or (q(8) shl 8) or q(0) }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun len(x: Float, y: Float) = sqrt(x * x + y * y)
    private fun box(x: Float, y: Float, h: Float, r: Float): Float { val a = abs(x) - h; val b = abs(y) - h; return len(max(a, 0f), max(b, 0f)) + min(max(a, b), 0f) - r }
    private fun heart(x0: Float, y0: Float): Float {
        val k = .60f; val x = abs(x0) * k; val y = .56f - y0 * k
        val d = if (x + y > 1f) len(x - .25f, y - .75f) - .35355f else { val m = .5f * max(x + y, 0f); sqrt(min(x * x + (y - 1f) * (y - 1f), (x - m) * (x - m) + (y - m) * (y - m))) * if (x > y) 1f else -1f }
        return d / k
    }
    /** 0 tròn, 1 vuông, 2 hoa, 3 tim, 10 sao, 11 trăng, 12 cỏ, 13 gấu, 14 mèo. */
    private fun sdf(shape: Int, x: Float, y: Float): Float = when (shape) {
        1 -> box(x, y, .60f, .25f)
        2 -> { val a = atan2(x, -y); (len(x, y) - (.745f + .185f * cos(5 * a))) * .86f }
        3 -> heart(x, y)
        10 -> { val a = atan2(x, -y); val s = 1.2566371f; var m = abs(((a + 6.2831853f + s / 2) % s) - s / 2); m /= s / 2; (len(x, y) - (.93f - .43f * smooth(0f, 1f, m.pow(.78f)))) * .74f }
        11 -> max(len(x + .06f, y) - .88f, .72f - len(x - .40f, y + .16f))
        12 -> { var d = 9f; for (q in 0..3) { val a = q * 1.5707963f + .7853982f; d = min(d, len(x - .46f * cos(a), y - .46f * sin(a)) - .43f) }; min(d, box(x - .12f, y - .74f, .02f, .07f)) }
        13 -> min(len(x, y - .12f) - .74f, min(len(x - .56f, y + .56f) - .30f, len(x + .56f, y + .56f) - .30f))
        14 -> { val h = len(x * .92f, y - .16f) - .70f; val ax = abs(x); min(h, max(max(-(y + .92f), (ax - .70f) * .95f + (y + .3f) * -.12f), -(ax * .62f + (y + .62f) * .55f) + .0f).let { max(it, y + .1f) }) }
        else -> len(x, y) - .93f
    }

    private class Field(val d: FloatArray, val nx: FloatArray, val ny: FloatArray, val nz: FloatArray)
    private val fields = java.util.concurrent.ConcurrentHashMap<Int, Field>()
    private fun field(shape: Int, bev: Float): Field = fields.computeIfAbsent(shape * 1000 + (bev * 100).toInt()) { build(shape, bev) }
    private fun build(shape: Int, bev: Float): Field {
        val d = FloatArray(S * S); val z = FloatArray(S * S)
        for (j in 0 until S) for (i in 0 until S) {
            val x = ((i + .5f) / S * 2 - 1) * 1.03f; val y = ((j + .5f) / S * 2 - 1) * 1.03f; val k = i + j * S; d[k] = sdf(shape, x, y)
            val t = (-d[k] / bev).coerceIn(0f, 1f); z[k] = sqrt(max(0f, 1 - (1 - t) * (1 - t))) * bev
            if (shape == 2) z[k] -= .16f * smooth(.42f, .12f, len(x, y))
            if (shape == 13 || shape == 14) for (e in floatArrayOf(-.27f, .27f)) z[k] -= .22f * smooth(.13f, .06f, len(x - e, y - .06f))
            if (shape == 13 || shape == 14) z[k] -= .18f * smooth(.13f, .05f, len(x * .8f, y - .34f))
        }
        val nx = FloatArray(S * S); val ny = FloatArray(S * S); val nz = FloatArray(S * S); val e = 2.06f / S
        for (j in 0 until S) for (i in 0 until S) {
            val k = i + j * S; val gx = (z[min(S - 1, i + 1) + j * S] - z[max(0, i - 1) + j * S]) / (2 * e); val gy = (z[i + min(S - 1, j + 1) * S] - z[i + max(0, j - 1) * S]) / (2 * e)
            val l = 1f / sqrt(gx * gx + gy * gy + 1f); nx[k] = -gx * l; ny[k] = -gy * l; nz[k] = l
        }
        return Field(d, nx, ny, nz)
    }

    private fun glass(shape: Int, rgb: Int, stone: Float, alpha: Float, seed: Int): Bitmap {
        val f = field(shape, if (shape == 0) .93f else if (shape == 1) .44f else .46f); val px = IntArray(S * S)
        val c = floatArrayOf((rgb shr 16) / 255f, ((rgb shr 8) and 255) / 255f, (rgb and 255) / 255f)
        for (j in 0 until S) for (i in 0 until S) {
            val k = i + j * S; val aa = smooth(.016f, -.016f, f.d[k]); if (aa <= 0f) continue
            val x = (i + .5f) / S * 2 - 1; val y = (j + .5f) / S * 2 - 1
            val nx = f.nx[k]; val ny = f.ny[k]; val nz = f.nz[k]; val ndl = -.48f * nx - .64f * ny + .60f * nz
            val glow = smooth(-.15f, .95f, .56f * nx + .72f * ny + .22f) ; val edge = 1 - nz
            val pool = smooth(1.1f, .1f, len(x - .26f, y - .34f)) // ánh sáng đi xuyên hạt, tụ ở phía đối diện đèn
            val vein = if (stone > 0f) stone * (.5f * sin(x * 5f + 3f * sin(y * 4f + seed) + seed * 1.7f) + .3f * sin(y * 11f + 2f * sin(x * 7f + seed))) else 0f
            val chan = if (stone > 0f) 0f else .20f * smooth(.12f, .07f, abs(y)) * smooth(-.02f, -.16f, f.d[k])
            var o = 0
            for (q in 0..2) {
                val deep = c[q] * c[q] * .55f + c[q] * .30f; val lite = min(1f, c[q] * .86f + .22f)
                var v = deep + (c[q] - deep) * (.42f + .58f * max(0f, ndl)) ; v += (lite - v) * (glow * .55f + pool * .50f) * (1 - stone * .45f)
                v *= 1 - .42f * edge * edge * edge * (1 - glow * .8f); v += (1f - v) * .30f * glow * edge.pow(3)
                v += (1f - v) * chan; v *= 1 + vein * .26f
                val sp = max(0f, ndl).pow(26) * .34f; v += (1 - v) * sp
                o = (o shl 8) or (v.coerceIn(0f, 1f) * 255).toInt()
            }
            // nhụy vàng cho hạt hoa
            if (shape == 2) { val m = smooth(.235f, .19f, len(x, y)); if (m > 0) { val g = .70f + .45f * max(0f, -(x + y) * 2f); val r = intArrayOf(255, 208, 84); var w = 0; for (q in 0..2) { val old = (o shr (16 - 8 * q)) and 255; w = (w shl 8) or (old + (min(255f, r[q] * g) - old) * m).toInt().coerceIn(0, 255) }; o = w } }
            val al = aa * (alpha + (1 - alpha) * edge); px[k] = ((al * 255).toInt() shl 24) or o
        }
        return Bitmap.createBitmap(px, S, S, Bitmap.Config.ARGB_8888)
    }

    private fun metal(shape: Int, gold: Boolean): Bitmap {
        val f = field(shape, if (shape < 2) .93f else .30f); val px = IntArray(S * S)
        val a = if (gold) arrayOf(floatArrayOf(.42f, .20f, .03f), floatArrayOf(.88f, .58f, .13f), floatArrayOf(1f, .86f, .44f), floatArrayOf(1f, .98f, .86f)) else arrayOf(floatArrayOf(.28f, .34f, .40f), floatArrayOf(.62f, .69f, .75f), floatArrayOf(.88f, .92f, .95f), floatArrayOf(1f, 1f, 1f))
        for (j in 0 until S) for (i in 0 until S) {
            val k = i + j * S; val aa = smooth(.016f, -.016f, f.d[k]); if (aa <= 0f) continue
            val y = (j + .5f) / S * 2 - 1
            val r = .5f + .5f * (-.42f * f.nx[k] - .74f * f.ny[k] + .30f * f.nz[k]); val sky = r + .10f * sin(f.ny[k] * 7f + 1f) + .05f * (-y)
            val t = (sky * 3f).coerceIn(0f, 2.999f); val n = t.toInt(); val u = t - n; var o = 0
            for (q in 0..2) { var v = a[n][q] + (a[n + 1][q] - a[n][q]) * u; v *= 1 - .35f * (1 - f.nz[k]).pow(4); o = (o shl 8) or (v.coerceIn(0f, 1f) * 255).toInt() }
            px[k] = ((aa * 255).toInt() shl 24) or o
        }
        return Bitmap.createBitmap(px, S, S, Bitmap.Config.ARGB_8888)
    }

    /** Vệt cửa sổ phản chiếu, luôn ở phía đèn dù hạt xoay. */
    private fun makeShine(): Bitmap {
        val px = IntArray(S * S)
        for (j in 0 until S) for (i in 0 until S) {
            val x = (i + .5f) / S * 2 - 1; val y = (j + .5f) / S * 2 - 1; val u = (x + .36f) * .80f - (y + .42f) * .60f; val v = (x + .36f) * .60f + (y + .42f) * .80f
            val w = len(u / .27f, v / .15f); val m = smooth(1.08f, .72f, w) * (.72f + .22f * smooth(.5f, -.5f, v / .15f)); val d = smooth(.10f, .04f, len(x + .02f, y + .60f)) * .55f
            val r = len(x, y); val arc = smooth(.74f, .82f, r) * smooth(.93f, .85f, r) * smooth(.75f, 1f, (x * .55f + y * .83f) / max(.01f, r)) * .42f
            px[i + j * S] = ((min(1f, m + d + arc) * 255).toInt() shl 24) or 0xFFFFFF
        }
        return Bitmap.createBitmap(px, S, S, Bitmap.Config.ARGB_8888)
    }
}
