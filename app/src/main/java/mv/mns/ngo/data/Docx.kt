package mv.mns.ngo.data

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A real Word file (.docx) from the simple pages the app writes for Word (owner, 2026-12-29: the ".doc" files were web
 * pages that Word opens, but other apps and assistants refused them as "not a Word file"). Only what those pages use is
 * read: a title (h1), headings (h2 to h4), paragraphs (left, centred, bold, coloured), line breaks, bold words, bullet
 * lists and tables (a first row of headings, a row spanning the table). Headings get Word's own heading styles, so
 * screen readers and Word's navigation find them; a right-to-left page (dir="rtl") is right to left throughout, its
 * Thaana in Faruma.
 */
object Docx {
    fun fromHtml(html: String): ByteArray {
        val rtl = Regex("""<(html|body)[^>]*dir="rtl"""").containsMatchIn(html)
        val title = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)?.let(::unescape).orEmpty()
        val body = html.substringAfter("<body", html).substringAfter('>').substringBefore("</body>")
        val out = Writer(rtl)
        out.read(body)
        return zip(mapOf(
            "[Content_Types].xml" to CONTENT_TYPES,
            "_rels/.rels" to ROOT_RELS,
            "docProps/core.xml" to core(title),
            "word/_rels/document.xml.rels" to DOCUMENT_RELS,
            "word/styles.xml" to styles(),
            "word/numbering.xml" to NUMBERING,
            "word/document.xml" to out.document()))
    }

    /** One run of words with how they look. */
    private data class Run(val text: String, val bold: Boolean, val colour: String?, val breakBefore: Boolean = false)

    private class Writer(val rtl: Boolean) {
        private val xml = StringBuilder()
        private val runs = mutableListOf<Run>()
        private var style: String? = null
        private var centred = false
        private var colour: String? = null
        private var boldBlock = false
        private var bold = 0
        private var pendingBreak = false
        // The table being read: its rows, each cell's runs and how many columns it spans; a first row of headings.
        private var rows: MutableList<MutableList<Pair<List<Run>, Int>>>? = null
        private var cellRuns: MutableList<Run>? = null
        private var cellSpan = 1
        private var headerRow = false
        private var firstRowHeader = false

