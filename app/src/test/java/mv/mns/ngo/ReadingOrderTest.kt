package mv.mns.ngo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Membership
import mv.mns.ngo.ui.access.AccessEditScreen
import mv.mns.ngo.ui.access.PositionEditScreen
import mv.mns.ngo.ui.access.WhoCanScreen
import mv.mns.ngo.ui.access.PermissionPeopleScreen
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.access.PositionsScreen
import mv.mns.ngo.data.Position
import mv.mns.ngo.ui.access.AccessList
import mv.mns.ngo.ui.access.AccessListScreen
import mv.mns.ngo.data.MyOrganisations
import mv.mns.ngo.data.RegisteredOrganisation
import mv.mns.ngo.ui.home.MyOrganisationsScreen
import mv.mns.ngo.ui.home.HomeTool
import mv.mns.ngo.ui.home.HomeWaiting
import mv.mns.ngo.ui.home.MenuScreen
import mv.mns.ngo.ui.home.OrganisationHomeScreen
import mv.mns.ngo.data.HistoryEntry
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.history.HistoryList
import mv.mns.ngo.ui.history.HistoryScreen
import mv.mns.ngo.ui.members.DetailsState
import mv.mns.ngo.ui.members.FieldEditScreen
import mv.mns.ngo.ui.members.ImportScreen
import mv.mns.ngo.ui.members.MemberDetailsScreen
import mv.mns.ngo.ui.members.MemberEditScreen
import mv.mns.ngo.ui.members.MembersSetupScreen
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.MembershipEvent
import mv.mns.ngo.data.PersonDetails
import mv.mns.ngo.ui.members.MembersList
import mv.mns.ngo.ui.members.MembersListScreen
import mv.mns.ngo.ui.platform.PlatformList
import mv.mns.ngo.ui.platform.PlatformScreen
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.Display
import mv.mns.ngo.ui.welcome.SignInSection
import mv.mns.ngo.ui.welcome.WelcomeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Every screen must read the same way with every screen reader (checked here for every screen). Material's Card and Surface
 * mark "reading groups", and Jieshuo read the last line of such a group first and then again at
 * the end (TalkBack did not). So no screen may contain a reading group other than a button
 * (read as one item) or the page's own scrolling area (it holds the whole page, so it changes
 * nothing about the order).
 */
@RunWith(RobolectricTestRunner::class)
// Real text measuring (Robolectric's default only pretends), on a common small phone screen, so
// the largest-text check measures text as a phone does.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(qualifiers = "w360dp-h780dp")
class ReadingOrderTest {

    @get:Rule
    val compose = createComposeRule()

    private val person = SignedInPerson("aminath@bvism.mv", "Aminath Ali", emailConfirmed = true)
    private val bvism = Membership("org_bvism", "BVISM", owner = true, status = Membership.Status.Open)

