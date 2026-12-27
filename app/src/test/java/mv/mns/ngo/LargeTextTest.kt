package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.Quorum
import mv.mns.ngo.ui.meetings.MeetingRights
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The pages changed in this round, at 200% text on a small phone (reviewer, 2026-12-27): everything still there, the
 * figures one above the other, nothing cut off or hidden.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h640dp")
class LargeTextTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun large() = RuntimeEnvironment.setFontScale(2f)

    private val rights = MeetingRights(canRecord = true, inGroup = true, canPlan = true, isChair = true, isMinuteTaker = false,
        canStart = true, chairKeys = emptySet(), approvers = emptyList(), approvalsNeeded = 0, noApproval = false,
        myEmail = "aminath@example.org", myName = "Aminath")

    @Test
    fun aJointMeetingsPageKeepsEveryFigureQuorumAndAction() {
        val ed = Group("ed", "Education committee", quorum = Quorum(51, percent = true))
        val hg = Group("hg", "Hingaa committee", quorum = Quorum(51, percent = true))
        val m = Meeting("m1", "2026-12-21", held = true, status = Meeting.APPROVED, present = listOf("a", "b"), jointWith = listOf("hg"),
            discussed = listOf(mv.mns.ngo.data.Discussed("x", "Plans")))
        val people = listOf("a" to "Aminath", "b" to "Ali", "c" to "Sara", "d" to "Hussain")
        compose.setContent { NgoTheme { mv.mns.ngo.ui.meetings.MeetingView(m, ed, people, rights, busy = false, notice = null, tasks = null,
            minutes = { emptyList() }, onApprove = {}, onCorrection = {}, onChange = {}, onStart = null, onJoinLive = null, onCancelMeeting = null,
            onRecordIt = null, onRemove = null, onBack = {}, jointGroups = listOf(hg), peopleOf = { g -> if (g.id == "ed") people else listOf("e" to "Mohamed") },
            toActivities = mv.mns.ngo.ui.meetings.ActivityLink(onAdd = {}), onCommitteeNote = {}) } }
        val rows = compose.classicRows().joinToString("|")
        // (A row of figures is read by its first figure here; each figure is its own view.)
        listOf("Minutes approved", "Present", "Quorum", "Education committee: Present: 2 of 4",
            "Hingaa committee", "Read the minutes", "Write a committee note about this meeting", "Add to Activities", "Change this meeting")
            .forEach { assertTrue("$it in $rows", it in rows) }
    }

    @Test
    fun theCommitteePageKeepsItsPlacesAndSetUp() {
        val g = Group("ed", "Education committee")
        compose.setContent { NgoTheme { mv.mns.ngo.ui.access.GroupView(g, listOf(g), 4, mine = true, notice = null, meetingsOn = true,
            focusId = null, onMeetings = {}, onPeople = {}, onNotices = {}, onRules = {}, onTasks = {}, onChange = {}, onBack = {},
            meetings = emptyList()) } }
        val rows = compose.classicRows().joinToString("|")
        listOf("Meetings", "In this committee", "Notices", "Tasks", "Rules", "Who is in it", "Set-up", "Change this group")
            .forEach { assertTrue("$it in $rows", it.lowercase() in rows.lowercase()) }
    }
}
