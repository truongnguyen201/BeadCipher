package com.sorenstudio.beadcipher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Tường xanh bạc hà có nắng xiên qua cửa sổ và bóng lá. Vẽ một lần ra ảnh nhỏ. */
class Wall(private val scale: Float = .5f) : Drawable() {
    private var b: Bitmap? = null; private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val r = bounds; if (r.isEmpty) return
        val w = max(1, (r.width() * scale).toInt()); val h = max(1, (r.height() * scale).toInt())
        val old = b; val bm = if (old != null && old.width == w && old.height == h) old else paint(w, h).also { b = it }
        c.drawBitmap(bm, null, r, p)
    }
    private fun paint(w: Int, h: Int): Bitmap {
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bm); val q = Paint(Paint.ANTI_ALIAS_FLAG)
        q.shader = LinearGradient(0f, 0f, w * .4f, h.toFloat(), 0xFFE4F5EF.toInt(), 0xFFB9E2D8.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), q); q.shader = null
        q.maskFilter = android.graphics.BlurMaskFilter(w * .022f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        c.save(); c.translate(w * .30f, h * .02f); c.skew(-.38f, .16f); q.color = 0x73FFFBE2
        for (j in 0..1) for (i in 0..1) c.drawRect(i * w * .40f, j * h * .27f, i * w * .40f + w * .365f, j * h * .27f + h * .245f, q); c.restore()
        q.color = 0x1F2E7D6C; val l = Path()
        for (s in 0..1) { var x = if (s == 0) w * 1.03f else w * -.05f; var y = if (s == 0) h * .40f else h * .74f; for (i in 0..4) { val a = (if (s == 0) 2.75f else -.35f) + i * .07f; x += cos(a) * w * .10f; y += sin(a) * w * .10f; for (k in intArrayOf(-1, 1)) { val z = a + k * .95f; val m = w * .20f * (1f - i * .11f); val ex = x + cos(z) * m; val ey = y + sin(z) * m; val nx = -sin(z) * m * .42f; val ny = cos(z) * m * .42f; l.moveTo(x, y); l.quadTo((x + ex) / 2 + nx, (y + ey) / 2 + ny, ex, ey); l.quadTo((x + ex) / 2 - nx, (y + ey) / 2 - ny, x, y) } } }
        c.drawPath(l, q); return bm
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}

/** Ô chữ của lời nhắn: hạt nhỏ ở trên, chữ ở dưới, xuống dòng theo từ. */
@SuppressLint("ViewConstructor")
class Slots(c: Context, private val font: Typeface, private val tap: (Int) -> Unit) : View(c) {
    private var b = Bracelet("", 0, 0); private var text = emptyList<String>(); private var known = BooleanArray(0); private var at = LongArray(0); private var bad = 0L; private var badSet = emptySet<Int>()
    var selected: Set<Int> = emptySet()
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textAlign = Paint.Align.CENTER; color = 0xFF143F3C.toInt() }
    private val cells = ArrayList<RectF>(); private var laid = 0
    fun set(br: Bracelet, k: BooleanArray) { b = br; text = Cipher.letters(br.beads); known = k; at = LongArray(k.size); selected = emptySet(); laid = 0; invalidate() }
    fun open(s: Set<Int>) { val n = System.nanoTime(); s.sorted().forEachIndexed { i, q -> at[q] = n + i * 45_000_000L }; invalidate() }
    fun bounce(i: Int) { at[i] = System.nanoTime(); invalidate() }
    fun wrong(s: Set<Int>) { bad = System.nanoTime(); badSet = s; invalidate() }

    private fun lay() {
        laid = width * 10000 + height; cells.clear(); val n = b.beads.size; if (n == 0) return
        val words = ArrayList<IntRange>(); var s = 0; for (i in 0..n) if (i == n || b.beads[i] == Cipher.GOLD) { if (i > s) words += s until i; s = i + 1 }
        var cw = min(width / 8f, height * .42f); var lines: List<List<IntRange>>
        while (true) { val per = (width / cw).toInt(); val ls = ArrayList<ArrayList<IntRange>>(); var used = 99999; for (w in words) { val m = w.last - w.first + 1; if (used + 1 + m > per) { ls += arrayListOf(w); used = m } else { ls.last() += w; used += 1 + m } }; lines = ls; if (ls.size * cw * 1.72f <= height && words.all { it.last - it.first + 1 <= per } || cw < 14f) break; cw *= .95f }
        val ch = cw * 1.72f; val top = (height - lines.size * ch) / 2; repeat(n) { cells += RectF() }
        lines.forEachIndexed { j, l -> val m = l.sumOf { it.last - it.first + 1 } + l.size - 1; var x = (width - m * cw) / 2; for (w in l) { for (i in w) { cells[i].set(x, top + j * ch, x + cw, top + (j + 1) * ch); x += cw }; x += cw } }
    }
    override fun onDraw(c: Canvas) {
        if (laid != width * 10000 + height) lay(); val now = System.nanoTime(); var busy = false; val sh = (now - bad) / 1e9f
        for (i in cells.indices) {
            val r = cells[i]; if (r.isEmpty) continue; val w = r.width(); var dx = 0f; if (i in badSet && sh < .45f) { dx = sin(sh * 55f) * w * .13f * (1 - sh / .45f); busy = true }
            val on = i in selected; if (on) { p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(r.left + w * .03f + dx, r.top + w * .03f, r.right - w * .03f + dx, r.bottom - w * .04f, w * .2f, w * .2f, p) }
            Paints.bead(c, b.palette, b.sprite(b.beads[i]), r.centerX() + dx, r.top + w * .46f, w * .33f * Paints.size(b.beads[i]).coerceAtLeast(.8f), 0f)
            val y = r.top + w * 1.50f; val s = if (at[i] == 0L) 9f else (now - at[i]) / 1e9f
            if (b.beads[i] == Cipher.SILVER) continue
            if (known[i] && s > 0f) { val g = if (s < 1f) { busy = true; 1f - exp(-s * 7f) * cos(s * 17f) } else 1f; t.textSize = w * .74f; t.color = if (s < .5f) 0xFFF2503B.toInt() else 0xFF143F3C.toInt(); c.save(); c.scale(g, g, r.centerX(), y - w * .25f); c.drawText(text[i], r.centerX() + dx, y, t); c.restore() }
            else { if (known[i]) busy = true; p.color = if (on) 0xFFF2503B.toInt() else 0x66143F3C; c.drawRoundRect(r.left + w * .18f + dx, y - w * .06f, r.right - w * .18f + dx, y + w * .02f, w * .04f, w * .04f, p) }
        }
        if (busy) postInvalidateOnAnimation()
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.action == MotionEvent.ACTION_UP) cells.indexOfFirst { it.contains(e.x, e.y) }.let { if (it >= 0) tap(it) }; return true }
}

