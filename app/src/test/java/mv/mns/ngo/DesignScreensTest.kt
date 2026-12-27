package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.DocDesign
import mv.mns.ngo.data.Looks
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.classes.CardDesignPage
import mv.mns.ngo.ui.documents.LookPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Design pages are live (owner, 2026-12-18: a colleague on another phone sees each change at once): each choice is
 * saved as it is made, only what changed, with no Save button; others' changes show at once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun tap(words: String) = compose.onNode(hasText(words) and hasClickAction()).also { runCatching { it.performScrollTo() } }.performClick()

    @Test
    fun theOrganisationsLook_savesTypedWordsOnceTypingStops_showsOthersChanges_andHasNoSaveButton() {
        var look by mutableStateOf(OrgLook(footer = "bvism2010@gmail.com"))
        val saved = mutableListOf<Map<String, Any?>>()
        compose.mainClock.autoAdvance = false
        compose.setContent { NgoTheme { LookPage(look, "BVISM", null, onChange = { saved += it }, onBack = {}) } }
        compose.mainClock.advanceTimeBy(100)
        compose.type("Footer", "Phone 6880000")
        compose.mainClock.advanceTimeBy(600)
        assertTrue("not while still typing", saved.isEmpty())
        compose.mainClock.advanceTimeBy(1500)
        assertEquals(listOf(mapOf<String, Any?>("footer" to "Phone 6880000")), saved)
        // A colleague changes the letterhead on their phone: it shows here at once.
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { look = look.copy(letterhead = "Hithadhoo, Addu City") }
        assertEquals("Hithadhoo, Addu City", compose.field("Letterhead").text.toString())
        compose.onNode(hasText("Save") and hasClickAction()).assertDoesNotExist()
    }

    private val c = SchoolClass("c1", "Arabic class", plan = AssessmentPlan(listOf(AssessmentPart("exam", "Exam", AssessmentPart.MARKS, 100))))

    @Test
    fun aClassCardDesign_savesOnlyThePartChanged_andIsUsedForEveryOrChosenClass() {
        val parts = mutableListOf<Pair<String, Boolean>>()
        val layouts = mutableListOf<String>()
        val usedFor = mutableListOf<List<String>>()
        val colours = mutableListOf<Pair<Int?, Int?>>()
        val others = listOf(SchoolClass("c2", "Quran class"), SchoolClass("c3", "Sign language"))
        compose.setContent { NgoTheme { CardDesignPage(c, DocDesign(Looks.MODERN), OrgLook(), "BVISM", others, null, busy = false,
            onLayout = { layouts += it }, onPart = { p, on -> parts += p to on }, onColours = { m, a -> colours += m to a },
            onUseFor = { usedFor += it.map { o -> o.id } }, onBack = {}) } }
        tap("Show the grade")
        assertEquals(listOf(Looks.PART_GRADE to false), parts)
        assertTrue(layouts.isEmpty())
        // Its own colours (owner, 2026-12-20): chosen, starting from the organisation's.
        compose.chooseFromDropDown("Colours", "Its own colours")
        assertEquals(listOf<Pair<Int?, Int?>>(Looks.NAVY to Looks.TEAL), colours)
        compose.onNode(hasText("Save") and hasClickAction()).assertDoesNotExist()
        // Asked first, naming the classes whose design it replaces (reviewer, 2026-12-27); nothing changes until confirmed.
        tap("Use it for all 2 other classes you look after")
        assertTrue(usedFor.isEmpty())
        compose.onNodeWithText("This design replaces the report card design of 2 classes: Quran class, Sign language. " +
            "Cards already released keep the design they were released with.").assertExists()
        tap("Use it for the 2 chosen classes")
        assertEquals(listOf(listOf("c2", "c3")), usedFor)
        tap("Choose classes to use it for")
        tap("Sign language")
        tap("Use it for the chosen class")
        tap("Use it for the chosen class")
        assertEquals(listOf("c3"), usedFor.last())
        // A change was made here, so it can be undone.
        compose.onNodeWithText("Undo the last change").assertExists()
    }

    @Test
    fun withNoOtherClass_itSaysSo() {
        compose.setContent { NgoTheme { CardDesignPage(c, DocDesign(), OrgLook(), "BVISM", emptyList(), null, busy = false,
            onLayout = {}, onPart = { _, _ -> }, onColours = { _, _ -> }, onUseFor = {}, onBack = {}) } }
        compose.onNode(hasText("You don't look after any other class.")).also { runCatching { it.performScrollTo() } }.assertExists()
    }
}
