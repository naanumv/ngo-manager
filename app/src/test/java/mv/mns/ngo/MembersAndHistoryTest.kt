package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.FieldInput
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.HistoryEntry
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MembershipEvent
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonDetails
import mv.mns.ngo.data.PersonInput
import mv.mns.ngo.ui.history.HistoryList
import mv.mns.ngo.ui.history.HistoryScreen
import mv.mns.ngo.ui.members.DetailsState
import mv.mns.ngo.ui.members.FieldEditScreen
import mv.mns.ngo.ui.members.MemberDetailsScreen
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.ui.members.AppAccess
import mv.mns.ngo.ui.members.MemberEditScreen
import mv.mns.ngo.ui.members.MembersList
import mv.mns.ngo.ui.members.MembersListScreen
import mv.mns.ngo.ui.members.MembersSetupScreen
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The members register, its form set-up and the activity history, as people meet them. */
@RunWith(RobolectricTestRunner::class)
class MembersAndHistoryTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val island = FormField("island", "Island", FieldType.Choice, required = true, inList = true,
        choices = listOf("Hithadhoo", "Maradhoo"))
    private val phone = FormField("phone", "Phone", FieldType.Phone)
    private val born = FormField("born", "Date of birth", FieldType.Date)
    private val form = MemberForm(listOf(island, phone, born))
    private val aminath = Person("p1", "Aminath Ali", listValues = mapOf("island" to "Maradhoo"))
    private val hassan = Person("p2", "Hassan Moosa", listValues = mapOf("island" to "Hithadhoo"))
    private val former = Person("p3", "Ibrahim Former", current = false)
    private val opened = mutableListOf<String>()
    private var saved: Triple<String, Boolean, Map<String, Any?>>? = null

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    private fun showList(canEdit: Boolean = true, sortBy: String = MemberForm.SORT_BY_NAME) {
        compose.setContent {
            NgoTheme {
                MembersListScreen(form.copy(sortBy = sortBy), MembersList.Loaded(listOf(former, hassan, aminath)), canEdit,
                    canSetUp = true, notice = null, returnTo = null,
                    onAdd = { opened += "add" }, onOpen = { opened += it.id }, onSetUp = { opened += "setup" },
                    onReload = {}, onBack = {})
            }
        }
    }

    @Test
    fun eachCategorySaysHowMany_andTheListShowsTheChosenFields() {
        showList()
        compose.onNode(hasText("Members") and isHeading).assertExists()
        assertEquals(true, compose.classicHeading("Active members, 2"))
        assertEquals(true, compose.classicHeading("Former members, 1"))
        assertEquals(true, compose.classicRows().contains("Aminath Ali. Island: Maradhoo"))
        compose.tapRow("Aminath Ali")
        assertEquals(listOf("p1"), opened)
    }

    @Test
    fun theListCanBeSortedByAField() {
        val byIsland = PersonInput.sorted(listOf(aminath, hassan), "island")
        assertEquals(listOf("Hassan Moosa", "Aminath Ali"), byIsland.map { it.name })
        assertEquals(listOf("Aminath Ali", "Hassan Moosa"), PersonInput.sorted(listOf(hassan, aminath)).map { it.name })
    }

    @Test
    fun searchingByNameSaysHowManyWereFound() {
        showList()
        compose.type("Search by name", "hass")
        assertEquals(true, compose.classicRows().contains("Found: 1"))
        assertEquals(false, compose.classicRows().any { it.startsWith("Aminath Ali") })
        compose.type("Search by name", "zzz")
        assertEquals(true, compose.classicRows().contains("No member matches your search."))
    }

    @Test
    fun onlyEditorsCanAddMembers() {
        showList(canEdit = false)
        compose.onAllNodesWithText("Add a member").assertCountEquals(0)
    }

    @Test
    fun withoutDetailsPermissionOnlyTheListFieldsShow() {
        compose.setContent {
            NgoTheme { MemberDetailsScreen(form, aminath, DetailsState.NotAllowed, canEdit = false, notice = null, {}, {}, {}) }
        }
        compose.onNode(hasText("Aminath Ali") and isHeading).assertExists()
        val rows = compose.classicRows()
        assertEquals(true, rows.contains("Island: Maradhoo"))
        assertEquals(false, rows.any { it.startsWith("Phone") })
        assertEquals(true, rows.contains("Other details are private."))
        assertEquals(false, rows.contains("Edit details"))
    }

    /** Owner, 2026-12-29: on someone's page, "Send a message" comes first, as on a profile in Telegram, with or without details. */
    @Test
    fun sendAMessageComesFirstOnAMembersPage() {
        var sent = false
        compose.setContent {
            NgoTheme { MemberDetailsScreen(form, aminath, DetailsState.NotAllowed, canEdit = false, notice = null, {}, {}, {}, onMessage = { sent = true }) }
        }
        assertEquals("Send a message", compose.classicRows().first())
        compose.tapRow("Send a message")
        assertEquals(true, sent)
    }

    @Test
    fun detailsShowEveryFieldAndTheMembershipHistory() {
        val details = PersonDetails(mapOf("island" to "Maradhoo", "phone" to "7771234"),
            listOf(MembershipEvent("joined", null, "bvism2010@gmail.com")))
        compose.setContent {
            NgoTheme { MemberDetailsScreen(form, aminath, DetailsState.Loaded(details), canEdit = true, notice = null, { opened += "edit" }, {}, {}) }
        }
        // A phone number starts a call when pressed; other answers read as one line.
        val list = compose.classicList()
        val phoneRow = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
            .first { it.contentDescription?.toString() == "Phone: 7771234" }
        assertEquals(true, phoneRow.isClickable)
        val rows = compose.classicRows()
        assertEquals(true, rows.contains("Date of birth: Not given"))
        assertEquals(true, compose.classicHeading("Membership history"))
        assertEquals(true, rows.contains("Added on  by bvism2010@gmail.com."))
        compose.tapRow("Edit details")
        assertEquals(listOf("edit"), opened)
    }

    @Test
    fun aNewMemberNeedsANameAndTheRequiredAnswers() {
        compose.setContent {
            NgoTheme { MemberEditScreen(form, null, emptyMap(), busy = false, notice = null, onSave = { n, c, a, _ -> saved = Triple(n, c, a) }, onCancel = {}) }
        }
        tap("Add")
        compose.onNodeWithText("Please enter their full name.").assertExists()
        compose.type("Full name", "Mariyam Saeed")
        tap("Add")
        compose.onNodeWithText("Some answers need checking. They are marked below.").assertExists()
        assertNull(saved)
        compose.onNode(hasText("Hithadhoo") and hasClickAction()).performScrollTo().performClick()
        compose.type("Phone", "7654321")
        tap("Add")
        assertEquals("Mariyam Saeed", saved?.first)
        assertEquals("Hithadhoo", saved?.third?.get("island"))
        assertEquals("7654321", saved?.third?.get("phone"))
    }

    @Test
    fun islandsFollowTheChosenAtoll_andAChangedAtollClearsTheIsland() {
        val atoll = FormField("atoll", "Atoll", FieldType.Choice, choices = listOf("Seenu", "Laamu"))
        val home = FormField("home", "Island", FieldType.Choice, choices = listOf("Hithadhoo", "Gan"), choicesFrom = "atoll",
            choiceGroups = linkedMapOf("Seenu" to listOf("Hithadhoo"), "Laamu" to listOf("Gan")))
        compose.setContent {
            NgoTheme { MemberEditScreen(MemberForm(listOf(atoll, home)), null, emptyMap(), busy = false, notice = null,
                onSave = { n, c, a, _ -> saved = Triple(n, c, a) }, onCancel = {}) }
        }
        compose.onAllNodesWithText("Island").assertCountEquals(0)
        tap("Seenu")
        tap("Hithadhoo")
        compose.onAllNodesWithText("Gan").assertCountEquals(0)
        tap("Laamu")
        compose.type("Full name", "Mariyam Saeed")
        tap("Add")
        assertEquals("Laamu", saved?.third?.get("atoll"))
        assertNull(saved?.third?.get("home"))
    }

    @Test
    fun aLongListOpensItsOwnPageWithSearch_andTheAnswerComesBack() {
        val many = FormField("isl", "Island", FieldType.Choice, choices = (1..9).map { "Island $it" } + "Hithadhoo")
        compose.setContent {
            NgoTheme { MemberEditScreen(MemberForm(listOf(many)), null, emptyMap(), busy = false, notice = null,
                onSave = { n, c, a, _ -> saved = Triple(n, c, a) }, onCancel = {}) }
        }
        compose.onNode(dropDownNamed("Island")).performScrollTo().performClick()
        compose.onNode(hasText("Island") and isHeading).assertExists()
        compose.type("Search", "hitha")
        compose.onNodeWithText("Found: 1").assertExists()
        tap("Hithadhoo")
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Island: Hithadhoo")).assertExists()
        compose.type("Full name", "Ali")
        tap("Add")
        assertEquals("Hithadhoo", saved?.third?.get("isl"))
    }

    @Test
    fun addingSomeoneWithTheSameNameAsksToConfirm() {
        compose.setContent {
            NgoTheme { MemberEditScreen(MemberForm(emptyList()), null, emptyMap(), busy = false, notice = null,
                otherNames = listOf("Aminath Ali"), onSave = { n, c, a, _ -> saved = Triple(n, c, a) }, onCancel = {}) }
        }
        compose.type("Full name", "aminath ali ")
        tap("Add")
        compose.onNodeWithText("There's already a member called Aminath Ali. If this is a different person, press Add again.").assertExists()
        assertNull(saved)
        tap("Add")
        assertEquals("aminath ali ", saved?.first)
    }

    @Test
    fun aFieldCanBeAskedOnlyForCertainAnswers_andMadeUnique() {
        var savedField: FormField? = null
        val volunteer = FormField("vol", "Volunteer", FieldType.YesNo)
        compose.setContent {
            NgoTheme { FieldEditScreen(MemberForm(listOf(volunteer)), null, canMoveAnswers = true, busy = false, notice = null,
                onSave = { savedField = it }, onCancel = {}) }
        }
        compose.type("Field name", "ID card number")
        compose.onNode(hasText("Each member's answer must be different") and hasClickAction()).performScrollTo().performClick()
        compose.chooseFromDropDown("When to ask this", "Only for a certain answer to Volunteer")
        tap("Add")
        compose.onNodeWithText("Please choose the answer that makes this field appear.").assertExists()
        assertNull(savedField)
        compose.onNode(hasText("Yes") and hasClickAction()).performScrollTo().performClick()
        tap("Add")
        assertEquals(true, savedField?.unique)
        assertEquals("vol", savedField?.showWhenField)
        assertEquals("yes", savedField?.showWhenValue)
    }

    @Test
    fun aDuplicateAnswerIsShownAtItsField_andEverythingTypedStays() {
        val card = FormField("card", "ID card", FieldType.Text, unique = true)
        compose.setContent {
            NgoTheme { MemberEditScreen(MemberForm(listOf(card)), null, emptyMap(), busy = false,
                notice = Notice(R.string.error_field_duplicate, args = listOf("Aminath Ali"), field = "card"),
                onSave = { n, c, a, _ -> saved = Triple(n, c, a) }, onCancel = {}) }
        }
        assertEquals("Aminath Ali already has this answer. Each member's answer must be different.",
            compose.field("ID card").forScreenReaders().error)
        compose.onNodeWithText("Some answers need checking. They are marked below.").assertExists()
        compose.type("ID card", "A999")
        assertNull(compose.field("ID card").forScreenReaders().error)
    }

    @Test
    fun aLinkShowsTheOrganisationsOwnWords_andPhoneNumbersCanBeCalled() {
        val idCard = FormField("doc", "ID card", FieldType.Link, linkText = "Open ID card")
        compose.setContent {
            NgoTheme { MemberDetailsScreen(MemberForm(listOf(idCard, phone)), aminath,
                DetailsState.Loaded(PersonDetails(mapOf("doc" to "https://drive.google.com/x", "phone" to "7771234"), emptyList())),
                canEdit = false, notice = null, {}, {}, {}) }
        }
        val list = compose.classicList()
        val views = (0 until list.adapter.count).map { list.adapter.getView(it, null, list) }
        assertEquals(true, views.first { it.contentDescription?.toString() == "ID card: Open ID card" }.isClickable)
        assertEquals(false, compose.classicRows().any { it.contains("https://drive.google.com/x") })
        assertEquals(true, views.first { it.contentDescription?.toString() == "Phone: 7771234" }.isClickable)
    }

    @Test
    fun aFormerMemberNeedsAReason_andTheListCanBeFilteredByIt() {
        var reason: String? = null
        compose.setContent {
            NgoTheme { MemberEditScreen(form, aminath, mapOf("island" to "Maradhoo"), busy = false, notice = null,
                onSave = { _, _, _, r -> reason = r ?: "none" }, onCancel = {}) }
        }
        compose.onNode(hasText("Active member") and hasClickAction()).performScrollTo().performClick()
        tap("Save")
        compose.onNodeWithText("Please choose why they left.").assertExists()
        assertNull(reason)
        tap("Passed away")
        tap("Save")
        assertEquals("@died", reason)
    }

    @Test
    fun formerMembersCanBeShownByReason() {
        val list = listOf(aminath, former.copy(leftReason = "@resigned"), Person("p4", "Moosa Late", current = false, leftReason = "@died"))
        compose.setContent {
            NgoTheme { MembersListScreen(form, MembersList.Loaded(list), true, canSetUp = false, notice = null, returnTo = null,
                onAdd = {}, onOpen = {}, onSetUp = {}, onReload = {}, onBack = {}) }
        }
        compose.chooseFromRow("Show former members", "Passed away (1)")
        assertEquals(true, compose.classicRows().any { it.startsWith("Moosa Late") })
        assertEquals(false, compose.classicRows().any { it.startsWith("Ibrahim Former") })
    }

    @Test
    fun deletingARecordAsksFirst() {
        var deleted = 0
        compose.setContent {
            NgoTheme { MemberDetailsScreen(form, aminath, DetailsState.Loaded(PersonDetails(emptyMap(), emptyList())),
                canEdit = true, notice = null, onEdit = {}, onReload = {}, onBack = {}, onDelete = { deleted++ }) }
        }
        compose.tapRow("Delete this record")
        assertEquals(true, compose.classicRows().any { it.startsWith("Delete the record of Aminath Ali?") })
        compose.tapRow("Keep the record")
        assertEquals(0, deleted)
        compose.tapRow("Delete this record")
        compose.tapRow("Delete the record")
        assertEquals(1, deleted)
    }

    @Test
    fun answersAreCheckedAndStoredByKind() {
        val age = FormField("age", "Age", FieldType.Number)
        assertEquals(R.string.error_field_number, FieldInput.problem(age, "abc"))
        assertEquals(42.0, FieldInput.stored(age, " 42 "))
        assertNull(FieldInput.stored(phone, "  "))
        assertEquals(R.string.error_field_required, FieldInput.problem(island, ""))
        assertNull(FieldInput.problem(FormField("ok", "OK", FieldType.YesNo, required = true), null))
    }

    @Test
    fun fieldsMoveUpAndDown_andNewOnesGoLast() {
        assertEquals(listOf("phone", "island", "born"), form.move("phone", -1).inUse.map { it.id })
        assertEquals(form, form.move("island", -1))
        val added = form.withField(FormField("x", "X", FieldType.Text))
        assertEquals("x", added.inUse.last().id)
        assertEquals(listOf("island", "phone"), form.withField(born.copy(retired = true)).inUse.map { it.id })
    }

    @Test
    fun setUpListsTheFieldsWithMoveButtons() {
        compose.setContent {
            NgoTheme {
                MembersSetupScreen(form, busy = false, notice = null, focusField = null,
                    onField = { opened += (it?.id ?: "new") }, onMove = { f, by -> opened += "${f.id}:$by" },
                    onSortBy = { opened += "sort:$it" }, onBack = {})
            }
        }
        compose.onNode(hasText("Set up members") and isHeading).assertExists()
        compose.onNodeWithText("Choice from a list, required, shown in the members list").assertExists()
        compose.onNode(hasContentDescription("Move Phone up")).performScrollTo().performClick()
        compose.onNode(hasContentDescription("Move Island up")).assertDoesNotExist()
        tap("Add a field")
        assertEquals(listOf("phone:-1", "new"), opened)
    }

    @Test
    fun aChoiceFieldNeedsAtLeastTwoChoices() {
        var savedField: FormField? = null
        compose.setContent {
            NgoTheme { FieldEditScreen(form, null, canMoveAnswers = true, busy = false, notice = null, onSave = { savedField = it }, onCancel = {}) }
        }
        compose.type("Field name", "Island")
        assertEquals(true, compose.chooseFromDropDown("Kind of answer", "Choice from a list").contains("Yes or no"))
        compose.type("Choices", "Hithadhoo")
        tap("Add")
        compose.onNodeWithText("Please enter at least two choices, one per line.").assertExists()
        compose.type("Choices", "Hithadhoo, Maradhoo, Hithadhoo")
        tap("Add")
        assertEquals(listOf("Hithadhoo", "Maradhoo"), savedField?.choices)
        assertEquals(FieldType.Choice, savedField?.type)
    }

    @Test
    fun theHistoryReadsAsPlainSentences() {
        val entries = listOf(
            HistoryEntry(null, "bvism2010@gmail.com", "member", "access.added", "naanu@gmail.com"),
            HistoryEntry(null, "bvism2010@gmail.com", "member", "member.left", "Ali"),
            HistoryEntry(null, "mns.dev.mv@gmail.com", "platform", "organisation.registered", "bvism2010@gmail.com")
        )
        compose.setContent { NgoTheme { HistoryScreen(HistoryList.Loaded(entries), onReload = {}, onBack = {}) } }
        compose.onNode(hasText("Activity history") and isHeading).assertExists()
        val read = historyRows()
        assertEquals(true, read[0].startsWith("bvism2010@gmail.com gave access to naanu@gmail.com."))
        assertEquals(true, read[1].startsWith("bvism2010@gmail.com marked Ali as a former member."))
        assertEquals(true, read[2].startsWith(
            "The platform (mns.dev.mv@gmail.com) registered the organisation, with bvism2010@gmail.com as its first owner."))
    }

    @Test
    fun withFewPermissionsNothingIsLeftEmpty() {
        compose.setContent {
            NgoTheme {
                MembersListScreen(form, MembersList.Loaded(listOf(aminath)), canEdit = false, canSetUp = false, notice = null, returnTo = null,
                    onAdd = {}, onOpen = {}, onSetUp = {}, onReload = {}, onBack = {})
            }
        }
        compose.onAllNodesWithText("Add a member").assertCountEquals(0)
        val rows = compose.classicRows()
        assertEquals(false, rows.contains("Set up members"))
        assertEquals(false, rows.contains("Import members"))
        compose.onNode(hasText("Members") and isHeading).assertExists()
        assertEquals(true, rows.any { it.startsWith("Aminath Ali") })
    }

    @Test
    fun aMembersPageSaysTheirAppAccessInAFewWords_theWholeListATapAway() {
        var state by mutableStateOf(AppAccess("aminath@bvism.mv", null) { opened += "give" })
        compose.setContent {
            NgoTheme { MemberDetailsScreen(form, aminath, DetailsState.NotAllowed, canEdit = false, notice = null, {}, {}, {}, appAccess = state) }
        }
        assertEquals(true, compose.classicRows().contains("App access: none yet."))
        compose.tapRow("Give app access")
        assertEquals(listOf("give"), opened)
        // Someone who may only see access hears the same, without a button.
        state = AppAccess("aminath@bvism.mv", AccessEntry("aminath@bvism.mv", active = true, owner = false,
            permissions = listOf("people.list")), onOpen = null)
        assertEquals(true, compose.classicRows().contains("App access. 1 permission."))
        assertEquals(false, compose.classicRows().contains("Change app access"))
        compose.tapRow("See what they can do in the app")
        assertEquals(true, compose.classicRows().contains("Can: See the members list"))
        compose.tapRow("Hide what they can do")
        assertEquals(false, compose.classicRows().contains("Can: See the members list"))
        // Their position is said first.
        state = AppAccess("aminath@bvism.mv", AccessEntry("aminath@bvism.mv", active = true, owner = false,
            permissions = listOf("people.list", "finance.view")), positionName = "Treasurer", onOpen = null)
        assertEquals(true, compose.classicRows().contains("App access. Treasurer, 2 permissions."))
        state = AppAccess(null, null) {}
        assertEquals(true, compose.classicRows().contains("App access: none yet. Add an email address to the record first."))
    }

    @Test
    fun aLongHistoryScrollsToItsLastEntry_andEachEntryReadsAsOne() {
        val entries = (1..150).map { HistoryEntry(null, "bvism2010@gmail.com", "member", "member.added", "Member $it", id = "e$it") }
        compose.setContent { NgoTheme { HistoryScreen(HistoryList.Loaded(entries), onReload = {}, onBack = {}) } }
        // Android's own list holds every entry, each read as one item: the sentence, then when.
        val list = historyList()
        // The page's few words, then every entry (no dates here, so no day headings).
        assertEquals(151, list.adapter.count)
        compose.runOnUiThread { list.setSelection(149) }
        compose.waitForIdle()
        assertEquals(true, historyRows().last().contains("Member 150"))
    }

    /** The History screen's list (Android's own ListView). */
    private fun historyList(): android.widget.ListView {
        compose.waitForIdle()
        fun find(v: android.view.View): android.widget.ListView? = when (v) {
            is android.widget.ListView -> v
            is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
            else -> null
        }
        return find(compose.activity.window.decorView) ?: error("No list on the screen")
    }

    /** What a screen reader reads for each row now on screen. */
    private fun historyRows(): List<String> {
        val list = historyList()
        return (0 until list.childCount).mapNotNull { list.getChildAt(it).contentDescription?.toString() }
    }

    @Test
    fun theLongSectionsOpenSettingOpensAMembersMoneyWhenTickedAndKeepsOnlyTheSummaryWhenNot() {
        // Owner, 2026-12-26: Settings' "long sections open" must work both ways.
        val form = MemberForm(emptyList())
        val aminath = Person("p1", "Aminath Ali")
        val money = listOf("e1" to "Paid to them: 500.00 MVR, 2 Jan 2026.")
        var round by mutableStateOf(0)
        compose.setContent {
            androidx.compose.runtime.key(round) {
                NgoTheme { MemberDetailsScreen(form, aminath, DetailsState.NotAllowed, canEdit = false, notice = null, {}, {}, {},
                    money = money, moneySummary = "Paid to them: 500.00 MVR.") }
            }
        }
        try {
            mv.mns.ngo.ui.Display.setSectionsOpen(compose.activity, true)
            round++
            compose.waitForIdle()
            assertEquals(true, compose.classicRows().contains("Paid to them: 500.00 MVR, 2 Jan 2026."))
            assertEquals(true, compose.classicRows().contains("Hide the entries"))
            mv.mns.ngo.ui.Display.setSectionsOpen(compose.activity, false)
            round++
            compose.waitForIdle()
            assertEquals(false, compose.classicRows().contains("Paid to them: 500.00 MVR, 2 Jan 2026."))
            assertEquals(true, compose.classicRows().contains("Paid to them: 500.00 MVR."))
        } finally {
            mv.mns.ngo.ui.Display.setSectionsOpen(compose.activity, false)
        }
    }
}
