package mv.mns.ngo.ui.documents

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import mv.mns.ngo.data.DesignElement
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Letterhead
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Every document the app makes, as A4 PDF pages in the organisation's look and the document's design (owner, 2026-12-18):
 * the heading of the first page as its layout lays it out (Classic: the logo, name and letterhead centred over a double
 * line; Modern: a band of the main colour with the logo and name, an accent line under it; Simple: the name and
 * letterhead plainly), the document's own words written by [Writer], and on each page the footer and its number.
 * Words in a right-to-left script (Dhivehi) run from the right. One painter for letters, report cards and certificates,
 * so a page is laid out in one place.
 */
object DocumentPdf {
    const val WIDTH = 595  // A4, in points
    const val HEIGHT = 842
    const val MARGIN = 48f
    private const val FOOTER_ROOM = 34f

    private val NUMBER_WITH_SIGN = Regex("\\d[\\d.,]*\\s?[%\u066A\u2030]")

    /**
     * In a right-to-left line Android lays a sign after a number ("96%") out as a right-to-left piece of its own, so it
     * stood on the number's left ("%96", owner, 2026-12-20). The number and its sign are kept one left-to-right piece
     * (Unicode's isolate marks, which draw nothing; the readable PDF leaves them out of the text).
     */
    internal fun numbersKept(text: String): String = NUMBER_WITH_SIGN.replace(text) { "\u2066${it.value}\u2069" }

    /** One row of a [Writer.table]: its cells, [bold] (a heading or total row), [indent] (a row under the one before). */
    data class Row(val cells: List<String>, val bold: Boolean = false, val indent: Boolean = false)

    /**
     * Where pages are drawn: PDF pages to share, or pictures (the live preview on the design pages, and the tests, which
     * have no PDF engine).
     */
    internal interface Pages {
        fun start(number: Int): Canvas
        fun finish()
    }