    /**
     * Every screen is also checked at the largest text: the phone's largest size with the app's own
     * "Largest" on top. No text may run off the screen, so low vision users can read everything.
     */
    private fun assertNoReadingGroups(screen: @Composable () -> Unit) {
        org.robolectric.RuntimeEnvironment.setFontScale(2f)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    androidx.compose.ui.platform.LocalDensity.current.density, 2f * Display.TEXT_SCALES.last())
            ) { NgoTheme { screen() } }
        }
        // Every text must lie within the screen's width: nothing may run off the side.
        val screenWidth = compose.onRoot().fetchSemanticsNode().size.width
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { node ->
                val bounds = node.boundsInRoot
                check(bounds.left >= -1f && bounds.right <= screenWidth + 1f) {
                    "Runs off the screen at the largest text: ${node.config[SemanticsProperties.Text]} ($bounds, screen width $screenWidth)"
                }
            }
        val group = SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true)
        val page = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        compose.onAllNodes(group and !hasClickAction() and !page, useUnmergedTree = true).assertCountEquals(0)
        // Lines merged into one item that is not a control: Jieshuo read the item and then each line
        // again. Such lines must use readAsOne (one description, no parts). Controls (buttons,
        // checkboxes, radio buttons) are read as one item by every screen reader.
        val mergedText = SemanticsMatcher("merges lines without being a control") {
            // Android's own text fields show up as an empty group; only groups with lines count.
            it.config.isMergingSemanticsOfDescendants && it.children.isNotEmpty() &&
                SemanticsProperties.ToggleableState !in it.config &&
                SemanticsProperties.Selected !in it.config
        }
        compose.onAllNodes(mergedText and !hasClickAction(), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun welcomeAndSignIn() = assertNoReadingGroups {
        WelcomeScreen("0.1.1", "en", {}) { SignInSection(false, null, {}, { _, _ -> }, {}) }
    }

    @Test
    fun yourOrganisations() = assertNoReadingGroups {
        MyOrganisationsScreen(person, MyOrganisations.Found(listOf(bvism, bvism.copy(orgId = "p", status = Membership.Status.Paused)),
            platformAdmin = true), null, {}, {}, {}, {})
    }

    @Test
    fun organisationHome() = assertNoReadingGroups {
        OrganisationHomeScreen(person, bvism)
    }

    @Test
    fun platform() = assertNoReadingGroups {
        PlatformScreen(
            PlatformList.Loaded(listOf(RegisteredOrganisation("org_bvism", "BVISM", true, "head@bvism.mv"))),
            busy = false, registerNotice = null, listNotice = null,
            onRegister = { _, _, _ -> }, onSetPaused = { _, _ -> }, onReload = {}, onBack = {}
        )
    }

    @Test
    fun platformAdmins() = assertNoReadingGroups {
        mv.mns.ngo.ui.platform.PlatformAdminsScreen(listOf("admin@mns.mv", "helper@mns.mv"), "admin@mns.mv", false, null, { _, _ -> }, {}, {})
    }

    @Test
    fun groups() = assertNoReadingGroups {
        val exec = mv.mns.ngo.data.Group("g1", "Executive committee")
        val report = mv.mns.ngo.data.Group("g2", "Report committee", "Writes the annual report", parent = "g1")
        mv.mns.ngo.ui.access.GroupsScreen(listOf(exec, report), canAdd = true, notice = null, returnTo = null, onAdd = {}, onOpen = {}, onBack = {})
    }

    @Test
    fun aGroup() = assertNoReadingGroups {
        val exec = mv.mns.ngo.data.Group("g1", "Executive committee", positions = listOf(mv.mns.ngo.data.GroupPosition("p1", "Chair")),
            people = listOf(mv.mns.ngo.data.GroupPerson("m:1", "Aminath", "1", "a@bvism.mv", "p1")))
        mv.mns.ngo.ui.access.GroupPage(exec, listOf(exec), emptyList(), topAllowed = true, limit = { null },
            people = emptyList(), watchers = listOf("a@bvism.mv" to "a@bvism.mv"), busy = false, notice = null,
            onSave = {}, onCancel = {})
    }

    @Test
    fun peopleWithAccess() = assertNoReadingGroups {
        AccessListScreen("BVISM", "owner@bvism.mv",
            AccessList.Loaded(listOf(AccessEntry("owner@bvism.mv", true, true, emptyList()))), null, null, {}, {}, {}, {})
    }

    @Test
    fun changingAccess() = assertNoReadingGroups {
        AccessEditScreen(AccessEntry("a@bvism.mv", true, false, emptyList()), emptyList(), true, false, null, {}, {})
    }

    private val form = MemberForm(listOf(
        FormField("island", "Island", FieldType.Choice, inList = true, choices = listOf("A", "B")),
        FormField("born", "Born", FieldType.Date), FormField("ok", "Volunteer", FieldType.YesNo)))

    @Test
    fun members() = assertNoReadingGroups {
        MembersListScreen(form, MembersList.Loaded(listOf(Person("p1", "Aminath", listValues = mapOf("island" to "A")),
            Person("p2", "Ali", current = false))), true, true, null, null, {}, {}, {}, {}, {})
    }

    @Test
    fun memberForm() = assertNoReadingGroups {
        MemberEditScreen(form, Person("p1", "Aminath"), mapOf("born" to "2000-01-02"), busy = false, notice = null,
            onSave = { _, _, _, _ -> }, onCancel = {})
    }

    @Test
    fun memberDetails() = assertNoReadingGroups {
        MemberDetailsScreen(form, Person("p1", "Aminath"),
            DetailsState.Loaded(PersonDetails(mapOf("ok" to true), listOf(MembershipEvent("joined", null, "a@b.mv")))),
            canEdit = true, notice = null, {}, {}, {})
    }

    @Test
    fun membersSetUp() = assertNoReadingGroups {
        MembersSetupScreen(form, busy = false, notice = null, focusField = null, {}, { _, _ -> }, {}, {})
    }

    @Test
    fun fieldSetUp() = assertNoReadingGroups {
        FieldEditScreen(form, form.fields.first(), canMoveAnswers = true, busy = false, notice = null, onSave = {}, onCancel = {})
    }

    @Test
    fun fieldSetUpWithACondition() = assertNoReadingGroups {
        FieldEditScreen(form, FormField("x", "Atoll", FieldType.Choice, choices = listOf("A", "B"), showWhenField = "ok", showWhenValue = "yes"),
            canMoveAnswers = true, busy = false, notice = null, onSave = {}, onCancel = {})
    }

    @Test
    fun choosingFromALongList() = assertNoReadingGroups {
        ChoicePage("Country", Countries.all(), selected = "MV", noneLabel = "Not chosen", onPick = {}, onCancel = {})
    }

    @Test
    fun memberDetailsWithALink() = assertNoReadingGroups {
        val withLink = MemberForm(listOf(FormField("card", "ID card", FieldType.Link)))
        MemberDetailsScreen(withLink, Person("p1", "Aminath"),
            DetailsState.Loaded(PersonDetails(mapOf("card" to "https://example.org/card"), emptyList())),
            canEdit = true, notice = null, {}, {}, {})
    }

    @Test
    fun positions() = assertNoReadingGroups {
        PositionsScreen(listOf(Position("p", "Treasurer", listOf("people.view"))), { 1 }, false, null, null, {}, {}, {})
    }

    @Test
    fun positionSetUp() = assertNoReadingGroups {
        PositionEditScreen(Position("p", "Treasurer", listOf("people.view")), emptyList(), 2, false, null, {}, {}, {})
    }

    @Test
    fun whoCanDoWhat() = assertNoReadingGroups {
        WhoCanScreen(listOf(AccessEntry("a@b.mv", true, false, listOf("people.view"))), null, {}, {})
    }

    @Test
    fun peopleWithOnePermission() = assertNoReadingGroups {
        PermissionPeopleScreen(Permission.ViewPeople, listOf(AccessEntry("a@b.mv", true, false, listOf("people.view"))),
            emptyList(), "me@b.mv", true, false, null, {}, {})
    }

    private val activity = mv.mns.ngo.data.Activity("a1", "2026-10-01", "@meeting", "held", partners = listOf("Council"))

    @Test
    fun activities() = assertNoReadingGroups {
        mv.mns.ngo.ui.activities.ActivitiesListScreen(mv.mns.ngo.ui.activities.ActivitiesList.Loaded(listOf(activity)), canEdit = true,
            notice = null, returnTo = null, onAdd = {}, onOpen = {}, onKinds = {}, onReload = {}, onBack = {}, onReport = {})
    }

    @Test
    fun activityDetails() = assertNoReadingGroups {
        mv.mns.ngo.ui.activities.ActivityDetailsScreen(activity, true, false, null, {}, {}, {}, {})
    }

    @Test
    fun recordingAnActivity() = assertNoReadingGroups {
        mv.mns.ngo.ui.activities.ActivityEditScreen(null, listOf(activity), mv.mns.ngo.data.ActivitySettings(partners = listOf("Council")),
            listOf(Person("p1", "Ali")), false, null, {}, {})
    }

    @Test
    fun activitiesSetUp() = assertNoReadingGroups {
        mv.mns.ngo.ui.activities.ActivitySetupScreen(mv.mns.ngo.data.ActivitySettings(form = form), false, null, null, {}, {}, { _, _ -> }, {}, {})
    }

    @Test
    fun activitiesImport() = assertNoReadingGroups {
        mv.mns.ngo.ui.activities.ActivityImportScreen(mv.mns.ngo.data.ActivitySettings(), emptyList(), false, null, {}, {})
    }

    @Test
    fun activitiesReport() = assertNoReadingGroups {
        mv.mns.ngo.ui.activities.ReportScreen(listOf(activity), emptyList(), "BVISM", {})
    }

    @Test
    fun annualReportActivitiesChoices() = assertNoReadingGroups {
        val c = mv.mns.ngo.data.SectionChoices(categories = listOf(mv.mns.ngo.data.ReportCategory("c1", "Rights and a long category name that wraps")))
            .place(listOf("a:a1"), "c1")
        mv.mns.ngo.ui.reports.ChooseActivities("2026", c, listOf(activity, activity.copy(id = "a2", date = "2026-10-05")), listOf("Education"),
            save = { _, _ -> mv.mns.ngo.data.ActionResult.Done }, onBack = {})
    }

    @Test
    fun annualReportMembersChoices() = assertNoReadingGroups {
        mv.mns.ngo.ui.reports.ChooseMembers("2026", mv.mns.ngo.data.SectionChoices(leftOut = setOf("j:p2")),
            mv.mns.ngo.data.MemberChanges(listOf(mv.mns.ngo.data.ReportMember("p1", "Mariyam Ibrahim", "147"), mv.mns.ngo.data.ReportMember("p2", "Test record")),
                listOf(mv.mns.ngo.data.ReportMember("p3", "Ali", reason = "@resigned")), 33),
            save = { _, _ -> mv.mns.ngo.data.ActionResult.Done }, onBack = {})
    }

    @Test
    fun annualReportFinanceChoices() = assertNoReadingGroups {
        mv.mns.ngo.ui.reports.ChooseFinance(mv.mns.ngo.data.SectionChoices(incomeAs = mapOf("@donation" to mv.mns.ngo.data.SectionChoices.BY_EVENT)), listOf("@sponsorship" to 2, "@donation" to 47),
            save = { _, _ -> mv.mns.ngo.data.ActionResult.Done }, onBack = {})
    }

    @Test
    fun bankRoles() = assertNoReadingGroups {
        val s = mv.mns.ngo.data.FinanceSettings(bankRolesOn = true, bankRule = "At least 2 approvers besides the one who makes the payment",
            bankHolders = listOf(mv.mns.ngo.data.BankHolder("h1", mv.mns.ngo.data.BankHolder.APPROVER, "Aminath Ali", from = "2025-04-11", decision = "Meeting 4, 11 April 2025")))
        mv.mns.ngo.ui.finance.BankRolesPage(s, busy = false, notice = null, returnTo = null, onHolder = { _, _ -> }, onRule = {}, onBack = {})
    }

    @Test
    fun aBudgetWithItsPaymentsByLine() = assertNoReadingGroups {
        val b = mv.mns.ngo.data.Budget("b1", "Annual Camp 2026 with a long name that wraps", amount = 22_000_000, lines = listOf(
            mv.mns.ngo.data.BudgetLine("acc", "Accommodation", "@accommodation", count = 15, times = 10, each = 50000,
                unit = mv.mns.ngo.data.BudgetLine.ROOMS, timesUnit = mv.mns.ngo.data.BudgetLine.DAYS),
            mv.mns.ngo.data.BudgetLine("close", "Closing ceremony", amount = 2_000_000)))
        val paid = listOf(
            mv.mns.ngo.data.FinanceEntry("e1", mv.mns.ngo.data.FinanceEntry.OUT, "2026-06-16", "main",
                listOf(mv.mns.ngo.data.EntryLine(522720, "@venue", "", "b1", "acc")), contactName = "A long hotel name that wraps at the largest text size"),
            mv.mns.ngo.data.FinanceEntry("e2", mv.mns.ngo.data.FinanceEntry.OUT, "2026-06-18", "main",
                listOf(mv.mns.ngo.data.EntryLine(1900800, "@meals", "", "b1", "")), contactName = "Hotel"))
        mv.mns.ngo.ui.finance.BudgetPage(b, paid, mv.mns.ngo.data.FinanceSettings(), canManage = true, busy = false, notice = null, focusId = null,
            onEntry = { _, _ -> }, onPlace = {}, onChange = {}, onMove = {}, onReport = {}, onMeeting = null, onBack = {})
    }

    @Test
    fun clearingTestEntries() = assertNoReadingGroups {
        val counts = mv.mns.ngo.data.TestCounts(mapOf(mv.mns.ngo.data.TestPiece.MEMBER_RECORDS to 12, mv.mns.ngo.data.TestPiece.ACTIVITIES to 30,
            mv.mns.ngo.data.TestPiece.FINANCE_ENTRIES to 140, mv.mns.ngo.data.TestPiece.FINANCE_BUDGETS to 4, mv.mns.ngo.data.TestPiece.FINANCE_STARTS to 2))
        mv.mns.ngo.ui.home.ClearTestsPage(Result.success(counts), busy = false, result = null, onClear = { _, _, _ -> }, onBack = {})
    }

    @Test
    fun aCancelledEntryAndCancellingOne() = assertNoReadingGroups {
        val e = mv.mns.ngo.data.FinanceEntry("e1", mv.mns.ngo.data.FinanceEntry.OUT, "2026-06-18", "main",
            listOf(mv.mns.ngo.data.EntryLine(150000, "@meals", "")), status = mv.mns.ngo.data.FinanceEntry.CANCELLED,
            notApprovedReason = "Paid twice by mistake, the bank returned it")
        mv.mns.ngo.ui.finance.EntryPage(e, mv.mns.ngo.data.FinanceSettings(), listOf(e), busy = false, notice = null, canApprove = true,
            whyNotMe = null, canChange = false, canRemove = false, onApprove = {}, onNotApprove = {}, onReject = {}, onChange = {},
            onRefund = null, onRemove = {}, onBack = {}, onCancelEntry = {})
    }

    @Test
    fun cancellingAnEntryWithItsReason() = assertNoReadingGroups {
        mv.mns.ngo.ui.finance.NotApprovePage("Money out 1,500.00, 18 June 2026", false, null, mv.mns.ngo.ui.finance.DecisionWords.CANCEL,
            onSend = {}, onCancel = {})
    }

    @Test
    fun importingBudgets_chosenOnTheImportPage() = assertNoReadingGroups {
        val choices = listOf(mv.mns.ngo.ui.finance.ImportWhat.ENTRIES, mv.mns.ngo.ui.finance.ImportWhat.BUDGETS)
        mv.mns.ngo.ui.finance.BudgetsImportPage(emptyList(), emptyMap(), busy = false, notice = null,
            chooser = { mv.mns.ngo.ui.finance.ImportWhatChoice(choices[1], choices, enabled = true) {} }, onImport = {}, onBack = {})
    }

    @Test
    fun importingPastMeetings() = assertNoReadingGroups {
        mv.mns.ngo.ui.meetings.MeetingsImportPage(mv.mns.ngo.data.Group("exec", "Executive committee"), listOf("m:1" to "Hussain Shareef"),
            emptyList(), "i1", "2026-11-08", busy = false, notice = null, membersOn = { _, _ -> 1 }, minutesOf = { emptyList() }, newId = { "x" }, onImport = {}, onBack = {})
    }

    @Test
    fun meetingImportsToUndo() = assertNoReadingGroups {
        val m = mv.mns.ngo.data.Meeting("p1", "2025-01-27", imported = true, importId = "i1", importedOn = "2026-11-08")
        mv.mns.ngo.ui.meetings.MeetingImportsPage(mv.mns.ngo.data.Group("exec", "Executive committee"),
            mv.mns.ngo.data.MeetingsImport.batches(listOf(m)), busy = false, notice = null, onUndo = {}, onBack = {})
    }

    @Test
    fun aBudgetFormAsItsParts() = assertNoReadingGroups {
        val b = mv.mns.ngo.data.Budget("b1", "Annual Camp 2026 with a long name that wraps", amount = 22_000_000, decision = "Hingaa committee 4, 2 May 2026: passed",
            lines = listOf(mv.mns.ngo.data.BudgetLine("acc", "Accommodation", "@accommodation", count = 15, times = 10, each = 50000,
                unit = mv.mns.ngo.data.BudgetLine.ROOMS, timesUnit = mv.mns.ngo.data.BudgetLine.DAYS)))
        mv.mns.ngo.ui.finance.BudgetEditPage(b, mv.mns.ngo.data.FinanceSettings(), busy = false, notice = null, meetings = { emptyList() },
            onSave = {}, onCancel = {})
    }

    @Test
    fun puttingPaymentsOnTheirLines() = assertNoReadingGroups {
        val b = mv.mns.ngo.data.Budget("b1", "Annual Camp", lines = listOf(mv.mns.ngo.data.BudgetLine("food", "Meals", "@meals"),
            mv.mns.ngo.data.BudgetLine("close", "Closing ceremony")))
        val paid = listOf(mv.mns.ngo.data.FinanceEntry("e2", mv.mns.ngo.data.FinanceEntry.OUT, "2026-06-18", "main",
            listOf(mv.mns.ngo.data.EntryLine(1900800, "@meals", "", "b1", "")), contactName = "A long hotel name that wraps at the largest text size"))
        mv.mns.ngo.ui.finance.PlacePaymentsPage(b, paid, mv.mns.ngo.data.FinanceSettings(), busy = false, notice = null, onSave = {}, onCancel = {})
    }

    @Test
    fun changesWaitingForApproval() = assertNoReadingGroups {
        mv.mns.ngo.ui.members.RequestsScreen(form,
            listOf(Triple(mv.mns.ngo.data.ChangeRequest("r", "p1", "Aminath", "a@b.mv", mapOf("born" to "2000-01-02"), "waiting", null),
                Person("p1", "Aminath"), emptyMap())), false, null, { _, _ -> }, onBack = {})
    }

    @Test
    fun settings() = assertNoReadingGroups { mv.mns.ngo.ui.home.SettingsScreen(onBack = {}) }

    @Test
    fun menu() = assertNoReadingGroups { MenuScreen(person, onSignOut = {}, onBack = {}, onPasswordLink = { mv.mns.ngo.auth.AuthResult.Done }) }

    private val asked = mv.mns.ngo.data.OrgRequest("u1", "head@deaf.mv", "Deaf Society", ownerName = "Aishath Ali", phone = "7771234")

    @Test
    fun registerANewOrganisation_onTheSignInScreen() = assertNoReadingGroups { mv.mns.ngo.ui.welcome.RegisterOrganisationSection(busy = false) {} }

    @Test
    fun aRequestDeclined_saysWhyAndOffersToSendAgain() = assertNoReadingGroups {
        mv.mns.ngo.ui.welcome.OrgRequestAnswer(asked.copy(status = "declined", reason = "No number"), onSendAgain = {}, onSignOut = {})
    }

    @Test
    fun requestsOnThePlatformPage() = assertNoReadingGroups {
        androidx.compose.foundation.layout.Column {
            mv.mns.ngo.ui.platform.OrgRequestsSection(listOf(asked), emptyList(), busy = false, notice = null, onApprove = {}, onDecline = { _, _ -> })
        }
    }

    @Test
    fun formerMembersByReason() = assertNoReadingGroups {
        MembersListScreen(form, MembersList.Loaded(listOf(Person("p1", "Ali", current = false, leftReason = "@resigned"),
            Person("p2", "Hassan", current = false, leftReason = "@died"))), true, true, null, null, {}, {}, {}, {}, {})
    }

    @Test
    fun importMembers() = assertNoReadingGroups {
        ImportScreen(form, emptyList(), busy = false, result = null, onImport = {}, onBack = {})
    }

    @Test
    fun history() = assertNoReadingGroups {
        HistoryScreen(HistoryList.Loaded(listOf(HistoryEntry(null, "a@b.mv", "member", "member.added", "Ali"))), {}, {})
    }

    @Test
    fun homeWithTools() = assertNoReadingGroups {
        OrganisationHomeScreen(person, bvism,
            tools = listOf(HomeTool("members", R.string.members_heading, R.string.people_entry_detail) {}))
    }

    @Test
    fun yourMoneyEntries() = assertNoReadingGroups {
        val e = mv.mns.ngo.data.FinanceEntry("e1", mv.mns.ngo.data.FinanceEntry.OUT, "2026-11-02", "main",
            listOf(mv.mns.ngo.data.EntryLine(5200, "@meals")), contactName = "A long shop name that wraps at the largest text size",
            status = mv.mns.ngo.data.FinanceEntry.NOT_APPROVED, notApprovedReason = "The amount does not match the bank")
        mv.mns.ngo.ui.finance.MyMoneyPage(mv.mns.ngo.data.MyMoney(listOf(e), listOf(e.copy(id = "e2", status = mv.mns.ngo.data.FinanceEntry.REJECTED)),
            listOf(e.copy(id = "e3", status = mv.mns.ngo.data.FinanceEntry.WAITING))), mv.mns.ngo.data.FinanceSettings(), null, {}, {})
    }

    @Test
    fun homeWithYourMoneyEntries() = assertNoReadingGroups {
        OrganisationHomeScreen(person, bvism,
            waiting = listOf(HomeWaiting("waiting_my_money", "Your money entries", "2 to correct. Since you last looked: 3 approved, 1 rejected. 4 waiting for approval.") {}))
    }

    @Test
    fun theFourPlacesAreAlwaysThere_andSayWhatWaits() {
        var section by mutableStateOf(mv.mns.ngo.ui.home.MainSection.HOME)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MainFrame(section, { section = it }, inboxCount = 3) {
            OrganisationHomeScreen(person, bvism) } } }
        listOf("Home", "Tools", "Me").forEach { compose.onAllNodesWithText(it).assertCountEquals(1) }
        // Inbox says how many wait with its name; the badge's number is not said on its own.
        compose.onNodeWithContentDescription("Inbox, 3 waiting").performClick()
        assertEquals(mv.mns.ngo.ui.home.MainSection.INBOX, section)
    }

    @Test
    fun me() = assertNoReadingGroups {
        mv.mns.ngo.ui.home.MePage(person, bvism, mv.mns.ngo.ui.home.MeActions(onMyDetails = {}, onOrgSettings = {}))
    }

    @Test
    fun organisationSettings() = assertNoReadingGroups {
        mv.mns.ngo.ui.home.OrgSettingsPage("BVISM", mv.mns.ngo.ui.home.OrgSettingsActions(onProfile = {}, onFeatures = {}, onLook = {},
            onAccess = {}, onSignatures = {}, onHistory = {}, onClearTests = {}), onBack = {})
    }

    @Test
    fun tools() = assertNoReadingGroups {
        mv.mns.ngo.ui.home.ToolsPage(listOf(HomeTool("members", R.string.members_heading, R.string.people_entry_detail) {}), "BVISM", onOrgProfile = {})
    }

    @Test
    fun inbox() = assertNoReadingGroups {
        mv.mns.ngo.ui.home.InboxPage(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
}
