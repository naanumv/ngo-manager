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
    fun aRemarkOfSevenLines_allOfItIsTheNote_andAReferenceReadInTwoPiecesIsOne() {
        // The owner's second BML receipt (2026-11-10): the remark's first line is nearer "Amount" than "Remarks",
        // and the reference was read as "BLAZ3888849" and "17976".
        val receipt = listOf(
            Line("Status", 45, 465, 121, 495), Line("Reference", 45, 571, 169, 601), Line("Transaction date", 45, 678, 255, 708),
            Line("From", 45, 785, 108, 815), Line("To", 45, 892, 73, 922), Line("Amount", 45, 999, 140, 1029),
            Line("Remarks", 45, 1240, 154, 1270), Line("4", 304, 45, 416, 158), Line("Transfer BML", 278, 208, 440, 238),
            Line("MVR 700.00", 204, 300, 516, 355), Line("SUCCESS", 523, 460, 675, 500), Line("BLAZ3888849", 349, 565, 560, 605),
            Line("17976", 565, 566, 675, 604), Line("20/07/2026 12:49", 399, 672, 675, 712), Line("7703700617001", 416, 780, 675, 818),
            Line("7701240005001", 416, 886, 675, 926), Line("MVR 700.00", 483, 993, 675, 1033),
            Line("bvism awareness camp 1 2026", 201, 1100, 675, 1138), Line("ge team members thakuge", 268, 1145, 675, 1183),
            Line("therein event ah dhiumah male", 201, 1190, 675, 1228), Line("annan jehey 5 faraaiythakuge", 222, 1235, 675, 1273),
            Line("therein membareh real king", 256, 1280, 675, 1318), Line("loanch gai f nilandhooin male", 218, 1325, 675, 1363),
            Line("aumuge kharadhu.,", 384, 1370, 675, 1408), Line("Bank of Maldives", 246, 1615, 475, 1648))
        val found = ReceiptReading.read(receipt)
        assertEquals(listOf("bvism awareness camp 1 2026 ge team members thakuge therein event ah dhiumah male annan jehey 5 " +
            "faraaiythakuge therein membareh real king loanch gai f nilandhooin male aumuge kharadhu.,"), found.remarks)
        assertEquals(listOf("BLAZ388884917976"), found.references)
        assertEquals(listOf(70_000L), found.amounts)
        assertEquals(listOf("2026-07-20"), found.dates)
        assertEquals("Amount: MVR 700.00", ReceiptReading.readable(receipt).first { it.startsWith("Amount") })
    }

    @Test
    fun aBmlStatementReceipt_minusAmount_referenceBeforeTransactionId_andPostDate() {
        // The owner's third BML receipt (2026-11-10), the kind saved from the account's history.
        val receipt = listOf(
            Line("Status", 45, 462, 121, 492), Line("Transaction ID", 45, 566, 224, 596), Line("Post date", 45, 670, 162, 700),
            Line("Transaction date", 45, 774, 255, 804), Line("From", 45, 878, 108, 908), Line("Reference", 45, 982, 169, 1012),
            Line("Amount", 45, 1085, 140, 1115), Line("Description", 45, 1189, 186, 1219), Line("4", 304, 45, 416, 158),
            Line("Transfer successful", 246, 208, 476, 238), Line("3,100.00", 255, 300, 466, 355), Line("MVR", 322, 365, 398, 400),
            Line("SUCCESS", 523, 457, 675, 497), Line("FT26312QLVWK\\B26", 338, 561, 675, 601), Line("08/11/2026", 497, 665, 675, 705),
            Line("08/11/2026", 497, 769, 675, 809), Line("7703700617001", 416, 873, 675, 913), Line("BLAZ61619", 350, 977, 520, 1017),
            Line("1391527", 525, 978, 675, 1016), Line("MVR -3,100.00", 440, 1080, 675, 1120),
            Line("08-11-2026 13-16-23", 327, 1184, 675, 1222), Line("FATHIMATH ZIHNA", 369, 1229, 675, 1267),
            Line("Internet Banking", 420, 1272, 675, 1310), Line("Bank of Maldives", 246, 1510, 475, 1543))
        val found = ReceiptReading.read(receipt)
        assertEquals(310_000L, found.amounts.first())
        assertTrue(100_00L !in found.amounts)
        assertEquals(listOf("BLAZ616191391527", "FT26312QLVWK\\B26"), found.references)
        assertEquals(listOf("2026-11-08"), found.dates)
        assertEquals(listOf("08-11-2026 13-16-23 FATHIMATH ZIHNA Internet Banking"), found.remarks)
    }

    @Test
    fun amountsAreTakenWhole() {
        assertEquals(310_000L, ReceiptReading.amountIn("MVR -3,100.00"))
        assertEquals(150_000L, ReceiptReading.amountIn("Rf 1,500"))
        assertEquals(null, ReceiptReading.amountIn("08/11/2026"))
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
