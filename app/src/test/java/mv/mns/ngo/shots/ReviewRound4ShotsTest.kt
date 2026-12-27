package mv.mns.ngo.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AnnualReport
import mv.mns.ngo.data.Cleared
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Discussed
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.data.TestCounts
import mv.mns.ngo.data.TestPiece
import mv.mns.ngo.ui.home.ClearTestsPage
import mv.mns.ngo.ui.meetings.FORM_RECORD
import mv.mns.ngo.ui.meetings.MeetingPage
import mv.mns.ngo.ui.meetings.MeetingRights
import mv.mns.ngo.ui.reports.Filled
import mv.mns.ngo.ui.reports.ReportPage
import mv.mns.ngo.ui.reports.SectionPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of the screens changed after the reviewer's review of build 275, for the next review (they check nothing).
 * Example data only; written to build/screenshots-round4.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class ReviewRound4ShotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bmp)) }
        File("build/screenshots-round4").apply { mkdirs() }.resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // With a quorum of half, so the attendance part shows it.
    private val ex = Group("ex", "Executive committee", quorum = mv.mns.ngo.data.Quorum(50))
    private val rights = MeetingRights(canRecord = true, inGroup = true, canPlan = true, isChair = true, isMinuteTaker = false,
        canStart = true, chairKeys = emptySet(), approvers = emptyList(), approvalsNeeded = 0, noApproval = true,
        myEmail = "aminath@example.org", myName = "Aminath Ali")
    private val people = listOf("m:1" to "Aminath Ali", "m:2" to "Hussain Shareef", "m:3" to "Mariyam Nisha", "m:4" to "Ahmed Rasheed",
        "m:5" to "Fathimath Zahra")
    private val meeting = Meeting("m1", "2026-12-20", held = true, time = "20:30", place = "BVISM office, Hithadhoo",
        present = listOf("m:1", "m:2", "m:3", "m:4"), apologies = listOf("m:5"),
        discussed = listOf(Discussed("n1", "Awareness camp places", "Three islands offered to host the camp.")),
        decisions = listOf(Decision("d1", "Hold the awareness camp in March 2027"), Decision("d2", "Approve the camp budget of 40,000 MVR")),
        followUps = listOf(FollowUp("f1", "Book the boat", "Hussain Shareef", "2027-01-15", decision = "d1")),
        minutes = "The chair thanked everyone.")

    private fun meetingPage(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        MeetingPage(meeting, ex, people, rights, FORM_RECORD, saveLabel = "Save", busy = false, notice = null, onSave = {}, onSend = null,
            minutesOf = { emptyList() }, onBack = {}) } }

    @Test fun r01_meetingParts() { meetingPage(); shot("01 A held meeting's record: what is recorded so far, and its parts") }
    @Test fun r02_meetingPartsScrolled() {
        meetingPage()
        compose.onNodeWithText("Cancel").performScrollTo()
        shot("02 A held meeting's record, scrolled to the end: the last parts and its buttons")
    }
    @Test fun r03_meetingDecisions() { meetingPage(); compose.onNodeWithText("Decisions").performScrollTo().performClick(); shot("03 One part on its own page: Decisions") }
    @Test fun r04_meetingAttendance() {
        meetingPage()
        compose.onNodeWithText("Who was there").performScrollTo().performClick()
        compose.onNodeWithText("Quorum", substring = true).performScrollTo()
        shot("04 One part on its own page: Who was there, with the quorum")
    }
    @Test fun r05_meetingDark() { meetingPage(dark = true); shot("05 A held meeting's record, dark") }
    @Test fun r06_meetingLargest() { RuntimeEnvironment.setFontScale(2f); meetingPage(); shot("06 A held meeting's record, text at 200 percent") }
    @Test @Config(qualifiers = "dv-w390dp-h844dp-xxhdpi") fun r07_meetingDhivehi() { meetingPage(); shot("07 A held meeting's record, Dhivehi") }

    private fun committee(dark: Boolean = false) = compose.setContent { NgoTheme(dark = dark) {
        mv.mns.ngo.ui.access.GroupView(ex, listOf(ex), 7, mine = true, notice = null, meetingsOn = true, focusId = null, onMeetings = {},
            onPeople = {}, onNotices = {}, onTasks = {}, onChange = {}, onBack = {},
            meetings = listOf(meeting, meeting.copy(id = "m2", date = "2026-11-02"), Meeting("m3", "2026-12-30", held = false, time = "20:30")),
            today = "2026-12-27") } }

    @Test fun r08_committee() { committee(); shot("08 A committee's page: its dashboard") }
    @Test fun r09_committeeDark() { committee(dark = true); shot("09 A committee's page, dark") }
    @Test fun r10_committeeLargest() { RuntimeEnvironment.setFontScale(2f); committee(); shot("10 A committee's page, text at 200 percent") }

    private val sections = listOf(ReportSection("a", "Information about the organisation"), ReportSection("b", "Activities of the year"),
        ReportSection("c", "Meetings held"), ReportSection("d", "Income and expenditure"), ReportSection("e", "Plans for next year"))
    private val report = AnnualReport("2026", sections, texts = mapOf("a" to "BVISM was registered in 2010.", "b" to "Awareness camps in three atolls."),
        done = listOf("a"))

    @Test fun r11_report() { compose.setContent { NgoTheme { ReportPage(report, canEdit = true, notice = null, returnTo = null, busyWith = { emptyList() },
        onSection = {}, onRead = {}, onFormat = {}, onBack = {}) } }; shot("11 Annual report: its completion, and the next section one tap away") }
    @Test fun r12_reportDark() { compose.setContent { NgoTheme(dark = true) { ReportPage(report, canEdit = true, notice = null, returnTo = null,
        busyWith = { emptyList() }, onSection = {}, onRead = {}, onFormat = {}, onBack = {}) } }; shot("12 Annual report, dark") }
    @Test fun r13_reportWriting() {
        compose.setContent { NgoTheme { SectionPage(report, sections[1], canEdit = true, busy = false, notice = null, filled = Filled.Written,
            draft = "Our camps:\n• Laamu atoll\n• Thaa atoll", onDraft = {}, choose = null, focusChoose = false, onChoose = {}, saved = "",
            onWords = { _, _ -> }, onDone = {}, onBack = {}) } }
        compose.onNodeWithText("Start a list item").performScrollTo()
        shot("13 Writing a section: the buttons that put the marks in")
    }

    private val counts = TestCounts(mapOf(TestPiece.FINANCE_ENTRIES to 140, TestPiece.FINANCE_BUDGETS to 4, TestPiece.ACTIVITIES to 30))
    @Test fun r14_clearing() { compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false, result = null,
        onClear = { _, _, _ -> }, onBack = {}) } }; shot("14 Clear test entries: short introduction, nothing ticked") }
    @Test fun r15_clearingResult() { compose.setContent { NgoTheme { ClearTestsPage(Result.success(counts), busy = false,
        result = Cleared(setOf(TestPiece.FINANCE_ENTRIES), TestPiece.ACTIVITIES, mv.mns.ngo.R.string.error_no_internet), onClear = { _, _, _ -> },
        onBack = {}, onRetry = {}) } }; shot("15 Clear test entries: the result, part by part, and Try the rest again") }

    @Test fun r16_minutesReading() {
        compose.setContent { NgoTheme {
            val template = mv.mns.ngo.ui.meetings.minutesTemplateOf(null, true)
            val lines = mv.mns.ngo.data.Minutes.write(template, meeting, ex.name, people.toMap(), mv.mns.ngo.ui.Dates::full, outside = false)
            mv.mns.ngo.ui.meetings.MinutesPage("Executive committee meeting", lines, "Draft: not yet approved.", onBack = {}, headings = template.headings)
        } }
        shot("16 Reading the minutes: a document with its parts as headings")
    }
    @Test fun r17_meetingPartsWords() { meetingPage(); compose.onNodeWithText("Parts of the record").performScrollTo(); shot("17 A held meeting's parts, each said in words") }
}
