package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AssessmentPart
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.SitCondition
import mv.mns.ngo.data.SitRule
import mv.mns.ngo.ui.classes.PlanPage
import mv.mns.ngo.ui.classes.StudentsPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Classes' screens (owner, 2026-11-17): the plan refuses parts that do not add up; students close to a rule are said so. */
@RunWith(RobolectricTestRunner::class)
class ClassScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val final = AssessmentPart("final", "Final exam", AssessmentPart.MARKS, 40)
    private val plan = AssessmentPlan(listOf(AssessmentPart("att", "Attendance", AssessmentPart.ATTENDANCE, 60), final),
        sitRules = listOf(SitRule("final", listOf(SitCondition(SitCondition.ATTENDANCE, 75)))))
    private val c = SchoolClass("c1", "Arabic class", plan = plan, students = listOf(
        ClassPerson("m:1", "Aisha", "1", "a@x.mv"), ClassPerson("n:ibrahim", "Ibrahim")))

    private fun save() = compose.onNode(hasText("Save how it is assessed") and hasClickAction()).performScrollTo().performClick()

    @Test
    fun aPlanThatDoesNotAddUpTo100IsRefused() {
        var saved: AssessmentPlan? = null
        compose.setContent { NgoTheme { PlanPage(c.copy(plan = plan.copy(parts = listOf(final))), editable = true, busy = false, notice = null,
            onSave = { saved = it }, onBack = {}) } }
        save()
        assertNull(saved)
        compose.onNodeWithText("The parts must add up to 100 points.").assertExists()
    }

    @Test
    fun aPlanThatAddsUpIsSavedWithItsRules() {
        var saved: AssessmentPlan? = null
        compose.setContent { NgoTheme { PlanPage(c, editable = true, busy = false, notice = null, onSave = { saved = it }, onBack = {}) } }
        save()
        assertEquals(listOf(SitRule("final", listOf(SitCondition(SitCondition.ATTENDANCE, 75)))), saved?.sitRules)
    }

    @Test
    fun studentsBelowARuleAreSaidSo() {
        val sessions = listOf(ClassSession("s1", "2026-03-01", present = setOf("m:1", "n:ibrahim")), ClassSession("s2", "2026-03-08", present = setOf("m:1")))
        compose.setContent { NgoTheme { StudentsPage(c, sessions, emptyList(), onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Ibrahim.") && "May not sit Final exam yet." in it && "Attendance at least 75% (now 50%)." in it && "Attending the next 2 sessions in a row reaches it." in it && "Does not use the app." in it })
        assertTrue(rows.toString(), rows.any { it.startsWith("Aisha.") && "Attendance 100% (2 of 2 sessions)." in it })
    }

    @Test
    fun aNewClassSaysWhatTheUsualPartsAre_andLeadsOnToTheOtherParts() {
        // Owner, 2026-12-01: "the usual parts" said nothing by itself, and "Done" read as if the class were finished.
        val usual = AssessmentPlan.starting { when (it) {
            AssessmentPlan.TESTS_NAME -> "Class tests"; AssessmentPlan.FINAL_NAME -> "Final exam"
            AssessmentPart.ATTENDANCE -> "Attendance"; else -> "Class participation" } }
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.ClassSetupPage(null, emptyList(), emptyList(), emptyList(), emptyList(),
            busy = false, notice = null, onSave = {}, onCancel = {}, usual = usual) } }
        compose.onNodeWithText("Attendance (20 points), Class tests (30 points), Class participation (10 points), Final exam (40 points). Grades:",
            substring = true).assertExists()
        compose.onNode(hasText("Go on to the other parts") and hasClickAction()).assertExists()
    }
}
