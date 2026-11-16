package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.ActivityColumns
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.ImportRow
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MemberImport
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.ui.members.ImportScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Fixing an import inside the app: a problem row opens as a small form, and is checked again. */
@RunWith(RobolectricTestRunner::class)
class ImportFixTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val island = FormField("island", "Island", FieldType.Choice, choices = listOf("Hithadhoo", "Maradhoo"))
    private val form = MemberForm(listOf(island))

    private fun tap(text: String) {
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun aWrongChoiceIsFixedInTheApp_andTheRowBecomesReady() {
        var imported: List<ImportRow>? = null
        compose.setContent { NgoTheme { ImportScreen(form, emptyList(), busy = false, result = null, onImport = { imported = it }, onBack = {}) } }
        compose.type("Or paste the rows here", "Full name,Island\nAminath Ali,Hithadu\nHassan Moosa,Maradhoo")
        tap("Check")
        compose.onNodeWithText("Row 2: Island: Hithadu is not one of the choices.").assertExists()
        tap("Fix row 2")
        compose.chooseFromDropDown("Island", "Hithadhoo")
        tap("Save and check again")
        compose.onNodeWithText("All 2 members are ready to import.").assertExists()
        tap("Import 2 members")
        assertEquals(listOf("Hithadhoo", "Maradhoo"), imported?.map { it.answers["island"] })
    }

    @Test
    fun aColumnTheAppDoesNotKnowCanBeMatchedToAQuestion() {
        compose.setContent { NgoTheme { ImportScreen(form, emptyList(), busy = false, result = null, onImport = {}, onBack = {}) } }
        compose.type("Or paste the rows here", "Full name,Islands\nAminath Ali,Maradhoo")
        tap("Check")
        compose.chooseFromDropDown("Column \"Islands\" is for", "Island")
        compose.onNodeWithText("All 1 members are ready to import.").assertExists()
    }

    @Test
    fun theSameNameAsAMemberCanBeImportedAsADifferentPerson() {
        val table = Table.parse("Full name,Island\nAminath Ali,Maradhoo")
        val names = setOf("full name")
        val existing = listOf(Person("p1", "Aminath Ali"))
        // Left out as already in the register (not a problem), until the person says it is someone else.
        assertEquals(listOf(2 to "Aminath Ali"), MemberImport.check(form, table, existing, names, setOf("active member")).alreadyIn)
        assertEquals(1, MemberImport.check(form, table, existing, names, setOf("active member"), allowSameName = setOf(2)).ready.size)
    }

    @Test
    fun aNameSharedByTwoMembersIsResolvedByWhoThePersonChose() {
        val members = listOf(Person("p1", "Ali Hassan"), Person("p2", "Ali Hassan"))
        val columns = ActivityColumns(setOf("date"), setOf("kind"), setOf("involvement"), setOf("partners"), setOf("place"),
            setOf("members"), setOf("guests"), setOf("series"), setOf("title"), setOf("notes"), mapOf("meeting" to "@meeting"), emptyMap())
        val table = Table.parse("Date,Kind,Members\n2026-10-01,Meeting,Ali Hassan")
        assertEquals(1, ActivityImport.check(ActivitySettings(), table, members, columns).problems.size)
        val fixed = ActivityImport.check(ActivitySettings(), table, members, columns, chosenMembers = mapOf(2 to mapOf("ali hassan" to "p2")))
        assertEquals(listOf("p2"), fixed.ready.single().activity.members.map { it.id })
    }
}
