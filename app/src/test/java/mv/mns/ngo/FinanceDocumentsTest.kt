package mv.mns.ngo

import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceDocument
import mv.mns.ngo.data.FinanceDocuments
import mv.mns.ngo.data.FinanceDocumentsSource
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The papers behind payments (owner, 2026-11-14): PDFs kept whole in pieces, and the bill rule. */
class FinanceDocumentsTest {
    @Test
    fun aPdfIsKeptExactly_inPiecesUnderTheLimit() {
        val pdf = ByteArray(2_000_001) { (it % 251).toByte() }
        val pieces = FinanceDocuments.pieces(pdf)
        assertEquals(3, pieces.size)
        assertTrue(pieces.all { it.size <= FinanceDocuments.PIECE })
        assertArrayEquals(pdf, FinanceDocuments.joined(pieces))
        assertEquals(1, FinanceDocuments.pieces(ByteArray(10)).size)
    }

    @Test
    fun onlyARealPdfIsTakenAsOne() {
        assertTrue(FinanceDocuments.looksLikePdf("%PDF-1.7 ...".toByteArray()))
        assertFalse(FinanceDocuments.looksLikePdf("<html>".toByteArray()))
        assertFalse(FinanceDocuments.looksLikePdf(ByteArray(2)))
    }

    @Test
    fun aPaperIsReadBackAsItWasWritten() {
        val d = FinanceDocument("d", FinanceDocument.QUOTATION, FinanceDocuments.PDF, "quote.pdf", 1234, 1, request = "r1", requestBy = "a@b.mv",
            addedByName = "Ali", addedOn = "2026-11-14")
        assertEquals(d, FinanceDocumentsSource.read("d", FinanceDocumentsSource.write(d)))
    }

    @Test
    fun theBillRule_aboveItsAmount_fromItsDay_moneyOutOnly() {
        val s = FinanceSettings(billOver = 100_000, billFrom = "2026-11-14")
        fun out(id: String, amount: Long, date: String = "2026-11-20", type: String = FinanceEntry.OUT, request: String = "") =
            FinanceEntry(id, type, date, "main", listOf(EntryLine(amount)), request = request)
        val bill = FinanceDocument("d1", FinanceDocument.BILL, FinanceDocuments.JPEG, "photo.jpg", 10, 1, entry = "big")
        assertTrue(FinanceDocuments.needsBill(out("big", 150_000), s, emptyList()))
        assertFalse(FinanceDocuments.needsBill(out("big", 150_000), s, listOf(bill)))
        // A transfer slip is not a bill.
        assertTrue(FinanceDocuments.needsBill(out("big", 150_000), s, listOf(bill.copy(kind = FinanceDocument.SLIP))))
        // At or below the amount, before the rule's day, money in, or no rule: not asked.
        assertFalse(FinanceDocuments.needsBill(out("small", 100_000), s, emptyList()))
        assertFalse(FinanceDocuments.needsBill(out("old", 150_000, date = "2026-11-13"), s, emptyList()))
        assertFalse(FinanceDocuments.needsBill(out("in", 150_000, type = FinanceEntry.IN), s, emptyList()))
        assertFalse(FinanceDocuments.needsBill(out("big", 150_000), FinanceSettings(), emptyList()))
        // The bill kept with the request it pays counts.
        val onRequest = bill.copy(entry = "", request = "r1")
        assertFalse(FinanceDocuments.needsBill(out("paid", 150_000, request = "r1"), s, listOf(onRequest)))
    }
}
