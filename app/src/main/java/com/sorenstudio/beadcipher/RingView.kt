package com.sorenstudio.beadcipher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Log
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Vẽ hạt, dùng chung cho vòng sống, ảnh thu nhỏ và thẻ chia sẻ. */
object Paints {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val o = RectF()
    fun bead(c: Canvas, palette: Int, sprite: Int, x: Float, y: Float, r: Float, deg: Float, alpha: Int = 255) {
        p.alpha = alpha; c.save(); c.rotate(deg, x, y); o.set(x - r * 1.05f, y - r * 1.05f, x + r * 1.05f, y + r * 1.05f); c.drawBitmap(Glass.beads(palette)[sprite], null, o, p); c.restore()
        if (sprite < 28 || sprite == 30) { val k = if (sprite < 28 && sprite % 4 != 0) .80f else 1f; o.set(x - r * k, y - r * k, x + r * k, y + r * k); c.drawBitmap(Glass.shine, null, o, p) }
    }
    fun shadow(c: Canvas, palette: Int, sprite: Int, x: Float, y: Float, r: Float) { p.alpha = 255; o.set(x - r * 1.15f, y - r * 1.05f, x + r * 1.15f, y + r * 1.15f); c.drawBitmap(Glass.shadow(Glass.spriteColor(palette, sprite)), null, o, p) }
    fun charm(c: Canvas, k: Int, x: Float, y: Float, r: Float, deg: Float) { p.alpha = 255; c.save(); c.rotate(deg, x, y); o.set(x - r, y - r, x + r, y + r); c.drawBitmap(Glass.charms[k], null, o, p); c.restore() }

    fun size(bead: Int) = when (bead) { Cipher.GOLD, Cipher.SILVER -> .70f; Cipher.PAD -> .50f; Cipher.HOOK -> .46f; else -> 1f }
    /** Thêm hạt đệm trong cho đủ một vòng: hạt đệm không mang nghĩa. */
    fun full(beads: IntArray): IntArray { val u = beads.sumOf { size(it).toDouble() }; val pads = max(3, ((15.5 - u) / size(Cipher.PAD)).toInt()); return intArrayOf(Cipher.HOOK) + beads + IntArray(pads) { Cipher.PAD } }

    /** Vòng tròn đứng yên, charm ở dưới, đọc theo chiều kim đồng hồ. */
    fun ring(c: Canvas, b: Bracelet, cx: Float, cy: Float, rad: Float) {
        val all = full(b.beads); val sum = all.sumOf { size(it) * 2.0 }.toFloat(); val u = 2 * PI.toFloat() * rad / sum; var a = 0f; val n = all.size
        val xs = FloatArray(n); val ys = FloatArray(n); val an = FloatArray(n)
        for (i in 0 until n) { if (i > 0) a += (size(all[i - 1]) + size(all[i])) / sum * 2 * PI.toFloat(); an[i] = a; xs[i] = cx - rad * sin(a); ys[i] = cy + rad * cos(a) }
        for (i in 0 until n) { val r = size(all[i]) * u; shadow(c, b.palette, b.sprite(all[i]), xs[i] + u * .35f, ys[i] + u * .6f, r) }
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1.5f, u * .10f); color = 0xFFC9A36A.toInt() }; c.drawCircle(cx, cy, rad, q); c.drawLine(cx, cy + rad, cx, cy + rad + u * 1.4f, q)
        for (i in n - 1 downTo 0) bead(c, b.palette, b.sprite(all[i]), xs[i], ys[i], size(all[i]) * u, Math.toDegrees(an[i].toDouble()).toFloat() + 180f)
        charm(c, b.charm, cx, cy + rad + u * 2.05f, u * 1.45f, 0f)
    }
}

/** Chiếc vòng sống: treo trên núm đồng, kéo, xoay, va lách cách. */
@SuppressLint("ViewConstructor")
class RingView(c: Context, private val font: Typeface, private val sound: (Int, Float, Float) -> Unit) : View(c) {
    private class Node(var type: Int, val slot: Int) { var x = 0f; var y = 0f; var px = 0f; var py = 0f; var k = 1f; var drop = 0f; var dv = 0f; var pop = 0f; var popV = 0f; var ang = 0f; var ready = false; var delay = 0f }
    private class Loose(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, var life: Float, val sprite: Int, val color: Int, var a: Float)

