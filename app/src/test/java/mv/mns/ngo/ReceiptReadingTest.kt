package mv.mns.ngo

import mv.mns.ngo.data.ReceiptReading
import mv.mns.ngo.data.ReceiptReading.Line
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bank transfer receipts as the phone reads them, turned into what the entry form needs (owner, 2026-11-10). */
class ReceiptReadingTest {

    @Test
    fun aReceiptWithLabelAndValueOnOneLine() {
        val found = ReceiptReading.read(listOf(
            Line("Transfer Receipt"), Line("Status SUCCESS"), Line("Reference FT26033K7QW2"),
            Line("Transaction date 02/02/2026 17:05"), Line("From MOHAMED ALI SAEED"), Line("To HASSAN ALI"),
            Line("7730000000017"), Line("Amount MVR 2,000.00"), Line("Remarks BVISM Arabi class 2025 batch one - 1 vana inaamu")))
        assertEquals(listOf("2026-02-02"), found.dates)
        assertEquals(listOf(200_000L), found.amounts)
        assertEquals("MVR", found.currency)
        assertEquals(listOf("FT26033K7QW2"), found.references)
        assertEquals(listOf("Hassan Ali"), found.to)
        assertEquals(listOf("Mohamed Ali Saeed"), found.from)
        assertEquals(listOf("BVISM Arabi class 2025 batch one - 1 vana inaamu"), found.remarks)
    }

    @Test
    fun aReceiptInTwoColumns_eachLabelGetsTheValueBesideIt() {
        // The phone reads the labels' column and the values' column apart; their places on the picture pair them.
        fun at(text: String, left: Int, row: Int) = Line(text, left, row * 40, left + 200, row * 40 + 30)
        val found = ReceiptReading.read(listOf(
            at("Transaction Date", 10, 1), at("Reference No", 10, 2), at("Beneficiary Name", 10, 3), at("Amount", 10, 4), at("Purpose", 10, 5),
            at("16 Feb 2025", 400, 1), at("BLAZ123456789", 400, 2), at("ALI AHMED", 400, 3), at("MVR 700.00", 400, 4), at("Podium mic hire", 400, 5)))
        assertEquals("2025-02-16", found.dates.first())
        assertEquals(listOf(70_000L), found.amounts)
        assertEquals(listOf("BLAZ123456789"), found.references)
        assertEquals(listOf("Ali Ahmed"), found.to)
        assertEquals(listOf("Podium mic hire"), found.remarks)
    }

    @Test
    fun twoAmountsAreBothOffered_andAccountNumbersAreNeverAmounts() {
        val found = ReceiptReading.read(listOf(Line("Amount MVR 1,500.00"), Line("Fee MVR 10.00"), Line("Savings MVR 7730000000017")))
        assertEquals(listOf(150_000L, 1_000L), found.amounts)
    }

    @Test
    fun datesInEveryUsualWay() {
        assertEquals("2026-02-02", ReceiptReading.dateIn("Date: Feb 02, 2026 5:05 PM"))
        assertEquals("2025-04-05", ReceiptReading.dateIn("05-04-2025"))
        assertEquals("2026-11-10", ReceiptReading.dateIn("2026-11-10T13:00"))
        assertEquals(null, ReceiptReading.dateIn("No date here"))
    }

    @Test
    fun wordsThatOnlyStartLikeALabelAreNotLabels() {
        // "Today" is not "To", "Total" not "To": nothing found for who it was paid to.
        val found = ReceiptReading.read(listOf(Line("Today's transfer"), Line("Total MVR 500.00")))
        assertTrue(found.to.isEmpty())
        assertEquals(listOf(50_000L), found.amounts)
    }
}