/** Bàn phím chữ; chữ đã biết thì mờ đi. */
@SuppressLint("ViewConstructor")
class Keys(c: Context, private val font: Typeface, private val press: (String) -> Unit) : View(c) {
    var digits = false
        set(v) { field = v; requestLayout() }
    var used: Set<String> = emptySet()
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textAlign = Paint.Align.CENTER }; private var down: String? = null
    private fun rows() = (if (digits) listOf("1234567890") else emptyList()) + listOf("ABCDEFGHI", "JKLMNOPQR", "STUVWXYZ")
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), (rows().size * 50 * resources.displayMetrics.density).toInt()) }
    private fun each(f: (String, RectF) -> Unit) { val rs = rows(); val rh = height / rs.size.toFloat(); val r = RectF(); rs.forEachIndexed { j, s -> val cw = width / (if (digits) 10f else 9f); val x0 = (width - cw * s.length) / 2; s.forEachIndexed { i, ch -> r.set(x0 + i * cw, j * rh, x0 + (i + 1) * cw, (j + 1) * rh); f("$ch", r) } } }
    override fun onDraw(c: Canvas) { val d = resources.displayMetrics.density; each { s, r -> val off = s in used; val dn = s == down && !off; val g = 2.5f * d; val lift = if (dn) 3 * d else 0f
        if (!off) { p.color = 0xFF8CC5B8.toInt(); c.drawRoundRect(r.left + g, r.top + g + 3 * d, r.right - g, r.bottom - g, 9 * d, 9 * d, p) }
        p.color = if (off) 0x40FFFFFF else if (dn) 0xFFFFE9A8.toInt() else 0xFFFFFFFF.toInt(); c.drawRoundRect(r.left + g, r.top + g + lift, r.right - g, r.bottom - g - 3 * d + lift, 9 * d, 9 * d, p); t.textSize = 20 * d; t.color = if (off) 0x4D143F3C else 0xFF143F3C.toInt(); c.drawText(s, r.centerX(), r.centerY() + 5.5f * d + lift, t) } }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { var hit: String? = null; each { s, r -> if (r.contains(e.x, e.y)) hit = s }
        when (e.actionMasked) { MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> down = hit; MotionEvent.ACTION_UP -> { down = null; hit?.takeIf { it !in used }?.let(press) }; else -> down = null }; invalidate(); return true }
}

/** Vẽ bằng một hàm, cho các ô nhỏ: vòng thu nhỏ, chọn màu, chọn charm, bảng mã. */
@SuppressLint("ViewConstructor")
class Pic(c: Context, private val f: (Canvas, Float, Float) -> Unit) : View(c) { override fun onDraw(c: Canvas) = f(c, width.toFloat(), height.toFloat()) }
