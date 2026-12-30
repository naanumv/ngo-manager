package mv.mns.ngo

import mv.mns.ngo.ui.balancedLines
import org.junit.Assert.assertEquals
import org.junit.Test

/** Figure cards in even lines (reviewer, 2026-12-31: a third card took half a line beside an empty half). */
class BalancedLinesTest {
    @Test
    fun figuresAreLaidInEvenLinesThatFillTheWidth() {
        assertEquals(listOf(listOf(1, 2), listOf(3)), balancedLines(listOf(1, 2, 3), 2))
        assertEquals(listOf(listOf(1, 2), listOf(3, 4)), balancedLines(listOf(1, 2, 3, 4), 3))
        assertEquals(listOf(listOf(1, 2, 3), listOf(4, 5)), balancedLines(listOf(1, 2, 3, 4, 5), 3))
        assertEquals(listOf(listOf(1), listOf(2), listOf(3)), balancedLines(listOf(1, 2, 3), 1))
        assertEquals(emptyList<List<Int>>(), balancedLines(emptyList<Int>(), 2))
    }
}
