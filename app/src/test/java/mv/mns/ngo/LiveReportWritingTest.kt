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
}