        fun read(body: String) {
            Regex("""<(/?)(\w+)([^>]*)>|([^<]+)""").findAll(body).forEach { m ->
                val (close, tag, attrs, text) = m.destructured
                if (text.isNotEmpty()) { word(unescape(text)); return@forEach }
                when (tag.lowercase()) {
                    "h1", "h2", "h3", "h4", "p", "li" -> if (close.isEmpty()) start(tag.lowercase(), attrs) else end()
                    "b", "strong" -> bold += if (close.isEmpty()) 1 else -1
                    "br" -> pendingBreak = true
                    "table" -> if (close.isEmpty()) { rows = mutableListOf(); firstRowHeader = false } else table()
                    "tr" -> if (close.isEmpty()) { rows?.add(mutableListOf()); headerRow = false }
                    "th", "td" -> if (close.isEmpty()) {
                        cellRuns = mutableListOf(); pendingBreak = false
                        cellSpan = Regex("""colspan="(\d+)"""").find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                        if (tag.lowercase() == "th") { headerRow = true; if (rows?.size == 1) firstRowHeader = true }
                    } else {
                        rows?.lastOrNull()?.add(cellRuns.orEmpty() to cellSpan); cellRuns = null
                    }
                }
            }
            end()
        }

        private fun word(text: String) {
            if (text.isBlank() && !pendingBreak) {
                if (text.isNotEmpty() && (cellRuns ?: runs).isNotEmpty()) (cellRuns ?: runs) += Run(" ", false, null)
                return
            }
            val target = cellRuns ?: runs
            target += Run(text, bold > 0 || boldBlock || headerRow, colour, pendingBreak && target.isNotEmpty())
            pendingBreak = false
        }

        private fun start(tag: String, attrs: String) {
            end()
            style = when (tag) { "h1" -> "Title"; "h2" -> "Heading1"; "h3" -> "Heading2"; "h4" -> "Heading3"; "li" -> "ListBullet"; else -> null }
            centred = tag == "h1" || Regex("""text-align:\s*center""").containsMatchIn(attrs)
            boldBlock = Regex("""font-weight:\s*bold""").containsMatchIn(attrs)
            colour = Regex("""color:\s*#([0-9A-Fa-f]{6})""").find(attrs)?.groupValues?.get(1)?.uppercase()
        }

        /** Ends the paragraph being read, if any. */
        private fun end() {
            if (runs.isNotEmpty()) xml.append(paragraph(runs, style, centred))
            runs.clear(); style = null; centred = false; boldBlock = false; colour = null; pendingBreak = false
        }

        private fun table() {
            val all = rows ?: return
            rows = null
            val width = all.maxOfOrNull { r -> r.sumOf { it.second } } ?: return
            if (width == 0) return
            xml.append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/>")
            // A table runs right to left when its words are Thaana, as a paragraph does.
            val words = all.flatten().flatMap { it.first }.joinToString("") { it.text }
            if (rightToLeft(words) || (rtl && !leftToRight(words))) xml.append("<w:bidiVisual/>")
            xml.append("<w:tblW w:w=\"5000\" w:type=\"pct\"/><w:tblBorders>")
            listOf("top", "start", "bottom", "end", "insideH", "insideV").forEach { xml.append("<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>") }
            xml.append("</w:tblBorders><w:tblLook w:val=\"04A0\" w:firstRow=\"1\"/></w:tblPr><w:tblGrid>")
            repeat(width) { xml.append("<w:gridCol w:w=\"${9000 / width}\"/>") }
            xml.append("</w:tblGrid>")
            all.forEachIndexed { i, cells ->
                xml.append("<w:tr>")
                // The first row of headings repeats on each page and is read as the table's headings.
                if (i == 0 && firstRowHeader) xml.append("<w:trPr><w:tblHeader/></w:trPr>")
                val used = cells.sumOf { it.second }
                cells.forEachIndexed { c, (cell, span) ->
                    val s = if (c == cells.lastIndex) span + (width - used) else span
                    xml.append("<w:tc><w:tcPr><w:tcW w:w=\"${9000 / width * s}\" w:type=\"dxa\"/>")
                    if (s > 1) xml.append("<w:gridSpan w:val=\"$s\"/>")
                    xml.append("</w:tcPr>").append(paragraph(cell, null, false)).append("</w:tc>")
                }
                if (cells.isEmpty()) xml.append("<w:tc><w:tcPr><w:gridSpan w:val=\"$width\"/></w:tcPr><w:p/></w:tc>")
                xml.append("</w:tr>")
            }
            xml.append("</w:tbl><w:p/>")
        }

        private fun paragraph(words: List<Run>, style: String?, centred: Boolean): String {
            val p = StringBuilder("<w:p><w:pPr>")
            style?.let { p.append("<w:pStyle w:val=\"$it\"/>") }
            if (style == "ListBullet") p.append("<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr>")
            // Each paragraph runs the way its own words read (owner's 2026 draft: English finance inside a Dhivehi report
            // came out mirrored, ".1 About"): Thaana right to left, English left to right, numbers alone as the page.
            val text = words.joinToString("") { it.text }
            val bidi = rightToLeft(text) || (rtl && !leftToRight(text))
            if (bidi) p.append("<w:bidi/>")
            if (centred) p.append("<w:jc w:val=\"center\"/>")
            p.append("</w:pPr>")
            words.forEach { r ->
                p.append("<w:r><w:rPr>")
                // Thaana in Faruma, Dhivehi's official font, named on the run itself (owner, 2026-12-29) so Word never
                // falls back to another font for it; rFonts comes first, as Word's order of run settings asks.
                if (thaana(r.text)) p.append("<w:rFonts w:ascii=\"Faruma\" w:hAnsi=\"Faruma\" w:cs=\"Faruma\"/>")
                if (r.bold) p.append("<w:b/><w:bCs/>")
                r.colour?.let { p.append("<w:color w:val=\"$it\"/>") }
                if (rightToLeft(r.text) || (bidi && !leftToRight(r.text))) p.append("<w:rtl/>")
                if (thaana(r.text)) p.append("<w:cs/>")
                p.append("</w:rPr>")
                if (r.breakBefore) p.append("<w:br/>")
                p.append("<w:t xml:space=\"preserve\">").append(esc(r.text)).append("</w:t></w:r>")
            }
            return p.append("</w:p>").toString()
        }

        fun document(): String = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:document xmlns:w=\"$W\"><w:body>$xml<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
            "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>" +
            (if (rtl) "<w:bidi/>" else "") + "</w:sectPr></w:body></w:document>"
    }

