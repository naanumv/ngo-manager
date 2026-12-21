package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.LiveForm
import mv.mns.ngo.ui.rememberLiveForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Owner, 2026-12-21: every screen live, forms included (one way for every form). */
@RunWith(RobolectricTestRunner::class)
class LiveFormTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun anUntouchedFormTakesTheirChange_aTouchedOneSaysItAndKeepsTheTyping() {
        var stored by mutableStateOf("Agenda: budget")
        var typed = ""
        var live: LiveForm<String>? = null
        compose.setContent {
            var start by remember { mutableStateOf(stored) }
            live = rememberLiveForm(stored, unchangedHere = { typed == start }) { r -> typed = r; start = r }
            if (typed.isEmpty()) typed = stored
        }
        compose.waitForIdle()
        // Nothing typed here: their change is simply taken in.
        stored = "Agenda: budget, trip"
        compose.waitForIdle()
        assertEquals("Agenda: budget, trip", typed)
        assertNull(live!!.theirs)
        // Typed here, then their change: kept, and said.
        typed = "Agenda: budget, trip, fees"
        stored = "Agenda: budget, trip, camp"
        compose.waitForIdle()
        assertEquals("Agenda: budget, trip, fees", typed)
        assertEquals("Agenda: budget, trip, camp", live!!.theirs)
        // Their version, on asking.
        compose.runOnIdle { live!!.takeTheirs() }
        assertEquals("Agenda: budget, trip, camp", typed)
        assertEquals("Agenda: budget, trip, camp", live!!.base)
        assertNull(live!!.theirs)
    }
}
