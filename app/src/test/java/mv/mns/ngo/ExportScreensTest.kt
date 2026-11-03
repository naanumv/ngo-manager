package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.ExportChoice
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.members.ExportScreen
import mv.mns.ngo.ui.members.MemberFilterPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Filtering members and exporting them in a few clear choices. */
@RunWith(RobolectricTestRunner::class)
class ExportScreensTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val island = FormField("island", "Island", FieldType.Choice, inList = true, choices = listOf("Hithadhoo", "Maradhoo"))
    private val phone = FormField("phone", "Phone", FieldType.Phone)
    private val form = MemberForm(listOf(island, phone))
    private val aminath = Person("p1", "Aminath Ali", listValues = mapOf("island" to "Hithadhoo"))
    private val hassan = Person("p2", "Hassan Moosa", listValues = mapOf("island" to "Maradhoo"))
    private val everyone = listOf(aminath to mapOf<String, Any>("island" to "Hithadhoo", "phone" to "7771234"),
        hassan to mapOf<String, Any>("island" to "Maradhoo", "phone" to "7779999"))

    private fun tap(text: String) {
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun aConditionOnAnyQuestionNarrowsTheMembers_andTheCountIsSaid() {
        var done: MemberFilter? = null
        compose.setContent {
            NgoTheme {
                MemberFilterPage("Filter members", form, form.inUse, MemberFilter(),
                    count = { f -> everyone.count { (p, a) -> f.matches(form, p, a, "2026-10-25") } },
                    choicesFor = { f -> f.choices.map { it to it } }, onDone = { done = it }, onCancel = {})
            }
        }
        compose.onNodeWithText("2 members match").assertExists()
        compose.chooseFromDropDown("Add a condition", "Island")
        compose.tickInDropDown("Their answer is one of", "Maradhoo")
        tap("Use this condition")
        compose.onNodeWithText("1 member matches").assertExists()
        compose.onNodeWithText("Island: Maradhoo").assertExists()
        tap("Show 1 member")
        assertEquals(listOf("Maradhoo"), done?.conditions?.single()?.values)
    }

    @Test
    fun exportingOnlyNameAndPhoneAsText() {
        var exported: List<List<String>>? = null
        compose.setContent {
            NgoTheme {
                ExportScreen(form, everyone, MemberFilter(), ExportChoice(format = ExportChoice.TEXT), emptyList(), busy = false, notice = null,
                    choicesFor = { emptyList() }, onExport = { _, rows, _ -> exported = rows }, onSaveQuick = { _, _ -> }, onBack = {})
            }
        }
        // Full name, Active member, Joined on, Left on (built in), then the form's Phone and Island.
        tap("Columns: all 6. Change")
        listOf("Active member", "Joined on", "Left on", "Island").forEach {
            compose.onNode(hasText(it) and isToggleable()).performScrollTo().performClick()
        }
        tap("Done, 2 columns")
        tap("Export 2 members, 2 columns")
        assertEquals(listOf(listOf("Full name", "Phone"), listOf("Aminath Ali", "7771234"), listOf("Hassan Moosa", "7779999")), exported)
    }

    @Test
    fun oneAnswerIsSetForManyMembers_onlyWhereMissingByDefault() {
        val category = FormField("cat", "Member category", FieldType.Choice, inList = true, choices = listOf("General member", "Volunteer member"))
        val withCategory = MemberForm(listOf(island, category), categoryField = "cat")
        val members = listOf(aminath to mapOf<String, Any>("cat" to "General member"), hassan to emptyMap())
        var applied: List<mv.mns.ngo.data.MemberUpdate>? = null
        compose.setContent {
            NgoTheme { mv.mns.ngo.ui.members.SetAnswerScreen(withCategory, members, busy = false, result = null, onApply = { applied = it }, onBack = {}) }
        }
        // The category question is offered first.
        compose.chooseFromDropDown("Member category: the answer", "Volunteer member")
        tap("Set it for 1 member")
        assertEquals(listOf("p2"), applied?.map { it.person.id })
        assertEquals(mapOf("cat" to "Volunteer member"), applied?.single()?.changes)
    }
}
