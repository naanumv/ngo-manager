package mv.mns.ngo

import mv.mns.ngo.data.FinanceImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The entries export with choices: in the import's columns, importable while it keeps a date and an amount (owner, 2026-11-16). */
class FinanceExportTest {
    private val file = listOf(
        listOf("Date", "Remark", "Contact", "Cash in", "Cash out", "Entry"),
        listOf("2025-02-18", "Ticket", "Sibqathulla Ahmed", "", "1359", "e1"))

    @Test
    fun chosenColumns_inTheFilesOrder_allWhenNoneChosen() {
        assertEquals(file, FinanceImport.only(file, emptyList()))
        assertEquals(listOf(listOf("Date", "Cash out"), listOf("2025-02-18", "1359")), FinanceImport.only(file, listOf("Cash out", "Date")))
    }

    @Test
    fun importable_onlyWithADateAndAnAmount() {
        assertTrue(FinanceImport.importable(file.first()))
        assertTrue(FinanceImport.importable(listOf("Date", "Cash in")))
        assertFalse(FinanceImport.importable(listOf("Remark", "Cash out")))
        assertFalse(FinanceImport.importable(listOf("Date", "Remark")))
    }
}
