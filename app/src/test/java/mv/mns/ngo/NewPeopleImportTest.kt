package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.finance.NewPeoplePage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Importing money: which new contacts are people, ticked on one page before anything is saved (owner, 2026-12-01). */
@RunWith(RobolectricTestRunner::class)
class NewPeopleImportTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun eachNewContactIsTickedOrNotAndTheCountSaysHowMany() {
        val ticks = mutableListOf<Pair<String, Boolean>>()
        var done = false
        compose.setContent {
            NgoTheme { NewPeoplePage(listOf("Ali Ahmed" to true, "City Taxi Pvt Ltd" to false), onTick = { n, on -> ticks += n to on }, onDone = { done = true }) }
        }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.contains("2 new contacts. People: 1. Shops, companies or offices: 1."))
        compose.tapRow("City Taxi Pvt Ltd")
        assertEquals(listOf("City Taxi Pvt Ltd" to true), ticks)
        compose.tapRow("Done, back to the import")
        assertTrue(done)
    }
}
