package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.NoticeAudience
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.data.TaskMath
import mv.mns.ngo.data.TaskPart
import mv.mns.ngo.data.WorkTask
import mv.mns.ngo.ui.tasks.AnswerPage
import mv.mns.ngo.ui.tasks.FOR_ME
import mv.mns.ngo.ui.tasks.TaskListPage
import mv.mns.ngo.ui.tasks.TaskPage
import mv.mns.ngo.ui.tasks.peopleIn
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.SimpleDateFormat
import java.util.Locale

/** Tasks as at work: what waits for whom, lateness, on-time records, who gives tasks, and the screens. */
@RunWith(RobolectricTestRunner::class)
class TasksTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = "2027-01-10"
    private val president = "president@ngo.mv"
    private val secretary = "secretary@ngo.mv"
    private val media = "media@ngo.mv"
    private fun task(id: String, to: List<String>, due: String = "", parts: Map<String, TaskPart> = emptyMap(), giver: String = president,
                     priority: String = WorkTask.NORMAL, mode: String = WorkTask.EACH) =
        WorkTask(id, "Task $id", due = due, giver = giver, giverName = "Aishath", to = to, toNames = to.map { it.substringBefore('@') },
            parts = parts, priority = priority, mode = mode)
    private fun day(s: String) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).parse(s)

    @Test
    fun myTasks_lateFirst_thenByDate_thenPriority_andOnlyOpenOnes() {
        val tasks = listOf(
            task("later", listOf(secretary), due = "2027-02-01", parts = mapOf(secretary to TaskPart(WorkTask.ACCEPTED))),
            task("urgent", listOf(secretary), due = "2027-02-01", priority = WorkTask.URGENT, parts = mapOf(secretary to TaskPart(WorkTask.WORKING))),
            task("late", listOf(secretary), due = "2027-01-05", parts = mapOf(secretary to TaskPart(WorkTask.WORKING))),
            task("done", listOf(secretary), due = "2027-01-01", parts = mapOf(secretary to TaskPart(WorkTask.DONE))),
            task("submitted", listOf(secretary), due = "2027-01-01", parts = mapOf(secretary to TaskPart(WorkTask.SUBMITTED))))
        assertEquals(listOf("late", "urgent", "later"), TaskMath.myOpen(tasks, secretary, today).map { it.id })
        assertTrue(TaskMath.late(tasks[2], secretary, today))
        // Submitted is not late any more: it waits for the giver.
        assertFalse(TaskMath.late(tasks[4], secretary, today))
    }

    @Test
    fun moreTimeGiven_isThatPersonsDate_andTheGiversCheckList_isWhatNeedsThem() {
        val t = task("t", listOf(secretary, media), due = "2027-01-05", parts = mapOf(
            secretary to TaskPart(WorkTask.WORKING, due = "2027-01-20"),
            media to TaskPart(WorkTask.SUBMITTED)))
        assertFalse(TaskMath.late(t, secretary, today))
        assertEquals("2027-01-20", t.dueOf(secretary))
        assertEquals(listOf("t" to media), TaskMath.forGiver(listOf(t), president).map { it.first.id to it.second })
        assertEquals(Triple(0, 2, 0), TaskMath.progress(t, today))
        // New to me: to accept or decline; sent back: to do again. My own tasks never wait as new.
        val new = task("n", listOf(secretary))
        val back = task("b", listOf(secretary), parts = mapOf(secretary to TaskPart(WorkTask.RETURNED)))
        val own = task("o", listOf(secretary), giver = secretary)
        assertEquals(listOf("n", "b"), TaskMath.toAnswer(listOf(new, back, own), secretary).map { it.id })
    }

    @Test
    fun onTime_countsSubmittingByTheDate_asTheServerTimedIt() {
        val onTime = task("a", listOf(media), due = "2027-01-05", parts = mapOf(media to TaskPart(WorkTask.DONE, at = day("2027-01-05 18:00"))))
        val late = task("b", listOf(media), due = "2027-01-05", parts = mapOf(media to TaskPart(WorkTask.DONE, at = day("2027-01-06 09:00"))))
        val open = task("c", listOf(media), due = "2027-01-05", parts = mapOf(media to TaskPart(WorkTask.WORKING)))
        assertEquals(1 to 2, TaskMath.onTime(listOf(onTime, late, open), media))
        assertNull(TaskMath.onTime(listOf(open), media))
    }

    @Test
    fun aTogetherTask_hasOnePart_forEveryoneInIt() {
        val t = task("t", listOf(secretary, media), mode = WorkTask.TOGETHER, parts = mapOf(WorkTask.ALL to TaskPart(WorkTask.WORKING)))
        assertEquals(WorkTask.WORKING, t.partOf(media).status)
        assertEquals(listOf(WorkTask.ALL), t.keys)
    }

    @Test
    fun whoGivesTasks_everyoneInTheCommittee_unlessItChoosesPlaces() {
        val sec = AccessEntry(secretary, true, false, emptyList())
        val out = AccessEntry("someone@ngo.mv", true, false, emptyList())
        val g = Group("g1", "Executive committee", people = listOf(GroupPerson("k1", "Ali", email = secretary, position = "gp1")), chairs = listOf("gp1"))
        assertTrue(TaskMath.givesIn(g, sec))
        assertFalse(TaskMath.givesIn(g, out))
        assertFalse(TaskMath.givesIn(g.copy(taskGivers = NoticeAudience.PLACES, taskGiverPlaces = listOf("gp2")), sec))
        assertTrue(TaskMath.givesIn(g.copy(taskGivers = NoticeAudience.CHAIRS), sec))
        assertFalse(TaskMath.givesIn(g.copy(closed = true), sec))
        // A group of all members starts with its chairs giving tasks.
        assertEquals(NoticeAudience.CHAIRS, Group("ga", "General assembly", allMembers = true).taskGivers)
    }

    @Test
    fun aTaskIsForTheCommitteesPeople_andItsPositionHolders() {
        val g = Group("g1", "Executive committee", people = listOf(GroupPerson("k1", "Ali", email = secretary), GroupPerson("k2", "Guest")),
            orgPositions = listOf("president"))
        val holders = listOf(OfficeHolder(president, "president", "President", "Aishath"), OfficeHolder(media, "media", "Media", "Hassan"))
        assertEquals(listOf(president to "Aishath", secretary to "Ali"), peopleIn("g1", listOf(g), holders, "me@ngo.mv", "Me"))
        assertEquals(listOf("me@ngo.mv" to "Me"), peopleIn(FOR_ME, listOf(g), holders, "me@ngo.mv", "Me"))
    }

    @Test
    fun theList_putsNewTasksFirst_andOffersGivingOne() {
        val tasks = listOf(task("new", listOf(secretary)), task("mine", listOf(secretary), due = "2027-01-05", parts = mapOf(secretary to TaskPart(WorkTask.WORKING))))
        var gave = 0
        compose.setContent { NgoTheme { TaskListPage(tasks, secretary, today, false, null, null, null, { "" }, emptySet(), false,
            onOpen = {}, onGive = { gave++ }, onFinished = {}, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.indexOf("New task to answer (1)") < rows.indexOf("My tasks (1)"))
        assertTrue(compose.classicHeading("New task to answer (1)"))
        compose.tapRow("Give a task")
        assertEquals(1, gave)
    }

    @Test
    fun aNewTask_isAcceptedOrDeclined_andTheGiverSeesEachPerson() {
        val t = task("t", listOf(secretary, media), due = "2027-01-20", parts = mapOf(media to TaskPart(WorkTask.SUBMITTED, note = "Posted on Facebook")))
        val answers = mutableListOf<String>()
        compose.setContent { NgoTheme { TaskPage(t, emptyList(), secretary, today, false, null, "Executive committee", managesIt = false,
            onAnswer = { answers += it }, onDecide = {}, onDoneMine = {}, onChange = {}, onCancel = {}, onComment = {}, onBack = {}) } }
        assertTrue(compose.classicHeading("Your part"))
        compose.tapRow("Accept")
        compose.tapRow("This isn't mine")
        assertEquals(listOf(WorkTask.ACCEPTED, WorkTask.DECLINED), answers)
        assertFalse(compose.classicRows().any { it == "Each person" })
    }

    @Test
    fun theGiver_opensEachPersonsPart() {
        val t = task("t", listOf(secretary, media), parts = mapOf(media to TaskPart(WorkTask.SUBMITTED, note = "Posted")))
        val opened = mutableListOf<String>()
        compose.setContent { NgoTheme { TaskPage(t, emptyList(), president, today, false, null, "", managesIt = true,
            onAnswer = {}, onDecide = { opened += it }, onDoneMine = {}, onChange = {}, onCancel = {}, onComment = {}, onBack = {}) } }
        assertTrue(compose.classicHeading("Each person"))
        compose.tapRow("media")
        assertEquals(listOf(media), opened)
        assertTrue(compose.classicRows().contains("Cancel the task"))
    }

    @Test
    fun decliningNeedsAReason() {
        var sent: String? = null
        compose.setContent { NgoTheme { AnswerPage(task("t", listOf(secretary)), WorkTask.DECLINED, secretary, false, null,
            onSend = { note, _ -> sent = note }, onCancel = {}) } }
        compose.onNode(hasText("Decline the task") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText("Write a few words first.").assertExists()
        assertNull(sent)
        compose.type("Why", "The media coordinator does this")
        compose.onNode(hasText("Decline the task") and hasClickAction()).performScrollTo().performClick()
        assertEquals("The media coordinator does this", sent)
    }

    @Test
    fun aRepeatingTaskComesAgain_onePeriodLater_keepingTheDayWhereItCan() {
        assertEquals("2027-01-17", TaskMath.nextDue("2027-01-10", WorkTask.WEEKLY, today))
        assertEquals("2027-02-28", TaskMath.nextDue("2027-01-31", WorkTask.MONTHLY, today))
        assertEquals("2028-01-10", TaskMath.nextDue("2027-01-10", WorkTask.YEARLY, today))
        assertEquals("2027-02-10", TaskMath.nextDue("", WorkTask.MONTHLY, today))
        // It comes again once finished for everyone (declined parts aside), never when all declined.
        val t = task("t", listOf(secretary, media))
        assertFalse(TaskMath.finished(t.copy(parts = mapOf(secretary to TaskPart(WorkTask.DONE)))))
        assertTrue(TaskMath.finished(t.copy(parts = mapOf(secretary to TaskPart(WorkTask.DONE), media to TaskPart(WorkTask.DECLINED)))))
        assertFalse(TaskMath.finished(t.copy(parts = mapOf(secretary to TaskPart(WorkTask.DECLINED), media to TaskPart(WorkTask.DECLINED)))))
    }

    @Test
    fun theOverview_showsWhatIsLate_dueThisWeek_stuck_toApprove_andEachPersonsLoad() {
        val tasks = listOf(
            task("late", listOf(secretary), due = "2027-01-05", parts = mapOf(secretary to TaskPart(WorkTask.WORKING))),
            task("week", listOf(media), due = "2027-01-15"),
            task("later", listOf(media), due = "2027-03-01", parts = mapOf(media to TaskPart(WorkTask.STUCK))),
            task("review", listOf(secretary), parts = mapOf(secretary to TaskPart(WorkTask.SUBMITTED))),
            task("own", listOf(president), due = "2027-01-01"))
        val o = TaskMath.overview(tasks, today)
        assertEquals(listOf("late"), o.late.map { it.id })
        assertEquals(listOf("week"), o.thisWeek.map { it.id })
        assertEquals(listOf("later"), o.stuck.map { it.id })
        assertEquals(listOf("review"), o.toReview.map { it.id })
        // The one with something late first; one's own personal tasks are nobody's business.
        assertEquals(listOf(secretary, media), o.people.map { it.email })
        assertEquals(1, o.people.first().late)
        assertEquals(mapOf(secretary to 1, media to 2), TaskMath.openCounts(tasks.filter { it.id != "own" }))
    }

    @Test
    fun theChecklistIsTickedInOnesOwnPart_andTheGiverSeesHowFarEachIs() {
        val t = task("t", listOf(secretary, media), parts = mapOf(secretary to TaskPart(WorkTask.WORKING, checked = listOf(0)),
            media to TaskPart(WorkTask.ACCEPTED))).copy(checklist = listOf("Collect receipts", "Write the report"), repeat = WorkTask.MONTHLY)
        val ticked = mutableListOf<List<Int>>()
        compose.setContent { NgoTheme { TaskPage(t, emptyList(), secretary, today, false, null, "", managesIt = false,
            onAnswer = {}, onDecide = {}, onDoneMine = {}, onChange = {}, onCancel = {}, onComment = {}, onBack = {},
            onTick = { ticked += it }) } }
        assertTrue(compose.classicHeading("Steps (2)"))
        assertTrue(compose.classicRows().any { it.contains("Repeats every month") })
        compose.tapRow("2. Write the report")
        assertEquals(listOf(listOf(0, 1)), ticked)
    }

    @Test
    fun eachPersonIsSaidWithTheirPositions() {
        val g = Group("g1", "Executive committee", positions = listOf(mv.mns.ngo.data.GroupPosition("gp1", "Secretary")),
            people = listOf(GroupPerson("k1", "Ali", email = secretary, position = "gp1")))
        val holders = listOf(OfficeHolder(president, "president", "President", "Aishath"))
        assertEquals(mapOf(president to "President", secretary to "Secretary"), mv.mns.ngo.ui.tasks.rolesOf(listOf(g), holders))
    }

    @Test
    fun theMinutesListTheTasksGivenAtTheMeeting() {
        val m = mv.mns.ngo.data.Meeting("m1", "2027-01-05")
        val template = mv.mns.ngo.data.MinutesTemplate(parts = mv.mns.ngo.data.MinutesTemplate.PARTS.map { mv.mns.ngo.data.TemplatePart(it, heading = it) },
            title = "[group]", byVote = "", byAll = "", byMost = "", passed = "", notPassed = "", kept = "")
        val lines = mv.mns.ngo.data.Minutes.write(template, m, "Executive committee", emptyMap(), { it }, outside = false,
            tasks = listOf(task("t", listOf(secretary), due = "2027-01-20")))
        assertTrue(lines.any { it == "1. Task t, secretary, 2027-01-20" })
    }

    /** The form in parts; steps, repeating and priority folded until wanted, and open when a task uses one. */
    @Test
    fun theTaskFormFoldsChoicesMostTasksDoNotNeed() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.tasks.GiveTaskPage(null, listOf(mv.mns.ngo.ui.tasks.GivingPlace(mv.mns.ngo.ui.tasks.FOR_ME, "Me")),
            { listOf("me@x.mv" to "Me") }, busy = false, notice = null, onGive = {}, onCancel = {}) } }
        compose.onNodeWithText("The task").assertExists()
        compose.onNodeWithText("More choices").assertDoesNotExist()
        compose.onNodeWithText("More choices: steps, repeating, priority").performScrollTo().performClick()
        compose.onNodeWithText("More choices").performScrollTo().assertExists()
    }
}
