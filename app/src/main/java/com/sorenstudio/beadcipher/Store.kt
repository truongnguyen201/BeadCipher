package com.sorenstudio.beadcipher

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** Hộp vòng và mật mã mỗi ngày, lưu trên máy. */
class Store(private val c: Context) {
    private val f = File(c.filesDir, "box.json"); private val pref = c.getSharedPreferences("daily", 0)
    val box = ArrayList<Bracelet>()
    init {
        runCatching { val a = JSONArray(f.readText()); for (i in 0 until a.length()) { val o = a.getJSONObject(i); val r = o.getJSONArray("o"); box += Bracelet(o.getString("t"), o.getInt("p"), o.getInt("c"), o.getLong("id"), IntArray(7) { r.getInt(it) }, o.optBoolean("d")) } }
    }
    private fun write() { val a = JSONArray(); for (b in box) a.put(JSONObject().put("t", b.text).put("p", b.palette).put("c", b.charm).put("id", b.id).put("d", b.daily).put("o", JSONArray(b.order.toList()))); File("$f.tmp").apply { writeText(a.toString()) }.renameTo(f) }
    fun add(b: Bracelet) { if (box.any { it.id == b.id }) return; box.add(0, b); write() }
    fun remove(b: Bracelet) { box.removeAll { it.id == b.id }; write() }

    private val day get() = LocalDate.now().toEpochDay()
    fun daily(): Bracelet { val q = c.resources.getStringArray(R.array.daily); val r = Random(day * 7919); return Bracelet(q[Math.floorMod(day, q.size.toLong()).toInt()], Math.floorMod(day, 4L).toInt(), Math.floorMod(day * 3, 5L).toInt(), -day, (0..6).shuffled(r).toIntArray(), true) }
    val solvedToday get() = pref.getLong("day", 0) == day
    val streak get() = if (pref.getLong("day", 0) >= day - 1) pref.getInt("streak", 0) else 0
    val total get() = pref.getInt("total", 0)
    fun solved() { if (solvedToday) return; pref.edit().putInt("streak", streak + 1).putInt("total", total + 1).putLong("day", day).apply(); add(daily()) }
}

/** Bảng mã 7 cột màu x 4 hàng hình. known = null: hiện hết; nếu không thì chỉ hiện chữ đã biết. */
object Table {
    fun draw(c: Canvas, b: Bracelet, box: RectF, font: Typeface, known: Set<Int>? = null) {
        val w = box.width() / 7; val h = box.height() / 4; val r = minOf(w * .225f, h * .33f)
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textSize = r * 1.5f; color = 0xFF143F3C.toInt(); textAlign = Paint.Align.CENTER }; val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (g in 0..6) {
            p.color = 0x99FFFFFF.toInt(); c.drawRoundRect(box.left + g * w + w * .04f, box.top, box.left + (g + 1) * w - w * .04f, box.bottom, w * .16f, w * .16f, p)
            for (s in 0..3) { val k = g * 4 + s; if (k > 25) continue
                val x = box.left + (g + .5f) * w; val y = box.top + (s + .5f) * h; Paints.bead(c, b.palette, b.sprite(k), x - w * .19f, y, r, 0f)
                val ok = known == null || k in known; t.color = if (ok) 0xFF143F3C.toInt() else 0x66143F3C; c.drawText(if (ok) "${'A' + k}" else "?", x + w * .25f, y + r * .52f, t) }
        }
    }
}

/** Thẻ ảnh để gửi: vòng, cách đọc và bảng mã. */
object Card {
    fun make(c: Context, b: Bracelet): Bitmap {
        val w = 1080; val h = 1440; val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(bmp); val title = c.resources.getFont(R.font.title); val bold = c.resources.getFont(R.font.bold); val body = c.resources.getFont(R.font.body)
        Wall(1f).apply { setBounds(0, 0, w, h); draw(cv) }
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = 0xFF143F3C.toInt(); typeface = title; fontVariationSettings = "'wght' 800"; textSize = 84f }
        val ask = c.getString(R.string.card_ask); while (t.measureText(ask) > w - 120) t.textSize -= 2f; cv.drawText(ask, w / 2f, 128f, t)
        Paints.ring(cv, b, w / 2f, 452f, 246f)
        t.fontVariationSettings = null; t.typeface = bold; t.textSize = 34f; cv.drawText(c.getString(R.string.l_read), w / 2f, 930f, t)
        Table.draw(cv, b, RectF(50f, 965f, w - 50f, 1275f), bold)
        t.typeface = body; t.textSize = 30f; t.textAlign = Paint.Align.LEFT; val num = Cipher.SILVER in b.beads
        val ls = listOf(28 to c.getString(R.string.l_gold), 30 to c.getString(R.string.l_pad)); var x = 70f
        for ((s, l) in ls) { Paints.bead(cv, b.palette, s, x + 18, 1318f, if (s == 28) 17f else 13f, 0f); cv.drawText(l, x + 48, 1329f, t); x += 80 + t.measureText(l) }
        if (num) { Paints.bead(cv, b.palette, 29, 88f, 1366f, 17f, 0f); cv.drawText(c.getString(R.string.l_silver), 118f, 1377f, t) }
        t.textAlign = Paint.Align.RIGHT; t.typeface = title; t.fontVariationSettings = "'wght' 700"; t.textSize = 32f; t.color = 0xFFF2503B.toInt(); cv.drawText(c.getString(R.string.app_name), w - 60f, 1424f, t)
        return bmp
    }
    /** Ảnh phải vẽ ở luồng chính (Paints dùng chung với màn hình), hàm này chỉ nén nên chạy ở luồng nền. */
    fun intent(c: Context, card: Bitmap): Intent {
        val d = File(c.cacheDir, "card").apply { mkdirs() }; d.listFiles()?.forEach { it.delete() }; val f = File(d, "vong-${System.currentTimeMillis()}.png"); f.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val u = Uri.parse("content://com.sorenstudio.beadcipher.card/${f.name}")
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_TEXT, c.getString(R.string.share_text)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.clipData = android.content.ClipData.newRawUri("", u)
        return Intent.createChooser(i, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

/** Chỉ cho app được chọn đọc đúng ảnh thẻ trong bộ nhớ đệm. */
class CardProvider : ContentProvider() {
    private fun file(u: Uri): File? = u.lastPathSegment?.takeIf { Regex("vong-\\d+\\.png").matches(it) }?.let { File(File(context!!.cacheDir, "card"), it) }?.takeIf { it.exists() }
    override fun onCreate() = true
    override fun getType(u: Uri) = "image/png"
    override fun openFile(u: Uri, mode: String): ParcelFileDescriptor? = file(u)?.let { ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY) }
    override fun query(u: Uri, pr: Array<String>?, s: String?, a: Array<String>?, o: String?) = file(u)?.let { f -> val cols = pr ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE); MatrixCursor(cols).apply { addRow(cols.map { when (it) { OpenableColumns.DISPLAY_NAME -> f.name; OpenableColumns.SIZE -> f.length(); else -> null } }) } }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
