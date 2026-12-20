package mv.mns.ngo.ui.classes

import android.graphics.Color
import android.text.Layout
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.ui.documents.DocumentPdf

/**
 * A report card as a PDF page, laid out as universities issue them (owner, 2026-12-06: "clear and professional, like
 * the university reports generated"): the organisation and title, who and which class, a table of each part with its
 * weight and the points given, the total, grade and attendance, and when it was issued.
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
        /** Grade and attendance, one a line, after the table. */
        val after: List<String>,
        val footer: String,
        val rtl: Boolean,
        /** Who released it (name and their position and committee) and their signature (owner, 2026-12-20). */
        val signer: Pair<String, String>? = null,
        val signature: ByteArray? = null
    )

    /**
     * The card as a PDF in the organisation's [look] and the class's card [design] (owner, 2026-12-18), through the one
     * document painter: the heading, the title, who and which class, the table, the total, grade and attendance, and
     * when it was issued.
     */
    fun make(card: Card, look: OrgLook = OrgLook(), design: DocDesign = DocDesign()): ByteArray =
        DocumentPdf.make(look, design, card.organisation, card.rtl, body(card))

    /** The card's first page as a picture: the live preview of a report card design. */
    fun firstPage(card: Card, look: OrgLook, design: DocDesign, scale: Float = 1.8f) =
        DocumentPdf.firstPage(look, design, card.organisation, card.rtl, scale, body(card))

    internal fun body(card: Card): DocumentPdf.Writer.() -> Unit = {
        title(card.title)
        card.about.forEach { text(it, 12f, after = 3f) }
        gap(8f)
        table(listOf(0.56f, 0.20f, 0.24f), DocumentPdf.Row(listOf(card.head.name, card.head.weight, card.head.points)),
            card.rows.map { DocumentPdf.Row(listOf(it.name, it.weight, it.points), it.bold, it.indent) },
            DocumentPdf.Row(listOf(card.total.name, card.total.weight, card.total.points), bold = true))
        gap(6f)
        card.after.forEach { text(it, 12f, after = 5f) }
        card.signer?.let { signatures(listOf(it), listOf(card.signature)) }
        gap(10f)
        text(card.footer, 9f, align = Layout.Alignment.ALIGN_CENTER, color = Color.DKGRAY)
        }
}