    private fun rightToLeft(s: String) = s.any { it in '\u0780'..'\u07BF' || it in '\u0600'..'\u06FF' || it in '\u0590'..'\u05FF' }
    private fun thaana(s: String) = s.any { it in '\u0780'..'\u07BF' }
    private fun leftToRight(s: String) = s.any { it in 'A'..'Z' || it in 'a'..'z' }

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun zip(files: Map<String, String>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { z -> files.forEach { (name, text) -> z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() } }
    }.toByteArray()

    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

    private val CONTENT_TYPES = HEAD + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "<Override PartName=\"/word/numbering.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml\"/>" +
        "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/></Types>"

    private val ROOT_RELS = HEAD + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/></Relationships>"

    private val DOCUMENT_RELS = HEAD + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering\" Target=\"numbering.xml\"/></Relationships>"

    private fun core(title: String) = HEAD + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
        "xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>${esc(title)}</dc:title></cp:coreProperties>"

    /** Word's own styles, so headings are headings; Thaana in Faruma, other letters in Calibri. */
    private fun styles(): String {
        fun heading(id: String, name: String, size: Int, level: Int?) = "<w:style w:type=\"paragraph\" w:styleId=\"$id\"><w:name w:val=\"$name\"/>" +
            "<w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/><w:pPr><w:keepNext/><w:spacing w:before=\"240\" w:after=\"120\"/>" +
            (level?.let { "<w:outlineLvl w:val=\"$it\"/>" } ?: "") + "</w:pPr><w:rPr><w:b/><w:bCs/><w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/></w:rPr></w:style>"
        return HEAD + "<w:styles xmlns:w=\"$W\"><w:docDefaults><w:rPrDefault><w:rPr>" +
            "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Faruma\"/><w:sz w:val=\"24\"/><w:szCs w:val=\"24\"/>" +
            "<w:lang w:val=\"en-GB\" w:bidi=\"dv-MV\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"120\"/>" +
            "</w:pPr></w:pPrDefault></w:docDefaults>" +
            "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>" +
            heading("Title", "Title", 32, 0) + heading("Heading1", "heading 1", 28, 0) + heading("Heading2", "heading 2", 26, 1) + heading("Heading3", "heading 3", 24, 2) +
            "<w:style w:type=\"paragraph\" w:styleId=\"ListBullet\"><w:name w:val=\"List Bullet\"/><w:basedOn w:val=\"Normal\"/></w:style>" +
            "<w:style w:type=\"table\" w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/></w:style></w:styles>"
    }

    private val NUMBERING = HEAD + "<w:numbering xmlns:w=\"$W\"><w:abstractNum w:abstractNumId=\"0\"><w:lvl w:ilvl=\"0\">" +
        "<w:start w:val=\"1\"/><w:numFmt w:val=\"bullet\"/><w:lvlText w:val=\"•\"/><w:lvlJc w:val=\"left\"/>" +
        "<w:pPr><w:ind w:start=\"720\" w:hanging=\"360\"/></w:pPr></w:lvl></w:abstractNum><w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num></w:numbering>"
}
