package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Condition
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.ExportChoice
import mv.mns.ngo.data.ExportStore
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.FormFields
import mv.mns.ngo.data.HistoryEntry
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.ClassicList
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.history.HistoryList
import mv.mns.ngo.ui.history.HistoryScreen
import mv.mns.ngo.ui.members.FieldAnswer
import mv.mns.ngo.ui.members.MembersList
import mv.mns.ngo.ui.members.MembersListScreen
import mv.mns.ngo.ui.platform.PlatformAdminsScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Drop-downs, the members list's order and positions, filters, and the platform admins. */
@RunWith(RobolectricTestRunner::class)
class ChoicesAndListsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val island = FormField("island", "Island", FieldType.Choice, inList = true, choices = listOf("Hithadhoo", "Maradhoo"))
    private val category = FormField("cat", "Category", FieldType.Choice, inList = true, choices = listOf("General member", "Volunteer"))
    private val note = FormField("note", "Note", FieldType.Text)
    private val form = MemberForm(listOf(category, island, note), categoryField = "cat")
    private val isDropDown = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList)

    @Test
    fun aChoiceQuestionCanBeADropDown_announcedAsOne() {
        var answer: Any? = null
        val asDropDown = island.copy(showAs = FormField.SHOW_DROPDOWN)
        compose.setContent {
            NgoTheme {
                FieldAnswer(asDropDown, asDropDown.choices, answer, error = null, enabled = true, focus = InputFocus(),
                    pickModifier = Modifier, onPick = {}, onChange = { answer = it })
            }
        }
        compose.onNode(dropDownNamed("Island") and isDropDown).assertExists()
        val offered = compose.chooseFromDropDown("Island", "Maradhoo")
        assertEquals(listOf("Not chosen", "Hithadhoo", "Maradhoo"), offered)
        assertEquals("Maradhoo", answer)
    }

    @Test
    fun aWordPutIntoAFieldKeepsTheCursorRightAfterIt() {
        // As typing does, so a screen reader goes on from there instead of from the start.
        var text by mutableStateOf("Proposed by  and seconded")
        val focus = InputFocus()
        compose.setContent { NgoTheme { TextInput(text, { text = it }, "Sentence", focus = focus) } }
        compose.field("Sentence")
        compose.runOnUiThread { assertTrue(focus.insert(12, 12, "[proposer]")) }
        val field = compose.field("Sentence")
        assertEquals("Proposed by [proposer] and seconded", text)
        assertEquals("Proposed by [proposer] and seconded", field.text.toString())
        assertEquals(22, field.selectionStart)
    }

    @Test
    fun howAChoiceQuestionIsShownIsKept() {
        val stored = FormFields.toStored(listOf(island.copy(showAs = FormField.SHOW_DROPDOWN), note))
        val read = FormFields.fromStored(stored)
        assertEquals(FormField.SHOW_DROPDOWN, read[0].showAs)
        assertEquals(FormField.SHOW_AUTO, read[1].showAs)
    }

    @Test
    fun severalChoicesInOneDropDown_saidAsAllOrByName() {
        var chosen by mutableStateOf(setOf("work", "talk", "walk", "camp"))
        compose.setContent {
            NgoTheme {
                MultiDropDownChoice("Kinds", listOf("work" to "Workshop", "talk" to "Talk", "walk" to "Walk", "camp" to "Camp"), chosen) { chosen = it }
            }
        }
        // A longer list wholly chosen: All. A few chosen are named, even when they are every choice offered.
        compose.onNode(hasContentDescription("Kinds: All") and isDropDown).assertExists()
        compose.tickInDropDown("Kinds", "Talk", "Walk", "Camp")
        assertEquals(setOf("work"), chosen)
        compose.onNode(hasContentDescription("Kinds: Workshop")).assertExists()
    }

    @Test
    fun aChoiceRowInAndroidsListIsAnnouncedAsADropDown() {
        compose.setContent {
            NgoTheme { ClassicList(listOf(ClassicRow.Choice("year", "Year", listOf("2025" to "2025", "2026" to "2026"), "2026") {})) }
        }
        val list = compose.classicList()
        val button = (list.adapter.getView(0, null, list) as android.view.ViewGroup).getChildAt(0)
        assertEquals("android.widget.Spinner", button.createAccessibilityNodeInfo().className)
    }

    @Test
    fun theListShowsAnswersInItsOwnOrder_andAPositionBeforeTheCategory() {
        val ordered = form.copy(listOrder = listOf("island", "cat"))
        assertEquals(listOf("island", "cat"), ordered.listFields.map { it.id })
        // The form's own order is not changed; only the list's.
        assertEquals(listOf("cat", "island", "note"), ordered.inUse.map { it.id })
        assertTrue("@listorder" in MemberForm.changes(form, ordered))
        val aminath = Person("p1", "Aminath Ali", listValues = mapOf("island" to "Maradhoo", "cat" to "General member"))
        val hassan = Person("p2", "Hassan Moosa", listValues = mapOf("island" to "Hithadhoo", "cat" to "General member"))
        compose.setContent {
            NgoTheme {
                MembersListScreen(ordered, MembersList.Loaded(listOf(aminath, hassan)), canEdit = false, canSetUp = false,
                    notice = null, returnTo = null, onAdd = {}, onOpen = {}, onSetUp = {}, onReload = {}, onBack = {},
                    positions = mapOf("p1" to "President"))
            }
        }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), "Aminath Ali. Island: Maradhoo; President" in rows)
        assertTrue(rows.toString(), "Hassan Moosa. Island: Hithadhoo; Category: General member" in rows)
    }

    @Test
    fun aTextAnswerCanBeFilteredByWhatItDoesNotContain() {
        val has = Condition("note", text = "blind")
        val hasNot = has.copy(notContains = true)
        assertTrue(Conditions.matches(note, has, "Blind since birth", "2026-10-26"))
        assertFalse(Conditions.matches(note, hasNot, "Blind since birth", "2026-10-26"))
        assertTrue(Conditions.matches(note, hasNot, "Low vision", "2026-10-26"))
        // No answer at all does not contain the words.
        assertTrue(Conditions.matches(note, hasNot, null, "2026-10-26"))
        // Kept with the export choices on the phone.
        val choice = ExportChoice(MemberFilter(conditions = listOf(hasNot)))
        assertEquals(choice, ExportStore.read(ExportStore.write(choice)))
    }

    @Test
    fun platformAdminsAreAddedAndRemoved_butNobodyRemovesThemselves() {
        val added = mutableListOf<String>()
        val removed = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                PlatformAdminsScreen(listOf("admin@mns.mv", "helper@mns.mv"), me = "admin@mns.mv", busy = false, notice = null,
                    onAdd = { email, done -> added += email; done() }, onRemove = { removed += it }, onBack = {})
            }
        }
        compose.onNodeWithText("admin@mns.mv (you)").assertExists()
        compose.onNode(hasContentDescription("Remove admin@mns.mv")).assertDoesNotExist()
        compose.onNode(hasContentDescription("Remove helper@mns.mv")).performScrollTo().performClick()
        // Asked in Android's own dialog (independent review, 2026-11-17), as the other confirmations are.
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog() as android.app.AlertDialog
        assertEquals("Remove helper@mns.mv from the platform admins?", org.robolectric.Shadows.shadowOf(dialog).title.toString())
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        compose.waitForIdle()
        assertEquals(listOf("helper@mns.mv"), removed)

        fun add(email: String) {
            compose.type("Their email", email)
            compose.onNode(hasText("Add as a platform admin") and hasClickAction()).performScrollTo().performClick()
        }
        add("Helper@MNS.mv")
        assertEquals("This email is already a platform admin.", compose.field("Their email").forScreenReaders().error)
        add("new@mns.mv")
        assertEquals(listOf("new@mns.mv"), added)
    }

    @Test
    fun thePlatformHistoryNamesTheOrganisationOrPerson() {
        val entries = listOf(
            HistoryEntry(null, "admin@mns.mv", "platform", "admin.added", "helper@mns.mv"),
            HistoryEntry(null, "admin@mns.mv", "platform", "organisation.registered", "BVISM", listOf("bvism2010@gmail.com"))
        )
        compose.setContent { NgoTheme { HistoryScreen(HistoryList.Loaded(entries), onReload = {}, onBack = {}, platform = true) } }
        compose.onNodeWithText("Platform history").assertExists()
        // The page's few words first, then the entries (shared page, reviewer 2026-12-31).
        val rows = compose.classicRows().drop(1)
        assertEquals("admin@mns.mv made helper@mns.mv a platform admin.", rows[0])
        assertEquals("admin@mns.mv registered BVISM, with bvism2010@gmail.com as its first owner.", rows[1])
        assertNull(rows.getOrNull(2))
    }

    @Test
    fun timesAreStoredTheSameWhateverThePhoneShows() {
        assertEquals("08:05", mv.mns.ngo.ui.Times.stored(8, 5))
        assertEquals(20 to 30, mv.mns.ngo.ui.Times.parts("20:30"))
        // Nothing (or something unreadable) starts the clock at 9:00.
        assertEquals(9 to 0, mv.mns.ngo.ui.Times.parts(null))
        assertEquals(9 to 0, mv.mns.ngo.ui.Times.parts("8:30 pm"))
    }
}
