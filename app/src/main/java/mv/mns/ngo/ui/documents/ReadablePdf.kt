package mv.mns.ngo.ui.documents

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.fonts.Font
import android.graphics.text.TextRunShaper
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater

/**
 * A PDF that screen readers read as it is written (owner, 2026-12-19: Dhivehi PDFs came out broken and backwards).
 * Android's own PDF maker loses which letter each Thaana glyph is, so readers pull words apart. Here every glyph is
 * drawn where the shaper puts it, and the font in the file says which letter each glyph stands for (where glyphs and
 * letters do not pair one to one, the run carries its words as ActualText). Each line is written in the order pdfium,
 * the reader in Android and Chrome, needs to give its letters back in reading order (checked line by line with pdfium
 * itself on the sample report cards, 2026-12-19). Other readers that sort letters by where they sit (poppler on computers) still read English well,
 * but not Dhivehi. The document says its language, and a right-to-left document says so. The page looks the same: it
 * is drawn by the same painter (DocumentPdf), on [ReadablePdf.Page.canvas], which records what is drawn instead of
 * painting pixels. Needs Android 12 (TextRunShaper); older phones keep Android's own PDF maker.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal class ReadablePdf(private val pageWidth: Int, private val pageHeight: Int, private val language: String, private val rtl: Boolean) {

    /**
     * A font as one PDF font. Right-to-left text gets its own copy of each font (sharing the font file), whose glyphs are
     * listed a full letter-width wider than they are: the pen then only ever steps back to the next glyph, never forward.
     * Readers take a forward step as a gap between words, and a fili's spot is a little forward of its letter's, so
     * without this they would read a space inside words.
     */
    internal class EmbeddedFont(val name: String, val bytes: ByteArray, val key: String, val rightToLeft: Boolean) {
        val letters = HashMap<Int, String>()
        val used = java.util.TreeSet<Int>()
        val metrics = FontMetrics.read(bytes)
        fun width(glyph: Int): Int = metrics.width(glyph) + if (rightToLeft) 1000 else 0
    }

    private class Image(val name: String, val bitmap: Bitmap)

    /** One glyph as drawn: its font, where it sits on the page, and the letter it stands for (when known). */
    internal class Glyph(val font: EmbeddedFont, val id: Int, val x: Float, val y: Float, val letter: Char?)

    /**
     * One run of text as drawn, kept until the page is done: readers need each line's letters in one particular order
     * (see [readerOrder]), and a line's runs (table cells, a name beside a label) are drawn one by one. Glyphs are in
     * the shaper's drawing order. A run whose glyphs and letters do not pair one to one carries its words instead.
     */
    internal class TextRun(val glyphs: List<Glyph>, val words: String, val paired: Boolean, val rtl: Boolean, val size: Float,
                          val colour: Int,
                          /** Leaning letters (a designer's italic words): the paint's skew, written as the text's slant. */
                          val skew: Float = 0f) {
        val baseline = glyphs.first().y
        val left = glyphs.minOf { it.x }
        val right = glyphs.maxOf { it.x + it.font.metrics.width(it.id) * size / 1000f }
    }

    inner class Page {
        /** Shapes, lines and pictures; the text goes after them, line by line, when the file is made. */
        internal val content = StringBuilder()
        internal val runs = mutableListOf<TextRun>()
        val canvas: Canvas = Recorder(this)
    }

    private val pages = mutableListOf<Page>()
    private val fonts = LinkedHashMap<String, EmbeddedFont>()
    private val images = mutableListOf<Image>()

    fun newPage(): Page = Page().also { pages += it }

    // Each font kept once: the same Font object is asked again for every glyph, and different objects may hold the same
    // data (Android hands out copies), so fonts are known by their content.
    private val known = java.util.IdentityHashMap<Font, EmbeddedFont?>()
    private val knownRtl = java.util.IdentityHashMap<Font, EmbeddedFont?>()

    private fun fontFor(font: Font, rtl: Boolean): EmbeddedFont? = (if (rtl) knownRtl else known).getOrPut(font) {
        val bytes = runCatching {
            font.file?.readBytes() ?: font.buffer.duplicate().let { b -> b.rewind(); ByteArray(b.remaining()).also { b.get(it) } }
        }.getOrNull()
        // A collection of fonts (.ttc) cannot be embedded as one font; its text is still read, from ActualText.
        if (bytes == null || bytes.size < 4 || String(bytes, 0, 4, Charsets.ISO_8859_1) == "ttcf") null
        else {
            val key = java.util.zip.CRC32().apply { update(bytes) }.value.toString() + ":" + bytes.size
            fonts.getOrPut("$key:$rtl") { EmbeddedFont("F${fonts.size + 1}", bytes, key, rtl) }
        }
    }

    /** Records what the painter draws, in PDF terms, for one page. */
    private inner class Recorder(private val page: Page) : Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
        private val out get() = page.content

        // Text is laid out only where the canvas can be seen; this one is a recorder, so every line can.
        override fun getClipBounds(bounds: Rect): Boolean {
            bounds.set(-100_000, -100_000, 100_000, 100_000)
            return true
        }

        private fun mapped(x: Float, y: Float): Pair<Float, Float> {
            val p = floatArrayOf(x, y)
            @Suppress("DEPRECATION") matrix.mapPoints(p)
            return p[0] to pageHeight - p[1]
        }

        private fun scaleNow(): Float {
            @Suppress("DEPRECATION") val m = matrix
            return m.mapRadius(1f)
        }

        private fun colour(c: Int, stroke: Boolean) {
            out.append(num(Color.red(c) / 255f)).append(' ').append(num(Color.green(c) / 255f)).append(' ')
                .append(num(Color.blue(c) / 255f)).append(if (stroke) " RG\n" else " rg\n")
        }

        override fun drawTextRun(text: CharSequence, start: Int, end: Int, contextStart: Int, contextEnd: Int, x: Float, y: Float,
                                 isRtl: Boolean, paint: Paint) = run(text.toString(), start, end, contextStart, contextEnd, x, y, isRtl, paint)

        override fun drawTextRun(text: CharArray, index: Int, count: Int, contextIndex: Int, contextCount: Int, x: Float, y: Float,
                                 isRtl: Boolean, paint: Paint) =
            run(String(text), index, index + count, contextIndex, contextIndex + contextCount, x, y, isRtl, paint)

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) = plain(text, x, y, paint)
        override fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: Paint) =
            plain(text.subSequence(start, end).toString(), x, y, paint)
        override fun drawText(text: CharArray, index: Int, count: Int, x: Float, y: Float, paint: Paint) =
            plain(String(text, index, count), x, y, paint)
        override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) =
            plain(text.substring(start, end), x, y, paint)

        private fun plain(text: String, x: Float, y: Float, paint: Paint) {
            val bidi = java.text.Bidi(text, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
            run(text, 0, text.length, 0, text.length, x, y, !bidi.baseIsLeftToRight(), paint)
        }

        /** One run of text: its glyphs where the shaper puts them, and its words in reading order for screen readers. */
        private fun run(text: String, start: Int, end: Int, contextStart: Int, contextEnd: Int, x: Float, y: Float, isRtl: Boolean, paint: Paint) {
            // Marks that draw nothing (the isolates keeping "96%" together, DocumentPdf.numbersKept) come at a run's ends:
            // they are left out, so the run's glyphs pair with its letters. They take no room, so the run starts where it did.
            fun mark(k: Int) = Character.getType(text[k]) == Character.FORMAT.toInt()
            var from = start; var to = end
            while (from < to && mark(from)) from++
            while (to > from && mark(to - 1)) to--
            if (to <= from) return
            if (from != start || to != end) return run(text, from, to, contextStart, contextEnd, x, y, isRtl, paint)
            fun drawn(k: Int) = !mark(k)
            val words = (start until end).filter(::drawn).map { text[it] }.joinToString("")
            val glyphs = TextRunShaper.shapeTextRun(text, start, end - start, contextStart, contextEnd - contextStart, x, y, isRtl, paint)
            val size = paint.textSize * scaleNow()
            // Which glyph each letter is drawn with, asked of the shaper letter by letter in the run's own context (so a
            // fili's form beside its letter is the same): each glyph then says which letter it stands for, exactly. A run
            // whose glyphs do not pair one to one with its letters (a ligature such as "fi") carries its words instead.
            val own = HashMap<Pair<Font, Int>, Char>()
            var paired = glyphs.glyphCount() == words.length
            for (k in (start until end).filter(::drawn)) {
                if (!paired) break
                val one = TextRunShaper.shapeTextRun(text, k, 1, contextStart, contextEnd - contextStart, 0f, 0f, isRtl, paint)
                if (one.glyphCount() != 1) paired = false else own[one.getFont(0) to one.getGlyphId(0)] = text[k]
            }
            // A sign such as ":" can come from another font when shaped alone than beside Dhivehi letters. When just one
            // glyph and one letter are left unmatched, they are each other.
            if (paired) {
                val loose = (0 until glyphs.glyphCount()).filter { (glyphs.getFont(it) to glyphs.getGlyphId(it)) !in own }
                if (loose.size == 1) {
                    val letters = (start until end).filter(::drawn)
                    val alone = letters.associateWith { k -> TextRunShaper.shapeTextRun(text, k, 1, contextStart, contextEnd - contextStart, 0f, 0f, isRtl, paint) }
                    val shown = (0 until glyphs.glyphCount()).map { glyphs.getFont(it) to glyphs.getGlyphId(it) }.toSet()
                    val left = letters.filter { k -> alone.getValue(k).let { it.getFont(0) to it.getGlyphId(0) } !in shown }
                    if (left.size == 1) own[glyphs.getFont(loose[0]) to glyphs.getGlyphId(loose[0])] = text[left[0]]
                }
                paired = (0 until glyphs.glyphCount()).all { (glyphs.getFont(it) to glyphs.getGlyphId(it)) in own }
            }
            // Only right-to-left letters need the widened font copy; digits and signs in a run of their own keep the plain
            // one, so they join the digits beside them in one piece.
            val widened = isRtl && words.any { Character.getDirectionality(it).let { d ->
                d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC } }
            val kept = (0 until glyphs.glyphCount()).mapNotNull { i ->
                val font = fontFor(glyphs.getFont(i), widened) ?: return@mapNotNull null
                val (gx, gy) = mapped(glyphs.getGlyphX(i), glyphs.getGlyphY(i))
                Glyph(font, glyphs.getGlyphId(i), gx, gy, if (paired) own.getValue(glyphs.getFont(i) to glyphs.getGlyphId(i)) else null)
            }
            if (kept.isNotEmpty()) page.runs += TextRun(kept, words, paired, isRtl, size, paint.color, paint.textSkewX)
        }

        override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {
            val (x1, y1) = mapped(left, top)
            val (x2, y2) = mapped(right, bottom)
            // A box drawn as its outline (a designer's frame) is stroked, never filled.
            val stroke = paint.style == Paint.Style.STROKE
            out.append("/Artifact BMC\n")
            colour(paint.color, stroke = stroke)
            if (stroke) out.append(num(paint.strokeWidth * scaleNow())).append(" w\n")
            out.append(num(minOf(x1, x2))).append(' ').append(num(minOf(y1, y2))).append(' ')
                .append(num(kotlin.math.abs(x2 - x1))).append(' ').append(num(kotlin.math.abs(y2 - y1))).append(if (stroke) " re S\nEMC\n" else " re f\nEMC\n")
        }

        /** An oval (a designer's circle): four curves, stroked or filled as its paint says. */
        override fun drawOval(oval: RectF, paint: Paint) {
            val (x1, y1) = mapped(oval.left, oval.top)
            val (x2, y2) = mapped(oval.right, oval.bottom)
            val cx = (x1 + x2) / 2f; val cy = (y1 + y2) / 2f
            val rx = kotlin.math.abs(x2 - x1) / 2f; val ry = kotlin.math.abs(y2 - y1) / 2f
            val k = 0.5523f
            val stroke = paint.style == Paint.Style.STROKE
            out.append("/Artifact BMC\n")
            colour(paint.color, stroke = stroke)
            if (stroke) out.append(num(paint.strokeWidth * scaleNow())).append(" w\n")
            fun p(x: Float, y: Float) = num(x) + " " + num(y)
            out.append(p(cx + rx, cy)).append(" m\n")
                .append(p(cx + rx, cy + ry * k)).append(' ').append(p(cx + rx * k, cy + ry)).append(' ').append(p(cx, cy + ry)).append(" c\n")
                .append(p(cx - rx * k, cy + ry)).append(' ').append(p(cx - rx, cy + ry * k)).append(' ').append(p(cx - rx, cy)).append(" c\n")
                .append(p(cx - rx, cy - ry * k)).append(' ').append(p(cx - rx * k, cy - ry)).append(' ').append(p(cx, cy - ry)).append(" c\n")
                .append(p(cx + rx * k, cy - ry)).append(' ').append(p(cx + rx, cy - ry * k)).append(' ').append(p(cx + rx, cy)).append(" c\n")
                .append(if (stroke) "S\nEMC\n" else "f\nEMC\n")
        }

        override fun drawRect(r: RectF, paint: Paint) = drawRect(r.left, r.top, r.right, r.bottom, paint)

        override fun drawLine(startX: Float, startY: Float, stopX: Float, stopY: Float, paint: Paint) {
            val (x1, y1) = mapped(startX, startY)
            val (x2, y2) = mapped(stopX, stopY)
            out.append("/Artifact BMC\n")
            colour(paint.color, stroke = true)
            out.append(num(maxOf(paint.strokeWidth, 0.5f) * scaleNow())).append(" w\n")
                .append(num(x1)).append(' ').append(num(y1)).append(" m ").append(num(x2)).append(' ').append(num(y2)).append(" l S\nEMC\n")
        }

        override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
            val (x1, y1) = mapped(dst.left, dst.top)
            val (x2, y2) = mapped(dst.right, dst.bottom)
            val image = Image("Im${images.size + 1}", bitmap.copy(Bitmap.Config.ARGB_8888, false))
            images += image
            out.append("/Artifact BMC\nq ").append(num(kotlin.math.abs(x2 - x1))).append(" 0 0 ").append(num(kotlin.math.abs(y2 - y1)))
                .append(' ').append(num(minOf(x1, x2))).append(' ').append(num(minOf(y1, y2))).append(" cm /").append(image.name).append(" Do Q\nEMC\n")
        }
    }

    /**
     * A page's text, line by line from the top. Each line's letters go out in the order pdfium (Android's and Chrome's
     * PDF reader) needs to give them back in reading order: it turns a line round by its own rule ([readerOrder]), so
     * the line is written already turned the other way. Every glyph still sits where the shaper put it, so the page looks
     * the same. Glyphs of one font next to each other share one piece of text, as Word writes them.
     */
    private fun text(runs: List<TextRun>): String {
        val out = StringBuilder()
        val lines = mutableListOf<MutableList<TextRun>>()
        for (run in runs.sortedByDescending { it.baseline }) {
            val line = lines.lastOrNull()
            if (line != null && kotlin.math.abs(line.first().baseline - run.baseline) <= 0.3f * maxOf(run.size, line.first().size)) line += run
            else lines += mutableListOf(run)
        }
        var colour: Int? = null
        for (line in lines) {
            // Reading order of the line's runs: from the right in a right-to-left document, else from the left; but runs
            // that touch and read the other way (an English name in Dhivehi text) are one phrase and keep their own order.
            val phrases = mutableListOf<MutableList<TextRun>>()
            for (run in line.sortedBy { it.left }) {
                val last = phrases.lastOrNull()?.last()
                val together = last != null && last.rtl == run.rtl && run.rtl != rtl && run.left - last.right < 0.2f * run.size
                if (together) phrases.last() += run else phrases += mutableListOf(run)
            }
            val ordered = (if (rtl) phrases.asReversed() else phrases).flatten()
            val reading = mutableListOf<Item>()
            var before: TextRun? = null
            for (run in ordered) {
                // Runs apart from each other with no space between (table cells, a value after its label) are words apart.
                val previous = reading.lastOrNull()
                val apart = before != null && (if (rtl) before.left - run.right else run.left - before.right) >= 0.2f * run.size
                before = run
                if (apart && previous != null && previous.letter != ' ' && (!run.paired || (if (run.rtl) run.glyphs.last() else run.glyphs.first()).letter != ' ')) {
                    val near = if (rtl) run.glyphs.maxBy { it.x } else run.glyphs.minBy { it.x }
                    near.font.metrics.spaceGlyph?.let { reading += Item(listOf(Glyph(near.font, it, near.x, near.y, ' ')), ' ', run) }
                }
                if (!run.paired) reading += Item(run.glyphs, null, run)
                // The shaper draws a right-to-left run from its end (its last letter first, each fili before its letter).
                else (if (run.rtl) run.glyphs.asReversed() else run.glyphs).forEach { reading += Item(listOf(it), it.letter, run) }
            }
            var piece: EmbeddedFont? = null
            var size = 0f
            var pen = 0f
            var lineY = 0f
            var slant = 0f
            fun close() { if (piece != null) out.append("] TJ\n"); piece = null }
            out.append("BT\n")
            for (item in readerOrder(reading)) {
                if (item.letter == null) {
                    // Words the reader cannot match to glyphs: written whole, for the reader to take as they are.
                    close()
                    out.append("/Span <</ActualText ").append(utf16(item.run.words)).append(">> BDC\n")
                    for (g in item.glyphs) {
                        if (item.run.colour != colour) { colour = item.run.colour; out.append(fill(item.run.colour)) }
                        g.font.used += g.id
                        out.append('/').append(g.font.name).append(' ').append(num(item.run.size)).append(" Tf 1 0 ").append(num(-item.run.skew)).append(" 1 ")
                            .append(num(g.x)).append(' ').append(num(g.y)).append(String.format(Locale.ROOT, " Tm <%04X> Tj\n", g.id))
                    }
                    out.append("EMC\n")
                    continue
                }
                val g = item.glyphs.single()
                val run = item.run
                // A space from another font is written with this piece's own space: a piece holding only a space is
                // skipped by readers, and the word gap with it. A space looks the same in any font.
                val swap = item.letter == ' ' && piece != null && g.font !== piece && piece!!.metrics.spaceGlyph != null
                val font = if (swap) piece!! else g.font
                val id = if (swap) font.metrics.spaceGlyph!! else g.id
                // A fili set a hair higher or lower stays in its letter's piece: the difference cannot be seen.
                if (font !== piece || run.size != size || run.colour != colour || run.skew != slant || kotlin.math.abs(g.y - lineY) > run.size * 0.05f) {
                    close()
                    if (run.colour != colour) { colour = run.colour; out.append(fill(run.colour)) }
                    out.append('/').append(font.name).append(' ').append(num(run.size)).append(" Tf 1 0 ").append(num(-run.skew)).append(" 1 ")
                        .append(num(g.x)).append(' ').append(num(g.y)).append(" Tm [")
                    piece = font; size = run.size; pen = g.x; lineY = g.y; slant = run.skew
                }
                val shift = (pen - g.x) * 1000f / size
                if (kotlin.math.abs(shift) > 0.05f) out.append(num(shift)).append(' ')
                out.append(String.format(Locale.ROOT, "<%04X>", id))
                font.used += id
                font.letters.putIfAbsent(id, item.letter.toString())
                pen = g.x + font.width(id) * size / 1000f
            }
            close()
            out.append("ET\n")
        }
        return out.toString()
    }

    /** A letter (or a run's words, when [letter] is null) with the glyphs that draw it. */
    private class Item(val glyphs: List<Glyph>, val letter: Char?, val run: TextRun)

    /** The colour operator for text. */
    private fun fill(c: Int) = "${num(Color.red(c) / 255f)} ${num(Color.green(c) / 255f)} ${num(Color.blue(c) / 255f)} rg\n"

    /**
     * The order to write a line in so that pdfium gives back [reading]. pdfium cuts a line into stretches by direction
     * (right-to-left letters; left-to-right letters; digits, fili and signs such as ":"; spaces and other marks), and when
     * the document is right to left, or the right-to-left stretches are at least as many as the left-to-right ones, it
     * takes the stretches from last to
     * first, turning round each right-to-left one (and each one of spaces and marks met while reading right to left).
     * Doing that to the reading order gives the order to write: done again, by the reader, it gives the reading order back.
     */
    private fun readerOrder(reading: List<Item>): List<Item> {
        fun direction(item: Item): Int = when {
            item.letter == null -> if (item.run.rtl) RIGHT else LEFT
            else -> when (Character.getDirectionality(item.letter)) {
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> LEFT
                Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> RIGHT
                Character.DIRECTIONALITY_ARABIC_NUMBER, Character.DIRECTIONALITY_EUROPEAN_NUMBER, Character.DIRECTIONALITY_NONSPACING_MARK,
                Character.DIRECTIONALITY_COMMON_NUMBER_SEPARATOR, Character.DIRECTIONALITY_EUROPEAN_NUMBER_SEPARATOR,
                Character.DIRECTIONALITY_EUROPEAN_NUMBER_TERMINATOR, Character.DIRECTIONALITY_BOUNDARY_NEUTRAL -> WEAK
                else -> NEUTRAL
            }
        }
        val stretches = mutableListOf<Pair<Int, MutableList<Item>>>()
        for (item in reading) {
            val d = direction(item)
            if (stretches.isNotEmpty() && stretches.last().first == d) stretches.last().second += item else stretches += d to mutableListOf(item)
        }
        // A right-to-left document says so in the file, and pdfium then takes every line as right to left.
        val rightToLeft = rtl || stretches.count { it.first == RIGHT }.let { it > 0 && it >= stretches.count { s -> s.first == LEFT } }
        if (!rightToLeft) return stretches.flatMap { (d, items) -> if (d == RIGHT) items.asReversed() else items }
        var current = RIGHT
        val written = mutableListOf<Item>()
        for ((d, items) in stretches.asReversed()) {
            if (d == RIGHT || (d == NEUTRAL && current == RIGHT)) { current = RIGHT; written += items.asReversed() }
            else { if (d != WEAK) current = LEFT; written += items }
        }
        return written
    }

    /** The whole file: catalog (language, reading direction), pages, fonts, images, cross-reference table. */
    fun finish(): ByteArray {
        val objects = mutableListOf<ByteArray>()
        fun add(body: ByteArray): Int { objects += body; return objects.size }
        fun add(text: String) = add(text.toByteArray(Charsets.ISO_8859_1))
        fun stream(dictionary: String, data: ByteArray, compress: Boolean = true): ByteArray {
            val bytes = if (compress) deflate(data) else data
            val head = "<< $dictionary${if (compress) " /Filter /FlateDecode" else ""} /Length ${bytes.size} >>\nstream\n"
            return head.toByteArray(Charsets.ISO_8859_1) + bytes + "\nendstream".toByteArray(Charsets.ISO_8859_1)
        }

        // The text first: writing it settles which glyphs each font uses and which letter each stands for.
        val texts = pages.map { text(it.runs) }
        // Object numbers are fixed up front: 1 catalog, 2 page tree; the rest follow as they are added.
        add("")
        add("")
        val files = HashMap<String, Int>()
        val fontRefs = fonts.values.map { f ->
            val file = files.getOrPut(f.key) { add(stream("/Length1 ${f.bytes.size}", f.bytes)) }
            val letters = add(stream("", toUnicode(f.letters).toByteArray(Charsets.ISO_8859_1)))
            val m = f.metrics
            val descriptor = add("<< /Type /FontDescriptor /FontName /${f.name} /Flags 4 /FontBBox [${m.box.joinToString(" ")}] /ItalicAngle 0 " +
                "/Ascent ${m.ascent} /Descent ${m.descent} /CapHeight ${m.ascent} /StemV 80 /FontFile2 $file 0 R >>")
            // Each glyph's width, so readers know where letters and spaces are.
            val widths = f.used.joinToString(" ") { "$it [${f.width(it)}]" }
            val cid = add("<< /Type /Font /Subtype /CIDFontType2 /BaseFont /${f.name} /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) " +
                "/Supplement 0 >> /FontDescriptor $descriptor 0 R /DW 0 /W [$widths] /CIDToGIDMap /Identity >>")
            f.name to add("<< /Type /Font /Subtype /Type0 /BaseFont /${f.name} /Encoding /Identity-H /DescendantFonts [$cid 0 R] " +
                "/ToUnicode $letters 0 R >>")
        }
        val imageRefs = images.map { image ->
            val w = image.bitmap.width; val h = image.bitmap.height
            val px = IntArray(w * h).also { image.bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            val rgb = ByteArray(w * h * 3); val alpha = ByteArray(w * h)
            px.forEachIndexed { i, c -> rgb[i * 3] = Color.red(c).toByte(); rgb[i * 3 + 1] = Color.green(c).toByte(); rgb[i * 3 + 2] = Color.blue(c).toByte()
                alpha[i] = Color.alpha(c).toByte() }
            val mask = add(stream("/Type /XObject /Subtype /Image /Width $w /Height $h /ColorSpace /DeviceGray /BitsPerComponent 8", alpha))
            image.name to add(stream("/Type /XObject /Subtype /Image /Width $w /Height $h /ColorSpace /DeviceRGB /BitsPerComponent 8 /SMask $mask 0 R", rgb))
        }
        val resources = "<< /Font << ${fontRefs.joinToString(" ") { "/${it.first} ${it.second} 0 R" }} >> " +
            "/XObject << ${imageRefs.joinToString(" ") { "/${it.first} ${it.second} 0 R" }} >> >>"
        val pageRefs = pages.mapIndexed { i, page ->
            val content = add(stream("", (page.content.toString() + texts[i]).toByteArray(Charsets.ISO_8859_1)))
            add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidth $pageHeight] /Resources $resources /Contents $content 0 R >>")
        }
        objects[1] = "<< /Type /Pages /Kids [${pageRefs.joinToString(" ") { "$it 0 R" }}] /Count ${pageRefs.size} >>".toByteArray(Charsets.ISO_8859_1)
        objects[0] = ("<< /Type /Catalog /Pages 2 0 R /Lang (${language})" +
            (if (rtl) " /ViewerPreferences << /Direction /R2L >>" else "") + " >>").toByteArray(Charsets.ISO_8859_1)

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.7\n%\u00E2\u00E3\u00CF\u00D3\n".toByteArray(Charsets.ISO_8859_1))
        val offsets = objects.mapIndexed { i, body ->
            val at = out.size()
            out.write("${i + 1} 0 obj\n".toByteArray(Charsets.ISO_8859_1)); out.write(body); out.write("\nendobj\n".toByteArray(Charsets.ISO_8859_1))
            at
        }
        val xref = out.size()
        val table = StringBuilder("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { table.append(String.format(Locale.ROOT, "%010d 00000 n \n", it)) }
        table.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.write(table.toString().toByteArray(Charsets.ISO_8859_1))
        images.forEach { it.bitmap.recycle() }
        return out.toByteArray()
    }

    private companion object {
        private const val LEFT = 0
        private const val RIGHT = 1
        private const val WEAK = 2
        private const val NEUTRAL = 3

        fun num(v: Float): String = String.format(Locale.ROOT, "%.3f", v).trimEnd('0').trimEnd('.').ifEmpty { "0" }

        /** Which letter each glyph stands for, as PDF readers look it up (a ToUnicode CMap). */
        fun toUnicode(letters: Map<Int, String>): String = buildString {
            append("/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n")
            append("/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n/CMapName /Adobe-Identity-UCS def\n/CMapType 2 def\n")
            append("1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n")
            letters.entries.sortedBy { it.key }.chunked(100).forEach { chunk ->
                append(chunk.size).append(" beginbfchar\n")
                chunk.forEach { (glyph, letter) ->
                    append(String.format(Locale.ROOT, "<%04X> <", glyph))
                    letter.forEach { append(String.format(Locale.ROOT, "%04X", it.code)) }
                    append(">\n")
                }
                append("endbfchar\n")
            }
            append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n")
        }

        /** Text for screen readers, as PDF wants it: UTF-16 with its byte order mark, written in hex. */
        fun utf16(text: String): String = "<FEFF" + text.map { String.format(Locale.ROOT, "%04X", it.code) }.joinToString("") + ">"

        fun deflate(data: ByteArray): ByteArray {
            val d = Deflater(Deflater.BEST_COMPRESSION).apply { setInput(data); finish() }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!d.finished()) out.write(buf, 0, d.deflate(buf))
            d.end()
            return out.toByteArray()
        }
    }
}

