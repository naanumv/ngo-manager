package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.data.Contact
import mv.mns.ngo.ui.finance.SortContactsPage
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
        compose.onNodeWithText("Done, back to the import").performClick()
        assertTrue(done)
    }

    @Test
    fun sortingContacts_savesWhoArePeopleAndWhoAreNot_andThoseSaidNotPeopleAreNotAskedAgain() {
        val contacts = listOf(Contact("c1", "Ali Ahmed"), Contact("c2", "Seagull Cafe"), Contact("c3", "Dhiraagu", notPerson = true),
            Contact("c4", "Hawwa", member = "m1"))
        var saved: Pair<List<String>, List<String>>? = null
        compose.setContent {
            NgoTheme { SortContactsPage(contacts, emptySet(), busy = false, notice = null, onKeep = { p, n -> saved = p.map { it.id } to n.map { it.id } }, onBack = {}) }
        }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.none { it.startsWith("Dhiraagu") || it.startsWith("Hawwa") })
        compose.onNodeWithText("Save: 1 people, 1 not people").performClick()
        assertEquals(listOf("c1") to listOf("c2"), saved)
    }
}
