package mv.mns.ngo

import mv.mns.ngo.ui.Dates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Dates in Dhivehi are written by the app (owner, 2026-12-07: Android wrote "2026 M12 7"). */
class DatesTest {
    @Test
    fun dhivehiDatesHaveMonthNames() {
        assertEquals("7 ޑިސެމްބަރު 2026", Dates.shown("2026-12-07", dhivehi = true))
        assertEquals("1 ޖެނުއަރީ 2026", Dates.shown("2026-01-01", dhivehi = true))
        assertEquals("ފެބުރުއަރީ 2026", Dates.month("2026-02", dhivehi = true))
        assertFalse(Dates.shown("2026-12-07", dhivehi = true).contains("M12"))
    }

    @Test
    fun theDayOfTheWeekIsTheRightOne() {
        // 7 December 2026 is a Monday, 6 December a Sunday, 5 December a Saturday.
        assertEquals("ހޯމަ، 7 ޑިސެމްބަރު 2026", Dates.full("2026-12-07", dhivehi = true))
        assertEquals("އާދިއްތަ، 6 ޑިސެމްބަރު 2026", Dates.full("2026-12-06", dhivehi = true))
        assertEquals("ހޮނިހިރު، 5 ޑިސެމްބަރު 2026", Dates.full("2026-12-05", dhivehi = true))
    }

    @Test
    fun aDateThatIsNotOneIsShownAsWritten() {
        assertEquals("someday", Dates.shown("someday", dhivehi = true))
    }
}
