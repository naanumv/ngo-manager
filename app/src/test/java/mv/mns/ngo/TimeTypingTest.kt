package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.Times
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Owner, 2026-12-21: a time is typed first (the clock is hard for some, and read wrongly in Dhivehi). */
@RunWith(RobolectricTestRunner::class)
class TimeTypingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun typedTimes_inTwentyFourAndTwelveHours() {
        assertEquals("18:30", Times.typed("18", "30", null))
        assertEquals("09:00", Times.typed("9", "", null))
        assertNull(Times.typed("24", "00", null))
        assertNull(Times.typed("18", "60", null))
        assertEquals("18:30", Times.typed("6", "30", pm = true))
        assertEquals("00:15", Times.typed("12", "15", pm = false))
        assertEquals("12:00", Times.typed("12", "0", pm = true))
        assertNull(Times.typed("13", "00", pm = true))
        assertEquals("18:30", Times.shown("18:30", twentyFour = true))
    }

    @Test
    fun theTimeIsTyped_andTheClockIsOneTapAway() {
        var time by mutableStateOf<String?>(null)
        compose.setContent { NgoTheme { TimeChoice("Begins at", time) { time = it } } }
        compose.onNodeWithText("Begins at", useUnmergedTree = true).performClick()
        val app = compose.activity
        val twentyFour = android.text.format.DateFormat.is24HourFormat(app)
        // The hour and minutes are asked first, the clock one tap away; nothing typed is said, not saved.
        compose.onNodeWithText(app.getString(R.string.time_use_clock)).assertExists()
        compose.onNodeWithText(app.getString(R.string.choice_done)).performClick()
        compose.onNodeWithText(app.getString(if (twentyFour) R.string.time_wrong_24 else R.string.time_wrong_12)).assertExists()
        assertNull(time)
    }
}
