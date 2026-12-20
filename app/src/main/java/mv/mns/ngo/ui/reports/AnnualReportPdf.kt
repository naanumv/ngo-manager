package mv.mns.ngo.ui.reports

import android.text.Layout
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.documents.DocumentPdf

/**
 * The annual report as an official document (owner, 2026-12-20: "polished and official, by default the official way, the
 * ministry's format"): a cover with the organisation's letterhead, the report's title, the organisation and its details;
 * a contents page with each section's page; then each section on a new page in the format's order, its words laid out as
 * the Word file lays them out (paragraphs, lists, small headings, tables). Every page numbered. The sections and their order
 * are the organisation's own format, changed whenever the ministry's changes.
 */
object AnnualReportPdf {
    /** The words it is made with, in the app's language. */
    data class Words(val contents: String, val section: String, val page: String)

    fun make(look: OrgLook, design: DocDesign, orgName: String, title: String, cover: List<String>, parts: List<Pair<String, String>>,
             words: Words, rtl: Boolean): ByteArray {
        // Made twice: the first time finds where each section starts, the second writes those pages in the contents.
        val starts = HashMap<Int, Int>()
        val ink = design.on(look).main.takeIf { mv.mns.ngo.data.Looks.readableOnPaper(it) } ?: android.graphics.Color.BLACK
        fun body(pages: Map<Int, Int>?): DocumentPdf.Writer.() -> Unit = {
            coverBody(title, orgName, cover, ink)()
            startPage()
            text(words.contents, 18f, bold = true, color = ink, after = 10f)
            table(listOf(0.82f, 0.18f), DocumentPdf.Row(listOf(words.section, words.page)),
                parts.mapIndexed { i, (heading, _) -> DocumentPdf.Row(listOf(heading, pages?.get(i)?.toString() ?: "")) }, null)
            parts.forEachIndexed { i, (heading, text) ->
                startPage()
                starts[i] = pageNo
                text(heading, 15f, bold = true, color = ink, after = 4f)
                rule(strong = true)
                gap(4f)
                blocks(text)
            }
        }
        DocumentPdf.make(look, design, orgName, rtl, body(null))
        return DocumentPdf.make(look, design, orgName, rtl, body(starts.toMap()))
    }

    /** The cover's words: the title, the organisation and its details, centred down the page. Also the designer's page. */
    fun coverBody(title: String, orgName: String, cover: List<String>, ink: Int): DocumentPdf.Writer.() -> Unit = {
        gap(150f)
        text(title, 26f, bold = true, align = Layout.Alignment.ALIGN_CENTER, color = ink, after = 18f)
        text(orgName, 16f, bold = true, align = Layout.Alignment.ALIGN_CENTER, after = 10f)
        cover.filter { it.isNotBlank() }.forEach { text(it, 13f, align = Layout.Alignment.ALIGN_CENTER, after = 6f) }
    }

    /**
     * A section's words, laid out as [reportDocument] lays them out: a line starting with "•" or "- " a list item; lines with
     * " | " between parts a table (the first row its heading; a row with only its first part a group title); a short line
     * ending with ":" a small heading; other lines paragraphs.
     */
    private fun DocumentPdf.Writer.blocks(words: String) {
        val rows = mutableListOf<List<String>>()
        fun flushTable() {
            if (rows.isEmpty()) return
            val width = rows.maxOf { it.size }
            val full = rows.map { it + List(width - it.size) { "" } }
            table(List(width) { 1f / width }, DocumentPdf.Row(full.first()),
                full.drop(1).map { r -> DocumentPdf.Row(r, bold = width > 1 && r.drop(1).all { it.isEmpty() }) }, null)
            gap(6f)
            rows.clear()
        }
        words.lines().forEach { raw ->
            val line = raw.trim()
            when {
                TABLE.containsMatchIn(line) -> rows += line.split(TABLE).map { it.trim() }
                else -> {
                    flushTable()
                    when {
                        line.isEmpty() -> gap(4f)
                        line.startsWith("•") || line.startsWith("- ") -> text("•  " + line.removePrefix("•").removePrefix("- ").trim(), 11.5f, after = 3f)
                        line.endsWith(":") && line.length <= 80 -> text(line, 12f, bold = true, after = 3f)
                        else -> text(line, 11.5f, after = 5f)
                    }
                }
            }
        }
        flushTable()
    }

    private val TABLE = Regex("\\s\\|\\s?|\\s?\\|\\s")
}
