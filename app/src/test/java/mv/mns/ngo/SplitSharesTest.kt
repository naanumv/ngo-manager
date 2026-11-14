package mv.mns.ngo

import mv.mns.ngo.data.SplitShares
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One payment shared out between lines (owner, 2026-11-14: a 696.00 payback split between two kinds). */
class SplitSharesTest {
    @Test
    fun theLineAddedLastTakesWhatIsLeft() {
        // Just split: line 1 still has the whole 696.00, so nothing is left for line 2 yet.
        assertEquals(listOf("696.00", ""), SplitShares.withRest(listOf("696.00", ""), 69_600, 1))
        // Line 1 changed to its own part: line 2 follows.
        assertEquals(listOf("393.40", "302.60"), SplitShares.withRest(listOf("393.40", ""), 69_600, 1))
        // A third line: it takes what the first two leave.
        assertEquals(listOf("393.40", "200.00", "102.60"), SplitShares.withRest(listOf("393.40", "200.00", "302.60"), 69_600, 2))
        // No line takes the rest (typed by hand), or no total: as typed.
        assertEquals(listOf("393.40", "100.00"), SplitShares.withRest(listOf("393.40", "100.00"), 69_600, null))
        assertEquals(listOf("393.40", "100.00"), SplitShares.withRest(listOf("393.40", "100.00"), null, 1))
    }

    @Test
    fun whatIsStillToShareOut() {
        assertEquals(0L, SplitShares.left(69_600, listOf("393.40", "302.60")))
        assertEquals(20_000L, SplitShares.left(69_600, listOf("393.40", "102.60")))
        assertEquals(-5_000L, SplitShares.left(69_600, listOf("393.40", "352.60")))
        assertEquals(69_600L, SplitShares.left(69_600, listOf("", "not a number")))
    }

    @Test
    fun removingALineMovesWhichLineTakesTheRest() {
        assertNull(SplitShares.restAfterRemoving(2, 2))
        assertEquals(1, SplitShares.restAfterRemoving(2, 0))
        assertEquals(1, SplitShares.restAfterRemoving(1, 2))
        assertNull(SplitShares.restAfterRemoving(null, 0))
    }
}
