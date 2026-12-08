package pk.ledger.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/** Draws simple A4 PDFs (statements and bills) with page breaks, and shares them. */
private class PdfWriter(private val title: String, private val subtitle: String) {
    val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    lateinit var c: Canvas
    var y = 0f
    private var pageNo = 0
    val W = 595f
    val H = 842f
    val L = 40f
    val R = 555f

    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF13315C.toInt(); textSize = 10f }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14202F.toInt(); textSize = 10f }
    val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B6B82.toInt(); textSize = 9f }
    val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14202F.toInt(); textSize = 10f; typeface = Typeface.DEFAULT_BOLD }
    val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD64545.toInt(); textSize = 10f }
    val green = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E9F6E.toInt(); textSize = 10f }
    val rule = Paint().apply { color = 0xFFDCE3EC.toInt(); strokeWidth = 0.8f }
    val band = Paint().apply { color = 0xFF13315C.toInt() }

    init { newPage() }

    fun newPage() {
        page?.let { doc.finishPage(it) }
        pageNo++
        val p = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
        page = p
        c = p.canvas
        c.drawRect(0f, 0f, W, 74f, band)
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 18f; typeface = Typeface.DEFAULT_BOLD }
        val whiteSoft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB7C6DE.toInt(); textSize = 10f }
        c.drawText(title, L, 36f, white)
        c.drawText(subtitle, L, 56f, whiteSoft)
        c.drawText("Page $pageNo", R - whiteSoft.measureText("Page $pageNo"), 56f, whiteSoft)
        y = 100f
    }

    fun need(h: Float, onNewPage: () -> Unit = {}) { if (y + h > H - 50f) { newPage(); onNewPage() } }
    fun right(s: String, x: Float, p: Paint) { c.drawText(s, x - p.measureText(s), y, p) }
    fun line() { c.drawLine(L, y, R, y, rule) }
    fun fit(s: String, width: Float, p: Paint): String {
        if (p.measureText(s) <= width) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > width) t = t.dropLast(1)
        return "$t…"
    }

    fun save(ctx: Context, name: String): File {
        page?.let { doc.finishPage(it) }
        page = null
        val dir = File(ctx.cacheDir, "pdf").apply { mkdirs() }
        val f = File(dir, name.replace(Regex("[^A-Za-z0-9 ._-]"), "").ifBlank { "ledger" } + ".pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }
}

fun statementPdf(ctx: Context, business: Business?, party: Party, entries: List<Entry>, balance: Double): File {
    val biz = business?.name ?: "Ledger"
    val w = PdfWriter(biz, listOfNotNull(business?.phone?.takeIf { it.isNotBlank() }, business?.address?.takeIf { it.isNotBlank() }).joinToString("  |  "))
    w.c.drawText("Statement for ${party.name}", w.L, w.y, w.bold.apply { textSize = 13f }); w.bold.textSize = 10f
    w.y += 16f
    if (party.phone.isNotBlank()) { w.c.drawText(party.phone, w.L, w.y, w.soft); w.y += 14f }
    w.c.drawText("Printed ${prettyDate(todayStr())}", w.L, w.y, w.soft)
    w.y += 24f

    val cGave = 360f; val cGot = 450f; val cBal = w.R
    fun header() {
        w.c.drawText("Date", w.L, w.y, w.soft); w.c.drawText("Details", 110f, w.y, w.soft)
        w.right("You gave", cGave, w.soft); w.right("You got", cGot, w.soft); w.right("Balance", cBal, w.soft)
        w.y += 6f; w.line(); w.y += 16f
    }
    header()
    var gave = 0.0; var got = 0.0
    for (e in entries.reversed()) {
        w.need(20f) { header() }
        w.c.drawText(shortDate(e.date) + " " + e.date.take(4), w.L, w.y, w.text)
        w.c.drawText(w.fit(e.note, 160f, w.text), 110f, w.y, w.text)
        if (e.kind == "gave") { w.right(money(e.amount), cGave, w.red); gave += e.amount } else { w.right(money(e.amount), cGot, w.green); got += e.amount }
        w.right((if (e.running < 0) "-" else "") + money(e.running), cBal, w.text)
        w.y += 6f; w.line(); w.y += 14f
    }
    w.need(70f)
    w.y += 8f
    w.c.drawText("Total", w.L, w.y, w.bold); w.right(money(gave), cGave, w.red); w.right(money(got), cGot, w.green)
    w.y += 26f
    val label = when { isZero(balance) -> "All settled"; balance > 0 -> "${party.name} has to pay"; else -> "$biz has to pay" }
    w.c.drawText(label, w.L, w.y, w.bold.apply { textSize = 13f })
    w.right(money(balance), w.R, if (balance > 0) w.red.apply { textSize = 15f } else w.green.apply { textSize = 15f })
    return w.save(ctx, "Statement ${party.name}")
}

fun billPdf(ctx: Context, business: Business?, bill: Bill, lines: List<BillLine>): File {
    val biz = business?.name ?: "Ledger"
    val w = PdfWriter(biz, listOfNotNull(business?.phone?.takeIf { it.isNotBlank() }, business?.address?.takeIf { it.isNotBlank() }).joinToString("  |  "))
    w.c.drawText("Bill #${bill.no}", w.L, w.y, w.bold.apply { textSize = 15f }); w.bold.textSize = 10f
    w.right(prettyDate(bill.date), w.R, w.text)
    w.y += 18f
    if (bill.customer.isNotBlank()) { w.c.drawText("Bill to: ${bill.customer}" + if (bill.phone.isNotBlank()) "  (${bill.phone})" else "", w.L, w.y, w.text); w.y += 14f }
    w.y += 14f

    val cQty = 330f; val cRate = 430f; val cAmt = w.R
    fun header() {
        w.c.drawText("Item", w.L, w.y, w.soft); w.right("Qty", cQty, w.soft); w.right("Rate", cRate, w.soft); w.right("Amount", cAmt, w.soft)
        w.y += 6f; w.line(); w.y += 16f
    }
    header()
    for (l in lines) {
        w.need(20f) { header() }
        w.c.drawText(w.fit(l.name, 240f, w.text), w.L, w.y, w.text)
        w.right(qtyText(l.qty), cQty, w.text); w.right(money(l.price), cRate, w.text); w.right(money(l.amount), cAmt, w.text)
        w.y += 6f; w.line(); w.y += 14f
    }
    w.need(110f)
    w.y += 6f
    fun total(label: String, v: Double, p: android.graphics.Paint) { w.c.drawText(label, cRate - 90f, w.y, p); w.right(money(v), cAmt, p); w.y += 16f }
    total("Subtotal", bill.subtotal, w.text)
    if (bill.discount > 0) total("Discount", bill.discount, w.text)
    total("Total", bill.total, w.bold)
    total("Paid", bill.paid, w.green)
    if (bill.due > 0) total("Balance due", bill.due, w.red)
    if (bill.note.isNotBlank()) { w.y += 10f; w.c.drawText("Note: " + bill.note, w.L, w.y, w.soft) }
    w.y += 30f
    w.c.drawText("Thank you for your business.", w.L, w.y, w.soft)
    return w.save(ctx, "Bill ${bill.no} ${bill.customer}")
}

fun shareFile(ctx: Context, f: File, mime: String = "application/pdf") {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val i = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(f.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(i, "Share"))
}

fun writeCacheFile(ctx: Context, name: String, content: String): File {
    val dir = File(ctx.cacheDir, "pdf").apply { mkdirs() }
    val f = File(dir, name)
    f.writeText(content)
    return f
}
