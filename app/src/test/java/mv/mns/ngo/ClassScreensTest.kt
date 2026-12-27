package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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

    private fun save() = compose.onNode(hasText("Save how it is assessed") and hasClickAction()).also { n -> runCatching { n.performScrollTo() } }.performClick()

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
        // Short in the list (reviewer, 2026-12-27): where they stand; the conditions and the path on their own page.
        assertTrue(rows.toString(), rows.any { it.startsWith("Ibrahim.") && "May not sit Final exam yet." in it && "reaches it" !in it })
        // Said once at the end, not on every line (owner, 2026-12-05).
        assertTrue(rows.toString(), "1 of them does not use the app yet." in rows && rows.none { "Does not use the app." in it })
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

    @Test
    fun choosingPeople_teachersAnyone_studentsMembersFirst_othersBySearch_andTheCommitteeChosenToBegin() {
        // Owner, 2026-12-02: a teacher need not use the app yet; the students list was every group at once.
        val ali = ClassPerson("m:1", "Ali Ahmed", "1")
        val sara = ClassPerson("m:2", "Sara Ibrahim", "2", "sara@x.mv")
        val guest = ClassPerson("p:g1", "Aiminath Sofaa", personId = "g1")
        val edu = mv.mns.ngo.data.Group("edu", "Education committee")
        var saved: SchoolClass? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.ClassSetupPage(SchoolClass("c1", "Braille", teachers = listOf(sara)),
            listOf(ali, sara, guest), listOf(edu), emptyList(), emptyList(), busy = false, notice = null, onSave = { saved = it }, onCancel = {},
            from = mapOf("p:g1" to "Guests"), startRunBy = "edu") } }
        compose.tapRow("Teachers and students")
        // Ali has no app yet and can still teach.
        compose.tickInDropDown("Teachers", "Ali Ahmed")
        // Members are listed; someone from another group is found by searching, said with where they are from.
        assertTrue(compose.tickInDropDown("Students").none { it.startsWith("Aiminath") })
        compose.type("Find or add another student", "aimi")
        compose.onNodeWithText("Add Aiminath Sofaa, Guests").performScrollTo().performClick()
        compose.type("Find or add another student", "Hawwa Leeshaa")
        compose.onNodeWithText("Add \"Hawwa Leeshaa\" as a new student").performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(mv.mns.ngo.R.string.class_part_done)).performScrollTo().performClick()
        compose.onNode(hasText("Save the change") and hasClickAction()).performClick()
        val c = saved!!
        assertEquals(setOf("Sara Ibrahim", "Ali Ahmed"), c.teachers.map { it.name }.toSet())
        assertEquals(setOf("Aiminath Sofaa", "Hawwa Leeshaa"), c.students.map { it.name }.toSet())
        // An existing class keeps its own committee (none); a new one starts with the committee given.
        assertNull(c.runBy?.ifEmpty { null })
    }

    @Test
    fun aNewClass_startsRunByTheCommitteeGiven() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.ClassSetupPage(null, emptyList(), listOf(mv.mns.ngo.data.Group("edu", "Education committee")),
            emptyList(), emptyList(), busy = false, notice = null, onSave = {}, onCancel = {}, startRunBy = "edu") } }
        compose.onNode(hasText("Go on to the other parts") and hasClickAction()).performScrollTo().performClick()
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { "Run by Education committee." in it })
    }

    @Test
    fun aClassDetailsPageIsLive_savesWhatChanged_andTakesAColleaguesChangeElsewhere() {
        // Owner, 2026-12-18: every screen live, a colleague's change seen at once.
        val sara = ClassPerson("m:2", "Sara Ibrahim", "2", "sara@x.mv")
        var remote by androidx.compose.runtime.mutableStateOf(SchoolClass("c1", "Braille", about = "Reading", teachers = listOf(sara)))
        val saves = mutableListOf<Pair<SchoolClass, SchoolClass>>()
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.ClassSetupPage(remote, listOf(sara), emptyList(), emptyList(), emptyList(),
            busy = false, notice = null, onSave = {}, onCancel = {}, onLiveSave = { before, after -> saves += before to after }) } }
        compose.onNode(hasText("Save the change") and hasClickAction()).assertDoesNotExist()
        compose.tapRow("About the class")
        compose.type("Name of the class", "Braille level 1")
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertEquals("Braille level 1", saves.last().second.name)
        assertEquals("Reading", saves.last().second.about)
        // A colleague changes the description: it comes in; the name changed here stays.
        compose.runOnIdle { remote = remote.copy(name = "Braille level 1", about = "Reading and writing") }
        assertEquals("Reading and writing", compose.field("About the class").text.toString())
        assertEquals("Braille level 1", compose.field("Name of the class").text.toString())
    }

    @Test
    fun aStudentAlreadyInTheClassIsNeverTakenOutByUnticking() {
        // Owner, 2026-12-22: unticking a student in the class's set-up took them out silently (14 became 13).
        val ali = ClassPerson("m:1", "Ali Ahmed", "1")
        val sara = ClassPerson("m:2", "Sara Ibrahim", "2", "sara@x.mv")
        var live: SchoolClass? = null
        var left: Pair<String, String>? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.ClassSetupPage(SchoolClass("c1", "Braille", teachers = listOf(sara), students = listOf(ali)),
            listOf(ali, sara), emptyList(), emptyList(), emptyList(), busy = false, notice = null, onSave = {}, onCancel = {},
            onLiveSave = { _, after -> live = after }, onStudentLeft = { k, on -> left = k to on }) } }
        compose.tapRow("Teachers and students")
        compose.tickInDropDown("Students", "Ali Ahmed")
        compose.waitForIdle()
        // Still in the class, and asked for the day they left.
        assertTrue(live?.students.orEmpty().any { it.key == "m:1" } || live == null)
        compose.onNodeWithText(compose.activity.getString(mv.mns.ngo.R.string.class_left_save)).performClick()
        assertEquals("m:1", left?.first)
        assertEquals(mv.mns.ngo.data.Conditions.today(), left?.second)
    }

    @Test
    fun aStudentsOwnPageSaysThePathOrThatItIsOutOfReachBeforeTheClassEnds() {
        val sessions = listOf(ClassSession("s1", "2026-03-01", present = setOf("m:1", "n:ibrahim")), ClassSession("s2", "2026-03-08", present = setOf("m:1")))
        var left by mutableStateOf<Int?>(null)
        compose.setContent { NgoTheme { StudentsPage(c, sessions, emptyList(), onBack = {}, remaining = left) } }
        compose.runOnUiThread { compose.classicItem("Ibrahim").performClick() }
        compose.waitForIdle()
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { "Attending the next 2 sessions in a row reaches it." in it })
        // Only one session left before the class ends: 2 in a row can no longer happen.
        left = 1
        compose.waitForIdle()
        assertTrue(compose.classicRows().toString(), compose.classicRows().none { "reaches it" in it })
    }

    @Test
    fun anImpossibleVerseHoldsTheStudentsPageUntilItIsPutRight() {
        // Owner and reviewer, 2026-12-27: Al-Baqarah verse 1526 (it has 286) must not let Done keep an earlier stretch.
        val hifz = c.copy(recitation = true)
        val app = compose.activity
        val day = ClassSession("s1", "2026-12-20", present = setOf("m:1"), notes = mapOf("m:1" to
            mv.mns.ngo.ui.classes.recitedWords(app.resources, mv.mns.ngo.data.Quran.Recited(2, 1, 5, 2))))
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.SessionPage(hifz, day, listOf(day), keeps = true, busy = false, notice = null,
            accepted = emptyList(), marksTeachers = false, startDay = null, startTopic = "", onSave = {}, onRemove = null, onBack = {}) } }
        compose.runOnUiThread { compose.classicItem(app.getString(R.string.class_session_of, "Aisha")).performClick() }
        compose.waitForIdle()
        compose.type(app.getString(R.string.class_recited_to), "1526")
        compose.onNodeWithText(app.getString(R.string.class_recited_fix_first)).performScrollTo().assertExists()
        compose.onNodeWithText(app.getString(R.string.class_part_done)).performScrollTo().assertIsNotEnabled()
        compose.type(app.getString(R.string.class_recited_to), "10")
        compose.onNodeWithText(app.getString(R.string.class_part_done)).performScrollTo().assertIsEnabled()
    }

    @Test
    fun markingEveryoneAtOnceSaysWhatItDid() {
        // Owner, 2026-12-27: the shortcut is meant; the page says so, so a class with one mark reads as chosen.
        val app = compose.activity
        val day = ClassSession("s2", "2026-12-21")
        compose.setContent { NgoTheme { mv.mns.ngo.ui.classes.SessionPage(c, day, listOf(day), keeps = true, busy = false, notice = null,
            accepted = emptyList(), marksTeachers = false, startDay = null, startTopic = "", onSave = {}, onRemove = null, onBack = {}) } }
        assertTrue(app.getString(R.string.class_session_shortcuts_help) in compose.classicRows())
        compose.tapRow(app.getString(R.string.class_session_all_present))
        assertTrue(compose.classicRows().toString(), app.getString(R.string.class_session_all_present_done) in compose.classicRows())
    }

    @Test
    fun aTeacherReadsHowTheClassIsAssessedAsInformation_noFormOfSwitchedOffFields() {
        // Owner, 2026-12-27: a part opened by a teacher showed the settings form, every field off.
        compose.setContent { NgoTheme { PlanPage(c, editable = false, busy = false, notice = null, onSave = {}, onBack = {}) } }
        compose.tapRow(compose.classicRows().first { it.startsWith("Final exam") })
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Worked out from: ") })
        assertTrue(rows.toString(), rows.any { "75" in it })
        compose.onNodeWithText("Name").assertDoesNotExist()
    }
}
