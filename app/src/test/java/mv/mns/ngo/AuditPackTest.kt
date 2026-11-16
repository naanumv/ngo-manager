package mv.mns.ngo

import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AuditPack
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetLine
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceDocument
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceImport
import mv.mns.ngo.data.Xlsx
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The audit pack as a whole backup (owner, 2026-11-16): exported, it imports back the same, a payment split into
 * parts, budgets and lines included, and every receipt and paper finds its payment again.
 * Robolectric: Excel files are read with Android's XML reader.
 */
@RunWith(RobolectricTestRunner::class)
class AuditPackTest {
    private val main = FinanceAccount("main", "Main account", opening = 85_470_566, openingDate = "2025-01-01")
    private val gifts = FinanceAccount("gifts", "Donation / Zakat")
    private val accounts = listOf(main, gifts)
    private val camp = Budget("b1", "Annual camp", lines = listOf(BudgetLine("meals", "Meals", "@meals"), BudgetLine("stay", "Accommodation", "@accommodation")))
    private val names = mapOf("@meals" to "Meals and refreshments", "@accommodation" to "Accommodation", "@donation" to "Donation")
    private val books = listOf(
        // One payment in two parts, on two lines of one budget.
        FinanceEntry("e1", FinanceEntry.OUT, "2025-04-05", "main", listOf(EntryLine(2_979_720, "@meals", budget = "b1", budgetLine = "meals"),
            EntryLine(4_125_000, "@accommodation", budget = "b1", budgetLine = "stay")), contactName = "Hotel", note = "Camp", receipt = true),
        FinanceEntry("e2", FinanceEntry.IN, "2025-05-01", "gifts", listOf(EntryLine(50_000, "@donation")), contactName = "Ali", note = "Gift"),
        FinanceEntry("e3", FinanceEntry.TRANSFER, "2025-06-01", "main", listOf(EntryLine(200_000)), toAccount = "gifts", note = "Moved"))
    private val photo = byteArrayOf(-1, -40, 1, 2, 3)
    private val pdf = "%PDF-1.4 bill".toByteArray()

    private fun pack(): ByteArray {
        fun file(a: FinanceAccount) = FinanceImport.asFile(a, accounts, books, listOf(camp), emptyList(), { names.getValue(it) }, opening = true)
        val e1 = books[0]
        return AuditPack.write(listOf(
            AuditPack.TABLE to Xlsx.write(listOf(listOf("ID"), listOf("e1")), "Entries"),
            AuditPack.importName(main.name) to Xlsx.write(file(main), "Entries"),
            AuditPack.importName(gifts.name) to Xlsx.write(file(gifts), "Entries"),
            AuditPack.receiptName(e1) to photo,
            AuditPack.paperName(e1, FinanceDocument.BILL, 1, pdf = true) to pdf,
            AuditPack.paperName(e1, FinanceDocument.BILL, 2, pdf = false) to photo))
    }

    @Test
    fun aPackReadsBack_eachAccountsFileAndEveryFileByItsPayment() {
        val read = AuditPack.read(pack())!!
        // A name with "/" is made safe in the file name, and still found for its account.
        assertEquals(listOf("Main account", "Donation - Zakat"), read.files.keys.toList())
        assertTrue(read.fileFor(gifts) != null && read.fileFor(main.copy(name = "MAIN ACCOUNT")) != null)
        assertNull(read.fileFor(FinanceAccount("x", "Savings")))
        assertArrayEquals(photo, read.receipts.getValue("e1"))
        assertEquals(listOf("e1" to true, "e1" to false), read.papers.map { it.entry to it.pdf })
        assertEquals(listOf("2025-04-05 e1 bill.pdf", "2025-04-05 e1 bill 2.jpg"), read.papers.map { AuditPack.paperFileName(it) })
        assertEquals(3, read.filesFor(setOf("e1")))
        assertEquals(0, read.filesFor(setOf("e2")))
    }

    @Test
    fun anExcelFileOrAnyOtherZipIsNotAPack() {
        assertNull(AuditPack.read(Xlsx.write(listOf(listOf("Date", "Cash in")), "Entries")))
        assertNull(AuditPack.read(AuditPack.write(listOf("notes.txt" to "hello".toByteArray()))))
        assertNull(AuditPack.read("Date,Cash in".toByteArray()))
    }

    @Test
    fun theRoundTrip_splitsBudgetsAndLinesComeBackTheSame_andFilesFollowTheirPayment() {
        val read = AuditPack.read(pack())!!
        val kinds = names.entries.associate { (k, v) -> v.lowercase() to k }
        fun import(a: FinanceAccount, existing: List<FinanceEntry> = emptyList()) = FinanceImport.check(read.fileFor(a)!!, a.id, Actor("u", "naanu@x.mv"),
            "Naanu", existing = existing, budgets = listOf(camp), kindNames = kinds, accounts = accounts)
        val intoMain = import(main)
        assertEquals(emptyList<Any>(), intoMain.problems)
        assertEquals(85_470_566L to "2025-01-01", intoMain.opening)
        fun essence(e: FinanceEntry) = listOf(e.type, e.date, e.account, e.toAccount, e.contactName, e.note,
            e.lines.map { listOf(it.amount, it.kind, it.budget, it.budgetLine) })
        assertEquals(listOf(books[0], books[2]).map(::essence), intoMain.ready.map { essence(it.entry) })
        // Each payment keeps its Entry, which is how its receipt and papers find it after the import.
        assertEquals(listOf("e1", "e3"), intoMain.ready.map { it.group })
        assertEquals(3, read.filesFor(intoMain.ready.map { it.group }.toSet()))
        // The other account: its gift, and the transfer already in from the main account's side is left out.
        val intoGifts = import(gifts, existing = intoMain.ready.map { it.entry })
        assertEquals(listOf(essence(books[1])), intoGifts.ready.map { essence(it.entry) })
        assertTrue(intoGifts.duplicates.isNotEmpty())
    }
}
