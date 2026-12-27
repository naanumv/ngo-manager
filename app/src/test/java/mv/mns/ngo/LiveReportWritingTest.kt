package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AnnualReport
import mv.mns.ngo.data.ReportSection
import mv.mns.ngo.ui.reports.Filled
import mv.mns.ngo.ui.reports.SectionPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * An annual report section is written live (owner, 2026-12-18): the words save a moment after typing stops, with no
 * Save button; a colleague's words come in at once; and when both wrote at the same time nothing is saved over theirs.
 */
@RunWith(RobolectricTestRunner::class)
class LiveReportWritingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val section = ReportSection("s1", "Our year")

    private fun page(report: () -> AnnualReport, saved: () -> String, theirs: () -> String?, draft: () -> String?,
                     words: MutableList<String>, done: MutableList<Boolean>) {
        compose.setContent {
            NgoTheme {
                SectionPage(report(), section, canEdit = true, busy = false, notice = null, filled = Filled.Written, draft = draft(), onDraft = {},
                    choose = null, focusChoose = false, onChoose = {}, saved = saved(), onWords = { w, _ -> words += w }, onDone = { done += it },
                    onBack = {}, theirs = theirs())
            }
        }
    }

    @Test
    fun wordsSaveOnceTypingStops_withNoSaveButton_andDoneIsSavedAtOnce() {
        val words = mutableListOf<String>()
        val done = mutableListOf<Boolean>()
        compose.mainClock.autoAdvance = false
        page({ AnnualReport("2026", listOf(section)) }, { "" }, { null }, { null }, words, done)
        compose.mainClock.advanceTimeBy(100)
        compose.type("The section's words", "We held 12 awareness sessions.  ")
        compose.mainClock.advanceTimeBy(500)
        assertTrue("not while still typing", words.isEmpty())
        compose.mainClock.advanceTimeBy(1500)
        assertEquals(listOf("We held 12 awareness sessions."), words)
        compose.mainClock.autoAdvance = true
        compose.onNode(hasText("Save") and hasClickAction()).assertDoesNotExist()
        compose.onNodeWithText("Your words are saved as you write, and everyone working on the report sees them.").assertExists()
        compose.onNode(hasText("This section is done", substring = true)).also { runCatching { it.performScrollTo() } }.performClick()
        assertEquals(listOf(true), done)
    }

    @Test
    fun aColleaguesWordsComeInAtOnce_whileThisPersonIsNotTyping() {
        var report by mutableStateOf(AnnualReport("2026", listOf(section), texts = mapOf("s1" to "First words.")))
        var theirs by mutableStateOf<String?>(null)
        val words = mutableListOf<String>()
        page({ report }, { "First words." }, { theirs }, { null }, words, mutableListOf())
        compose.runOnIdle { report = report.copy(texts = mapOf("s1" to "Aishath's words.")); theirs = "Aishath's words." }
        assertEquals("Aishath's words.", compose.field("The section's words").text.toString())
        assertTrue("taking theirs saves nothing", words.isEmpty())
    }

    @Test
    fun whenBothWroteAtOnce_theirWordsAreShown_andNothingIsSavedOverThem() {
        val words = mutableListOf<String>()
        page({ AnnualReport("2026", listOf(section), texts = mapOf("s1" to "Their words.")) }, { "" }, { "Their words." }, { "My words." },
            words, mutableListOf())
        compose.mainClock.advanceTimeBy(3000)
        assertTrue(words.isEmpty())
        assertEquals("My words.", compose.field("The section's words").text.toString())
        compose.onNode(hasText("Their saved words")).assertExists()
    }

    @Test
    fun theReportPageOpensWithItsCompletionAndTheNextSectionToWorkOn() {
        // Reviewer, 2026-12-27: a completion dashboard, incomplete sections easy to find.
        val sections = listOf(ReportSection("a", "About us"), ReportSection("b", "Activities"), ReportSection("c", "Finance"))
        val r = AnnualReport("2026", sections, texts = mapOf("a" to "Done words.", "b" to "Some words."), done = listOf("a"))
        var opened: String? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.reports.ReportPage(r, canEdit = true, notice = null, returnTo = null, busyWith = { emptyList() },
            onSection = { opened = it }, onRead = {}, onFormat = null, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Done\n1") })
        assertTrue(rows.toString(), "2. Activities. Being written. Some words." in rows && "3. Finance. Not written yet" in rows)
        compose.runOnUiThread {
            val list = compose.classicList()
            val row = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) as android.view.View }
                .first { it is android.view.ViewGroup && ((it.getChildAt(0) as? android.widget.TextView)?.text?.toString() == "Continue: Activities") }
            (row as android.view.ViewGroup).getChildAt(0).performClick()
        }
        assertEquals("b", opened)
    }

    @Test
    fun formattingButtonsPutTheMarksWhereTheCursorIs() {
        // Reviewer, 2026-12-27: no need to learn "•", "|" or the colon.
        val words = mutableListOf<String>()
        page({ AnnualReport("2026", listOf(section)) }, { "" }, { null }, { null }, words, mutableListOf())
        compose.type("The section's words", "Our camps")
        compose.onNodeWithText("End this line as a small heading").performScrollTo().performClick()
        compose.onNodeWithText("Start a list item").performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2500)
        assertTrue(words.toString(), words.last().startsWith("Our camps:\n\n•"))
    }
    @Test
    fun approvalIsSaidOnlyFromTheDecisionMarkedAsApprovingTheReport() {
        // Reviewer, 2026-12-27: linked to its decision, never found by words; who voted and how.
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val vote = mv.mns.ngo.data.Decision("d", "Annual report approved", how = mv.mns.ngo.data.Decision.BY_VOTE, inFavour = 30, against = 2,
            abstained = 1, approvesReport = "2025")
        val agm = mv.mns.ngo.data.Meeting("g", "2026-02-10", held = true, kind = mv.mns.ngo.data.Meeting.ANNUAL, present = (1..40).map { "m:$it" },
            decisions = listOf(vote))
        val lines = mv.mns.ngo.ui.reports.approvalLines(context, listOf(agm), "2025", null)
        assertTrue(lines.first(), "33 members voted, 30 for, 2 against, 1 abstained" in lines.first())
        // A decision with "report" in its words but not marked: still to be approved, not claimed.
        val unmarked = mv.mns.ngo.ui.reports.approvalLines(context, listOf(agm.copy(decisions = listOf(vote.copy(approvesReport = "")))), "2025", null)
        assertEquals(context.getString(R.string.reports_fill_approval_pending), unmarked.first())
        // Marked but voted down: not approved.
        val lost = mv.mns.ngo.ui.reports.approvalLines(context, listOf(agm.copy(decisions = listOf(vote.copy(inFavour = 2, against = 30)))), "2025", null)
        assertEquals(context.getString(R.string.reports_fill_approval_pending), lost.first())
    }

    @Test
    fun aReportNotYetApprovedIsSavedAsADraft_sayingWhichSectionsAreNotFinished() {
        // Owner, 2026-12-27: Word at any time, with "Draft, not yet approved" at the top.
        val vote = mv.mns.ngo.data.Decision("d", "Annual report approved", approvesReport = "2025")
        val agm = mv.mns.ngo.data.Meeting("g", "2026-02-10", held = true, kind = mv.mns.ngo.data.Meeting.ANNUAL, decisions = listOf(vote))
        assertTrue(mv.mns.ngo.ui.reports.reportApproval(listOf(agm), "2025") != null)
        assertEquals(null, mv.mns.ngo.ui.reports.reportApproval(listOf(agm.copy(decisions = emptyList())), "2025"))
        val html = mv.mns.ngo.ui.reports.reportDocument("Report 2025", listOf("1. About (not finished)" to "Words"), "Draft, not yet approved.")
        assertTrue(html.indexOf("Draft, not yet approved.") in html.indexOf("</h1>")..html.indexOf("<h2>"))
        assertTrue("1. About (not finished)" in html)
        assertTrue("Draft" !in mv.mns.ngo.ui.reports.reportDocument("Report 2025", listOf("1. About" to "Words")))
    }

    @Test
    fun aReportChangedAfterItsApprovalSaysTheChangesAreNotApproved() {
        val r = mv.mns.ngo.data.AnnualReport("2025", emptyList(), changedOn = "2026-03-01")
        assertEquals(mv.mns.ngo.data.ReportStanding.Draft, mv.mns.ngo.data.ReportStanding.of(r, ""))
        assertEquals(mv.mns.ngo.data.ReportStanding.Amended("2026-02-10", "2026-03-01"), mv.mns.ngo.data.ReportStanding.of(r, "2026-02-10"))
        // Changed on the meeting's own day, as it was put right there: approved as it is.
        assertEquals(mv.mns.ngo.data.ReportStanding.Approved("2026-02-10"),
            mv.mns.ngo.data.ReportStanding.of(r.copy(changedOn = "2026-02-10"), "2026-02-10"))
    }
}