    private val nodes = ArrayList<Node>(); private val loose = ArrayList<Loose>(); private val rnd = Random(5)
    var bracelet = Bracelet("", 0, 0); private set
    private var pegX = 0f; private var pegY = 0f; private var pegR = 0f; private var rad = 0f; private var unit = 0f
    private var chX = 0f; private var chY = 0f; private var chPx = 0f; private var chPy = 0f; private var chPop = 0f; private var chPopV = 0f
    private var last = 0L; private var t = 0f; private var grab = -1; private var tx = 0f; private var ty = 0f; private var downX = 0f; private var downY = 0f; private var moved = false
    private var lastClack = 0f; private var topNode = -1; private var outside = 0; private var bornNodes = false
    /** Nhãn chữ đã giải trên từng hạt; hạt nào đang chọn. */
    var labels: Array<String?> = emptyArray()
    var selected: Set<Int> = emptySet()
    var onBead: ((Int) -> Unit)? = null
    var idle = true
    private var revealAt = -1f; private var revealed = 0; private var onReveal: ((Int) -> Unit)? = null; private var onEnd: (() -> Unit)? = null; private var rays = 0f; private var raysTo = 0f
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textAlign = Paint.Align.CENTER; fontVariationSettings = "'wght' 800" }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val cord = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFC9A36A.toInt(); strokeCap = Paint.Cap.ROUND }; private val path = Path()
    private var frames = 0; private var fpsAt = 0L; var tag = ""

    /** fresh: thay hẳn vòng, hạt rơi vào lần lượt; không fresh: chỉ thêm bớt phần chữ thay đổi. */
    fun show(b: Bracelet, fresh: Boolean) {
        val old = bracelet; bracelet = b; if (fresh) { nodes.clear(); loose.clear(); labels = arrayOfNulls(b.beads.size); selected = emptySet(); revealAt = -1f; raysTo = 0f; chPop = -1f; chPopV = 0f }
        else if (old.charm != b.charm) { chPop = -.7f; chPopV = 0f; sound(R.raw.pop, .5f, 1.1f) }
        if (!fresh && old.palette != b.palette) { nodes.forEachIndexed { i, n -> n.popV += 5f + i * .06f }; sound(R.raw.spark, .5f, 1.2f) }
        sync(fresh); invalidate()
    }

    private fun sync(fresh: Boolean) {
        if (width == 0) return
        val want = Paints.full(bracelet.beads)
        if (nodes.isEmpty()) {
            nodes += want.mapIndexed { i, ty -> Node(ty, i - 1) }; measureRing(); layoutRing()
            if (fresh) nodes.forEachIndexed { i, n -> if (n.type != Cipher.PAD && i > 0) { n.drop = height * .9f; n.delay = .15f + i * .055f; n.ready = false } else n.ready = true }
            return
        }
        // giữ phần đầu giống nhau, bỏ và thêm phần đuôi
        val cur = nodes.filter { it.type != Cipher.PAD }.map { it.type }; val letters = want.filter { it != Cipher.PAD }; var same = 0
        while (same < cur.size && same < letters.size && cur[same] == letters[same]) same++
        val keep = nodes.subList(0, same).toList(); val gone = nodes.subList(same, cur.size).toList(); val pads = nodes.subList(cur.size, nodes.size).toMutableList()
        for (g in gone) { loose += Loose(g.x, g.y, (rnd.nextFloat() - .5f) * unit * 9, -unit * (4 + rnd.nextFloat() * 6), unit * Paints.size(g.type), 2.2f, bracelet.sprite(g.type), 0, 0f) }
        if (gone.isNotEmpty()) sound(R.raw.pop, .5f, .85f)
        val out = ArrayList(keep); val anchor = keep.last()
        for (i in same until letters.size) {
            val from = pads.firstOrNull() ?: anchor
            out += Node(letters[i], i - 1).apply { x = from.x; y = from.y; px = from.x; py = from.y; k = .1f; drop = max(height * .5f, from.y + unit * 2); delay = (i - same) * .07f }
            if (pads.isNotEmpty() && pads.size > want.count { it == Cipher.PAD }) pads.removeAt(0)
        }
        val np = want.count { it == Cipher.PAD }
        while (pads.size > np) pads.removeAt(0)
        while (pads.size < np) { val f = pads.firstOrNull() ?: out.last(); pads.add(0, Node(Cipher.PAD, -2).apply { x = f.x + rnd.nextFloat(); y = f.y + rnd.nextFloat(); px = x; py = y; k = .1f; ready = true }) }
        nodes.clear(); nodes += out; nodes += pads; measureRing()
    }

    private fun measureRing() {
        pegR = min(width, height) * .036f; pegX = width / 2f; val m = height * .025f
        val sum = nodes.sumOf { Paints.size(it.type) * 2.0 }.toFloat()
        val ratio = 2 * PI.toFloat() / sum; rad = min(width * .385f, (height - m) / (2.42f + 5.2f * ratio)); unit = rad * ratio; pegY = m + 2 * unit + pegR
    }

    private fun layoutRing() {
        var a = 0f; val sum = nodes.sumOf { Paints.size(it.type) * 2.0 }.toFloat(); val cy = pegY - pegR - unit + rad
        nodes.forEachIndexed { i, n -> if (i > 0) a += (Paints.size(nodes[i - 1].type) + Paints.size(n.type)) / sum * 2 * PI.toFloat(); n.x = pegX - rad * sin(a); n.y = cy + rad * cos(a); n.px = n.x + unit * .05f; n.py = n.y }
        chX = pegX; chY = cy + rad + unit * 2; chPx = chX; chPy = chY; bornNodes = true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w == 0 || h == 0) return
        if (nodes.isEmpty() || ow == 0) { nodes.clear(); sync(true); return }
        // đổi khung (bàn phím bật lên): co giãn cả vòng, giữ vị trí
        val or = rad; val ox = pegX; val oy = pegY; measureRing(); val k = rad / or
        for (n in nodes) { n.x = pegX + (n.x - ox) * k; n.y = pegY + (n.y - oy) * k; n.px = n.x; n.py = n.y }; chX = pegX + (chX - ox) * k; chY = pegY + (chY - oy) * k; chPx = chX; chPy = chY
    }

    fun shake(power: Float = 1f) { for (n in nodes) { n.px -= power * unit * .22f; n.py += power * unit * .10f * (rnd.nextFloat() - .3f) } }
    fun celebrate() { raysTo = 1f; shake(.7f); nodes.forEachIndexed { i, n -> n.popV += 6f; if (i % 2 == 0) burst(n.x, n.y, 3, color(n)) }; sound(R.raw.win, .8f, 1f) }
    fun calm() { raysTo = 0f; selected = emptySet() }
    fun pop(slots: Set<Int>) { for (n in nodes) if (n.slot in slots) { n.popV += 9f; burst(n.x, n.y, 7, color(n)) } }
    fun wobble(slots: Set<Int>) { for (n in nodes) if (n.slot in slots) { n.popV -= 6f; n.px += unit * .35f } }
    /** Thắp từng hạt theo thứ tự đọc. */
    fun reveal(each: (Int) -> Unit, end: () -> Unit) { revealAt = t + .35f; revealed = 0; onReveal = each; onEnd = end; raysTo = 1f }
    private fun color(n: Node) = Glass.spriteColor(bracelet.palette, bracelet.sprite(n.type))
    private fun burst(x: Float, y: Float, n: Int, col: Int) { repeat(n) { val a = rnd.nextFloat() * 6.28f; val s = unit * (3f + rnd.nextFloat() * 8f); loose += Loose(x, y, cos(a) * s, sin(a) * s - unit * 2, unit * (.10f + rnd.nextFloat() * .17f), .5f + rnd.nextFloat() * .5f, -1, if (it % 3 == 0) 0xFFFFFFFF.toInt() else col, rnd.nextFloat() * 6) } }

    // ---------- Vật lý ----------
    private fun step(dt: Float) {
        val n = nodes.size; if (n < 4) return
        val g = max(height * 1.9f, 900f); val sub = 3; val h = dt / sub; val fr = exp(-h * 1.15f)
        var len = 0f; for (q in nodes) { q.k += (1f - q.k) * (1f - exp(-dt * 9f)); len += 2 * r(q) }
        val area0 = len * len / (4 * PI.toFloat()) * .95f; var jolt = 0f
        // không ai cầm thì cả chuỗi tự trượt cho charm về đáy, để lúc nào cũng đọc được từ charm
        var mx = 0f; var my = 0f; for (q in nodes) { mx += q.x / n; my += q.y / n }
        val turn = if (grab >= 0) 0f else -g * 1.1f * sin(atan2(mx - nodes[0].x, nodes[0].y - my) / 2)
        repeat(sub) {
            var area = 0f; for (i in 0 until n) { val a = nodes[i]; val b = nodes[(i + 1) % n]; area += a.x * b.y - b.x * a.y }; area /= 2
            val push = (1f - area / area0).coerceIn(-.3f, .8f) * g * 26f
            for (i in 0 until n) {
                val q = nodes[i]; val a = nodes[(i + n - 1) % n]; val b = nodes[(i + 1) % n]; val dx = b.x - a.x; val dy = b.y - a.y; val l = max(1f, sqrt(dx * dx + dy * dy))
                var ax = dy / l * push + dx / l * turn; var ay = -dx / l * push + dy / l * turn + g * if (i == 0) 3f else 1f
                if (idle && grab < 0) ax += g * .035f * sin(t * 1.1f)
                val vx = (q.x - q.px) * fr; val vy = (q.y - q.py) * fr; q.px = q.x; q.py = q.y; q.x += vx + ax * h * h; q.y += vy + ay * h * h
            }
            val cvx = (chX - chPx) * exp(-h * .9f); val cvy = (chY - chPy) * exp(-h * .9f); chPx = chX; chPy = chY; chX += cvx; chY += cvy + g * h * h
            if (grab in 0 until n) { val q = nodes[grab]; val dx = tx - q.x; val dy = ty - q.y; val l = max(.001f, sqrt(dx * dx + dy * dy)); val m = min(l * .45f, unit * .9f); q.x += dx / l * m; q.y += dy / l * m }
            for (it2 in 0 until 14) {
                for (i0 in 0 until n) {
                    val i = if (it2 % 2 == 0) i0 else n - 1 - i0; val a = nodes[i]; val b = nodes[(i + 1) % n]; val dx = b.x - a.x; val dy = b.y - a.y; val d = max(.001f, sqrt(dx * dx + dy * dy)); val e = (d - r(a) - r(b)) * .5f / d
                    a.x += dx * e; a.y += dy * e; b.x -= dx * e; b.y -= dy * e
                }
                if (it2 % 3 == 2) for (i in 0 until n) {
                    val a = nodes[i]
                    for (j in i + 2 until n) { if (i == 0 && j == n - 1) continue; val b = nodes[j]; val dx = b.x - a.x; val rr = r(a) + r(b); if (abs(dx) > rr) continue; val dy = b.y - a.y; val d2 = dx * dx + dy * dy; if (d2 < rr * rr && d2 > .01f) { val d = sqrt(d2); val e = (rr - d) * .5f / d; a.x -= dx * e; a.y -= dy * e; b.x += dx * e; b.y += dy * e } }
                }
                for (q in nodes) { val dx = q.x - pegX; val dy = q.y - pegY; val rr = pegR + r(q) * .95f; val d = sqrt(dx * dx + dy * dy); if (d < rr && d > .01f) { q.x = pegX + dx / d * rr; q.y = pegY + dy / d * rr } }
            }
            for (q in nodes) { val rr = r(q); if (width > rr * 2) q.x = q.x.coerceIn(rr, width - rr); q.y = max(q.y, rr) }
            val q = nodes[0]; val dx = chX - q.x; val dy = chY - q.y; val d = max(.01f, sqrt(dx * dx + dy * dy)); val lk = unit * 2.0f; chX = q.x + dx / d * lk; chY = q.y + dy / d * lk; chX = chX.coerceIn(unit * 1.3f, max(unit * 1.4f, width - unit * 1.3f))
        }
        val cap = unit * 2.2f
        for (i in 0 until n) {
            val q = nodes[i]; val vx = q.x - q.px; val vy = q.y - q.py; val v = sqrt(vx * vx + vy * vy); if (v > cap) { q.px = q.x - vx / v * cap; q.py = q.y - vy / v * cap }
            val a = nodes[(i + n - 1) % n]; val b = nodes[(i + 1) % n]; q.ang = Math.toDegrees(atan2(b.y - a.y, b.x - a.x).toDouble()).toFloat()
            val c = nodes[(i + 1) % n]; val rv = abs((vx - (c.x - c.px)) + (vy - (c.y - c.py))); jolt = max(jolt, rv)
        }
        if (jolt > unit * .16f && t - lastClack > .075f) { lastClack = t; sound(R.raw.clack, (jolt / unit * .5f).coerceIn(.06f, .55f), .85f + rnd.nextFloat() * .4f) }
        var best = 0; var bd = 1e9f; for (i in 0 until n) { val q = nodes[i]; val e = abs(q.x - pegX) + max(0f, q.y - pegY) * 3; if (e < bd) { bd = e; best = i } }
        if (best != topNode) { if (topNode >= 0 && grab >= 0) sound(R.raw.tick, .45f, .9f + rnd.nextFloat() * .25f); topNode = best }
        if (inside(pegX, pegY)) outside = 0 else if (++outside > 20 && grab < 0) { outside = 0; layoutRing() }
        for (q in nodes) if (q.x.isNaN()) { layoutRing(); break }
    }

    private fun r(q: Node) = Paints.size(q.type) * unit * q.k
    private fun inside(x: Float, y: Float): Boolean { var o = false; var j = nodes.size - 1; for (i in nodes.indices) { val a = nodes[i]; val b = nodes[j]; if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) o = !o; j = i }; return o }

    private fun animate(dt: Float) {
        for (q in nodes) {
            if (q.type == Cipher.PAD || q.ready) { q.ready = true } else {
                if (q.delay > 0f) q.delay -= dt else {
                    q.dv += height * 7f * dt; q.drop -= q.dv * dt
                    if (q.drop <= 0f) { q.drop = 0f; q.ready = true; q.popV += 7f; q.py -= unit * .55f; burst(q.x, q.y, 4, color(q)); val sc = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16); val s = q.slot.coerceAtLeast(0); sound(R.raw.note, .5f, Math.pow(2.0, (sc[s % 8] - 5) / 12.0).toFloat()); sound(R.raw.clack, .25f, 1.1f) }
                }
            }
            q.popV += (-q.pop * 260f - q.popV * 13f) * dt; q.pop += q.popV * dt
        }
        chPopV += (-chPop * 170f - chPopV * 11f) * dt; chPop += chPopV * dt
        rays += (raysTo - rays) * (1 - exp(-dt * 3.5f))
        val it = loose.iterator(); while (it.hasNext()) { val l = it.next(); l.life -= dt; l.vy += (if (l.sprite >= 0) height * 2.4f else unit * 14f) * dt; if (l.sprite < 0) { val f = exp(-dt * 2.4f); l.vx *= f; l.vy *= f }; l.x += l.vx * dt; l.y += l.vy * dt; l.a += dt * 5; if (l.life <= 0 || l.y > height + unit * 2) it.remove() }
        if (revealAt >= 0f) {
            val k = ((t - revealAt) / .15f).toInt(); val b = bracelet.beads
            while (revealed <= k && revealed < b.size) { val i = revealed++; val n = nodes.firstOrNull { it.slot == i } ?: continue; n.popV += 11f; burst(n.x, n.y, 6, color(n)); onReveal?.invoke(i); if (b[i] < 26) sound(R.raw.note, .6f, Math.pow(2.0, (intArrayOf(0, 4, 7, 12, 9, 7, 4, 2)[i % 8] + (i / 8) * 2 - 5) / 12.0).toFloat()) }
            if (revealed >= b.size && k > b.size + 2) { revealAt = -1f; celebrate(); onEnd?.invoke() }
        }
    }

    // ---------- Vẽ ----------
    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); val dt = if (last == 0L || now - last > 200_000_000L) .016f else min(.034f, (now - last) / 1e9f); last = now; t += dt
        if (nodes.isEmpty()) sync(true)
        step(dt); animate(dt)
        val b = bracelet; val pal = b.palette
        if (rays > .01f) { val cx = pegX; val cy = pegY - pegR + rad; c.save(); c.rotate(t * 9f, cx, cy); p.style = Paint.Style.FILL
            p.color = -1; p.shader = RadialGradient(cx, cy, rad * 1.9f, intArrayOf(((150 * rays).toInt() shl 24) or 0xFFFFFF, ((70 * rays).toInt() shl 24) or 0xFFF3C4, 0x00FFF3C4), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
            path.rewind(); for (i in 0..11) { val a = i * .5236f; val w = if (i % 2 == 0) .15f else .08f; path.moveTo(cx, cy); path.lineTo(cx + cos(a - w) * rad * 1.9f, cy + sin(a - w) * rad * 1.9f); path.lineTo(cx + cos(a + w) * rad * 1.9f, cy + sin(a + w) * rad * 1.9f); path.close() }; c.drawPath(path, p); p.shader = null; c.restore() }
        for (n in nodes) if (n.ready) Paints.shadow(c, pal, b.sprite(n.type), n.x + unit * .42f, n.y + unit * .75f, r(n))
        // núm đồng
        p.shader = null; p.color = 0x30204A46; c.drawCircle(pegX + unit * .3f, pegY + unit * .55f, pegR * 1.05f, p)
        p.color = -1; p.shader = RadialGradient(pegX - pegR * .35f, pegY - pegR * .4f, pegR * 1.5f, intArrayOf(0xFFFFF3C6.toInt(), 0xFFE5AE45.toInt(), 0xFF8E5A17.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawCircle(pegX, pegY, pegR, p); p.shader = null
        path.rewind(); nodes.forEachIndexed { i, n -> if (i == 0) path.moveTo(n.x, n.y) else path.lineTo(n.x, n.y) }; path.close(); cord.strokeWidth = max(2f, unit * .10f); c.drawPath(path, cord)
        nodes.firstOrNull()?.let { h -> c.drawLine(h.x, h.y, chX, chY, cord) }
        for (i in nodes.indices.reversed()) {
            val n = nodes[i]; if (n.delay > 0f && !n.ready) continue
            val on = n.slot in selected; val rr = r(n) * (1f + n.pop * .5f + if (on) .13f + .05f * sin(t * 7f) else 0f); val y = n.y - n.drop
            if (on) { p.color = 0xF2FFFFFF.toInt(); c.drawCircle(n.x, y, rr * 1.20f, p); p.color = 0xFFFF5A3C.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = unit * .13f; c.drawCircle(n.x, y, rr * 1.22f, p); p.style = Paint.Style.FILL }
            Paints.bead(c, pal, b.sprite(n.type), n.x, y, max(1f, rr), n.ang)
            val l = labels.getOrNull(n.slot); if (l != null && l.isNotBlank()) { text.textSize = rr * 1.15f; text.style = Paint.Style.STROKE; text.strokeWidth = rr * .22f; text.color = 0xD9143F3C.toInt(); c.drawText(l, n.x, y + rr * .41f, text); text.style = Paint.Style.FILL; text.color = -1; c.drawText(l, n.x, y + rr * .41f, text) }
        }
        nodes.firstOrNull()?.let { h -> Paints.charm(c, b.charm, chX, chY, max(1f, unit * 1.5f * (1f + chPop)), Math.toDegrees(atan2((h.x - chX).toDouble(), (chY - h.y).toDouble())).toFloat()) }
        for (l in loose) if (l.sprite >= 0) Paints.bead(c, pal, l.sprite, l.x, l.y, l.r, l.a * 60) else { p.color = (l.color and 0xFFFFFF) or ((min(1f, l.life * 2.5f) * 255).toInt() shl 24); spark(c, l.x, l.y, l.r * 1.9f, l.a) }
        frames++; if (now - fpsAt > 2_000_000_000L) { if (BuildConfig.DEBUG && fpsAt != 0L) Log.d("Ring", "%s fps=%.1f hat=%d".format(tag, frames * 1e9f / (now - fpsAt), nodes.size)); fpsAt = now; frames = 0 }
        if (isShown) postInvalidateOnAnimation()
    }
    override fun onVisibilityAggregated(v: Boolean) { super.onVisibilityAggregated(v); if (v) { last = 0L; fpsAt = 0L; frames = 0; invalidate() } }

    private fun spark(c: Canvas, x: Float, y: Float, r: Float, a: Float) { path.rewind(); for (i in 0 until 8) { val q = if (i % 2 == 0) r else r * .30f; val z = a + i * .7853982f; if (i == 0) path.moveTo(x + cos(z) * q, y + sin(z) * q) else path.lineTo(x + cos(z) * q, y + sin(z) * q) }; path.close(); c.drawPath(path, p) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        tx = e.x; ty = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                var bd = unit * 1.9f; grab = -1; nodes.forEachIndexed { i, n -> val d = sqrt((n.x - e.x) * (n.x - e.x) + (n.y - e.y) * (n.y - e.y)); if (d < bd) { bd = d; grab = i } }
                if (grab < 0 && sqrt((chX - e.x) * (chX - e.x) + (chY - e.y) * (chY - e.y)) < unit * 2) grab = 0
                downX = e.x; downY = e.y; moved = false; if (grab < 0) return false; parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> if (abs(e.x - downX) + abs(e.y - downY) > unit * .8f) moved = true
            MotionEvent.ACTION_UP -> { if (!moved && grab in nodes.indices) { val s = nodes[grab].slot; if (s in bracelet.beads.indices) { nodes[grab].popV += 6f; onBead?.invoke(s) } else sound(R.raw.tick, .4f, 1f) }; grab = -1 }
            MotionEvent.ACTION_CANCEL -> grab = -1
        }
        return true
    }
}