/**
 * What a PDF needs to know of a TrueType font, read from its own tables: units per em, bounding box, ascent and descent,
 * and each glyph's advance width (all given in thousandths of the text size).
 */
internal class FontMetrics private constructor(private val unitsPerEm: Int, val box: List<Int>, val ascent: Int, val descent: Int,
                                               private val advances: IntArray, val spaceGlyph: Int?) {
    fun width(glyph: Int): Int = if (advances.isEmpty()) 500 else advances[glyph.coerceAtMost(advances.size - 1)] * 1000 / unitsPerEm

    companion object {
        fun read(bytes: ByteArray): FontMetrics = runCatching {
            val b = java.nio.ByteBuffer.wrap(bytes)
            val tables = HashMap<String, Int>()
            for (i in 0 until (b.getShort(4).toInt() and 0xFFFF)) {
                val at = 12 + i * 16
                tables[String(bytes, at, 4, Charsets.ISO_8859_1)] = b.getInt(at + 8)
            }
            val head = tables.getValue("head"); val hhea = tables.getValue("hhea"); val hmtx = tables.getValue("hmtx")
            val em = b.getShort(head + 18).toInt() and 0xFFFF
            fun scaled(v: Int) = v * 1000 / em
            val box = listOf(36, 38, 40, 42).map { scaled(b.getShort(head + it).toInt()) }
            val count = b.getShort(hhea + 34).toInt() and 0xFFFF
            val advances = IntArray(count) { b.getShort(hmtx + it * 4).toInt() and 0xFFFF }
            FontMetrics(em, box, scaled(b.getShort(hhea + 4).toInt()), scaled(b.getShort(hhea + 6).toInt()), advances,
                tables["cmap"]?.let { runCatching { spaceIn(b, it) }.getOrNull() })
        }.getOrElse { FontMetrics(1000, listOf(-600, -400, 1600, 1200), 1000, -300, IntArray(0), null) }

        /** The font's own glyph for a space, from its Unicode character map (format 4), if it has one. */
        private fun spaceIn(b: java.nio.ByteBuffer, cmap: Int): Int? {
            fun u16(at: Int) = b.getShort(at).toInt() and 0xFFFF
            for (i in 0 until u16(cmap + 2)) {
                val at = cmap + 4 + i * 8
                val sub = cmap + b.getInt(at + 4)
                if (u16(at) != 3 || u16(at + 2) != 1 || u16(sub) != 4) continue
                val segments = u16(sub + 6) / 2
                val ends = sub + 14; val starts = ends + segments * 2 + 2; val deltas = starts + segments * 2; val offsets = deltas + segments * 2
                for (k in 0 until segments) {
                    if (u16(ends + k * 2) < 0x20) continue
                    if (u16(starts + k * 2) > 0x20) return null
                    val offset = u16(offsets + k * 2)
                    val glyph = if (offset == 0) 0x20 + u16(deltas + k * 2)
                        else u16(offsets + k * 2 + offset + (0x20 - u16(starts + k * 2)) * 2).let { if (it == 0) 0 else it + u16(deltas + k * 2) }
                    return (glyph and 0xFFFF).takeIf { it != 0 }
                }
            }
            return null
        }
    }
}
