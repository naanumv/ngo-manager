package mv.mns.ngo

import mv.mns.ngo.data.Fee
import mv.mns.ngo.data.FeeMath
import mv.mns.ngo.data.FeePayment
import mv.mns.ngo.data.FeeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeesTest {
    private val monthly = Fee("f1", "Membership", 10000, Fee.MONTHLY, "2027-01-31")
    private fun paid(from: String, periods: Int, cancelled: Boolean = false) =
        FeePayment("x", "p1", "Ali", "f1", from, periods, 10000L * periods, from, cancelled = cancelled)

    @Test
    fun monthsKeepTheirDay_orTheMonthsLastDay() {
        assertEquals("2027-02-28", FeeMath.periodStart(monthly, 1))
        assertEquals("2027-03-31", FeeMath.periodStart(monthly, 2))
        assertEquals("2028-02-29", FeeMath.periodStart(monthly, 13))
        assertEquals("2027-02-27", FeeMath.periodEnd(monthly, 0))
        assertEquals(0, FeeMath.periodOf(monthly, "2027-02-27"))
        assertEquals(1, FeeMath.periodOf(monthly, "2027-02-28"))
        assertEquals(-1, FeeMath.periodOf(monthly, "2027-01-30"))
    }

    @Test
    fun weeksAndYearsAndOnce() {
        val weekly = Fee("w", "Class", 500, Fee.WEEKLY, "2026-12-28")
        assertEquals("2027-01-04", FeeMath.periodStart(weekly, 1))
        assertEquals(2, FeeMath.periodOf(weekly, "2027-01-11"))
        val yearly = Fee("y", "Year", 5000, Fee.YEARLY, "2024-02-29")
        assertEquals("2025-02-28", FeeMath.periodStart(yearly, 1))
        assertEquals(1, FeeMath.periodOf(yearly, "2026-01-01"))
        val once = Fee("o", "Joining", 2000, Fee.ONCE, "2027-01-01")
        assertEquals(0, FeeMath.periodOf(once, "2030-05-05"))
        val s = FeeMath.standing(once, emptyList(), "", "", "2027-06-01")
        assertEquals(1, s.due); assertEquals(2000, s.owed)
        assertFalse(FeeMath.standing(once, listOf(FeePayment("x", "p1", "Ali", "o", "2027-01-01", 1, 2000, "2027-01-01")), "", "", "2027-06-01").behind)
    }

    @Test
    fun standing_countsFromJoining_untilToday_orLeaving() {
        // Joined in March: January and February are not theirs to pay.
        val s = FeeMath.standing(monthly, listOf(paid("2027-03-31", 2)), "2027-04-10", "", "2027-06-15")
        // Due: March 31 - April 29 (joined in it), April 30.., May 31.. (running) = 3 periods; 2 paid.
        assertEquals(3, s.due)
        assertEquals(listOf(4), s.unpaid)
        assertEquals("2027-05-30", s.paidUntil)
        assertEquals(4, s.nextPeriod)
        assertEquals(10000, s.owed)
        // A former member owes only up to when they left.
        val left = FeeMath.standing(monthly, emptyList(), "", "2027-02-10", "2027-12-01")
        assertEquals(1, left.due)
    }

    @Test
    fun cancelledPaymentsDoNotCount_andGapsAreOwed() {
        val s = FeeMath.standing(monthly, listOf(paid("2027-01-31", 1), paid("2027-02-28", 1, cancelled = true), paid("2027-03-31", 1)),
            "", "", "2027-04-01")
        assertEquals(listOf(1), s.unpaid)
        assertEquals("2027-02-27", s.paidUntil)
        assertEquals(1, s.nextPeriod)
        assertTrue(s.behind)
    }

    @Test
    fun feesForAKindOfMember_andStoppedFees() {
        val student = Fee("s", "Student", 5000, Fee.MONTHLY, "2027-01-01", kinds = listOf("Student"))
        val everyone = Fee("e", "Everyone", 10000, Fee.MONTHLY, "2027-01-01")
        val stopped = Fee("x", "Old", 100, Fee.MONTHLY, "2020-01-01", stoppedOn = "2020-02-15")
        val settings = FeeSettings("MVR", listOf(student, everyone, stopped))
        assertEquals(listOf("s", "e", "x"), settings.forKind("Student").map { it.id })
        assertEquals(listOf("e", "x"), settings.forKind("").map { it.id })
        // Stopped: only the periods up to its last day stay due.
        assertEquals(2, FeeMath.standing(stopped, emptyList(), "", "", "2027-01-01").due)
    }

    @Test
    fun datesAreChecked() {
        assertTrue(FeeMath.valid("2028-02-29"))
        assertFalse(FeeMath.valid("2027-02-29"))
        assertFalse(FeeMath.valid("29-02-2028"))
        assertEquals("2027-03-01", FeeMath.addDays("2027-02-28", 1))
    }
}
