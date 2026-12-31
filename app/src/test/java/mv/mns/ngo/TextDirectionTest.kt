package mv.mns.ngo

import mv.mns.ngo.ui.otherDirection
import org.junit.Assert.assertEquals
import org.junit.Test

/** People's words in their own direction, the app's texts in the screen's (reviewer, build 304). */
class TextDirectionTest {
    @Test
    fun wordsWhollyInTheOtherScriptReadTheirOwnWay() {
        assertEquals(false, otherDirection("Did the canes arrive?", rtlScreen = true))
        assertEquals(true, otherDirection("ކޭންތައް އައީތަ؟", rtlScreen = false))
        assertEquals(true, otherDirection("هل وصلت العصي؟", rtlScreen = false))
    }

    @Test
    fun anythingWithTheScreensOwnLettersFollowsTheScreen() {
        // A Dhivehi text beginning with an English name, as the app's texts do.
        assertEquals(null, otherDirection("Naanu ގެ ބައްދަލުވުން", rtlScreen = true))
        assertEquals(null, otherDirection("Meeting with ޢަލީ", rtlScreen = false))
        assertEquals(null, otherDirection("2027-01-15 16:00", rtlScreen = true))
        assertEquals(null, otherDirection("", rtlScreen = true))
    }
}