    private class PdfPages(val doc: PdfDocument) : Pages {
        private var page: PdfDocument.Page? = null
        override fun start(number: Int): Canvas = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create()).also { page = it }.canvas
        override fun finish() { page?.let { doc.finishPage(it) }; page = null }
    }

    /** Pages as pictures, [scale] times the page's size in points (only the first is kept: it is what a preview shows). */
    private class PicturePages(val scale: Float) : Pages {
        var first: Bitmap? = null
        private var current: Bitmap? = null
        override fun start(number: Int): Canvas {
            val bitmap = Bitmap.createBitmap((WIDTH * scale).toInt(), (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            current = bitmap
            return Canvas(bitmap).apply { scale(scale, scale) }
        }
        override fun finish() { if (first == null) first = current else current?.recycle(); current = null }
    }

    /** Writes the document's own words onto the pages, starting a new page whenever one is full. */
    class Writer internal constructor(private val pages: Pages, private val look: OrgLook, private val design: DocDesign,
                                      private val rtl: Boolean, private val newPageHeading: (Writer) -> Unit) {
        internal var canvas: Canvas? = null
        internal var pageNo = 0
        var y = 0f
            internal set
        private val inner = WIDTH - 2 * MARGIN
        /** The colour for headings and table heads on white paper: the main colour where it reads well there, else black. */
        val ink: Int = if (Looks.readableOnPaper(look.main)) look.main else Color.BLACK

        fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = DocumentFonts.typeface(look.font == Looks.SERIF, bold)
        }

        // The document's direction, not each line's first letter, decides where a line starts (owner, 2026-12-19: in a
        // Dhivehi report "Attendance" or a name typed in English stood on the left): a Dhivehi document is right to left
        // throughout, English words inside it in their place.
        fun layout(text: String, p: TextPaint, width: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout {
            val shown = if (rtl) numbersKept(text) else text
            return StaticLayout.Builder.obtain(shown, 0, shown.length, p, width.toInt().coerceAtLeast(1)).setAlignment(align)
                .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR).build()
        }

        internal fun startPage() {
            if (canvas != null) finishPage()
            pageNo++
            canvas = pages.start(pageNo)
            y = MARGIN
            newPageHeading(this)
        }

        /** Room for [height] on this page, or a new page. */
        fun room(height: Float) { if (canvas == null || y + height > HEIGHT - MARGIN - FOOTER_ROOM) startPage() }

        fun draw(l: StaticLayout, x: Float, atY: Float = y) {
            val c = canvas!!
            c.save(); c.translate(x, atY); l.draw(c); c.restore()
        }

        /** A paragraph (or line) of words across the page. */
        fun text(words: String, size: Float = 11f, bold: Boolean = false, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
                 color: Int = Color.BLACK, after: Float = 4f) {
            if (words.isBlank()) { y += after; return }
            val p = paint(size, bold, color)
            val l = layout(words, p, inner, align)
            val pageRoom = HEIGHT - MARGIN - FOOTER_ROOM
            if (l.height <= pageRoom - MARGIN - 60f) {
                // Fits on a page: kept together, on the next page if need be.
                room(l.height.toFloat())
                draw(l, MARGIN)
                y += l.height + after
                return
            }
            // Longer than a page (a long note, owner 2026-12-27): carried on page after page, as many whole lines on each
            // as fit. Each piece is laid out again from its own words, so every canvas, the readable PDF's too, gets
            // only what is on its page.
            var line = 0
            while (line < l.lineCount) {
                room((l.getLineBottom(line) - l.getLineTop(line)).toFloat())
                val avail = pageRoom - y
                var last = line
                while (last + 1 < l.lineCount && l.getLineBottom(last + 1) - l.getLineTop(line) <= avail) last++
                // Cut from the laid-out words themselves (already prepared for right-to-left), with the same direction.
                val piece = StaticLayout.Builder.obtain(l.text, l.getLineStart(line), l.getLineEnd(last), p, inner.toInt().coerceAtLeast(1))
                    .setAlignment(align).setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL
                        else android.text.TextDirectionHeuristics.LTR).build()
                draw(piece, MARGIN)
                y += piece.height
                line = last + 1
                if (line < l.lineCount) startPage()
            }
            y += after
        }

        /** The document's title, in the heading colour. */
        fun title(words: String) {
            y += 4f
            text(words, 18f, bold = true, align = Layout.Alignment.ALIGN_CENTER, color = ink, after = 10f)
        }

        fun gap(height: Float) { y += height }

        /** A line across the page, in the accent colour where [strong], else light grey. */
        fun rule(strong: Boolean = false) {
            room(6f)
            canvas!!.drawLine(MARGIN, y, WIDTH - MARGIN, y, Paint().apply {
                color = if (strong) look.accent else Color.LTGRAY; strokeWidth = if (strong) 1.4f else 0.6f
            })
            y += 6f
        }

        /**
         * A table: [widths] as parts of the page's width, its [head] in the heading colour (on a band of it in the Modern
         * layout), [rows], and a [total] row under a line. Right to left, the columns run from the right.
         */
        fun table(widths: List<Float>, head: Row, rows: List<Row>, total: Row?) {
            val cols = widths.map { it * inner }
            fun x(i: Int): Float { val before = cols.take(i).sum(); return if (rtl) WIDTH - MARGIN - before - cols[i] else MARGIN + before }
            fun row(r: Row, isHead: Boolean = false) {
                val color = when {
                    isHead && design.layout == Looks.MODERN -> Looks.textOn(look.main)
                    isHead -> ink
                    else -> Color.BLACK
                }
                val p = paint(11f, r.bold || isHead, color)
                val cells = r.cells.mapIndexed { i, words ->
                    val width = cols[i] - 8f - if (i == 0 && r.indent) 16f else 0f
                    layout(words, p, width, if (i == 0) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER)
                }
                val h = cells.maxOf { it.height }.toFloat() + 8f
                room(h)
                if (isHead && design.layout == Looks.MODERN) {
                    canvas!!.drawRect(MARGIN, y, WIDTH - MARGIN, y + h, Paint().apply { this.color = look.main })
                }
                cells.forEachIndexed { i, l ->
                    val shift = if (i == 0 && r.indent && !rtl) 16f else 0f
                    draw(l, x(i) + 4f + shift, y + 4f)
                }
                y += h
            }
            if (design.layout != Looks.MODERN) rule()
            row(head, isHead = true)
            rule()
            rows.forEach { row(it) }
            total?.let { rule(); row(it.copy(bold = true)) }
            rule(strong = true)
        }

        /** Each signer's line, name and position; over the line their signature ([images], in the same order) when kept. */
        fun signatures(people: List<Pair<String, String>>, images: List<ByteArray?> = emptyList()) {
            if (people.isEmpty()) return
            // A third of the width each, the row centred: one signer stands in the middle, as on a printed form.
            val each = inner / 3
            people.withIndex().chunked(3).forEach { line ->
                room(80f)
                y += 40f
                val start = (inner - each * line.size) / 2f
                line.forEachIndexed { i, (index, person) ->
                    val (name, position) = person
                    val x = if (rtl) WIDTH - MARGIN - start - each * (i + 1) else MARGIN + start + each * i
                    images.getOrNull(index)?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }?.let { sig ->
                        val h = 36f
                        val w = (h * sig.width / sig.height.coerceAtLeast(1)).coerceAtMost(each - 24f)
                        val left = x + 8f + (each - 24f - w) / 2f
                        canvas!!.drawBitmap(sig, null, RectF(left, y - h - 2f, left + w, y - 2f), Paint(Paint.FILTER_BITMAP_FLAG))
                        sig.recycle()
                    }
                    canvas!!.drawLine(x + 8f, y, x + each - 16f, y, Paint().apply { color = Color.DKGRAY; strokeWidth = 0.7f })
                    draw(layout(name + "\n" + position, paint(10f), each - 16f, Layout.Alignment.ALIGN_CENTER), x + 8f, y + 4f)
                }
                y += 36f
            }
        }

        /**
         * What the designer put on this page (owner, 2026-12-20: the first, every one, or every one after it), over everything else: words in their font, size,
         * colour and place; lines, boxes and circles; pictures, kept in their shape inside their box.
         */
        private fun drawElements(canvas: Canvas) = (look.head.elements + design.elements).filter { it.on(pageNo) }.forEach { e ->
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = e.colour; strokeWidth = e.thickness; style = Paint.Style.STROKE }
            val fill = e.fill?.let { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = it; style = Paint.Style.FILL } }
            val box = RectF(e.x, e.y, e.x + e.w, e.y + e.h)
            when (e.kind) {
                DesignElement.TEXT -> {
                    val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = e.size; color = e.colour; typeface = DocumentFonts.typefaceOf(e.font, e.bold); if (e.italic) textSkewX = -0.22f
                    }
                    val align = when (e.align) {
                        DesignElement.CENTRE -> Layout.Alignment.ALIGN_CENTER
                        DesignElement.END -> Layout.Alignment.ALIGN_OPPOSITE
                        else -> Layout.Alignment.ALIGN_NORMAL
                    }
                    val l = layout(e.text, p, e.w, align)
                    canvas.save(); canvas.translate(e.x, e.y); l.draw(canvas); canvas.restore()
                }
                DesignElement.LINE -> canvas.drawLine(e.x, e.y, e.x + e.w, e.y + e.h, line)
                DesignElement.BOX -> { fill?.let { canvas.drawRect(box, it) }; canvas.drawRect(box, line) }
                DesignElement.CIRCLE -> { fill?.let { canvas.drawOval(box, it) }; canvas.drawOval(box, line) }
                // A drawing: each stroke as short lines, so the readable PDF and the page picture draw it the same.
                DesignElement.DRAWING -> e.strokes.forEach { st ->
                    val round = Paint(line).apply { strokeCap = Paint.Cap.ROUND }
                    st.zipWithNext().forEach { (a, b) -> canvas.drawLine(e.x + a.first * e.w, e.y + a.second * e.h, e.x + b.first * e.w, e.y + b.second * e.h, round) }
                }
                DesignElement.PICTURE -> e.picture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { b ->
                    val scale = minOf(e.w / b.width, e.h / b.height)
                    val w = b.width * scale; val h = b.height * scale
                    val left = e.x + (e.w - w) / 2f; val top = e.y + (e.h - h) / 2f
                    canvas.drawBitmap(b, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
                    b.recycle()
                }
            }
        }

        /** The footer and number of this page, then the page is done. */
        internal fun finishPage() {
            val canvas = canvas ?: return
            drawElements(canvas)
            val bottom = HEIGHT - MARGIN + 10f
            // The organisation's own letterhead's motto, over a line of its colour, at the foot of every page.
            if (look.head.own && look.head.motto.isNotBlank()) {
                canvas.drawRect(MARGIN + 20f, bottom - 30f, WIDTH - MARGIN - 20f, bottom - 30f + look.head.lineWidth * 0.9f,
                    Paint().apply { color = look.head.line })
                val motto = layout(look.head.motto.trim(), paint(10f, color = Color.DKGRAY).apply { textSkewX = -0.2f }, inner - 40f, Layout.Alignment.ALIGN_CENTER)
                canvas.save(); canvas.translate(MARGIN + 20f, bottom - 26f); motto.draw(canvas); canvas.restore()
            } else if (design.shows(Looks.PART_FOOTER) && look.footer.isNotBlank()) {
                canvas.drawLine(MARGIN, bottom - 18f, WIDTH - MARGIN, bottom - 18f, Paint().apply { color = look.accent; strokeWidth = 0.8f })
                val l = layout(look.footer.lines().filter { it.isNotBlank() }.joinToString("  ·  ") { it.trim() }, paint(8.5f, color = Color.DKGRAY),
                    inner - 40f, Layout.Alignment.ALIGN_CENTER)
                canvas.save(); canvas.translate(MARGIN + 20f, bottom - 14f); l.draw(canvas); canvas.restore()
            }
            val number = layout(pageNo.toString(), paint(8.5f, color = Color.GRAY), 30f, Layout.Alignment.ALIGN_OPPOSITE)
            canvas.save(); canvas.translate(if (rtl) MARGIN else WIDTH - MARGIN - 30f, bottom - 14f); number.draw(canvas); canvas.restore()
            pages.finish()
            this.canvas = null
        }
    }

    /**
     * A document of [orgName]'s, in [look] and [design]: the first page's heading as the layout lays it out, then [body].
     * [rtl]: the document's language runs right to left.
     */
    fun make(look: OrgLook, design: DocDesign, orgName: String, rtl: Boolean, body: Writer.() -> Unit): ByteArray {
        // A PDF screen readers read in order (Android 12 and later); before that, Android's own PDF maker.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val pdf = ReadablePdf(WIDTH, HEIGHT, Locale.getDefault().language, rtl)
            draw(object : Pages {
                override fun start(number: Int): Canvas = pdf.newPage().canvas
                override fun finish() {}
            }, look, design, orgName, rtl, body)
            return pdf.finish()
        }
        val doc = PdfDocument()
        draw(PdfPages(doc), look, design, orgName, rtl, body)
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }

    /** The first page as a picture, [scale] times its size in points: the live preview of a design. */
    fun firstPage(look: OrgLook, design: DocDesign, orgName: String, rtl: Boolean, scale: Float = 1.8f, body: Writer.() -> Unit): Bitmap =
        PicturePages(scale).also { draw(it, look, design, orgName, rtl, body) }.first!!

    /** How many pages the document takes (for the tests, which have no PDF engine). */
    internal fun pageCount(look: OrgLook, design: DocDesign, orgName: String, rtl: Boolean, body: Writer.() -> Unit): Int {
        var count = 0
        draw(object : Pages {
            override fun start(number: Int): Canvas { count = number; return Canvas(Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)) }
            override fun finish() {}
        }, look, design, orgName, rtl, body)
        return count
    }

    private fun draw(pages: Pages, orgLook: OrgLook, design: DocDesign, orgName: String, rtl: Boolean, body: Writer.() -> Unit) {
        val look = design.on(orgLook)
        val logo: Bitmap? = if (design.shows(Looks.PART_LOGO)) look.logo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } else null
        val writer = Writer(pages, look, design, rtl) { w ->
            if (w.pageNo == 1) when {
                look.head.own -> ownLetterhead(w, look, orgName, logo, rtl)
                look.head.asPicture -> pictureLetterhead(w, look.head.picture!!)
                else -> heading(w, look, design, orgName, logo)
            }
        }
        writer.startPage()
        writer.body()
        writer.finishPage()
        logo?.recycle()
    }

    /**
     * The organisation's own letterhead (owner, 2026-12-20; BVISM's measured from its proposals: a line above all centred,
     * the names on one side and the logo on the other, the address lines on each side under them, then a coloured line).
     * Drawn higher than the body's margin, as printed letterheads are.
     */
    private fun ownLetterhead(w: Writer, look: OrgLook, orgName: String, logo: Bitmap?, rtl: Boolean) {
        val canvas = w.canvas!!
        val head = look.head
        val left = if (rtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        val right = if (rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
        val centre = Layout.Alignment.ALIGN_CENTER
        val inner = WIDTH - 2 * MARGIN
        var top = 20f
        if (head.top.isNotBlank()) {
            val l = w.layout(head.top.trim(), w.paint(12f), inner, centre)
            w.draw(l, MARGIN, top); top += l.height + 4f
        }
        val logoHeight = 64f
        val logoWidth = logo?.let { logoHeight * it.width / it.height.coerceAtLeast(1) } ?: 0f
        val names = head.names.lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(orgName) }
        fun namesAt(x: Float, width: Float, align: Layout.Alignment, from: Float): Float {
            var y = from
            names.forEachIndexed { i, name ->
                val l = w.layout(name, w.paint(if (i == 0) 15f else 13.5f, bold = i == 0, color = w.ink), width, align)
                w.draw(l, x, y); y += l.height + 1f
            }
            return y
        }
        val below: Float = if (head.logoSide == Letterhead.CENTRE) {
            var y = top
            if (logo != null) {
                canvas.drawBitmap(logo, null, RectF((WIDTH - logoWidth) / 2f, y, (WIDTH + logoWidth) / 2f, y + logoHeight), Paint(Paint.FILTER_BITMAP_FLAG))
                y += logoHeight + 4f
            }
            namesAt(MARGIN, inner, centre, y)
        } else {
            val logoLeft = head.logoSide == Letterhead.LEFT
            if (logo != null) {
                val x = if (logoLeft) MARGIN else WIDTH - MARGIN - logoWidth
                canvas.drawBitmap(logo, null, RectF(x, top, x + logoWidth, top + logoHeight), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val textWidth = inner - if (logo != null) logoWidth + 14f else 0f
            val textX = if (logoLeft && logo != null) MARGIN + logoWidth + 14f else MARGIN
            maxOf(namesAt(textX, textWidth, if (logoLeft) right else left, top + 4f), top + if (logo != null) logoHeight else 0f)
        }
        // The lines under the names, each block on its own side (an address in two languages, say).
        var y = below + 6f
        val blockWidth = inner / 2f - 6f
        val l1 = head.left.trim().takeIf { it.isNotEmpty() }?.let { w.layout(it, w.paint(8f, color = Color.DKGRAY), blockWidth, left) }
        val l2 = head.right.trim().takeIf { it.isNotEmpty() }?.let { w.layout(it, w.paint(8f, color = Color.DKGRAY), blockWidth, right) }
        l1?.let { w.draw(it, MARGIN, y) }
        l2?.let { w.draw(it, WIDTH - MARGIN - blockWidth, y) }
        y += maxOf(l1?.height ?: 0, l2?.height ?: 0) + 6f
        canvas.drawRect(MARGIN, y, WIDTH - MARGIN, y + head.lineWidth * 0.9f, Paint().apply { color = head.line })
        w.gap(y + head.lineWidth + 18f - w.y)
    }

    /** A picture of the organisation's letterhead across the top of the first page, as it is. */
    private fun pictureLetterhead(w: Writer, picture: ByteArray) {
        val bitmap = BitmapFactory.decodeByteArray(picture, 0, picture.size) ?: return
        val height = WIDTH.toFloat() * bitmap.height / bitmap.width.coerceAtLeast(1)
        w.canvas!!.drawBitmap(bitmap, null, RectF(0f, 0f, WIDTH.toFloat(), height), Paint(Paint.FILTER_BITMAP_FLAG))
        bitmap.recycle()
        w.gap(maxOf(height + 14f - w.y, 0f))
    }

    /** The first page's heading, as the design's layout lays it out. */
    private fun heading(w: Writer, look: OrgLook, design: DocDesign, orgName: String, logo: Bitmap?) {
        val canvas = w.canvas!!
        val inner = WIDTH - 2 * MARGIN
        val lines = look.letterhead.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        fun logoAt(x: Float, top: Float, height: Float): Float {
            if (logo == null) return 0f
            val width = height * logo.width / logo.height.coerceAtLeast(1)
            canvas.drawBitmap(logo, null, RectF(x, top, x + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
            return width
        }
        when (design.layout) {
            Looks.MODERN -> {
                val band = 92f
                canvas.drawRect(0f, 0f, WIDTH.toFloat(), band, Paint().apply { color = look.main })
                canvas.drawRect(0f, band, WIDTH.toFloat(), band + 5f, Paint().apply { color = look.accent })
                val on = Looks.textOn(look.main)
                val logoWidth = logoAt(MARGIN, 18f, 56f)
                val textX = MARGIN + if (logoWidth > 0) logoWidth + 14f else 0f
                val name = w.layout(orgName, w.paint(18f, bold = true, color = on), WIDTH - MARGIN - textX)
                w.draw(name, textX, 22f)
                if (lines.isNotEmpty()) w.draw(w.layout(lines, w.paint(9.5f, color = on), WIDTH - MARGIN - textX), textX, 26f + name.height)
                w.gap(band + 24f - MARGIN)
            }
            Looks.SIMPLE -> {
                val logoWidth = logoAt(MARGIN, MARGIN, 40f)
                val textX = MARGIN + if (logoWidth > 0) logoWidth + 12f else 0f
                val name = w.layout(orgName, w.paint(15f, bold = true), WIDTH - MARGIN - textX)
                w.draw(name, textX, MARGIN)
                var used = name.height.toFloat()
                if (lines.isNotEmpty()) {
                    val l = w.layout(lines, w.paint(9f, color = Color.DKGRAY), WIDTH - MARGIN - textX)
                    w.draw(l, textX, MARGIN + used + 2f); used += l.height + 2f
                }
                w.gap(maxOf(used, if (logoWidth > 0) 40f else 0f) + 8f)
                w.rule()
            }
            else -> {
                if (logo != null) {
                    val height = 60f
                    val width = height * logo.width / logo.height.coerceAtLeast(1)
                    logoAt((WIDTH - width) / 2f, w.y, height)
                    w.gap(height + 8f)
                }
                w.text(orgName, 17f, bold = true, align = Layout.Alignment.ALIGN_CENTER, color = w.ink, after = 2f)
                if (lines.isNotEmpty()) w.text(lines, 9.5f, align = Layout.Alignment.ALIGN_CENTER, color = Color.DKGRAY, after = 6f)
                // The double line of an official letterhead.
                val paint = Paint().apply { color = look.main }
                canvas.drawRect(MARGIN, w.y, MARGIN + inner, w.y + 1.8f, paint)
                canvas.drawRect(MARGIN, w.y + 3.6f, MARGIN + inner, w.y + 4.2f, paint)
                w.gap(14f)
            }
        }
    }
}
