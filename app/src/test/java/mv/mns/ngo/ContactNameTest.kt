package mv.mns.ngo

import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import org.junit.Assert.assertEquals
import org.junit.Test

/** A contact's spelling corrected on their payments too (owner, 2026-11-15: Sibghathulla, Sibqathulla in the register). */
class ContactNameTest {
    private fun e(id: String, contact: String, name: String, status: String = FinanceEntry.APPROVED) =
        FinanceEntry(id, FinanceEntry.OUT, "2025-02-18", "main", emptyList(), contact = contact, contactName = name, status = status)

    @Test
    fun theirPaymentsWrittenOtherwise_notOthersNorThoseNeverChangedAgain() {
        val all = listOf(
            e("1", "k1", "Sibghathulla Ahmed"),
            e("2", "k1", "Sibqathulla Ahmed"),
            e("3", "k1", "Sibghathulla Ahmed", FinanceEntry.WAITING),
            e("4", "k1", "Sibghathulla Ahmed", FinanceEntry.CANCELLED),
            e("5", "k2", "Sibghathulla Ahmed"))
        assertEquals(listOf("1", "3"), FinanceMath.namedOtherwise(all, "k1", " Sibqathulla Ahmed ").map { it.id })
    }
}
