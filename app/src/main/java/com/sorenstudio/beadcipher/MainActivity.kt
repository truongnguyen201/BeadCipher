package com.sorenstudio.beadcipher

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.max

/** Bản thử: nhà (mật mã hôm nay, hộp vòng) → xâu vòng → xem, gửi, đố, làm thật. */
class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var store: Store
    private val stack = ArrayList<View>()
    private lateinit var pool: SoundPool
    private val snd = HashMap<Int, Int>()
    private var music: MediaPlayer? = null
    private val buzz by lazy { getSystemService(Vibrator::class.java) }
    private val title by lazy { resources.getFont(R.font.title) }
    private val body by lazy { resources.getFont(R.font.body) }
    private val bold by lazy { resources.getFont(R.font.bold) }
    private var padTop = 0; private var padBottom = 0; private var ime = false
    private var onIme: ((Boolean) -> Unit)? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val loc = Locale(intent.getStringExtra("lang") ?: "vi"); Locale.setDefault(loc)
        @Suppress("DEPRECATION") resources.updateConfiguration(android.content.res.Configuration(resources.configuration).apply { setLocale(loc) }, resources.displayMetrics)
        if (BuildConfig.DEBUG) Log.d("Ring", "tu kiem ma: ${Cipher.selfTest() ?: "dung"}")
        store = Store(this); Glass.open(this)
        pool = SoundPool.Builder().setMaxStreams(10).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        for (r in intArrayOf(R.raw.clack, R.raw.tick, R.raw.note, R.raw.pop, R.raw.wrong, R.raw.win, R.raw.spark)) snd[r] = pool.load(this, r, 1)
        music = MediaPlayer.create(this, R.raw.tune)?.apply { isLooping = true; setVolume(.28f, .28f) }
        root = FrameLayout(this).apply { background = Wall() }
        setContentView(root)
        @Suppress("DEPRECATION")
        root.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        root.setOnApplyWindowInsetsListener { _, i ->
            if (Build.VERSION.SDK_INT >= 30) { val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); val k = i.getInsets(WindowInsets.Type.ime()).bottom; padTop = s.top; padBottom = max(s.bottom, k); imeNow(k > 0) }
            else @Suppress("DEPRECATION") { padTop = i.systemWindowInsetTop; padBottom = i.systemWindowInsetBottom; imeNow(i.systemWindowInsetBottom > i.stableInsetBottom + dp(60)) }
            for (v in stack) v.setPadding(0, padTop, 0, padBottom); i
        }
        if (BuildConfig.DEBUG && intent.hasExtra("bake")) { thread { Glass.bake(java.io.File(filesDir, "bake")); Log.d("Ring", "bake xong") }; return }
        val t0 = System.nanoTime(); push(home(), false); if (BuildConfig.DEBUG) Log.d("Ring", "mo nha ${(System.nanoTime() - t0) / 1_000_000} ms")
        thread { for (p in 0 until Glass.palettes) Glass.beads(p) }
    }

    private fun imeNow(v: Boolean) { if (v != ime) { ime = v; onIme?.invoke(v) } }
    private fun play(r: Int, v: Float = .6f, rate: Float = 1f) { pool.play(snd[r] ?: 0, v, v, 1, 0, rate.coerceIn(.5f, 2f)) }
    private fun tick(ms: Long = 12, a: Int = 70) { buzz?.vibrate(VibrationEffect.createOneShot(ms, a)) }

    // ---------- Chuyển trang ----------
    private fun push(v: View, anim: Boolean = true) {
        val old = stack.lastOrNull(); stack += v; v.setPadding(0, padTop, 0, padBottom); root.addView(v, FrameLayout.LayoutParams(-1, -1)); onIme = null
        if (!anim) return
        v.translationX = root.width.toFloat(); v.animate().translationX(0f).setDuration(420).setInterpolator(DecelerateInterpolator(2.2f)).start()
        old?.animate()?.translationX(-root.width * .5f)?.alpha(0f)?.setDuration(300)?.withEndAction { old.visibility = View.GONE }?.start()
    }
    private fun back(refreshHome: Boolean = true) {
        if (stack.size < 2) return
        hideKeys(); onIme = null
        val v = stack.removeAt(stack.size - 1)
        if (stack.size == 1 && refreshHome) { root.removeView(stack[0]); stack[0] = home(); stack[0].setPadding(0, padTop, 0, padBottom); root.addView(stack[0], 0, FrameLayout.LayoutParams(-1, -1)) }
        val n = stack.last(); n.animate().cancel(); n.visibility = View.VISIBLE; n.alpha = 0f; n.translationX = -root.width * .4f; n.animate().translationX(0f).alpha(1f).setDuration(380).setInterpolator(DecelerateInterpolator(2f)).start()
        v.animate().translationX(root.width.toFloat()).setDuration(300).setInterpolator(android.view.animation.AccelerateInterpolator(1.4f)).withEndAction { root.removeView(v) }.start()
    }
    private fun toHome() { while (stack.size > 2) { root.removeView(stack.removeAt(stack.size - 2)) }; back() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() {
        val s = root.findViewWithTag<View>("sheet"); if (s != null) s.performClick() else if (stack.size > 1) { play(R.raw.pop, .4f, .9f); back() } else @Suppress("DEPRECATION") super.onBackPressed()
    }
    private fun hideKeys() { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(root.windowToken, 0) }

    // ---------- Khối giao diện ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun lp(w: Int, h: Int, t: Int = 0, g: Float = 0f) = LinearLayout.LayoutParams(w, h, g).apply { topMargin = dp(t) }
    private fun head(s: String, size: Float) = TextView(this).apply { text = s; textSize = size; setTextColor(INK); typeface = title; fontVariationSettings = "'wght' 800"; includeFontPadding = true }
    private fun say(s: String, size: Float = 15f, strong: Boolean = false, color: Int = INK) = TextView(this).apply { text = s; textSize = size; setTextColor(color); typeface = if (strong) bold else body; setLineSpacing(0f, 1.06f) }
    private fun plate(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    /** Nút có gờ dưới như phím đồ chơi, bấm thì lún. */
    private fun button(s: String, main: Boolean, small: Boolean = false, f: () -> Unit): TextView = say(s, if (small) 15f else 18f, true, if (main) -1 else INK).apply {
        gravity = Gravity.CENTER; val v = if (small) 10 else 14; setPadding(dp(16), dp(v), dp(16), dp(v + 4)); maxLines = 1
        val edge = plate(if (main) 0xFFB52F1F.toInt() else 0xFF8CC5B8.toInt(), 18); background = LayerDrawable(arrayOf(edge, plate(if (main) CORAL else -1, 18))).apply { setLayerInset(1, 0, 0, 0, dp(4)) }
        setOnClickListener { play(R.raw.pop, .5f); tick(); f() }; squish(this)
    }
    @SuppressLint("ClickableViewAccessibility")
    private fun squish(v: View) = v.setOnTouchListener { x, e ->
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> x.animate().scaleX(.93f).scaleY(.90f).setStartDelay(0).setDuration(70).start(); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> x.animate().scaleX(1f).scaleY(1f).setInterpolator(OvershootInterpolator(3f)).setStartDelay(0).setDuration(320).start() }; false
    }
    private fun popIn(v: View, delay: Long) { v.scaleX = .4f; v.scaleY = .4f; v.alpha = 0f; v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(delay).setDuration(400).setInterpolator(OvershootInterpolator(2f)).start() }
    private fun bar(s: String, right: View? = null) = row().apply {
        setPadding(dp(12), dp(8), dp(12), dp(4))
        addView(Pic(context) { c, w, h -> val p = android.graphics.Paint(1).apply { color = INK; style = android.graphics.Paint.Style.STROKE; strokeWidth = w * .085f; strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND }; c.drawPath(android.graphics.Path().apply { moveTo(w * .58f, h * .28f); lineTo(w * .36f, h * .5f); lineTo(w * .58f, h * .72f) }, p) }.apply { background = plate(-1, 24); contentDescription = getString(R.string.close); setOnClickListener { play(R.raw.pop, .4f, .9f); back() }; squish(this) }, lp(dp(46), dp(46)))
        addView(head(s, if (s.length > 13 && right != null) 17f else 23f).apply { maxLines = 2; setLineSpacing(0f, .92f); ellipsize = android.text.TextUtils.TruncateAt.END }, lp(0, -2, 0, 1f).apply { marginStart = dp(12); marginEnd = dp(8) }); if (right != null) addView(right, lp(-2, -2))
    }
    private fun ring(tag: String) = RingView(this, bold) { r, v, k -> play(r, v, k) }.also { it.tag = tag }

    // ---------- Nhà ----------
    private fun home(): View {
        val page = FrameLayout(this); val sc = ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipToPadding = false }; val c = col().apply { setPadding(dp(18), dp(10), dp(18), dp(104)) }; sc.addView(c)
        val day = store.daily(); val done = store.solvedToday
        val top = row(); top.addView(head(getString(R.string.app_name), 31f), lp(0, -2, 0, 1f)); top.addView(button(getString(R.string.code), false, true) { sheetTable(Bracelet("", 0, 0), null) }, lp(-2, -2)); c.addView(top, lp(-1, -2))
        val hero = FrameLayout(this).apply { clipChildren = false }; val rv = ring("nha"); hero.addView(rv, FrameLayout.LayoutParams(-1, dp(372))); c.addView(hero, lp(-1, -2, 2)); rv.show(day, true)
        if (done) rv.labels = Cipher.letters(day.beads).toTypedArray()
        rv.onBead = { open(day, done) }
        val card = row().apply { background = plate(0xD9FFFFFF.toInt(), 22); setPadding(dp(18), dp(14), dp(12), dp(14)) }
        val tx = col(); tx.addView(say(getString(if (done) R.string.today_done else R.string.today), 18f, true)); tx.addView(say(if (done) "“${day.text}”" else if (store.total > 0) getString(R.string.streak, store.streak, store.total) else getString(R.string.streak0), 14f), lp(-1, -2, 2))
        if (done) tx.addView(say(getString(R.string.streak, store.streak, store.total) + ". " + getString(R.string.tomorrow), 13f, false, 0xFF45706B.toInt()), lp(-1, -2, 2))
        card.addView(tx, lp(0, -2, 0, 1f)); card.addView(button(getString(if (done) R.string.again else R.string.solve), !done, true) { open(day, done) }, lp(-2, -2).apply { marginStart = dp(8) }); c.addView(card, lp(-1, -2, 4))
        c.addView(head(getString(R.string.box), 22f), lp(-1, -2, 22))
        if (store.box.isEmpty()) c.addView(say(getString(R.string.box_empty)), lp(-1, -2, 4))
        store.box.chunked(3).forEachIndexed { j, r -> val line = row(); for (i in 0..2) { val b = r.getOrNull(i); val v: View = if (b == null) View(this) else FrameLayout(this).apply {
                background = plate(0x8CFFFFFF.toInt(), 20); addView(Pic(context) { cv, w, h -> Paints.ring(cv, b, w / 2, h * .44f, w * .33f) }, FrameLayout.LayoutParams(-1, -1)); contentDescription = b.text; setOnClickListener { play(R.raw.clack, .6f); push(view(b, false)) }; squish(this); popIn(this, 120L + (j * 3 + i) * 50L) }
            line.addView(v, lp(0, dp(122), 0, 1f).apply { if (i > 0) marginStart = dp(9) }) }; c.addView(line, lp(-1, -2, 9)) }
        page.addView(sc, FrameLayout.LayoutParams(-1, -1))
        page.addView(button(getString(R.string.new_), true) { push(make()) }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(18), 0, dp(18), dp(14)) })
        return page
    }
    private fun open(day: Bracelet, done: Boolean) { play(R.raw.pop, .5f); push(if (done) view(day, false) else crack(day)) }

    // ---------- Xâu vòng ----------
    private fun make(): View {
        val c = col(); var pal = 0; var charm = 0; var busy = false
        val rv = ring("xau"); c.addView(bar(getString(R.string.new_)), lp(-1, -2)); c.addView(rv, lp(-1, 0, 0, 1f)); rv.show(Bracelet("", pal, charm), true)
        val pan = col().apply { background = GradientDrawable().apply { setColor(0xF2FFFFFF.toInt()); val r = dp(26).toFloat(); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }; setPadding(dp(18), dp(16), dp(18), dp(14)) }
        val ed = EditText(this).apply { typeface = bold; textSize = 20f; setTextColor(INK); setHintTextColor(0x80143F3C.toInt()); hint = getString(R.string.hint_msg); background = plate(0xFFE3F3EE.toInt(), 14); setPadding(dp(14), dp(12), dp(14), dp(12)); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI; filters = arrayOf(InputFilter.LengthFilter(40)); maxLines = 1 }
        val note = say(getString(R.string.no_marks), 14f, false, 0xFF45706B.toInt())
        fun now() = Bracelet(ed.text.toString().trim(), pal, charm)
        ed.addTextChangedListener(object : TextWatcher {
            var keep = ""
            override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, d: Int) { keep = s.toString() }
            override fun onTextChanged(s: CharSequence, a: Int, b: Int, d: Int) {}
            override fun afterTextChanged(s: Editable) {
                if (busy) return
                if (!Cipher.fits(s.toString())) { busy = true; s.replace(0, s.length, keep); busy = false; note.text = getString(R.string.too_long); play(R.raw.wrong, .4f); rv.shake(.6f); return }
                val p = Cipher.plain(s.toString()); note.text = if (p.isEmpty()) getString(R.string.no_marks) else getString(R.string.will_write, p); rv.show(now(), false)
            }
        })
        pan.addView(ed, lp(-1, -2)); pan.addView(note, lp(-1, -2, 7))
        val extra = col(); val chips = row(); val cs = row(); val all = ArrayList<View>()
        fun ringed(v: View, on: Boolean) { v.background = plate(if (on) 0xFFFFE3A1.toInt() else 0xFFE9F5F1.toInt(), 16); v.animate().scaleX(if (on) 1f else .92f).scaleY(if (on) 1f else .92f).setInterpolator(OvershootInterpolator(3f)).setDuration(260).start() }
        for (k in 0 until Glass.palettes) { val v = col().apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(5)); addView(Pic(context) { cv, w, h -> for (i in 0..3) Paints.bead(cv, k, i * 8 + i % 4 - if (i * 8 + i % 4 > 27) 4 else 0, w * (.2f + .2f * i), h / 2, h * .36f, 0f) }, lp(-1, dp(24))); addView(say(resources.getStringArray(R.array.palettes)[k], 13f, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, 1)) }
            v.setOnClickListener { if (pal != k) { pal = k; for (i in 0 until chips.childCount) ringed(chips.getChildAt(i), i == k); rv.show(now(), false); tick() } }; chips.addView(v, lp(0, -2, 0, 1f).apply { if (k > 0) marginStart = dp(6) }); all += v; ringed(v, k == 0) }
        for (k in 0..4) { val v = Pic(this) { cv, w, h -> Paints.charm(cv, k, w / 2, h / 2, h * .38f, 0f) }; v.contentDescription = resources.getStringArray(R.array.charms)[k]; v.setOnClickListener { if (charm != k) { charm = k; for (i in 0 until cs.childCount) ringed(cs.getChildAt(i), i == k); rv.show(now(), false); tick() } }; cs.addView(v, lp(0, dp(50), 0, 1f).apply { if (k > 0) marginStart = dp(6) }); ringed(v, k == 0) }
        extra.addView(chips, lp(-1, -2, 12)); extra.addView(cs, lp(-1, -2, 8)); pan.addView(extra)
        pan.addView(button(getString(R.string.tie), true) {
            if (now().beads.none { it < 26 }) { note.text = getString(R.string.need); rv.shake(.6f); play(R.raw.wrong, .4f) } else { hideKeys(); val b = now().let { Bracelet(it.text, it.palette, it.charm, System.currentTimeMillis()) }; store.add(b); root.postDelayed({ val old = stack.removeAt(stack.size - 1); val v = view(b, true); push(v); root.postDelayed({ root.removeView(old) }, 450) }, 120) }
        }, lp(-1, -2, 12))
        c.addView(pan, lp(-1, -2)); push2Ime(c) { extra.visibility = if (it) View.GONE else View.VISIBLE }
        ed.setOnEditorActionListener { _, _, _ -> hideKeys(); true }
        return c
    }
    private fun push2Ime(v: View, f: (Boolean) -> Unit) { v.post { onIme = f; f(ime) } }

    // ---------- Xem một vòng ----------
    private fun view(b: Bracelet, fresh: Boolean): View {
        val c = col(); val del = if (b.id > 0) button(getString(R.string.delete), false, true) { askRemove(b) } else null
        c.addView(bar(b.text, del), lp(-1, -2)); val rv = ring("xem"); c.addView(rv, lp(-1, 0, 0, 1f)); rv.show(b, true); rv.labels = Cipher.letters(b.beads).toTypedArray()
        rv.onBead = { }
        if (fresh) rv.postDelayed({ rv.celebrate(); tick(30, 150) }, 700L + b.beads.size * 55L)
        val pan = col().apply { setPadding(dp(18), dp(6), dp(18), dp(14)) }
        val a = row(); val d = row(); val items = listOf(button(getString(R.string.share), true) { play(R.raw.spark, .5f); send(b) }, button(getString(R.string.dare), false) { push(crack(b)) }, button(getString(R.string.real), false) { push(real(b)) }, button(getString(R.string.code), false) { sheetTable(b, null) })
        a.addView(items[0], lp(0, -2, 0, 1f)); a.addView(items[1], lp(0, -2, 0, 1f).apply { marginStart = dp(10) }); d.addView(items[2], lp(0, -2, 0, 1f)); d.addView(items[3], lp(0, -2, 0, 1f).apply { marginStart = dp(10) })
        items.forEachIndexed { i, v -> popIn(v, 250L + i * 80L) }; pan.addView(a, lp(-1, -2)); pan.addView(d, lp(-1, -2, 10)); c.addView(pan, lp(-1, -2)); return c
    }

    // ---------- Giải mã ----------
    private fun crack(b: Bracelet): View {
        val c = col(); val text = Cipher.letters(b.beads); val n = b.beads.size; val known = BooleanArray(n) { b.beads[it] >= 26 }; var hints = 0; var miss = 0; var sel = -1; var over = false
        val shown = HashSet<Int>()                                  // nhóm chữ đã biết, để tô bảng mã
        fun mates(i: Int) = (0 until n).filter { b.beads[it] == b.beads[i] && text[it] == text[i] }.toSet()
        val rv = ring("giai"); lateinit var slots: Slots; lateinit var keys: Keys
        fun learn(i: Int) { val m = mates(i); for (q in m) { known[q] = true }; shown += b.beads[i]; rv.labels = Array(n) { if (known[it] && b.beads[it] < 26) text[it] else null }; keys.used = keys.used + text[i]; slots.open(m); rv.pop(m) }
        fun pick(i: Int) { if (over || b.beads[i] >= 26) return; sel = i; val m = mates(i); rv.selected = m; slots.selected = m; tick() }
        fun next() { val i = (0 until n).firstOrNull { !known[it] }; if (i != null) pick(i) else if (!over) { over = true; rv.selected = emptySet(); slots.selected = emptySet(); if (b.daily) store.solved(); keys.animate().alpha(0f).translationY(dp(80).toFloat()).setDuration(250).start(); rv.postDelayed({ rv.reveal({ k -> slots.bounce(k) }) { tick(35, 160); finale(b, hints, miss) } }, 350) } }
        slots = Slots(this, bold) { pick(it) }; rv.onBead = { pick(it) }
        keys = Keys(this, bold) { s -> if (!over && sel >= 0 && !known[sel]) { val m = mates(sel); if (s == text[sel]) { play(R.raw.note, .7f, 1.2f); play(R.raw.pop, .4f, 1.2f); tick(18, 110); learn(sel); next() } else { miss++; play(R.raw.wrong, .5f); tick(40, 90); slots.wrong(m); rv.wobble(m) } } }
        keys.digits = text.any { it.firstOrNull()?.isDigit() == true }
        val hint = button(getString(R.string.hint), false, true) { if (!over && sel >= 0) { hints++; play(R.raw.spark, .5f); learn(sel); next() } }
        c.addView(bar(getString(R.string.crack), hint), lp(-1, -2)); c.addView(rv, lp(-1, 0, 0, 1f)); rv.show(b, true); slots.set(b, known)
        c.addView(slots, lp(-1, dp(136)).apply { marginStart = dp(14); marginEnd = dp(14) })
        val tip = row().apply { setPadding(dp(18), dp(4), dp(18), dp(6)) }; tip.addView(say(getString(R.string.crack_tip), 13.5f, false, 0xFF2C5D58.toInt()), lp(0, -2, 0, 1f)); tip.addView(button(getString(R.string.code), false, true) { sheetTable(b, shown) }, lp(-2, -2).apply { marginStart = dp(8) }); c.addView(tip, lp(-1, -2))
        c.addView(keys, lp(-1, -2).apply { marginStart = dp(8); marginEnd = dp(8); bottomMargin = dp(8) })
        // cho sẵn vài chữ, mỗi chữ thuộc một màu khác nhau để có chỗ suy ra
        val r = kotlin.random.Random(b.text.hashCode()); val kinds = (0 until n).filter { b.beads[it] < 26 }.distinctBy { b.beads[it] to text[it] }.shuffled(r); val gs = kinds.map { b.beads[it] / 4 }.distinct(); val give = kinds.distinctBy { b.beads[it] / 4 }.take(max(if (kinds.size > 2) 1 else 0, ceil(gs.size * .55).toInt()).coerceAtMost(kinds.size - 1))
        rv.postDelayed({ if (!over) { for (i in give) learn(i); play(R.raw.spark, .5f); next() } }, 900L + n * 55L)
        return c
    }

    private fun finale(b: Bracelet, hints: Int, miss: Int) {
        val p = col().apply { gravity = Gravity.CENTER_HORIZONTAL; background = plate(-1, 28); setPadding(dp(22), dp(20), dp(22), dp(20)) }
        p.addView(say(getString(R.string.solved), 16f, true, CORAL), lp(-2, -2)); val t = head(b.text, if (b.text.length > 16) 30f else 36f).apply { gravity = Gravity.CENTER }; p.addView(t, lp(-1, -2, 4))
        p.addView(say(if (hints == 0 && miss == 0) getString(R.string.no_help) else getString(R.string.helped, hints, miss), 14f), lp(-2, -2, 6))
        val r = row(); val a = button(getString(if (b.daily) R.string.ok else R.string.ok2), true) { root.removeView(p); if (b.daily) toHome() else back(false) }; r.addView(a, lp(0, -2, 0, 1f)); r.addView(button(getString(R.string.share), false) { send(b) }, lp(0, -2, 0, 1f).apply { marginStart = dp(10) }); p.addView(r, lp(-1, -2, 16))
        val page = stack.last() as ViewGroup; val holder = page.getChildAt(page.childCount - 1); val y = holder.height
        root.addView(p, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(14), 0, dp(14), padBottom + dp(12)) }); p.translationY = (y + dp(320)).toFloat(); p.animate().translationY(0f).setDuration(560).setInterpolator(OvershootInterpolator(1.15f)).start(); popIn(t, 260)
        page.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener { override fun onViewAttachedToWindow(v: View) {} override fun onViewDetachedFromWindow(v: View) { root.post { root.removeView(p) } } })
    }

    private fun send(b: Bracelet) { val card = Card.make(this, b); thread { val i = Card.intent(this, card); runOnUiThread { if (!isFinishing) startActivity(i) } } }
    private fun askRemove(b: Bracelet) {
        val veil = FrameLayout(this).apply { tag = "sheet"; setBackgroundColor(0x80113835.toInt()); alpha = 0f }; val p = col().apply { background = plate(-1, 28); setPadding(dp(20), dp(18), dp(20), dp(18)); isClickable = true }
        fun close() { veil.tag = null; veil.animate().alpha(0f).setDuration(200).withEndAction { root.removeView(veil) }.start() }
        p.addView(Pic(this) { c, w, h -> Paints.ring(c, b, w / 2, h * .45f, h * .34f) }, lp(-1, dp(130))); p.addView(say(getString(R.string.delete_ask), 18f, true).apply { gravity = Gravity.CENTER }, lp(-1, -2, 4))
        val r = row(); r.addView(button(getString(R.string.no), false) { close() }, lp(0, -2, 0, 1f)); r.addView(button(getString(R.string.yes), true) { close(); store.remove(b); back() }, lp(0, -2, 0, 1f).apply { marginStart = dp(10) }); p.addView(r, lp(-1, -2, 14)); veil.setOnClickListener { close() }
        veil.addView(p, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(12), 0, dp(12), padBottom + dp(12)) }); root.addView(veil, FrameLayout.LayoutParams(-1, -1)); veil.animate().alpha(1f).setDuration(180).start(); p.translationY = dp(320).toFloat(); p.animate().translationY(0f).setDuration(400).setInterpolator(OvershootInterpolator(1f)).start()
    }

    // ---------- Bảng mã ----------
    private fun sheetTable(b: Bracelet, known: Set<Int>?) {
        hideKeys(); val veil = FrameLayout(this).apply { tag = "sheet"; setBackgroundColor(0x80113835.toInt()); alpha = 0f }; val p = col().apply { background = plate(0xFFEAF7F3.toInt(), 28); setPadding(dp(16), dp(18), dp(16), dp(16)); isClickable = true }
        p.addView(head(getString(R.string.code_title), 25f)); p.addView(say(getString(if (known == null) R.string.code_rule else R.string.code_known), 14.5f), lp(-1, -2, 2))
        val k = known?.toSet(); p.addView(Pic(this) { c, w, h -> Table.draw(c, b, RectF(0f, 0f, w, h), bold, k) }, lp(-1, dp(196), 12))
        for ((s, r) in listOf(28 to R.string.l_gold, 29 to R.string.l_silver, 30 to R.string.l_pad, -1 to R.string.l_read)) { val l = row(); l.addView(Pic(this) { c, w, h -> if (s < 0) Paints.charm(c, b.charm, w / 2, h / 2, h * .46f, 0f) else Paints.bead(c, b.palette, s, w / 2, h / 2, h * if (s == 30) .30f else .38f, 0f) }, lp(dp(28), dp(28))); l.addView(say(getString(r), 14.5f), lp(0, -2, 0, 1f).apply { marginStart = dp(10) }); p.addView(l, lp(-1, -2, 7)) }
        fun close() { veil.tag = null; veil.animate().alpha(0f).setDuration(200).withEndAction { root.removeView(veil) }.start(); p.animate().translationY(p.height + dp(40).toFloat()).setDuration(220).start() }
        p.addView(button(getString(R.string.close), true, true) { close() }, lp(-1, -2, 14)); veil.setOnClickListener { close() }
        veil.addView(p, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(10), 0, dp(10), padBottom + dp(10)) }); root.addView(veil, FrameLayout.LayoutParams(-1, -1)); veil.animate().alpha(1f).setDuration(180).start(); p.translationY = dp(520).toFloat(); p.animate().translationY(0f).setDuration(440).setInterpolator(OvershootInterpolator(.9f)).start()
    }

    // ---------- Làm thật ----------
    private fun real(b: Bracelet): View {
        val c = col(); c.addView(bar(getString(R.string.real_title)), lp(-1, -2)); val sc = ScrollView(this).apply { isVerticalScrollBarEnabled = false }; val l = col().apply { setPadding(dp(18), dp(4), dp(18), dp(24)) }; sc.addView(l); c.addView(sc, lp(-1, 0, 0, 1f)); var wrist = 16
        fun mm(k: Int) = when (k) { Cipher.PAD -> 4; Cipher.GOLD, Cipher.SILVER -> 6; else -> 8 }
        fun name(k: Int) = when (k) { Cipher.GOLD -> getString(R.string.r_gold); Cipher.SILVER -> getString(R.string.r_silver); Cipher.PAD -> getString(R.string.r_pad); else -> getString(R.string.bead_name, resources.getStringArray(R.array.shapes)[k % 4], resources.getStringArray(R.array.colors)[b.palette * 7 + b.sprite(k) / 4]).replaceFirstChar { it.uppercase() } }
        fun fill() {
            l.removeAllViews(); val used = b.beads.sumOf { mm(it) }; val want = (wrist + 1) * 10; val pads = max(0, (want - used) / 4); val seq = b.beads.toList() + List(pads) { Cipher.PAD }; val total = used + pads * 4
            l.addView(say(getString(R.string.real_wrist), 17f, true)); val ws = row(); for (k in 14..19) ws.addView(say("$k cm", 15f, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(11), 0, dp(11)); background = plate(if (k == wrist) 0xFFFFD978.toInt() else 0xB3FFFFFF.toInt(), 14); setOnClickListener { wrist = k; play(R.raw.tick, .5f); fill() } }, lp(0, -2, 0, 1f).apply { if (k > 14) marginStart = dp(5) }); l.addView(ws, lp(-1, -2, 6))
            if (used > want) l.addView(say(getString(R.string.real_long, (used - want) / 10f), 14.5f, true, 0xFFB52F1F.toInt()), lp(-1, -2, 10))
            l.addView(say(getString(R.string.real_note, total / 10 + 10), 14f), lp(-1, -2, 10)); l.addView(head(getString(R.string.real_buy), 22f), lp(-1, -2, 18))
            val box = col().apply { background = plate(0xD9FFFFFF.toInt(), 22); setPadding(dp(14), dp(6), dp(14), dp(6)) }
            fun item(pic: Pic, s: String, q: Int, first: Boolean) { val r = row(); r.addView(pic, lp(dp(38), dp(38))); r.addView(say(s, 16f), lp(0, -2, 0, 1f).apply { marginStart = dp(12) }); r.addView(say("× $q", 17f, true)); box.addView(r, lp(-1, -2, if (first) 4 else 6).apply { bottomMargin = dp(4) }) }
            item(Pic(this) { cv, w, h -> Paints.charm(cv, b.charm, w / 2, h / 2, h * .46f, 0f) }, getString(R.string.r_charm) + ": " + resources.getStringArray(R.array.charms)[b.charm].lowercase(), 1, true)
            seq.groupingBy { it }.eachCount().toList().sortedWith(compareBy({ it.first >= 26 }, { -it.second }, { it.first })).forEach { (k, q) -> item(Pic(this) { cv, w, h -> Paints.bead(cv, b.palette, b.sprite(k), w / 2, h / 2, h * if (k == Cipher.PAD) .26f else if (k >= 26) .34f else .44f, 0f) }, name(k), q, false) }
            l.addView(box, lp(-1, -2, 8)); l.addView(head(getString(R.string.real_order), 22f), lp(-1, -2, 20)); l.addView(say(getString(R.string.real_start), 14f), lp(-1, -2, 2)); val per = 8; val rows = (seq.size + per - 1) / per
            l.addView(Pic(this) { cv, w, _ -> val cw = w / per; val t = android.graphics.Paint(1).apply { typeface = bold; textAlign = android.graphics.Paint.Align.CENTER; color = 0xFF2C5D58.toInt(); textSize = cw * .27f }; val s = android.graphics.Paint(1).apply { color = 0xFFC9A36A.toInt(); strokeWidth = cw * .03f }
                for (r in 0 until rows) cv.drawLine(cw * .1f, r * cw * 1.32f + cw * .45f, cw * (minOf(per, seq.size - r * per) - .1f), r * cw * 1.32f + cw * .45f, s)
                seq.forEachIndexed { i, k -> val x = (i % per + .5f) * cw; val y = (i / per) * cw * 1.32f + cw * .45f; Paints.bead(cv, b.palette, b.sprite(k), x, y, cw * .40f * Paints.size(k), 0f); cv.drawText("${i + 1}", x, y + cw * .70f, t) } }, lp(-1, (rows * (resources.displayMetrics.widthPixels - dp(36)) / per * 1.32f).toInt(), 12))
        }
        fill(); return c
    }

    override fun onResume() { super.onResume(); music?.start() }
    override fun onPause() { super.onPause(); music?.pause() }
    override fun onDestroy() { super.onDestroy(); pool.release(); music?.release() }

    private companion object { const val INK = 0xFF143F3C.toInt(); const val CORAL = 0xFFF2503B.toInt() }
}
