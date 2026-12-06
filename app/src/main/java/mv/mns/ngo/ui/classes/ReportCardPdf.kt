package mv.mns.ngo.ui.classes

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

/**
 * A report card as a PDF page, laid out as universities issue them (owner, 2026-12-06: "clear and professional, like
 * the university reports generated"): the organisation and title, who and which class, a table of each part with its
 * weight and the points given, the total, grade and attendance, then what the student may sit, and when it was issued.
 * Every word is given already in the app's language; right to left (Dhivehi) the columns run from the right.
 */
object ReportCardPdf {
    /** One row of the table: the part (or a test under it, [indent]), its weight ("" for a test) and what it gave. */
    data class Row(val name: String, val weight: String, val points: String, val indent: Boolean = false, val bold: Boolean = false)

    data class Card(
        val organisation: String,
        val title: String,
        /** Student, class, term, place: each "Label: value", one a line. */
        val about: List<String>,
        val head: Row,
        val rows: List<Row>,
        val total: Row,
        /** Grade, attendance and what they may sit, one a line, after the table. */
        val after: List<String>,
        val footer: String,
        val rtl: Boolean
    )

    private const val WIDTH = 595  // A4, in points
    private const val HEIGHT = 842
    private const val MARGIN = 48f

    fun make(card: Card): ByteArray {
        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        val inner = WIDTH - 2 * MARGIN
        fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        fun layout(text: String, p: TextPaint, width: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
            StaticLayout.Builder.obtain(text, 0, text.length, p, width.toInt().coerceAtLeast(1)).setAlignment(align).build()
        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, pageNo).create())
            y = MARGIN
        }
        fun room(height: Float) { if (page == null || y + height > HEIGHT - MARGIN - 24) newPage() }
        fun draw(l: StaticLayout, x: Float) {
            val canvas = page!!.canvas
            canvas.save(); canvas.translate(x, y); l.draw(canvas); canvas.restore()
        }
        fun line(text: String, p: TextPaint, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, after: Float = 4f) {
            val l = layout(text, p, inner, align)
            room(l.height.toFloat()); draw(l, MARGIN); y += l.height + after
        }
        fun rule(width: Float = 0.8f) {
            room(4f)
            page!!.canvas.drawLine(MARGIN, y, WIDTH - MARGIN, y, Paint().apply { color = Color.DKGRAY; strokeWidth = width })
            y += 6f
        }
        // Columns: the part's name takes most; weight and points are narrow. Right to left, they run from the right.
        val widths = floatArrayOf(inner * 0.56f, inner * 0.20f, inner * 0.24f)
        fun cellX(i: Int): Float {
            val before = widths.take(i).sum()
            return if (card.rtl) WIDTH - MARGIN - before - widths[i] else MARGIN + before
        }
        fun row(r: Row) {
            val p = paint(11f, r.bold)
            val nameWidth = widths[0] - if (r.indent) 16f else 0f
            val cells = listOf(layout(r.name, p, nameWidth), layout(r.weight, p, widths[1] - 6, Layout.Alignment.ALIGN_CENTER),
                layout(r.points, p, widths[2] - 6, Layout.Alignment.ALIGN_CENTER))
            val h = cells.maxOf { it.height }.toFloat()
            room(h + 6)
            cells.forEachIndexed { i, l ->
                val shift = if (i == 0 && r.indent) (if (card.rtl) 0f else 16f) else 0f
                draw(l, cellX(i) + shift)
            }
            y += h + 6
        }

        newPage()
        line(card.organisation, paint(13f, color = Color.DKGRAY), Layout.Alignment.ALIGN_CENTER, 2f)
        line(card.title, paint(20f, bold = true), Layout.Alignment.ALIGN_CENTER, 10f)
        rule(1.4f)
        card.about.forEach { line(it, paint(12f), after = 3f) }
        y += 8f
        rule(); row(card.head.copy(bold = true)); rule()
        card.rows.forEach { row(it) }
        rule(); row(card.total.copy(bold = true)); rule(1.4f)
        y += 6f
        card.after.forEach { line(it, paint(12f), after = 5f) }
        // The footer at the bottom of the last page.
        val foot = layout(card.footer, paint(9f, color = Color.DKGRAY), inner, Layout.Alignment.ALIGN_CENTER)
        page!!.canvas.apply { save(); translate(MARGIN, HEIGHT - MARGIN - foot.height); foot.draw(this); restore() }
        doc.finishPage(page)
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }
}
