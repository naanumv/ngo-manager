package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.ui.meetings.FORM_RECORD
import mv.mns.ngo.ui.meetings.MeetingPage
import mv.mns.ngo.ui.meetings.MeetingRights
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A held meeting's record in parts (reviewer, 2026-12-27): each part its own page, saved from any of them. */
@RunWith(RobolectricTestRunner::class)
class MeetingPartsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val rights = MeetingRights(canRecord = true, inGroup = true, canPlan = true, isChair = true, isMinuteTaker = false,
        canStart = true, chairKeys = emptySet(), approvers = emptyList(), approvalsNeeded = 0, noApproval = true,
        myEmail = "aminath@example.org", myName = "Aminath")

    @Test
    fun aHeldMeetingOpensAsItsPartsAndEachPartIsItsOwnPage() {
        val m = Meeting("m1", "2026-12-20", held = true, present = listOf("m:1"), decisions = listOf(Decision("d1", "Hold the camp in March")))
        var saved: Meeting? = null
        compose.setContent { NgoTheme { MeetingPage(m, Group("ex", "Executive committee"), listOf("m:1" to "Ali", "m:2" to "Sara"), rights,
            FORM_RECORD, saveLabel = "Save", busy = false, notice = null, onSave = { saved = it }, onSend = null, minutesOf = { emptyList() },
            onBack = {}) } }
        // The overview: the parts, each with what it holds; no part's fields yet.
        compose.onNodeWithText("Parts of the record").performScrollTo()
        compose.onNodeWithText("Present: 1. Apologies: 0.").assertExists()
        compose.onNodeWithText("What was decided", substring = true).assertDoesNotExist()
        // A part opens on its own, under its own heading, and comes back to the parts.
        compose.onNodeWithText("Decisions").performScrollTo().performClick()
        compose.onNodeWithText("Executive committee meeting: Decisions").assertExists()
        compose.onNodeWithText("1. Hold the camp in March", substring = true).assertExists()
        compose.onNodeWithText("Parts of the record").assertDoesNotExist()
        compose.onNodeWithText("Back to the parts").performScrollTo().performClick()
        compose.onNodeWithText("Parts of the record").assertExists()
        // Saved from the overview with everything in it.
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf("Hold the camp in March"), saved?.decisions?.map { it.text })
    }

    /** Owner, 2026-12-30: a meeting recorded without marking anyone said everyone came; now it asks first. */
    @Test
    fun aHeldMeetingWithNobodyMarkedPresentIsNotSaved() {
        val m = Meeting("m2", "2026-12-20", held = true)
        var saved: Meeting? = null
        compose.setContent { NgoTheme { MeetingPage(m, Group("ex", "Executive committee"), listOf("m:1" to "Ali", "m:2" to "Sara"), rights,
            FORM_RECORD, saveLabel = "Save", busy = false, notice = null, onSave = { saved = it }, onSend = null, minutesOf = { emptyList() },
            onBack = {}) } }
        compose.onNodeWithText("Present: 0. Apologies: 0.").performScrollTo().assertExists()
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(null, saved)
        compose.onNodeWithText("Mark who was present first: nobody is marked yet.").assertExists()
    }

    @Test
    fun theMinutesReadAsADocumentWithItsPartsAsHeadings() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.meetings.MinutesPage("Executive committee meeting", listOf("Present", "Aminath Ali", "",
            "Decisions", "1. Hold the camp in March"), null, onBack = {}, headings = setOf("Present", "Decisions")) } }
        val rows = compose.classicRows()
        assertEquals(listOf("Present", "Aminath Ali", "Decisions", "1. Hold the camp in March"), rows.take(4))
        // The part names are headings, so TalkBack moves through the minutes by part.
        compose.runOnUiThread {
            val list = compose.classicList()
            val view = list.adapter.getView(0, null, list)
            assertEquals(true, view.isAccessibilityHeading)
        }
    }

    @Test
    fun aHeldOfficialJointMeetingOffersAddToActivities() {
        // Owner, 2026-12-27 (build 280): not seen on an approved joint meeting kept by the committee.
        val m = Meeting("m1", "2026-12-21", held = true, status = Meeting.APPROVED, present = listOf("m:1"), jointWith = listOf("hg"),
            discussed = listOf(mv.mns.ngo.data.Discussed("x", "Plans")))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.meetings.MeetingView(m, Group("ed", "Education committee"), listOf("m:1" to "Ali"), rights,
            busy = false, notice = null, tasks = null, minutes = { emptyList() }, onApprove = {}, onCorrection = {}, onChange = {}, onStart = null,
            onJoinLive = null, onCancelMeeting = null, onRecordIt = null, onRemove = null, onBack = {}, toActivities = mv.mns.ngo.ui.meetings.ActivityLink(onAdd = {}), onCommitteeNote = {}) } }
        org.junit.Assert.assertTrue(compose.classicRows().toString(), "Add to Activities" in compose.classicRows().joinToString("|"))
        // A note for the committee about it, in its own notes (no second kind of private note).
        org.junit.Assert.assertTrue(compose.classicRows().toString(), "Write a committee note about this meeting" in compose.classicRows().joinToString("|"))
    }

    @Test
    fun aMemberSendsApologiesAndThePlannerAnswersThem() {
        // Owner, 2026-12-29: apologies from the meeting, with a reason; the planner accepts or not.
        val m = Meeting("m1", "2027-01-20", held = false)
        val waiting = mv.mns.ngo.data.Apology("sara@bvism.mv", "Sara", "Travelling")
        var sent: String? = null
        var answered: Pair<String, Boolean>? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.meetings.MeetingView(m, Group("ed", "Education committee"), listOf("m:1" to "Ali"), rights,
            busy = false, notice = null, tasks = null, minutes = { emptyList() }, onApprove = {}, onCorrection = {}, onChange = null, onStart = null,
            onJoinLive = null, onCancelMeeting = null, onRecordIt = null, onRemove = null, onBack = {},
            apologies = mv.mns.ngo.ui.meetings.Apologies(mv.mns.ngo.data.Apology("aminath@example.org", "Aminath", "At a workshop", "accepted"), true, listOf(waiting), onSend = { sent = it }, onWithdraw = {},
                onAnswer = { a, yes -> answered = a.email to yes })) } }
        val rows = compose.classicRows()
        org.junit.Assert.assertTrue(rows.toString(), "Sara: Travelling. Waiting for an answer." in rows)
        compose.tapRow("Accept apologies from Sara")
        assertEquals("sara@bvism.mv" to true, answered)
        org.junit.Assert.assertTrue(rows.toString(), "Your apologies: At a workshop. Accepted." in rows)
        // Changing the reason opens the writing page with it, under its own heading; sending asks again.
        compose.tapRow("Change the reason")
        compose.onNodeWithText("Send apologies").assertExists()
        compose.onNodeWithText("Send").performScrollTo().performClick()
        assertEquals("At a workshop", sent)
    }

    @Test
    fun approvedMinutesReadByOneWhoDoesNotRecordStillOfferAddToActivities() {
        // Owner, 2026-12-27 (build 281): the owner, not the committee's minute taker, reads approved meetings as
        // minutes, and "Add to Activities" was only on the recorders' page.
        val m = Meeting("m1", "2026-12-21", held = true, status = Meeting.APPROVED, present = listOf("m:1"))
        var added = false
        compose.setContent { NgoTheme { mv.mns.ngo.ui.meetings.MinutesPage("Executive committee meeting", listOf("Present", "Ali"), null, onBack = {},
            first = mv.mns.ngo.ui.meetings.activityRow(m, mv.mns.ngo.ui.meetings.ActivityLink(onAdd = { added = true }), busy = false)) } }
        assertEquals("Add to Activities", compose.classicRows().first())
        compose.tapRow("Add to Activities")
        org.junit.Assert.assertTrue(added)
    }

    @Test
    fun aJointMeetingKeptByAnotherCommitteeReadsNameFirstAsOwnMeetingsDo() {
        // Owner, 2026-12-27: in Hingaa committee the joint meeting began with its date, its own meetings with their name.
        var row: ClassicRow.Item? = null
        compose.setContent { NgoTheme { row = mv.mns.ngo.ui.meetings.jointRow(mv.mns.ngo.data.JointMeeting("m1", "tc", "thauleemee committee",
            "2026-12-21", "Keerithi Quraana Behey Qaumee Marukaza Eku", held = true), "open") {} } }
        compose.waitForIdle()
        assertEquals("Keerithi Quraana Behey Qaumee Marukaza Eku", row!!.line)
        assertEquals("Dec 21, 2026. Kept by thauleemee committee.", row!!.detail)
    }

    @Test
    fun oneWhoCannotRecordActivitiesSendsTheMeetingThereAndIsToldItWaits() {
        // Owner, 2026-12-27: a minute taker or chair without the right to record activities sends it, to be added.
        val m = Meeting("m1", "2026-12-21", held = true, status = Meeting.APPROVED, present = listOf("m:1"))
        var sent = false
        val waiting = androidx.compose.runtime.mutableStateOf<Boolean?>(null)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.meetings.MinutesPage("Executive committee meeting", listOf("Present", "Ali"), null, onBack = {},
            first = mv.mns.ngo.ui.meetings.activityRow(m, mv.mns.ngo.ui.meetings.ActivityLink(sent = waiting.value, onSend = { sent = true }), busy = false)) } }
        assertEquals("Send to Activities", compose.classicRows().first())
        compose.tapRow("Send to Activities")
        org.junit.Assert.assertTrue(sent)
        waiting.value = true
        compose.waitForIdle()
        assertEquals("Sent to Activities, waiting to be added.", compose.classicRows().first())
    }
}
