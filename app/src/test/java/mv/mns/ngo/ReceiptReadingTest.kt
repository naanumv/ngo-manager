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
    fun aBmlReceipt_aRemarkOverSeveralLinesIsOneNote_andTheLogoAndFooterAreLeftOut() {
        // As the phone read the owner's BML receipt (2026-11-10): the labels' column first, then the values; the
        // sail logo read as "4"; the remark on four lines, the bank's name below it.
        val receipt = listOf(
            Line("Status", 57, 600, 160, 640), Line("Reference", 57, 740, 225, 780), Line("Transaction date", 57, 880, 337, 920),
            Line("From", 57, 1020, 142, 1060), Line("To", 57, 1160, 95, 1200), Line("Amount", 57, 1300, 187, 1340),
            Line("Remarks", 57, 1537, 202, 1577), Line("4", 415, 60, 555, 195), Line("Transfer BML", 372, 260, 596, 300),
            Line("MVR 700.00", 270, 380, 700, 450), Line("SUCCESS", 702, 595, 912, 645), Line("BLAZ331897547693", 462, 735, 912, 785),
            Line("10/11/2026 14:12", 530, 875, 912, 925), Line("7703700617001", 551, 1015, 912, 1065),
            Line("7730000152737", 551, 1155, 912, 1205), Line("MVR 700.00", 646, 1295, 912, 1345),
            Line("bvism awareness camp 3 ge", 312, 1440, 912, 1485), Line("Bank of Maldives", 331, 1940, 639, 1980),
            Line("2 team nembaraku practise", 335, 1503, 912, 1548), Line("session ah aumah male", 419, 1566, 912, 1611),
            Line("aumuge kharadhu", 528, 1629, 912, 1674))
        val found = ReceiptReading.read(receipt)
        val remark = "bvism awareness camp 3 ge 2 team nembaraku practise session ah aumah male aumuge kharadhu"
        assertEquals(listOf(remark), found.remarks)
        assertEquals(listOf("2026-11-10"), found.dates)
        assertEquals(listOf(70_000L), found.amounts)
        assertEquals(listOf("BLAZ331897547693"), found.references)
        // Account numbers are not people.
        assertTrue(found.to.isEmpty() && found.from.isEmpty())
        // Read out as the receipt shows it: each label with its value, the bank's name last.
        val text = ReceiptReading.readable(receipt)
        assertEquals("Status: SUCCESS", text.first { it.startsWith("Status") })
        assertEquals("Remarks: $remark", text.first { it.startsWith("Remarks") })
        assertEquals("Bank of Maldives", text.last())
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
