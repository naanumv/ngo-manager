package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityMember
import mv.mns.ngo.data.ActivityRules
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.activities.ActivitiesList
import mv.mns.ngo.ui.activities.ActivitiesListScreen
import mv.mns.ngo.ui.activities.ActivityDetailsScreen
import mv.mns.ngo.ui.activities.ActivityEditScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The activity log: recorded with choices, remembered names, and series suggested for related sessions. */
@RunWith(RobolectricTestRunner::class)
class ActivitiesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val session1 = Activity("a1", "2026-09-01", "@workshop", Activity.HELD, partners = listOf("Elections Commission"),
        series = "Disability Act validation", members = listOf(ActivityMember("p1", "Aminath Ali")))
    private val meeting = Activity("a2", "2026-10-05", "@meeting", Activity.ATTENDED, title = "Board meeting", place = "Hithadhoo")
    private val settings = ActivitySettings(partners = listOf("Elections Commission", "Addu City Council"), places = listOf("Hithadhoo"))
    private val members = listOf(Person("p1", "Aminath Ali"), Person("p2", "Hassan Moosa"))

    /** Taps a button; buttons in a page's fixed top area are not in the scrolling part, so they are not scrolled to. */
    private fun tap(text: String) {
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun relatedSessionsAreSuggestedAsOneSeries() {
        assertEquals("Disability Act validation", ActivityRules.suggestedSeries(listOf(session1, meeting), "@workshop", listOf("elections commission")))
        assertNull(ActivityRules.suggestedSeries(listOf(session1), "@meeting", listOf("Elections Commission")))
        assertEquals(listOf("Disability Act validation"), ActivityRules.seriesNames(listOf(meeting, session1)))
    }

    @Test
    fun searchFindsNamesPartnersAndPlaces() {
        assertEquals(listOf(session1), ActivityRules.matching(listOf(session1, meeting), "aminath"))
        assertEquals(listOf(meeting), ActivityRules.matching(listOf(session1, meeting), "hithadhoo"))
    }

    @Test
    fun repeatingKeepsEverythingButTheDateAndNotes() {
        val again = ActivityRules.repeat(session1.copy(notes = "Went well"), "2026-10-24")
        assertEquals(session1.copy(id = "", date = "2026-10-24"), again)
    }

    @Test
    fun partnersAndPlacesAreRemembered_mostRecentFirst() {
        val after = settings.remembering(meeting.copy(partners = listOf("Police"), place = "Feydhoo"))
        assertEquals(listOf("Police", "Elections Commission", "Addu City Council"), after.partners)
        assertEquals(listOf("Feydhoo", "Hithadhoo"), after.places)
    }

    @Test
    fun recordingIsDoneWithChoices_andTheSeriesIsSuggested() {
        var saved: Activity? = null
        compose.setContent {
            NgoTheme { ActivityEditScreen(null, listOf(session1), settings, members, busy = false, notice = null, onSave = { saved = it }, onCancel = {}) }
        }
        tap("Add")
        compose.onNodeWithText("Please choose the kind of activity.").assertExists()
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        compose.chooseFromDropDown("Add a partner", "Elections Commission")
        compose.onNodeWithText("Chosen as part of Disability Act validation, like earlier ones of this kind with this partner. Change it below if not.")
            .assertExists()
        tap("We took part")
        compose.onNode(hasText("0 members chosen") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Hassan Moosa") and isToggleable()).performScrollTo().performClick()
        tap("Done, 1 chosen")
        tap("Add")
        val activity = saved!!
        assertEquals("@workshop", activity.kind)
        assertEquals(Activity.TOOK_PART, activity.involvement)
        assertEquals(listOf("Elections Commission"), activity.partners)
        assertEquals(listOf(ActivityMember("p2", "Hassan Moosa")), activity.members)
        assertEquals("Disability Act validation", activity.series)
    }

    @Test
    fun theListGroupsByMonthAndOpensEachActivity() {
        val opened = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                ActivitiesListScreen(ActivitiesList.Loaded(listOf(session1, meeting)), canEdit = true, notice = null, returnTo = null,
                    onAdd = {}, onOpen = { opened += it.id }, onKinds = {}, onReload = {}, onBack = {})
            }
        }
        compose.onNode(hasText("Activities") and isHeading).assertExists()
        compose.onNode(hasText("Record an activity") and hasClickAction()).assertExists()
        compose.onNode(hasText("We attended", substring = true) and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf("a2"), opened)
    }

    @Test
    fun anActivityReadsAsOneLinePerPart() {
        compose.setContent {
            NgoTheme { ActivityDetailsScreen(session1, canEdit = true, busy = false, notice = null, onEdit = {}, onRepeat = {}, onDelete = {}, onBack = {}) }
        }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Members who took part: Aminath Ali")).assertExists()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Part of a series: Disability Act validation")).assertExists()
        tap("Record it again for today")
    }
}
