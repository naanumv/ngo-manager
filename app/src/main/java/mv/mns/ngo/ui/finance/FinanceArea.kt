package mv.mns.ngo.ui.finance

import mv.mns.ngo.ui.forWords
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.BudgetsImport
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceDuties
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.FinanceSummaries
import mv.mns.ngo.data.FinanceSummary
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PlanSuggestions
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken

/** Where the person is inside Finance. */
private sealed interface Place {
    data object Home : Place
    data class Account(val id: String) : Place
    data class Entries(val filter: EntryFilter) : Place
    data class Entry(val id: String) : Place
    /** Recording or changing an entry; [fromRequest]: opened from that request, and back to it after. */
    data class Form(val start: FinanceEntry, val fromRequest: String? = null, val shared: Boolean = false) : Place
    /** A receipt shared into the app: what it is for; [attaching]: choosing the entry to attach it to. */
    data class Shared(val attaching: Boolean = false) : Place
    /** Sending back for correction, or rejecting ([reject]). */
    data class NotApprove(val id: String, val reject: Boolean = false) : Place
    data class CancelEntry(val id: String) : Place
    /** Correcting an approved entry (security review 2026-12-17): why, then the corrected entry, recorded in its place. */
    data class Correct(val id: String) : Place
    data class Receipt(val id: String) : Place
    /** The payments the bill rule asks a bill of that have none. */
    data object NeedBills : Place
    /** A bill or other paper ([id]), opened from [back] (a payment's or a request's page). */
    data class Paper(val id: String, val back: Place) : Place
    /** Adding a paper to payment [entry] or request [request] (the other ""). */
    data class AddPaper(val entry: String, val request: String, val back: Place) : Place
    data object Setup : Place
    data object Budgets : Place
    data class Budget(val id: String) : Place
    /** Adding or changing a budget; [extra]: an amount a waiting payment [forEntry] needs added to it. */
    /** [fromName]: a new budget made from that event name; its past payments are linked once it is saved. */
    data class BudgetEdit(val id: String?, val extra: Long = 0, val forEntry: String? = null, val fromName: String? = null,
                          /** Started from a suggestion for next year ([PlanSuggestions.Suggestion.key]). */
                          val suggestion: String? = null) : Place
    /** Choosing an event name to make a budget of. */
    data object MakeBudget : Place
    /** Next year's plan: activities held every year, not planned yet (see [PlanSuggestions]). */
    data object Suggestions : Place
    data class Move(val id: String) : Place
    /** Putting budget [id]'s payments that are on no line on their lines. */
    data class PlaceLines(val id: String) : Place
    /** Linking the payments [filter] shows to a budget. */
    data class Link(val filter: EntryFilter) : Place
    /** Every budget of [year], with the totals. */
    data class BudgetYear(val year: String) : Place
    /** A programme's report: its budgets together. */
    data class Programme(val name: String) : Place
    /** The shared meeting that approved budget [budget]. */
    data class BudgetMeeting(val budget: String, val meeting: String) : Place
    /** An event's report: from its budget, or (no budget) from the entries named [purpose]. */
    data class Report(val budget: String?, val purpose: String) : Place
    /** The annual financial report of [year]. */
    data class Year(val year: String) : Place
    /** The published summaries (totals only, owner, 2026-12-18), and one of them. */
    data object Summaries : Place
    data class Summary(val id: String) : Place
    /** What a summary about to be published says, exactly as readers will read it, before publishing it from [back]. */
    data class Preview(val back: Place) : Place
    data object Import : Place
    /** The imports done, newest first, each one able to be undone; [key]: the one being undone. */
    data class Imports(val key: String? = null) : Place
    /** The entries a filter shows, as text to read, copy or share (a statement). */
    data class EntriesText(val filter: EntryFilter) : Place
    /** The export with choices of the entries [filter] shows. */
    data class ExportEntries(val filter: EntryFilter) : Place
    data class Requests(val status: String) : Place
    data class Request(val id: String) : Place
    data class RequestForm(val start: MoneyRequest) : Place
    data object Contacts : Place
    /** "Which of your contacts are people?": each unlinked contact ticked as a person or not, then kept in People. */
    data object SortContacts : Place
    /** "Your money entries": to correct, decided since last looked, waiting for approval. */
    data object Mine : Place
    data class OneContact(val id: String) : Place
    data class NotApproveRequest(val id: String) : Place
}

/** How many of the newest shared meetings are offered when choosing the decision that approved a budget. */
private const val SHARED_MEETINGS_TO_CHOOSE = 100L

/**
 * Finance: the accounts and their balances, money in and out, transfers and refunds, approval as
 * the organisation set it, the entries with a filter, budgets and event reports, asking for money
 * (requests, advances, paying people back), and the set-up. Everything is live: what anyone
 * records or approves shows at once. Someone who may only ask for money sees only their requests.
 */
@Composable
fun FinanceArea(
    membership: Membership,
    actor: Actor,
    /** This person's name, said with their approvals. */
    myName: String,
    onBack: () -> Unit,
    /**
     * Opened from Home's "Waiting for approval": starts at the waiting entries themselves, and Back
     * from them returns straight to Home (owner, 2026-11-02: a shortcut in, a shortcut out).
     */
    startAtWaiting: Boolean = false,
    /**
     * Opened from Home's "Your money entries": starts there, and Back from it returns to Home. The
     * value is when they were last looked at before (what was decided since then is listed).
     */
    startAtMine: Long? = null,
    /** Opened at one contact from a person's page in People: Back from it returns there. */
    startContact: String? = null,
    /** Opens a linked contact's record in People ([personId], and the contact to come back to); null: not offered. */
    onOpenPerson: ((personId: String, contactId: String) -> Unit)? = null,
    /** Back from a person's record opened from a contact: Finance starts at that contact again, Back from it to the contacts. */
    backAtContact: String? = null,
    /**
     * Finance was opened only to ask what a shared receipt is for: choosing not to use it leaves Finance, back to where
     * the person was (owner, 2027-01-01: dismissing it left them in Finance).
     */
    openedForReceipt: Boolean = false,
    source: FinanceSource = FinanceSource(),
    peopleSource: mv.mns.ngo.data.PeopleSource = mv.mns.ngo.data.PeopleSource(),
    summariesSource: mv.mns.ngo.data.FinanceSummariesSource = mv.mns.ngo.data.FinanceSummariesSource()
) {
    val orgId = membership.orgId
    val canRecord = membership.can(Permission.RecordFinance.id)
    val canApprove = membership.can(Permission.ApproveFinance.id)
    val canSetUp = membership.can(Permission.SetUpFinance.id)
    val canBudget = membership.can(Permission.ManageBudgets.id)
    val canView = membership.can(Permission.ViewFinance.id)
    // Export and share: its own permission, included in Record money (saved lists from before it
    // existed hold Record money without it, so Record money counts too).
    val canExport = membership.can(Permission.ExportFinance.id) || canRecord
    // Asking is its own permission (owner, 2026-11-01): recording money does not include it.
    val canAsk = membership.can(Permission.AskForMoney.id)
    // Money levels (owner, 2026-12-18): published summaries, for those given them and everyone who sees finance (lists
    // saved before summaries existed hold See finance alone); published and withdrawn by the treasurer, who records the
    // money and prepares its reports (owner, 2026-12-31), and by those who approve or set up.
    val seesSummaries = canView || membership.can(Permission.ViewFinanceSummaries.id)
    val canPublish = canRecord || canApprove || canSetUp
    // Importing entries: as recording money (or setting up finance, for an account's start).
    val canEntriesImport = canSetUp || canRecord
    var importWhat by rememberSaveable { mutableStateOf(ImportWhat.ENTRIES) }
    var requests by remember { mutableStateOf<List<MoneyRequest>>(emptyList()) }
    var budgets by remember { mutableStateOf<List<Budget>>(emptyList()) }
    var settings by remember { mutableStateOf<FinanceSettings?>(null) }
    var entries by remember { mutableStateOf<List<FinanceEntry>?>(null) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    // Someone who only asks for money starts (and stays) with their requests.
    var place by remember { mutableStateOf<Place>(when {
        !canView && seesSummaries -> Place.Summaries
        !canView -> Place.Requests("")
        startAtWaiting -> Place.Entries(EntryFilter(period = EntryFilter.PERIOD_ALL, status = FinanceEntry.WAITING))
        startAtMine != null && canRecord -> Place.Mine
        startContact != null && canRecord -> Place.OneContact(startContact)
        backAtContact != null && canRecord -> Place.OneContact(backAtContact)
        else -> Place.Home
    }) }
    // A receipt shared into the app ([SharedReceipt]): Finance asks what it is for, wherever it was.
    val sharedReceipt = SharedReceipt.waiting
    // Where Finance was when the receipt came, to go back to when it is not used.
    var beforeShared by remember { mutableStateOf<Place?>(null) }
    LaunchedEffect(sharedReceipt != null) {
        if (sharedReceipt != null && canRecord && place !is Place.Shared && (place as? Place.Form)?.shared != true) {
            beforeShared = place
            place = Place.Shared()
        }
    }
    // Where an entry was opened from (a list of entries or an account), so Back returns there.
    var entryFrom by remember { mutableStateOf<Place?>(null) }
    // The meetings shared with everyone, read only while choosing a decision (a budget's, a bank role's), so opening
    // a page costs nothing extra.
    val sharedMeetings: @Composable () -> List<mv.mns.ngo.data.SharedMeeting>? = {
        var shared by remember { mutableStateOf<List<mv.mns.ngo.data.SharedMeeting>?>(null) }
        LaunchedEffect(Unit) {
            mv.mns.ngo.data.MeetingsSource().watchLatestShared(orgId, SHARED_MEETINGS_TO_CHOOSE).collect { answer ->
                shared = answer.getOrNull() ?: shared ?: emptyList()
            }
        }
        shared
    }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        source.watchSettings(orgId).collect { answer -> answer.fold({ settings = it }, { problem = messageForDatabaseError(it) }) }
    }
    LaunchedEffect(reload) {
        if (!canView) { entries = emptyList(); return@LaunchedEffect }
        source.watchEntries(orgId, approvedOnly = !mv.mns.ngo.data.seesUnapproved(membership)).collect { answer -> answer.fold({ entries = it; problem = null }, { problem = messageForDatabaseError(it) }) }
    }
    var summaries by remember { mutableStateOf<List<mv.mns.ngo.data.FinanceSummary>?>(null) }
    // A summary made from a report, shown before it is published (its event names come from labels people typed).
    var candidate by remember { mutableStateOf<FinanceSummary?>(null) }
    LaunchedEffect(reload) {
        if (seesSummaries) summariesSource.watch(orgId).collect { answer -> answer.getOrNull()?.let { summaries = it } }
    }
    LaunchedEffect(reload) {
        source.watchRequests(orgId, onlyBy = if (canView) null else actor.email).collect { answer -> answer.getOrNull()?.let { requests = it } }
    }
    LaunchedEffect(reload) { if (canView) source.watchContacts(orgId).collect { answer -> answer.getOrNull()?.let { contacts = it } } }
    // Members of the register, to choose as who was paid or who paid, for those who may see the list.
    var people by remember { mutableStateOf<List<mv.mns.ngo.data.Person>>(emptyList()) }
    var memberForm by remember { mutableStateOf<mv.mns.ngo.data.MemberForm?>(null) }
    val seesMembers = membership.can(Permission.ListPeople.id) && (canRecord || canAsk || canSetUp)
    LaunchedEffect(reload) { if (seesMembers) peopleSource.watchList(orgId).collect { answer -> answer.getOrNull()?.let { people = it } } }
    LaunchedEffect(reload) { if (seesMembers) peopleSource.watchForm(orgId).collect { answer -> answer.getOrNull()?.let { memberForm = it } } }
    val peopleById = remember(people) { people.associateBy { it.id } }
    // Contacts with a member's name, not linked yet: the finance team is asked whether they are the same person.
    val sameNamed = remember(contacts, people) { mv.mns.ngo.data.ContactMembers.sameNamed(contacts, people) }
    // People in roles who are not members (volunteers, people served...), for those given those roles: chosen and
    // linked like members (owner, 2026-12-01: one person, linked everywhere).
    val others = mv.mns.ngo.ui.people.rememberOthersInPeople(membership, peopleById.keys, reload)
    // The groups this person may add people to, for a contact who is a person kept nowhere yet.
    val rolesSource = remember { mv.mns.ngo.data.RolesSource() }
    val allRoles = mv.mns.ngo.ui.people.rememberPeopleRoles(membership, reload)
    // Their own group ("Paid or paying") for whoever records money, and any group they were given to add people to.
    // Whether a new contact said to be a person is kept in People at once (their own group, "Paid or paying").
    val keepsNewPeople = allRoles.any { it.id == mv.mns.ngo.data.BuiltInGroups.PAYEES && it.on &&
        (membership.can(it.editPermission) || mv.mns.ngo.data.BuiltInGroups.recordsInto(membership, it.id)) }
    // The questions asked of Paid or paying in People, for a new contact (owner, 2026-12-06), sensitive ones left to People.
    var payeeQuestions by remember { mutableStateOf(mv.mns.ngo.data.MemberForm(emptyList())) }
    LaunchedEffect(orgId) {
        mv.mns.ngo.data.PeopleQuestionsSource().watchForm(orgId).collect { a -> a.getOrNull()?.let { f ->
            payeeQuestions = mv.mns.ngo.data.MemberForm(mv.mns.ngo.data.PeopleAnswers.askedFor(f, listOf(mv.mns.ngo.data.BuiltInGroups.PAYEES)).filter { !it.sensitive })
        } }
    }
    val addableRoles = allRoles.filter { it.on && (membership.can(it.editPermission) || mv.mns.ngo.data.BuiltInGroups.recordsInto(membership, it.id)) }
    val othersRoles = remember(others) { others.mapValues { it.value.roles } }
    val paidOrPayingName = allRoles.firstOrNull { it.id == mv.mns.ngo.data.BuiltInGroups.PAYEES }?.name.orEmpty()
    val members = people.map { p ->
        Contact(MEMBER_CHOICE + p.id, p.name, mv.mns.ngo.ui.activities.memberDetail(p, memberForm, null).orEmpty(), member = p.id)
    }
    // Who can be chosen as paid or paying, and linked to a contact: members, then people in roles still in them (said
    // with their roles). Imports and bank holders keep to members.
    val choices = members + others.values.filter { it.current }.map { Contact(MEMBER_CHOICE + it.id, it.name, it.roles, person = it.id) }
    LaunchedEffect(reload) { if (canView) source.watchBudgets(orgId).collect { answer -> answer.getOrNull()?.let { budgets = it } } }
    // The papers behind payments and requests (bills, slips, quotations): their details, for those who see finance.
    val paperSource = remember { mv.mns.ngo.data.FinanceDocumentsSource() }
    var papers by remember { mutableStateOf<List<mv.mns.ngo.data.FinanceDocument>>(emptyList()) }
    LaunchedEffect(reload) { if (canView) paperSource.watchAll(orgId).collect { answer -> answer.getOrNull()?.let { papers = it } } }
    // Someone who only asks sees the papers of the request open, their own.
    var myRequestPapers by remember { mutableStateOf<List<mv.mns.ngo.data.FinanceDocument>>(emptyList()) }
    val openRequest = (place as? Place.Request)?.id ?: ((place as? Place.AddPaper)?.request) ?: (((place as? Place.Paper)?.back as? Place.Request)?.id)
    LaunchedEffect(openRequest, reload) {
        myRequestPapers = emptyList()
        if (!canView && openRequest != null) paperSource.watchMine(orgId, openRequest, actor.email).collect { a -> a.getOrNull()?.let { myRequestPapers = it } }
    }
    val allPapers = if (canView) papers else myRequestPapers
    val needingBills = settings?.let { st -> FinanceMath.sorted(entries.orEmpty().filter { mv.mns.ngo.data.FinanceDocuments.needsBill(it, st, papers) }) }.orEmpty()

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }
    fun go(to: Place) { notice = null; place = to }

    // Still trying the app (no "Real use starts now" yet): any import can be undone, and approved entries removed.
    var testing by remember { mutableStateOf(false) }
    LaunchedEffect(orgId) {
        mv.mns.ngo.data.TestEntriesSource().watchLive(orgId).collect { answer -> testing = answer.isSuccess && answer.getOrNull() == null }
    }

    val s = settings
    val all = entries
    if (s == null || all == null) {
        BackHandler(onBack = onBack)
        ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_heading)) }, rows = listOf(
            ClassicRow.Line("loading", problem?.let { stringResource(it) } ?: stringResource(R.string.working), error = problem != null, live = true),
            if (problem != null) ClassicRow.Action("again", stringResource(R.string.check_again)) { problem = null; reload++ }
            else ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack)))
        return
    }
    val today = Conditions.today()
    val context = LocalContext.current
    val currency = Currencies.first(s.openAccounts)
    // Next year's plan: what is held every year and not planned yet (owner, 2026-11-10).
    val nextYear = ((today.take(4).toIntOrNull() ?: 0) + 1).toString()
    val suggestions = remember(budgets, all, nextYear) { PlanSuggestions.of(budgets, all, nextYear) }
    // Each advance given is its own place in the books (the money the person holds), so what was
    // given, spent and given back is recorded like any account (owner, 2026-10-27).
    val advances = requests.filter { it.kind == MoneyRequest.ADVANCE && (it.status == FinanceEntry.APPROVED || it.status == MoneyRequest.CLOSED) }
    val advanceAccounts = advances.map { r ->
        FinanceAccount(r.advanceAccount, stringResource(R.string.finance_advance_account, r.byName.ifBlank { r.by }), cash = true, currency = currency,
            closed = r.status == MoneyRequest.CLOSED)
    }
    val sv = s.copy(accounts = s.accounts + advanceAccounts)
    fun requestOf(id: String) = requests.firstOrNull { it.id == id }

    when (val shown = place) {
        Place.Home -> {
            BackHandler(onBack = onBack)
            FinanceHome(s, all, canRecord, canSetUp, busy, notice, returnTo,
                onEntry = { id -> returnTo = "recent-$id"; entryFrom = shown; go(Place.Entry(id)) },
                onBudgets = if (budgets.isNotEmpty() || canBudget) ({ returnTo = "budgets"; go(Place.Budgets) }) else null,
                // The list of requests: while a way of asking is on, or while an earlier request is still open (so it can be finished).
                requests = if (s.asking || requests.any { it.status == FinanceEntry.WAITING || it.status == FinanceEntry.APPROVED }) requests else null,
                advances = advances.filter { it.status == FinanceEntry.APPROVED }.map { r ->
                    stringResource(R.string.finance_advance_holds, r.byName.ifBlank { r.by }, "${Money.shown(FinanceMath.held(r, all))} $currency")
                },
                onRequests = { status -> returnTo = "requests-$status"; go(Place.Requests(status)) },
                onAsk = if (s.asking && canAsk) ({ returnTo = "ask"; go(Place.RequestForm(newRequest(s, today, actor, myName))) }) else null,
                onYear = { returnTo = "year"; go(Place.Year(today.take(4))) },
                onSummaries = { returnTo = "summaries"; go(Place.Summaries) },
                // One import page: entries (into an account, so only once there is one) and, for those who make budgets, budgets.
                onImport = if (s.importOn && ((canEntriesImport && s.accounts.isNotEmpty()) || canBudget)) ({ returnTo = "import"; go(Place.Import) }) else null,
                // Undoing an import removes approved entries: those who approve money only, while importing is on, for a few days.
                onImports = if (canApprove && s.importOn && mv.mns.ngo.data.FinanceImports.undoable(all, s.undoDays, testing).isNotEmpty())
                    ({ returnTo = "imports"; go(Place.Imports()) }) else null,
                onContacts = if (canRecord) ({ returnTo = "contacts"; go(Place.Contacts) }) else null,
                onAccount = { returnTo = it; go(Place.Account(it)) },
                onRecord = { type -> returnTo = "record-$type"; go(Place.Form(newEntry(type, s, today, actor, myName))) },
                onEntries = { filter -> returnTo = if (filter.status.isNotEmpty()) "waiting" else "entries"; go(Place.Entries(filter)) },
                onSetup = { returnTo = "setup"; go(Place.Setup) },
                onBack = onBack,
                needBills = needingBills.size,
                onNeedBills = { returnTo = "need-bills"; go(Place.NeedBills) },
                email = actor.email, canApprove = canApprove,
                onMine = { returnTo = "to-correct"; go(Place.Mine) })
        }
        Place.NeedBills -> {
            BackHandler { go(Place.Home) }
            // The payments the bill rule asks a bill of that have none, newest first, each opened to add it.
            ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_papers)) }, rows = buildList {
                add(ClassicRow.Line("about", stringResource(R.string.finance_bills_missing_about, "${Money.shown(s.billOver)} $currency".trim())))
                if (needingBills.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_bills_missing_none), tone = ClassicRow.EMPTY))
                needingBills.forEach { e ->
                    add(entryRow(e.id, e, sv, stringResource(R.string.org_open)) { returnTo = e.id; entryFrom = shown; go(Place.Entry(e.id)) })
                }
                add(ClassicRow.Action("back", stringResource(R.string.finance_back)) { go(Place.Home) })
            }, focusId = returnTo)
        }
        is Place.Account -> {
            BackHandler { go(Place.Home) }
            val account = s.account(shown.id)
            if (account == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            AccountPage(account, s, all,
                onEntry = { returnTo = it; entryFrom = shown; go(Place.Entry(it)) },
                onWaiting = { returnTo = "waiting"; go(Place.Entries(EntryFilter(account = account.id, period = EntryFilter.PERIOD_ALL,
                    status = FinanceEntry.WAITING))) },
                onBack = { go(Place.Home) },
                focusId = returnTo)
        }
        is Place.Entries -> {
            val leave = { if (startAtWaiting) onBack() else go(Place.Home) }
            // Kinds as people read them, for the audit pack's import files (the same words the entries export uses).
            val packKinds = all.flatMap { e -> e.lines.map { it.kind } }.filter { it.isNotEmpty() }.distinct().associateWith { kindName(it) }
            BackHandler(onBack = leave)
            EntriesPage(shown.filter, sv, all, contacts, returnTo,
                onFilter = { notice = null; place = Place.Entries(it) },
                onShare = if (canExport) ({ go(Place.EntriesText(shown.filter)) }) else null,
                onEntry = { returnTo = it; entryFrom = shown; go(Place.Entry(it)) },
                onBack = leave,
                budgets = budgets,
                notice = notice,
                busy = busy,
                onExport = if (!canExport) null else { table, withReceipts ->
                    busy = true
                    notice = null
                    scope.launch {
                        val inTable = all.filter { e -> table.any { row -> row.firstOrNull() == e.id } }
                        // The pack imports back (owner, 2026-11-16): each account's approved entries in the import's columns,
                        // from its opening balance when the list is from the start.
                        val importFiles = if (!withReceipts) emptyList() else sv.accounts.mapNotNull { a ->
                            if (inTable.none { (it.account == a.id || it.toAccount == a.id) && it.status == FinanceEntry.APPROVED }) null
                            else a.name to mv.mns.ngo.data.FinanceImport.asFile(a, sv.accounts, inTable, budgets, sv.questions.fields,
                                { k -> packKinds[k] ?: k }, opening = shown.filter.period == EntryFilter.PERIOD_ALL)
                        }
                        notice = FinanceExport.share(context, orgId, table, inTable.filter { it.receipt }, withReceipts, today, source,
                            // Each payment's papers, and those of the request it pays.
                            papers = inTable.flatMap { e ->
                                papers.filter { it.entry == e.id || (e.request.isNotEmpty() && it.request == e.request) }.map { it to e }
                            }, importFiles = importFiles)
                        busy = false
                    }
                },
                onExportEntries = if (!canExport) null else ({ go(Place.ExportEntries(shown.filter)) }),
                onLink = if (canBudget) ({ returnTo = "link"; go(Place.Link(shown.filter)) }) else null)
        }
        is Place.ExportEntries -> {
            val back = { go(Place.Entries(shown.filter)) }
            BackHandler(onBack = back)
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            FinanceExportPage(shown.filter.apply(all, today), sv, budgets, shown.filter.account, shown.filter.period == EntryFilter.PERIOD_ALL, busy, notice,
                filterText = filterWords(shown.filter, sv, contacts, budgets),
                onExport = { rows, format, accountName ->
                    val name = context.getString(R.string.finance_export_file, accountName, today)
                    when (format) {
                        mv.mns.ngo.ui.activities.ExportFormat.EXCEL -> {
                            busy = true
                            scope.launch { notice = FinanceExport.share(context, orgId, rows, emptyList(), false, today, source, name = "$name.xlsx"); busy = false }
                        }
                        mv.mns.ngo.ui.activities.ExportFormat.CSV ->
                            notice = mv.mns.ngo.ui.ShareFile.share(context, mv.mns.ngo.data.ExportTable.csv(rows).toByteArray(Charsets.UTF_8), "$name.csv", "text/csv")
                        mv.mns.ngo.ui.activities.ExportFormat.TEXT -> {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(mv.mns.ngo.data.ExportTable.text(rows)))
                            notice = Notice(R.string.finance_export_copied, isError = false, args = listOf((rows.size - 1).toString()))
                        }
                    }
                }, onBack = back)
        }
        is Place.Link -> {
            val back = { go(Place.Entries(shown.filter)) }
            BackHandler(enabled = !busy, onBack = back)
            LinkEntriesPage(shown.filter.apply(all, today), budgets, busy, notice,
                onLink = { budget, linked ->
                    busy = true
                    notice = null
                    scope.launch {
                        when (val result = source.linkToBudget(orgId, linked, budget, actor)) {
                            ActionResult.Done -> { place = Place.Entries(shown.filter); notice = Notice(R.string.finance_linked, isError = false, args = listOf(linked.size.toString(), budget.name)) }
                            is ActionResult.Problem -> notice = Notice(result.message)
                        }
                        busy = false
                    }
                },
                onCancel = back)
        }
        is Place.Entry -> {
            val back = { go(entryFrom ?: Place.Home) }
            BackHandler(enabled = !busy, onBack = back)
            // As it is now; gone (removed by someone): back to Finance.
            val entry = all.firstOrNull { it.id == shown.id }
            if (entry == null) { LaunchedEffect(Unit) { back() }; return }
            val about = entrySummary(entry, sv)
            val removedAbout = entrySentence(entry, sv)
            mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.entryTopic(orgId, entry.id))
            EntryPage(entry, sv, all, busy, notice,
                canApprove = canApprove && FinanceMath.mayApprove(s, entry, actor.email),
                whyNotMe = when {
                    !canApprove || entry.status != FinanceEntry.WAITING -> null
                    actor.email in entry.approvals -> R.string.finance_already_approved
                    FinanceMath.ownWork(s, entry, actor.email) -> R.string.finance_not_own
                    else -> null
                },
                // Only an entry not approved yet is changed; an approved one is corrected (cancelled and recorded again),
                // a rejected or cancelled one stays as it was decided (security review 2026-12-17).
                canChange = canRecord && (entry.status == FinanceEntry.WAITING || entry.status == FinanceEntry.NOT_APPROVED),
                onCorrect = if (canRecord && entry.status == FinanceEntry.APPROVED) ({ go(Place.Correct(entry.id)) }) else null,
                // Those who record remove what is not approved yet; approvers an approved one only while trying the
                // app (a wrong one would otherwise stay in the books): on a waiting one they approve, send back or
                // reject. In real use an approved entry is cancelled with a reason and kept (owner, 2026-11-08).
                // Only what was never decided (waiting, or sent back) is removed in real use; approved, cancelled and
                // rejected entries stay on record (security review 2026-12-18; the database rules say the same).
                canRemove = if (testing) canRecord || canApprove
                    else canRecord && (entry.status == FinanceEntry.WAITING || entry.status == FinanceEntry.NOT_APPROVED),
                onCancelEntry = if (FinanceMath.mayCancel(s, entry, canApprove, canRecord) && !testing) ({ go(Place.CancelEntry(entry.id)) }) else null,
                onApprove = { run(R.string.finance_approved_done, { source.approve(orgId, entry.id, s, myName, actor, about) }) {} },
                onNotApprove = { go(Place.NotApprove(entry.id)) },
                onReject = { go(Place.NotApprove(entry.id, reject = true)) },
                onChange = { go(Place.Form(entry)) },
                onRefund = if (canRecord && entry.type == FinanceEntry.OUT && entry.status == FinanceEntry.APPROVED) ({
                    go(Place.Form(entry.copy(id = "", type = FinanceEntry.REFUND, date = today, refundOf = entry.id, reference = "", note = "", receipt = false,
                        status = FinanceEntry.APPROVED, approvals = emptyList(), approvedBy = emptyList(), notApprovedReason = "",
                        recordedBy = actor.email, recordedByName = myName)))
                }) else null,
                // The history keeps what was removed: its state, date, amount, who and account (reviewer, 2026-12-21: "someone
                // removed something" alone helps little in an investigation).
                onRemove = { run(R.string.finance_removed, { source.remove(orgId, entry.id, actor, removedAbout) }) { returnTo = null; place = entryFrom ?: Place.Home } },
                onReceipt = if (entry.receipt) ({ go(Place.Receipt(entry.id)) }) else null,
                papers = paperRows(allPapers.filter { it.entry == entry.id },
                    fromRequest = if (entry.request.isEmpty()) emptyList() else allPapers.filter { it.request == entry.request },
                    missingBillOver = if (mv.mns.ngo.data.FinanceDocuments.needsBill(entry, s, allPapers)) "${Money.shown(s.billOver)} $currency".trim() else null,
                    busy = busy, onPaper = { go(Place.Paper(it, shown)) },
                    onAdd = if (canRecord) ({ go(Place.AddPaper(entry.id, "", shown)) }) else null),
                onBack = back,
                budgets = budgets,
                onIncrease = if (canBudget) ({ budgetId, needed -> go(Place.BudgetEdit(budgetId, needed, entry.id)) }) else null)
        }
        is Place.Paper -> {
            val d = allPapers.firstOrNull { it.id == shown.id }
            // Gone (removed by someone, or this one): back to where it was opened from.
            if (d == null) { LaunchedEffect(Unit) { place = shown.back }; return }
            val title = all.firstOrNull { it.id == d.entry }?.let { entrySentence(it, sv) } ?: requestOf(d.request)?.about.orEmpty()
            val r = requestOf(d.request)
            val mayRemove = canRecord || (r != null && r.by == actor.email && r.status == FinanceEntry.WAITING)
            PaperPage(orgId, d, title, paperSource, busy, notice,
                onRemove = if (mayRemove) ({
                    run(R.string.finance_paper_removed_done, { paperSource.remove(orgId, d, actor, title) }) { place = shown.back }
                }) else null,
                onBack = { go(shown.back) })
        }
        is Place.AddPaper -> {
            val entry = all.firstOrNull { it.id == shown.entry }
            val r = requestOf(shown.request)
            val title = entry?.let { entrySentence(it, sv) } ?: r?.about.orEmpty()
            AddPaperPage(title, if (r != null) mv.mns.ngo.data.FinanceDocument.QUOTATION else mv.mns.ngo.data.FinanceDocument.BILL, busy, notice,
                onAdd = { kind, type, name, bytes ->
                    val d = mv.mns.ngo.data.FinanceDocument(mv.mns.ngo.data.FinanceDocumentsSource.newId(), kind, type, name, bytes.size, 0,
                        entry = shown.entry, request = shown.request, requestBy = r?.by.orEmpty(), addedByName = myName)
                    run(R.string.finance_paper_added_done, { paperSource.add(orgId, d, bytes, actor, today, title) }) { place = shown.back }
                },
                onCancel = { go(shown.back) })
        }
        is Place.Receipt -> {
            BackHandler { go(Place.Entry(shown.id)) }
            val entry = all.firstOrNull { it.id == shown.id }
            ReceiptPage(orgId, shown.id, entry?.let { entrySentence(it, sv) }.orEmpty(), source, onBack = { go(Place.Entry(shown.id)) })
        }
        is Place.NotApprove -> {
            BackHandler(enabled = !busy) { go(Place.Entry(shown.id)) }
            val entry = all.firstOrNull { it.id == shown.id }
            if (entry == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            val about = entrySummary(entry, s)
            NotApprovePage(about, busy, notice, if (shown.reject) DecisionWords.REJECT else DecisionWords.SEND_BACK,
                onSend = { reason ->
                    run(if (shown.reject) R.string.finance_rejected_done else R.string.finance_not_approved_done,
                        { source.notApprove(orgId, entry.id, reason, actor, about, reject = shown.reject) }) {
                        place = Place.Entry(entry.id)
                    }
                },
                onCancel = { go(Place.Entry(shown.id)) })
        }
        is Place.Correct -> {
            BackHandler(enabled = !busy) { go(Place.Entry(shown.id)) }
            val entry = all.firstOrNull { it.id == shown.id }
            if (entry == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            NotApprovePage(entrySummary(entry, s), busy, notice, DecisionWords.CORRECT,
                onSend = { reason ->
                    // The corrected entry starts as this one, to change what was wrong; recorded by this person.
                    go(Place.Form(entry.copy(id = "", replaces = entry.id, replaceReason = reason.trim(), status = FinanceEntry.APPROVED,
                        approvals = emptyList(), approvedBy = emptyList(), notApprovedReason = "", receipt = false, imported = false, importId = "",
                        editors = emptyList(), replacedBy = "", recordedBy = actor.email, recordedByName = myName)))
                },
                onCancel = { go(Place.Entry(shown.id)) })
        }
        is Place.CancelEntry -> {
            BackHandler(enabled = !busy) { go(Place.Entry(shown.id)) }
            val entry = all.firstOrNull { it.id == shown.id }
            if (entry == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            val about = entrySummary(entry, s)
            NotApprovePage(about, busy, notice, DecisionWords.CANCEL,
                onSend = { reason ->
                    run(R.string.finance_cancelled_done, { source.cancel(orgId, entry.id, reason, actor, about) }) { place = Place.Entry(entry.id) }
                },
                onCancel = { go(Place.Entry(shown.id)) })
        }
        is Place.Form -> {
            val existing = shown.start.id.takeIf { it.isNotEmpty() }
            val back = {
                when {
                    shown.fromRequest != null -> go(Place.Request(shown.fromRequest))
                    existing != null -> go(Place.Entry(existing))
                    // Opened for a shared receipt: back to choosing what it is for.
                    shown.shared -> go(Place.Shared())
                    else -> go(Place.Home)
                }
            }
            BackHandler(enabled = !busy, onBack = back)
            androidx.compose.runtime.CompositionLocalProvider(LocalKeepsNewPeople provides keepsNewPeople, LocalPayeeQuestions provides payeeQuestions) {
            EntryForm(shown.start, sv, contacts, FinanceMath.purposes(all), budgets.filter { !it.closed }, all, busy, notice,
                members = choices,
                startReceipt = if (shown.shared) SharedReceipt.waiting else null,
                newContactId = { source.newContactId(orgId) },
                onSave = { entry, newContact, receipt ->
                    // Saved waiting for approval when the organisation's rule says so; a change starts its approvals afresh.
                    // Paying an approved request counts at once: it was approved before the spending.
                    // Over its budget's whole plan, it waits for approval whatever the usual rule (owner, 2026-11-01).
                    // A correction counted at once cancels the entry it corrects in the same step, when this person may cancel
                    // it; otherwise it waits, and its approval cancels it (security review 2026-12-17).
                    val replaced = all.firstOrNull { it.id == entry.replaces && entry.replaces.isNotEmpty() && it.status == FinanceEntry.APPROVED }
                    val mayCancelReplaced = replaced != null && FinanceMath.mayCancel(s, replaced, canApprove, canRecord)
                    val status = when {
                        entry.overBudget > 0 -> FinanceEntry.WAITING
                        replaced != null && !mayCancelReplaced -> FinanceEntry.WAITING
                        else -> FinanceMath.statusFor(s, entry, requestOf(entry.request))
                    }
                    val saved = entry.copy(status = status, approvals = emptyList(), approvedBy = emptyList(), notApprovedReason = "")
                    val adds = FinanceMath.addsToRequest(s, saved)
                    val summary = summaryText(context, saved, sv, newContact?.name ?: saved.contactName)
                    run(if (saved.status == FinanceEntry.WAITING) R.string.finance_saved_waiting else R.string.finance_saved,
                        { source.save(orgId, saved, newContact, actor, summary, (receipt as? ReceiptChange.New)?.bytes, addsToRequest = adds,
                            cancelsReplaced = replaced != null && saved.status == FinanceEntry.APPROVED) }) {
                        if (shown.shared) SharedReceipt.done()
                        returnTo = existing
                        place = when {
                            shown.fromRequest != null -> Place.Request(shown.fromRequest)
                            existing != null -> Place.Entry(existing)
                            else -> Place.Home
                        }
                    }
                },
                onCancel = back)
            }
        }
        is Place.Shared -> {
            val bytes = SharedReceipt.waiting
            val leave = {
                SharedReceipt.done()
                if (openedForReceipt) onBack() else go(beforeShared ?: Place.Home)
                beforeShared = null
            }
            if (bytes == null) { LaunchedEffect(Unit) { go(Place.Home) }; return }
            if (shown.attaching) {
                BackHandler(enabled = !busy) { go(Place.Shared()) }
                // Entries a receipt can go with; rejected entries and transfers never.
                val possible = all.filter { it.status != FinanceEntry.REJECTED && it.status != FinanceEntry.CANCELLED && it.type != FinanceEntry.TRANSFER }
                AttachReceiptPage(possible.filter { !it.receipt }, anyEntries = possible.isNotEmpty(), sv, busy, notice,
                    onRecordOut = { go(Place.Form(newEntry(FinanceEntry.OUT, s, today, actor, myName), shared = true)) },
                    onAttach = { e ->
                        run(R.string.finance_receipt_attached_done, { source.attachReceipt(orgId, e.id, bytes, actor, entrySummaryText(context, e, sv)) }) {
                            SharedReceipt.done(); returnTo = e.id; entryFrom = null; place = Place.Entry(e.id)
                        }
                    },
                    onBack = { go(Place.Shared()) })
            } else {
                BackHandler(onBack = leave)
                SharedReceiptPage(
                    onOut = { go(Place.Form(newEntry(FinanceEntry.OUT, s, today, actor, myName), shared = true)) },
                    onIn = { go(Place.Form(newEntry(FinanceEntry.IN, s, today, actor, myName), shared = true)) },
                    onAttach = { go(Place.Shared(attaching = true)) },
                    onCancel = leave)
            }
        }
        Place.Budgets -> {
            BackHandler { go(Place.Home) }
            // The lines' kinds in the organisation's words, for the file to import again.
            val lineKinds = budgets.flatMap { b -> b.lines.map { it.kind } }.filter { it.isNotEmpty() }.distinct().associateWith { kindName(it) }
            BudgetsPage(budgets, all, canBudget, returnTo,
                // Events, projects and labels without a budget of their own: each has a report across budgets and years.
                others = (FinanceMath.purposes(all) + FinanceMath.labels(all)).distinctBy { it.lowercase() }
                    .filter { p -> budgets.none { it.name.equals(p, ignoreCase = true) } },
                onBudget = { returnTo = it; go(Place.Budget(it)) },
                onOther = { p -> returnTo = "p-$p"; go(Place.Report(null, p)) },
                onProgramme = { p -> returnTo = "prog-$p"; go(Place.Programme(p)) },
                onAdd = { go(Place.BudgetEdit(null)) },
                onMakeBudget = if (canBudget && mv.mns.ngo.data.FinanceMath.eventNames(all, budgets).isNotEmpty())
                    ({ returnTo = "make-budget"; go(Place.MakeBudget) }) else null,
                onYear = { y -> returnTo = "year"; go(Place.BudgetYear(y)) },
                thisYear = today.take(4),
                suggestions = if (canBudget) suggestions.size else 0,
                nextYear = nextYear,
                onSuggestions = { returnTo = "suggestions"; go(Place.Suggestions) },
                // Those who plan budgets or may take finance out (owner, 2026-12-30: recording finance, he found no export).
                onExport = if (!canBudget && !canExport) null else ({
                    busy = true
                    notice = null
                    scope.launch {
                        notice = mv.mns.ngo.ui.ShareFile.table(context, BudgetsImport.asFile(budgets) { lineKinds[it].orEmpty() }, "Budgets",
                            context.getString(R.string.finance_budgets_export_file, today), BudgetsImport.AMOUNT_COLUMNS)
                        busy = false
                    }
                }),
                busy = busy, notice = notice,
                onBack = { go(Place.Home) })
        }
        Place.Suggestions -> {
            BackHandler { go(Place.Budgets) }
            PlanSuggestionsPage(nextYear, suggestions, s.openAccounts.firstOrNull()?.currency.orEmpty(), returnTo,
                onPick = { key -> returnTo = "s-$key"; go(Place.BudgetEdit(null, suggestion = key)) },
                onBack = { go(Place.Budgets) })
        }
        is Place.BudgetYear -> {
            BackHandler { go(Place.Budgets) }
            BudgetYearPage(shown.year, budgets, all,
                onYear = { place = Place.BudgetYear(it) },
                onBudget = { returnTo = it; go(Place.Budget(it)) },
                onBack = { go(Place.Budgets) },
                focusId = returnTo)
        }
        is Place.BudgetMeeting -> {
            val back = { go(Place.Budget(shown.budget)) }
            BackHandler(onBack = back)
            var meeting by remember { mutableStateOf<mv.mns.ngo.data.SharedMeeting?>(null) }
            var gone by remember { mutableStateOf(false) }
            LaunchedEffect(shown.meeting) {
                mv.mns.ngo.data.MeetingsSource().watchSharedOne(orgId, shown.meeting).collect { answer ->
                    answer.onSuccess { meeting = it; gone = it == null }
                }
            }
            val m = meeting
            if (m != null) mv.mns.ngo.ui.meetings.SharedMeetingPage(m, onBack = back)
            else ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_open_meeting)) }, rows = listOf(
                ClassicRow.Line("loading", stringResource(if (gone) R.string.finance_meeting_not_shared else R.string.working), live = true),
                ClassicRow.Action("back", stringResource(R.string.finance_budgets_back), onClick = back)))
        }
        is Place.Budget -> {
            BackHandler(enabled = !busy) { go(Place.Budgets) }
            val b = budgets.firstOrNull { it.id == shown.id }
            if (b == null) { LaunchedEffect(Unit) { go(Place.Budgets) }; return }
            BudgetPage(b, all, s, canBudget, busy, notice, returnTo,
                onEntry = { row, id -> returnTo = row; entryFrom = shown; go(Place.Entry(id)) },
                onPlace = { returnTo = "place"; go(Place.PlaceLines(b.id)) },
                onChange = { go(Place.BudgetEdit(b.id)) },
                onMove = { go(Place.Move(b.id)) },
                onReport = { go(Place.Report(b.id, b.name)) },
                onMeeting = if (b.decisionMeeting.isNotEmpty()) ({ go(Place.BudgetMeeting(b.id, b.decisionMeeting)) }) else null,
                onBack = { go(Place.Budgets) },
                // Only while trying the app, and only with no payment or request on it, so nothing is left pointing nowhere.
                onRemove = if (canBudget && testing && all.none { e -> e.lines.any { it.budget == b.id } } &&
                    requests.none { r -> r.lines.any { it.budget == b.id } }) ({
                    run(R.string.finance_budget_removed, { source.removeBudget(orgId, b, actor) }) { returnTo = null; place = Place.Budgets }
                }) else null)
        }
        Place.MakeBudget -> {
            BackHandler(enabled = !busy) { go(Place.Budgets) }
            EventNamePickPage(mv.mns.ngo.data.FinanceMath.eventNames(all, budgets),
                onPick = { go(Place.BudgetEdit(null, fromName = it)) }, onCancel = { go(Place.Budgets) })
        }
        is Place.BudgetEdit -> {
            val existing = shown.id?.let { id -> budgets.firstOrNull { it.id == id } }
            val back = { when {
                shown.forEntry != null -> go(Place.Entry(shown.forEntry))
                existing != null -> go(Place.Budget(existing.id))
                shown.suggestion != null -> go(Place.Suggestions)
                else -> go(Place.Budgets)
            } }
            val suggested = shown.suggestion?.let { key -> suggestions.firstOrNull { it.key == key } }
            BackHandler(enabled = !busy, onBack = back)
            // Made from an event name: its name and the dates of its payments filled in.
            val named = shown.fromName?.let { n -> all.filter { e -> e.lines.any { it.budget.isEmpty() && it.purpose.trim().equals(n, ignoreCase = true) } }.map { it.date } }
            BudgetEditPage(existing, s, busy, notice, myName = myName, extra = shown.extra,
                programmes = budgets.map { it.programme }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sorted(),
                meetings = sharedMeetings,
                prefill = shown.fromName?.let { n -> Budget(Budget.newId(), n, from = named.orEmpty().minOrNull().orEmpty(), to = named.orEmpty().maxOrNull().orEmpty()) }
                    ?: suggested?.let { sg -> PlanSuggestions.budgetFor(sg, nextYear, Budget.newId()).copy(note = stringResource(R.string.plan_suggestion_note,
                        sg.last.name, sg.last.year, "${Money.shown(sg.spent)} ${s.openAccounts.firstOrNull()?.currency.orEmpty()}".trim())) },
                onSave = { b -> run(R.string.finance_saved, {
                    val saved = source.saveBudget(orgId, b, actor, if (existing == null) "budget.added" else "budget.changed")
                    // Its past payments, linked to it (only the parts of that name).
                    val linking = shown.fromName?.let { mv.mns.ngo.data.FinanceMath.madeBudget(all, it, b) }.orEmpty()
                    if (saved is ActionResult.Problem || linking.isEmpty()) saved else source.linkToBudget(orgId, linking, b, actor)
                }) {
                    // Increased for a waiting payment: back to it, to approve it now.
                    if (shown.forEntry != null) place = Place.Entry(shown.forEntry) else { returnTo = b.id; place = Place.Budget(b.id) }
                } },
                onCancel = back)
        }
        is Place.Move -> {
            BackHandler(enabled = !busy) { go(Place.Budget(shown.id)) }
            val b = budgets.firstOrNull { it.id == shown.id }
            if (b == null) { LaunchedEffect(Unit) { go(Place.Budgets) }; return }
            MovePage(b, all, myName, busy, notice,
                onSave = { move -> run(R.string.finance_moved, { source.saveBudget(orgId, b.copy(moves = b.moves + move), actor, "budget.moved") }) {
                    place = Place.Budget(b.id)
                } },
                onCancel = { go(Place.Budget(shown.id)) })
        }
        is Place.PlaceLines -> {
            BackHandler(enabled = !busy) { go(Place.Budget(shown.id)) }
            val b = budgets.firstOrNull { it.id == shown.id }
            if (b == null) { LaunchedEffect(Unit) { go(Place.Budgets) }; return }
            PlacePaymentsPage(b, all, s, busy, notice,
                onSave = { placed -> run(R.string.finance_placed, { source.linkToBudget(orgId, placed, b, actor) }) { place = Place.Budget(b.id) } },
                onCancel = { go(Place.Budget(shown.id)) })
        }
        is Place.Programme -> {
            BackHandler { go(Place.Budgets) }
            val inIt = budgets.filter { it.programme.equals(shown.name, ignoreCase = true) }
            val currency = s.openAccounts.firstOrNull()?.currency.orEmpty()
            val kindWords = (s.offeredSpendingKinds + s.offeredIncomeKinds + all.flatMap { e -> e.lines.map { it.kind } }).distinct()
                .associateWith { kindName(it) }
            mv.mns.ngo.ui.meetings.MinutesPage(stringResource(R.string.finance_programme_report, shown.name),
                programmeLines(context, shown.name, inIt, all, currency) { kindWords[it] ?: it }, null, onBack = { go(Place.Budgets) },
                backLabel = stringResource(R.string.finance_budgets_back))
        }
        is Place.Report -> {
            val b = shown.budget?.let { id -> budgets.firstOrNull { it.id == id } }
            val back = { if (b != null) go(Place.Budget(b.id)) else go(Place.Budgets) }
            BackHandler(onBack = back)
            // The currency of the accounts the event's money went through (the first one).
            val currency = all.firstOrNull { e -> e.lines.any { (b != null && it.budget == b.id) || it.purpose.equals(shown.purpose, ignoreCase = true) } }
                ?.let { s.account(it.account)?.currency }.orEmpty()
            val title = stringResource(R.string.finance_report_title, b?.name ?: shown.purpose)
            val forReports = FinanceMath.forReports(all, contacts)
            val summaryId = FinanceSummary.eventId(b, shown.purpose)
            mv.mns.ngo.ui.meetings.MinutesPage(title, reportLines(b?.name ?: shown.purpose, b, shown.purpose, forReports, currency), null, onBack = back,
                backLabel = stringResource(R.string.finance_budgets_back),
                // Its totals only (no givers, payees or payments) published for those who see summaries (owner, 2026-12-18).
                extra = if (!canPublish) emptyList() else publishRows(summaries?.firstOrNull { it.id == summaryId }, busy, notice) {
                    val r = FinanceMath.eventReport(forReports, b, shown.purpose)
                    candidate = FinanceSummary(summaryId, FinanceSummary.EVENT, b?.name ?: shown.purpose, r.first, r.last,
                        listOf(FinanceSummaries.ofEvent(forReports, b, shown.purpose, currency)), myName, null)
                    go(Place.Preview(shown))
                })
        }
        Place.Summaries -> {
            val leave = if (canView) ({ go(Place.Home) }) else onBack
            BackHandler(onBack = leave)
            SummariesPage(summaries, returnTo, onOpen = { returnTo = it; go(Place.Summary(it)) }, onBack = leave,
                backLabel = if (canView) R.string.finance_back else R.string.back_to_home,
                onRequests = if (!canView && canAsk) ({ returnTo = "requests"; go(Place.Requests("")) }) else null)
        }
        is Place.Summary -> {
            val back = { go(Place.Summaries) }
            BackHandler(enabled = !busy, onBack = back)
            val one = summaries?.firstOrNull { it.id == shown.id }
            if (one == null) { LaunchedEffect(summaries) { if (summaries != null) go(Place.Summaries) }; return }
            mv.mns.ngo.ui.meetings.MinutesPage(stringResource(if (one.kind == FinanceSummary.YEAR) R.string.finance_summary_year_title
                    else R.string.finance_summary_event_title, one.title), summaryLines(one), null, onBack = back,
                backLabel = stringResource(R.string.finance_summaries_back),
                // Withdrawn by those who publish (it can be published again from its report).
                extra = if (!canPublish) emptyList() else buildList {
                    if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
                    notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
                    add(ClassicRow.Action("withdraw", stringResource(R.string.finance_summary_withdraw), ClassicRow.DANGER, enabled = !busy) {
                        run(R.string.finance_summary_withdrawn, { summariesSource.withdraw(orgId, one, actor) }) { returnTo = null; place = Place.Summaries }
                    })
                })
        }
        is Place.Preview -> {
            val back = { candidate = null; go(shown.back) }
            BackHandler(enabled = !busy, onBack = back)
            val c = candidate
            if (c == null) { LaunchedEffect(Unit) { go(shown.back) }; return }
            mv.mns.ngo.ui.meetings.MinutesPage(stringResource(R.string.finance_summary_preview_heading), summaryLines(c), null, onBack = back,
                backLabel = stringResource(R.string.finance_summary_preview_cancel),
                first = ClassicRow.Line("check", stringResource(R.string.finance_summary_preview_check)),
                extra = buildList {
                    if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
                    notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
                    add(ClassicRow.Action("publish", stringResource(R.string.finance_summary_publish_now), ClassicRow.FILLED, enabled = !busy) {
                        run(R.string.finance_summary_published, {
                            summariesSource.publish(orgId, c.id, c.kind, c.title, c.from, c.to, c.parts, c.publishedBy, actor)
                        }) { candidate = null; place = shown.back }
                    })
                })
        }
        Place.Mine -> {
            val leave = { if (startAtMine != null) onBack() else go(Place.Home) }
            BackHandler(onBack = leave)
            MyMoneyPage(mv.mns.ngo.data.MyMoney.of(all, all.filter { it.recordedBy == actor.email }, startAtMine ?: 0), sv, returnTo,
                onEntry = { returnTo = it; entryFrom = Place.Mine; go(Place.Entry(it)) }, onBack = leave)
        }
        Place.Contacts -> {
            BackHandler { go(Place.Home) }
            ContactsPage(contacts, all, requests, returnTo, busy, notice, onOpen = { returnTo = it; go(Place.OneContact(it)) },
                people = peopleById, sameNamed = sameNamed, others = othersRoles,
                onSortPeople = if (keepsNewPeople) ({ go(Place.SortContacts) }) else null,
                onRemoveUnused = { unused -> run(R.string.finance_contacts_removed, { source.removeContacts(orgId, unused, actor) }) { returnTo = null } },
                onBack = { go(Place.Home) })
        }
        Place.SortContacts -> {
            BackHandler(enabled = !busy) { go(Place.Contacts) }
            SortContactsPage(contacts, sameNamed.keys, busy, notice,
                onKeep = { chosen, notPeople -> run(R.string.finance_sort_kept, { source.keepContactsAsPeople(orgId, chosen, notPeople, actor) }) { returnTo = "sort-people"; place = Place.Contacts } },
                onBack = { returnTo = "sort-people"; go(Place.Contacts) })
        }
        is Place.OneContact -> {
            val c = contacts.firstOrNull { it.id == shown.id }
            // Approved only, newest first (owner, 2026-11-11: a waiting entry belongs to Finance until approved).
            val theirs = all.filter { it.contact == shown.id && it.status == FinanceEntry.APPROVED }.sortedByDescending { it.date }
            val leave = { if (shown.id == startContact) onBack() else go(Place.Contacts) }
            BackHandler(enabled = !busy, onBack = leave)
            // Removed (by this person or someone else): back to the list.
            if (c == null) LaunchedEffect(shown.id, contacts) { if (contacts.isNotEmpty()) leave() }
            else {
                // One person, one record: a linked contact shows their details from People, and opens their record.
                val linkedId = c.member.ifEmpty { c.person }
                val details = if (linkedId.isEmpty()) emptyList() else mv.mns.ngo.ui.people.rememberRecordDetails(membership, linkedId,
                    c.member.ifEmpty { null }, others[c.person]?.roleIds.orEmpty())
                ContactEditPage(c, usesOf(c, all, requests), busy, notice,
                recordDetails = details, questions = payeeQuestions,
                onOpenRecord = onOpenPerson?.takeIf { linkedId.isNotEmpty() }?.let { open -> { open(linkedId, c.id) } },
                personOf = { peopleById[it] }, sameNamed = sameNamed[c.id].orEmpty(), memberChoices = choices, otherOf = { id -> others[id]?.let { it.name to it.roles } },
                onNotThem = { p -> run(R.string.finance_contact_saved, { source.saveContact(orgId, c.copy(notMembers = (c.notMembers + p.id).distinct()), actor) }) {} },
                onSave = { after, alsoPayments ->
                    val renameIn = if (alsoPayments) FinanceMath.namedOtherwise(all, c.id, after.name).map { it.id } else emptyList()
                    // Unlinked from the person kept for them in Paid or paying: taken out of it too, when nothing else needs them.
                    val unlinked = c.person.takeIf { it.isNotEmpty() && after.person.isEmpty() && after.member.isEmpty() }
                    var leftPeople = false
                    run(R.string.finance_contact_saved, {
                        source.saveContact(orgId, after, actor, renameIn, oldName = c.name).also { saved ->
                            if (saved == ActionResult.Done && unlinked != null)
                                leftPeople = source.leavePaidOrPaying(orgId, unlinked, c.id, paidOrPayingName, actor)
                        }
                    }) {
                        if (leftPeople) notice = Notice(R.string.finance_contact_left_people, isError = false)
                        place = Place.Contacts
                    }
                },
                namedOtherwise = { name -> FinanceMath.namedOtherwise(all, c.id, name).size },
                onRemove = { run(R.string.finance_contact_removed, { source.removeContact(orgId, c, actor) }) { returnTo = null; place = Place.Contacts } },
                onCancel = leave,
                money = theirs.map { e -> e.id to entryForMember(e, s, peopleById[c.member]) }, moneySummary = moneySummary(theirs, s),
                addTo = addableRoles.map { it.id to it.name },
                onAddTo = { roleId ->
                    val role = addableRoles.firstOrNull { it.id == roleId } ?: return@ContactEditPage
                    // Kept in People in that group, then linked: one person, their details filled in in People.
                    val id = rolesSource.newId(orgId)
                    run(R.string.finance_contact_added_to_people, {
                        rolesSource.save(orgId, role, null, id, c.name, true, mv.mns.ngo.data.Conditions.today(), "", actor).let { saved ->
                            if (saved != mv.mns.ngo.data.ActionResult.Done) saved else source.saveContact(orgId, c.copy(person = id), actor)
                        }
                    }) {}
                })
            }
        }
        Place.Import -> {
            // What to import, on the page itself (owner, 2026-11-10): entries unless this person may only make budgets.
            val choices = listOfNotNull(ImportWhat.ENTRIES.takeIf { canEntriesImport && s.accounts.isNotEmpty() }, ImportWhat.BUDGETS.takeIf { canBudget })
            val what = importWhat.takeIf { it in choices } ?: choices.first()
            val chooser: @Composable () -> Unit = { if (choices.size > 1) ImportWhatChoice(what, choices, enabled = !busy) { importWhat = it } }
            if (what == ImportWhat.BUDGETS) {
                BudgetsImportPage(budgets, s.offeredSpendingKinds.associateBy { kindName(it).lowercase() }, busy, notice, chooser = chooser,
                    onImport = { made -> run(R.string.budgets_imported, { source.importBudgets(orgId, made, actor) }) { returnTo = null; place = Place.Budgets } },
                    onBack = { go(Place.Home) })
            } else {
                BackHandler(enabled = !busy) { go(Place.Home) }
                FinanceImportPage(s, actor.email, myName, busy, notice, canSetStart = canSetUp, all = all, budgets = budgets, contacts = contacts,
                    members = members.map { it.copy(id = it.member) }, canBudget = canBudget, chooser = chooser, keepsPeople = keepsNewPeople,
                    budgetForm = if (canBudget) ({ prefill, close ->
                        BudgetEditPage(null, s, busy, notice, myName = myName, meetings = sharedMeetings, prefill = prefill,
                            programmes = budgets.map { it.programme }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sorted(),
                            onSave = { b -> run(R.string.finance_saved, { source.saveBudget(orgId, b, actor, "budget.added") }) { close() } },
                            onCancel = close)
                    }) else null,
                    onImport = { rows, startAccount, moves, pack ->
                        busy = true
                        notice = null
                        scope.launch {
                            // The account's starting balance first, from the file's opening line, then the entries.
                            val started = startAccount?.let { a ->
                                source.saveSettings(orgId, s.copy(accounts = s.accounts.map { if (it.id == a.id) a else it }), actor, a.name)
                            } ?: ActionResult.Done
                            var made = emptyMap<String, String>()
                            val imported = if (started is ActionResult.Problem) started else source.importEntries(orgId, rows, contacts, actor, keepPeople = keepsNewPeople) { made = it }
                            // Then the lines it took over, covered from other lines as chosen on the page.
                            val result = if (imported is ActionResult.Problem) imported else moves.groupBy({ it.first }, { it.second }).entries.fold(imported) { done, (budgetId, moved) ->
                                val b = budgets.firstOrNull { it.id == budgetId }
                                if (done is ActionResult.Problem || b == null) done else source.saveBudget(orgId, b.copy(moves = b.moves + moved), actor, "budget.moved")
                            }
                            // From an audit pack: each receipt and paper back on its payment, once the payments are saved.
                            val files = pack?.filesFor(made.keys) ?: 0
                            val missed = if (pack != null && files > 0 && imported == ActionResult.Done) source.attachPackFiles(orgId, made, pack, actor, myName, today) else 0
                            notice = when {
                                result is ActionResult.Problem -> Notice(result.message)
                                missed > 0 -> Notice(R.string.finance_imported_files_missed, args = listOf(missed.toString()))
                                files > 0 -> Notice(R.string.finance_imported_files, isError = false, args = listOf(files.toString()))
                                else -> Notice(R.string.finance_imported, isError = false)
                            }
                            if (imported == ActionResult.Done) place = Place.Home
                            busy = false
                        }
                    },
                    onBack = { go(Place.Home) })
            }
        }
        is Place.Imports -> {
            val batches = mv.mns.ngo.data.FinanceImports.undoable(all, s.undoDays, testing)
            val undoing = shown.key?.let { k -> batches.firstOrNull { it.key == k } }
            if (undoing == null) {
                BackHandler(enabled = !busy) { go(Place.Home) }
                ImportsPage(batches, sv, busy, notice, returnTo,
                    onUndo = { key -> returnTo = key; go(Place.Imports(key)) },
                    onBack = { returnTo = "imports"; go(Place.Home) })
            } else {
                BackHandler(enabled = !busy) { go(Place.Imports()) }
                val accountName = sv.account(undoing.account)?.name.orEmpty()
                // The contacts this import added that nothing else names go with it.
                val rest = all.filter { it.id !in undoing.ids }
                val added = contacts.filter { it.importId == undoing.key && usesOf(it, rest, requests) == 0 }
                UndoImportPage(undoing, sv, added.size, busy, notice,
                    onUndo = { run(R.string.finance_import_undone, { source.undoImport(orgId, undoing, added, actor, accountName) }) { returnTo = null; place = Place.Imports() } },
                    onCancel = { go(Place.Imports()) })
            }
        }
        is Place.Year -> {
            BackHandler { go(Place.Home) }
            val years = (all.map { it.date.take(4) } + today.take(4)).filter { it.length == 4 }.distinct().sortedDescending()
            mv.mns.ngo.ui.meetings.MinutesPage(stringResource(R.string.finance_year_title, shown.year),
                yearReportLines(shown.year, membership.name.orEmpty(), sv.accounts, FinanceMath.forReports(all, contacts)), null, onBack = { go(Place.Home) },
                first = ClassicRow.Choice("year", stringResource(R.string.finance_year), years.map { it to it }, shown.year) { place = Place.Year(it) },
                backLabel = stringResource(R.string.finance_back),
                // Its totals published for those who see summaries (owner, 2026-12-18).
                extra = if (!canPublish || sv.accounts.isEmpty()) emptyList() else publishRows(summaries?.firstOrNull { it.id == FinanceSummary.yearId(shown.year) }, busy, notice) {
                    candidate = FinanceSummary(FinanceSummary.yearId(shown.year), FinanceSummary.YEAR, shown.year, "${shown.year}-01-01",
                        "${shown.year}-12-31", FinanceSummaries.ofYear(shown.year, sv.accounts, FinanceMath.forReports(all, contacts)), myName, null)
                    go(Place.Preview(shown))
                })
        }
        is Place.EntriesText -> {
            BackHandler { go(Place.Entries(shown.filter)) }
            val list = shown.filter.apply(all, today)
            val (from, to) = shown.filter.range(today)
            val lines = listOf(stringResource(R.string.finance_entries_heading), "") + list.map { entrySentence(it, sv) } + listOf("",
                stringResource(R.string.finance_found_totals, amounts(FinanceMath.income(list, sv.accounts, from, to)),
                    amounts(FinanceMath.spending(list, sv.accounts, from, to))))
            mv.mns.ngo.ui.meetings.MinutesPage(stringResource(R.string.finance_entries_heading), lines, null, onBack = { go(Place.Entries(shown.filter)) },
                backLabel = stringResource(R.string.finance_entries_back))
        }
        is Place.Requests -> {
            val back = when {
                canView -> ({ go(Place.Home) })
                seesSummaries -> ({ returnTo = "requests"; go(Place.Summaries) })
                else -> onBack
            }
            BackHandler(onBack = back)
            RequestsPage(requests, shown.status, currency, canAsk && s.asking, returnTo,
                onStatus = { place = Place.Requests(it) },
                onRequest = { returnTo = it; go(Place.Request(it)) },
                onAsk = { returnTo = "ask"; go(Place.RequestForm(newRequest(s, today, actor, myName))) },
                onBack = back, backLabel = when {
                    canView -> R.string.finance_back
                    seesSummaries -> R.string.finance_summaries_back
                    else -> R.string.back_to_home
                })
        }
        is Place.Request -> {
            val back = { go(Place.Requests("")) }
            BackHandler(enabled = !busy, onBack = back)
            val r = requestOf(shown.id)
            if (r == null) { LaunchedEffect(Unit) { back() }; return }
            val firstBank = s.openAccounts.firstOrNull()?.id.orEmpty()
            fun entryFor(type: String, account: String, lines: List<EntryLine>, to: String = "") = FinanceEntry("", type, today, account, lines,
                toAccount = to, contact = if (type == FinanceEntry.OUT && r.kind == MoneyRequest.REQUEST) r.contact else "",
                contactName = when {
                    type != FinanceEntry.OUT -> ""
                    r.kind == MoneyRequest.REQUEST -> r.contactName
                    r.kind == MoneyRequest.CLAIM -> r.byName
                    else -> ""
                }, recordedBy = actor.email, recordedByName = myName, request = r.id)
            val paid = FinanceMath.paid(r, all)
            mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.requestTopic(orgId, r.id))
            RequestPage(r, sv, all, currency, busy, notice,
                canApprove = canApprove && FinanceMath.mayApprove(s, r, actor.email),
                whyNotMe = when {
                    !canApprove || r.status != FinanceEntry.WAITING -> null
                    actor.email in r.approvals -> R.string.finance_already_approved
                    s.notOwn && r.by == actor.email -> R.string.finance_request_not_own
                    else -> null
                },
                mine = r.by == actor.email,
                canRecord = canRecord,
                onApprove = { moves -> run(R.string.finance_approved_done, { source.approveRequest(orgId, r.id, s, myName, actor, moves) }) {} },
                onNotApprove = { go(Place.NotApproveRequest(r.id)) },
                onChange = { go(Place.RequestForm(r)) },
                onRemove = { run(R.string.finance_request_removed, { source.removeRequest(orgId, r, actor) }) { place = Place.Requests("") } },
                onPay = { go(Place.Form(entryFor(FinanceEntry.OUT, firstBank, r.lines), fromRequest = r.id)) },
                onGiveAdvance = { go(Place.Form(entryFor(FinanceEntry.TRANSFER, firstBank, listOf(EntryLine((r.amount - paid).coerceAtLeast(0))), r.advanceAccount), fromRequest = r.id)) },
                onSpendAdvance = { go(Place.Form(entryFor(FinanceEntry.OUT, r.advanceAccount, r.lines.map { it.copy(amount = 0) }), fromRequest = r.id)) },
                onReturnAdvance = { go(Place.Form(entryFor(FinanceEntry.TRANSFER, r.advanceAccount, listOf(EntryLine(FinanceMath.held(r, all))), firstBank), fromRequest = r.id)) },
                onClose = { run(R.string.finance_request_closed_done, { source.closeRequest(orgId, r, actor) }) {} },
                // Back from the payment returns to this request.
                onEntry = { returnTo = it; entryFrom = shown; go(Place.Entry(it)) },
                onBack = back,
                budgets = budgets,
                approvalCompletes = FinanceMath.approvedBy(s, r, actor.email, myName).status == FinanceEntry.APPROVED,
                // Its papers (a quotation, a bill): added by whoever asked while it waits, or by those who record.
                papers = paperRows(allPapers.filter { it.request == r.id }, busy = busy, onPaper = { go(Place.Paper(it, shown)) },
                    onAdd = if (canRecord || (r.by == actor.email && r.status == FinanceEntry.WAITING)) ({ go(Place.AddPaper("", r.id, shown)) }) else null))
        }
        is Place.RequestForm -> {
            val existing = shown.start.id.takeIf { it.isNotEmpty() }
            val back = { if (existing != null) go(Place.Request(existing)) else if (canView) go(Place.Home) else go(Place.Requests("")) }
            BackHandler(enabled = !busy, onBack = back)
            androidx.compose.runtime.CompositionLocalProvider(LocalKeepsNewPeople provides keepsNewPeople, LocalPayeeQuestions provides payeeQuestions) {
            RequestForm(shown.start, s, contacts, FinanceMath.purposes(all), budgets.filter { !it.closed }, busy, notice,
                members = choices,
                all = all,
                newContactId = { source.newContactId(orgId) },
                onSave = { req, newContact ->
                    val saved = req.copy(status = FinanceMath.statusFor(s, req), approvals = emptyList(), approvedBy = emptyList(), notApprovedReason = "")
                    run(if (saved.status == FinanceEntry.WAITING) R.string.finance_request_sent else R.string.finance_saved,
                        { source.saveRequest(orgId, saved, newContact, actor) }) {
                        place = if (existing != null) Place.Request(existing) else Place.Requests("")
                    }
                },
                onCancel = back)
            }
        }
        is Place.NotApproveRequest -> {
            BackHandler(enabled = !busy) { go(Place.Request(shown.id)) }
            val r = requestOf(shown.id)
            if (r == null) { LaunchedEffect(Unit) { go(Place.Requests("")) }; return }
            NotApprovePage(r.about, busy, notice, DecisionWords.REQUEST,
                onSend = { reason -> run(R.string.finance_request_not_approved_done, { source.notApproveRequest(orgId, r, reason, actor) }) { place = Place.Request(r.id) } },
                onCancel = { go(Place.Request(shown.id)) })
        }
        Place.Setup -> {
            BackHandler(enabled = !busy) { go(Place.Home) }
            FinanceSetupArea(s, all, busy, notice, contacts = contacts, members = members, meetings = sharedMeetings,
                onSave = { after, change -> run(R.string.access_saved, { source.saveSettings(orgId, after, actor, change) }) {} },
                trying = testing,
                onRemoveAccount = { after, account, ids -> run(R.string.finance_account_removed, { source.removeAccount(orgId, after, account, ids, actor) }) {} },
                onBack = { go(Place.Home) })
        }
    }
}

/** A new request by this person, dated today, of the first way the organisation allows. */
private fun newRequest(s: FinanceSettings, today: String, actor: Actor, myName: String) = MoneyRequest(
    id = "", kind = when {
        s.requestsOn -> MoneyRequest.REQUEST
        s.advancesOn -> MoneyRequest.ADVANCE
        else -> MoneyRequest.CLAIM
    }, date = today, about = "", lines = listOf(mv.mns.ngo.data.EntryLine(0)), by = actor.email, byName = myName)

/** A new entry of [type], dated today, from the first open account. */
private fun newEntry(type: String, s: FinanceSettings, today: String, actor: Actor, myName: String) = FinanceEntry(
    id = "", type = type, date = today, account = s.openAccounts.firstOrNull()?.id.orEmpty(),
    lines = listOf(mv.mns.ngo.data.EntryLine(0)), recordedBy = actor.email, recordedByName = myName,
    toAccount = if (type == FinanceEntry.TRANSFER) s.openAccounts.getOrNull(1)?.id.orEmpty() else ""
)

@Composable
internal fun FinanceHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** "980,453.63 MVR"; several currencies: "980,453.63 MVR, 120.00 USD". */
internal fun amounts(byCurrency: Map<String, Long>): String =
    byCurrency.filter { it.value != 0L }.ifEmpty { mapOf("" to 0L) }.entries.joinToString(", ") { (c, a) ->
        listOf(Money.shown(a), c).filter { it.isNotBlank() }.joinToString(" ")
    }

/** An account as said in lists: "Main account, BML 7730000000017, MVR". */
@Composable
internal fun accountWords(a: FinanceAccount): String = listOf(a.name,
    if (a.cash) stringResource(R.string.finance_cash) else listOf(a.bank, a.number).filter { it.isNotBlank() }.joinToString(" "),
    a.currency).filter { it.isNotBlank() }.joinToString(", ")

/** The ready-made kinds in the app's language; the organisation's own as they are. */
@Composable
internal fun kindName(kind: String): String = READY_FINANCE_KINDS[kind]?.let { stringResource(it) } ?: kind

/** The ready-made kinds of money in and out and their words ("" is a part with no kind); imports read them in every language. */
internal val READY_FINANCE_KINDS = mapOf(
    "" to R.string.finance_no_kind,
    "@sponsorship" to R.string.finance_kind_sponsorship,
    "@donation" to R.string.finance_kind_donation,
    "@membership" to R.string.finance_kind_membership,
    "@sales" to R.string.finance_kind_sales,
    "@grant" to R.string.finance_kind_grant,
    "@income_other" to R.string.finance_kind_income_other,
    "@travel" to R.string.finance_kind_travel,
    "@accommodation" to R.string.finance_kind_accommodation,
    "@meals" to R.string.finance_kind_meals,
    "@venue" to R.string.finance_kind_venue,
    "@equipment" to R.string.finance_kind_equipment,
    "@supplies" to R.string.finance_kind_supplies,
    "@prizes" to R.string.finance_kind_prizes,
    "@fees" to R.string.finance_kind_fees,
    "@bank" to R.string.finance_kind_bank,
    "@admin" to R.string.finance_kind_admin,
    "@fundraising" to R.string.finance_kind_fundraising,
    "@projects" to R.string.finance_kind_projects,
    "@spending_other" to R.string.finance_kind_spending_other
)

/**
 * An entry in a list (reviewer, 2026-12-21: a clear hierarchy, not a paragraph): who or what it was for, its amount
 * with its sign, its state in words when not yet counted, and date, kind and account beneath; said as [entrySentence],
 * as before, so screen reader users hear the same words.
 */
@Composable
internal fun entryRow(id: String, e: FinanceEntry, s: FinanceSettings, clickLabel: String?, onClick: (() -> Unit)?): ClassicRow.Money {
    val account = s.account(e.account)
    val to = s.account(e.toAccount)
    val kinds = e.lines.takeIf { e.type != FinanceEntry.TRANSFER }?.map { line ->
        listOf(kindName(line.kind), line.purpose).filter { it.isNotBlank() }.joinToString(", ")
    }?.distinct()?.joinToString("; ")?.ifBlank { null }
    val title = when {
        e.type == FinanceEntry.TRANSFER -> listOfNotNull(account?.name, to?.name).joinToString(" \u2192 ")
        e.contactName.isNotBlank() -> e.contactName
        else -> kinds ?: account?.name.orEmpty()
    }
    val direction = when (e.type) {
        FinanceEntry.IN -> ClassicRow.IN
        FinanceEntry.TRANSFER -> ClassicRow.MOVED
        // A refund is money coming back in.
        FinanceEntry.REFUND -> ClassicRow.IN
        else -> ClassicRow.OUT
    }
    val details = listOfNotNull(Dates.shown(e.date), kinds.takeIf { e.contactName.isNotBlank() },
        account?.name.takeIf { e.type != FinanceEntry.TRANSFER }).joinToString(" \u00b7 ")
    return ClassicRow.Money(id, title, "${Money.shown(e.amount)} ${account?.currency.orEmpty()}".trim(), direction, statusWords(e), details,
        entrySentence(e, s), clickLabel, onClick)
}

/**
 * An entry said as one sentence (owner, 2026-10-27): "Waiting for approval. 12 Dec 2025. Paid Ever
 * Fresh 150.00 MVR from Main account. Event supplies, B Atoll Awareness." Not yet counted is said
 * first, so it is heard while swiping (owner, 2026-11-02); approved entries say nothing about it.
 */
@Composable
internal fun entrySentence(e: FinanceEntry, s: FinanceSettings, withStatus: Boolean = true): String {
    val parts = listOfNotNull(
        if (withStatus) statusWords(e) else null,
        Dates.shown(e.date),
        entrySummary(e, s),
        e.lines.takeIf { e.type != FinanceEntry.TRANSFER }?.map { line ->
            listOf(kindName(line.kind), line.purpose, line.label).filter { it.isNotBlank() }.joinToString(", ")
        }?.distinct()?.joinToString("; ")?.ifBlank { null },
        if (e.receipt) stringResource(R.string.finance_receipt_attached) else null
    )
    return parts.joinToString(". ")
}

/**
 * A person's or business's money in one line, for their page: "Paid to them: 3,000.00 MVR. Received from them: 500.00
 * MVR." (approved entries; each currency on its own). A side with nothing is not said (owner, 2026-11-11: no zeros);
 * null when there is nothing at all, as the page then has no money section.
 */
/** [e] said for [p]'s money, marked when it was before they joined or after they left (see [ContactMembers.standing]). */
@Composable
internal fun entryForMember(e: FinanceEntry, s: FinanceSettings, p: mv.mns.ngo.data.Person?): String {
    val sentence = entrySentence(e, s)
    val standing = p?.let { mv.mns.ngo.data.ContactMembers.standing(it, e.date) } ?: return sentence
    return stringResource(R.string.finance_entry_with_standing, sentence, stringResource(when (standing) {
        mv.mns.ngo.data.ContactMembers.Standing.BEFORE_JOINING -> R.string.finance_before_joining
        mv.mns.ngo.data.ContactMembers.Standing.AFTER_LEAVING -> R.string.finance_after_leaving
    }))
}

@Composable
internal fun moneySummary(entries: List<FinanceEntry>, s: FinanceSettings): String? {
    val (paid, received) = FinanceMath.personTotals(entries) { s.account(it)?.currency.orEmpty() }
    fun words(m: Map<String, Long>) = m.entries.joinToString(", ") { (c, v) -> "${Money.shown(v)} $c".trim() }
    return listOfNotNull(
        paid.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.money_paid_to_them, words(it)) },
        received.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.money_received_from_them, words(it)) }
    ).joinToString(" ").ifEmpty { null }
}

/** What the entry did, without the date: "Paid Ever Fresh 150.00 MVR from Main account". */
@Composable
internal fun entrySummary(e: FinanceEntry, s: FinanceSettings): String = summaryText(LocalContext.current, e, s, e.contactName)

/** As [entrySummary], outside a screen (for the history, when saving). */
internal fun summaryText(context: Context, e: FinanceEntry, s: FinanceSettings, who: String): String {
    val account = s.account(e.account)
    val money = "${Money.shown(e.amount)} ${account?.currency.orEmpty()}".trim()
    val from = account?.name.orEmpty()
    return when (e.type) {
        FinanceEntry.IN -> if (who.isBlank()) context.getString(R.string.finance_sentence_in_noone, money, from)
            else context.getString(R.string.finance_sentence_in, money, who, from)
        FinanceEntry.REFUND -> if (who.isBlank()) context.getString(R.string.finance_sentence_refund_noone, money, from)
            else context.getString(R.string.finance_sentence_refund, money, who, from)
        FinanceEntry.TRANSFER -> {
            val to = s.account(e.toAccount)
            val arrived = if (e.toAmount > 0) " (${Money.shown(e.toAmount)} ${to?.currency.orEmpty()})" else ""
            context.getString(R.string.finance_sentence_transfer, money, from, to?.name.orEmpty()) + arrived
        }
        else -> if (who.isBlank()) context.getString(R.string.finance_sentence_out_noone, money, from)
            else context.getString(R.string.finance_sentence_out, who, money, from)
    }
}

/** "Waiting for approval", "Not approved: ..."; nothing when approved. */
@Composable
internal fun statusWords(e: FinanceEntry): String? = when (e.status) {
    FinanceEntry.WAITING -> stringResource(R.string.finance_status_waiting)
    FinanceEntry.NOT_APPROVED -> listOf(stringResource(R.string.finance_status_sent_back), e.notApprovedReason)
        .filter { it.isNotBlank() }.joinToString(": ")
    FinanceEntry.REJECTED -> listOf(stringResource(R.string.finance_status_rejected), e.notApprovedReason)
        .filter { it.isNotBlank() }.joinToString(": ")
    FinanceEntry.CANCELLED -> listOf(stringResource(R.string.finance_status_cancelled), e.notApprovedReason)
        .filter { it.isNotBlank() }.joinToString(": ")
    else -> null
}

/** How many of the newest entries Finance's first page shows. */
private const val RECENT_ENTRIES = 3

/** The balances and totals at the top of Finance. */
/** A place to go from the finance page: its name, what it holds, its sign; opened by a tap ("Open"). */
@Composable
private fun place(id: String, name: Int, holds: Int, icon: Int, onClick: () -> Unit): ClassicRow =
    ClassicRow.Item(id, stringResource(name), stringResource(holds), stringResource(R.string.org_open), icon = icon, onClick = onClick)

@Composable
internal fun FinanceHome(
    s: FinanceSettings,
    all: List<FinanceEntry>,
    canRecord: Boolean,
    canSetUp: Boolean,
    busy: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAccount: (String) -> Unit,
    onRecord: (String) -> Unit,
    onEntries: (EntryFilter) -> Unit,
    onSetup: () -> Unit,
    onBack: () -> Unit,
    onBudgets: (() -> Unit)? = null,
    /** Requests, when the organisation asks for money (null: it does not). */
    requests: List<MoneyRequest>? = null,
    /** "Ali holds 255.00 MVR of an advance", for each advance not yet settled. */
    advances: List<String> = emptyList(),
    onRequests: (String) -> Unit = {},
    onAsk: (() -> Unit)? = null,
    onYear: () -> Unit = {},
    onSummaries: () -> Unit = {},
    onImport: (() -> Unit)? = null,
    onImports: (() -> Unit)? = null,
    onContacts: (() -> Unit)? = null,
    /** How many payments need a bill and have none (the bill rule), opened as a list. */
    needBills: Int = 0,
    onNeedBills: () -> Unit = {},
    /** Opens one entry (the newest entries on this page). */
    onEntry: (String) -> Unit = {},
    /** Who is looking, and whether they approve money: what is theirs to do (FinanceDuties). */
    email: String = "",
    canApprove: Boolean = false,
    /** This person's own entries (Your money entries), where the ones sent back are corrected. */
    onMine: () -> Unit = {}
) {
    val year = Conditions.today().take(4)
    // Figures and the ways to record side by side, unless the text is large or the screen narrow.
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / (mv.mns.ngo.ui.Display.textScale * it.fontScale) >= 340 }
    val waiting = all.filter { it.status == FinanceEntry.WAITING }
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (s.accounts.isEmpty()) {
            add(ClassicRow.Line("none", stringResource(if (canSetUp) R.string.finance_no_accounts_setup else R.string.finance_no_accounts), tone = ClassicRow.EMPTY))
        } else {
            // What the organisation has, as the banks show it, and this year's money in and out.
            val shownTotal = s.openAccounts.groupBy { it.currency }.mapValues { (_, l) -> l.sumOf { FinanceMath.shown(it, all) } }
            // Approved money apart from what still waits (redesign stage 3): the balance counts approved entries only;
            // what it would be once the waiting ones are approved is said on its own line.
            // The balance large, on its own card, with what it would be once the waiting entries are approved; this
            // year's money in and out on two cards beside each other, one above the other at large text (reviewer,
            // 2026-12-21: presented as the approved design, not only said).
            add(ClassicRow.Figures("total", listOf(ClassicRow.Figure(stringResource(R.string.finance_balance_label), amounts(shownTotal),
                if (waiting.isEmpty()) null else stringResource(R.string.finance_after_waiting, amounts(
                    s.openAccounts.groupBy { it.currency }.mapValues { (_, l) -> l.sumOf { FinanceMath.shown(it, all, withWaiting = true) } })))), main = true))
            val moneyIn = ClassicRow.Figure(stringResource(R.string.finance_in_year, year), amounts(FinanceMath.income(all, s.accounts, "$year-01-01", "$year-12-31")))
            val moneyOut = ClassicRow.Figure(stringResource(R.string.finance_out_year, year), amounts(FinanceMath.spending(all, s.accounts, "$year-01-01", "$year-12-31")))
            if (wide) add(ClassicRow.Figures("this-year", listOf(moneyIn, moneyOut)))
            else { add(ClassicRow.Figures("this-year-in", listOf(moneyIn))); add(ClassicRow.Figures("this-year-out", listOf(moneyOut))) }
            // What this person has to do, apart from what only waits for someone else (FinanceDuties, reviewer 306).
            val duties = FinanceDuties.of(s, all, requests.orEmpty(), email, canApprove, canRecord)
            val waitingFilter = { onEntries(EntryFilter(status = FinanceEntry.WAITING)) }
            val attention = buildList {
                if (duties.toApprove > 0) add(ClassicRow.Item("to-approve", pluralStringResource(R.plurals.finance_to_approve, duties.toApprove, duties.toApprove),
                    stringResource(R.string.finance_waiting_detail), openLabel, onClick = waitingFilter))
                if (duties.toCorrect > 0) add(ClassicRow.Item("to-correct", pluralStringResource(R.plurals.finance_to_correct, duties.toCorrect, duties.toCorrect),
                    stringResource(R.string.finance_to_correct_detail), openLabel, onClick = onMine))
                if (needBills > 0) add(ClassicRow.Item("need-bills", pluralStringResource(R.plurals.finance_bills_missing, needBills, needBills),
                    stringResource(R.string.finance_bills_missing_detail), openLabel, onClick = onNeedBills))
                if (requests != null) {
                    if (duties.requestsToDecide > 0) add(ClassicRow.Item("requests-waiting", pluralStringResource(R.plurals.finance_requests_to_decide, duties.requestsToDecide, duties.requestsToDecide),
                        stringResource(R.string.finance_waiting_detail), openLabel) { onRequests(FinanceEntry.WAITING) })
                    if (duties.requestsToPay > 0) add(ClassicRow.Item("requests-approved", pluralStringResource(R.plurals.finance_requests_to_pay, duties.requestsToPay, duties.requestsToPay),
                        stringResource(R.string.finance_requests_to_pay_detail), openLabel) { onRequests(FinanceEntry.APPROVED) })
                    advances.forEachIndexed { index, words -> add(ClassicRow.Line("advance-$index", words)) }
                }
            }
            if (attention.isNotEmpty()) {
                add(ClassicRow.Heading("h-attention", stringResource(R.string.finance_needs_attention)))
                addAll(attention)
            }
            // Waiting for someone else: seen, so nothing is lost, but not asked of this person.
            val others = buildList {
                if (duties.mineWaiting > 0) add(ClassicRow.Item("mine-waiting", pluralStringResource(R.plurals.finance_mine_waiting_others, duties.mineWaiting, duties.mineWaiting),
                    stringResource(R.string.finance_waiting_others_detail), openLabel, onClick = waitingFilter))
                if (duties.othersWaiting > 0) add(ClassicRow.Item("others-waiting", pluralStringResource(R.plurals.finance_waiting_others, duties.othersWaiting, duties.othersWaiting),
                    stringResource(R.string.finance_waiting_others_detail), openLabel, onClick = waitingFilter))
                if (requests != null) {
                    val n = duties.myRequestsWaiting + duties.otherRequestsWaiting
                    if (n > 0) add(ClassicRow.Item("requests-waiting-others", pluralStringResource(R.plurals.finance_requests_waiting, n, n),
                        stringResource(R.string.finance_waiting_others_detail), openLabel) { onRequests(FinanceEntry.WAITING) })
                }
            }
            if (others.isNotEmpty()) {
                add(ClassicRow.Heading("h-waiting-others", stringResource(R.string.finance_waiting_others_heading)))
                addAll(others)
            }
            if (canRecord && s.openAccounts.isNotEmpty()) {
                // The three ways money moves, as tiles with their pictures (compact, as the approved design).
                add(ClassicRow.Heading("h-record", stringResource(R.string.finance_record_heading)))
                val ways = listOfNotNull(
                    ClassicRow.Tile("record-in", stringResource(R.string.finance_record_in), R.drawable.ic_money_in, mv.mns.ngo.ui.MONEY_IN_COLOUR) { onRecord(FinanceEntry.IN) },
                    ClassicRow.Tile("record-out", stringResource(R.string.finance_record_out), R.drawable.ic_money_out, mv.mns.ngo.ui.MONEY_OUT_COLOUR) { onRecord(FinanceEntry.OUT) },
                    if (s.openAccounts.size > 1) ClassicRow.Tile("record-transfer", stringResource(R.string.finance_record_transfer), R.drawable.ic_money_transfer,
                        mv.mns.ngo.ui.MONEY_MOVED_COLOUR) { onRecord(FinanceEntry.TRANSFER) } else null)
                addAll(mv.mns.ngo.ui.tileRows("record", ways, if (wide) ways.size else 1))
            }
            add(ClassicRow.Heading("h-accounts", pluralStringResource(R.plurals.finance_accounts, s.accounts.size, s.accounts.size)))
            s.accounts.forEach { a ->
                val waitingHere = waiting.any { it.account == a.id || it.toAccount == a.id }
                add(ClassicRow.Item(a.id, a.name, listOfNotNull(
                    // The bank and number; the currency is said once, with the balance (reviewer, build 305: "MVR.
                    // Available balance: 0.00 MVR").
                    accountWords(a.copy(currency = "")).removePrefix(a.name).removePrefix(", ").ifBlank { null },
                    // What can be used, on the list (owner, 2026-11-08); the account's page has both of the bank's balances.
                    stringResource(R.string.finance_available_balance, "${Money.shown(FinanceMath.shown(a, all))} ${a.currency}"),
                    if (waitingHere) stringResource(R.string.finance_after_waiting, "${Money.shown(FinanceMath.shown(a, all, withWaiting = true))} ${a.currency}") else null,
                    if (a.closed) stringResource(R.string.finance_account_closed) else null
                ).joinToString(". "), openLabel) { onAccount(a.id) })
            }
            // The newest entries, each opening itself (approved design: recent transactions).
            val recent = all.sortedWith(compareByDescending<FinanceEntry> { it.date }.thenByDescending { it.id }).take(RECENT_ENTRIES)
            if (recent.isNotEmpty()) {
                add(ClassicRow.Heading("h-recent", stringResource(R.string.finance_recent)))
                recent.forEach { e -> add(entryRow("recent-${e.id}", e, s, openLabel) { onEntry(e.id) }) }
            }
            add(ClassicRow.Heading("h-entries", stringResource(R.string.finance_entries_reports)))
            // Places to go are rows with a sign and what each holds, as on Home; buttons stay for doing something
            // (reviewer, build 304: eight equal buttons were hard to scan).
            add(place("entries", R.string.finance_all_entries, R.string.finance_go_entries, R.drawable.ic_money_transfer) { onEntries(EntryFilter()) })
            add(place("year", R.string.finance_year_open, R.string.finance_go_year, R.drawable.ic_tool_reports, onYear))
            add(place("summaries", R.string.finance_summaries_heading, R.string.finance_go_summaries, R.drawable.ic_tool_finance, onSummaries))
            onBudgets?.let { add(place("budgets", R.string.finance_budgets_and_reports, R.string.finance_go_budgets, R.drawable.ic_part_schedule, it)) }
            onAsk?.let { add(place("ask", R.string.finance_ask, R.string.finance_go_ask, R.drawable.ic_money_out, it)) }
            if (requests != null) add(place("requests", R.string.finance_requests_all, R.string.finance_go_requests, R.drawable.ic_nav_inbox) { onRequests("") })
        }
        if (onContacts != null || onImport != null || onImports != null || canSetUp) add(ClassicRow.Heading("h-setting-up", stringResource(R.string.finance_setting_up)))
        onContacts?.let { add(place("contacts", R.string.finance_contacts, R.string.finance_go_contacts, R.drawable.ic_tool_people, it)) }
        onImport?.let { add(place("import", R.string.finance_import, R.string.finance_go_import, R.drawable.ic_action_import, it)) }
        onImports?.let { add(place("imports", R.string.finance_imports, R.string.finance_go_imports, R.drawable.ic_tool_history, it)) }
        // Setting up is the first thing to do while there are no accounts: then it stays the page's main button.
        if (canSetUp) add(if (s.accounts.isEmpty()) ClassicRow.Action("setup", stringResource(R.string.finance_setup), ClassicRow.FILLED, onClick = onSetup)
            else place("setup", R.string.finance_setup, R.string.finance_go_setup, R.drawable.ic_action_settings, onSetup))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_heading)) }, rows = rows, focusId = returnTo)
}

/** One account: its balance as the bank shows it, what the bank holds, this year, and its entries. */
@Composable
private fun AccountPage(a: FinanceAccount, s: FinanceSettings, all: List<FinanceEntry>, onEntry: (String) -> Unit, onWaiting: () -> Unit, onBack: () -> Unit,
                        /** The row to return to: the entry opened from here (owner, 2026-11-15: back went to the top of the list). */
                        focusId: String? = null) {
    val year = Conditions.today().take(4)
    val mine = FinanceMath.sorted(all.filter { (it.account == a.id || it.toAccount == a.id) && it.date >= a.openingDate })
    val money = { v: Long -> "${Money.shown(v)} ${a.currency}" }
    val here = mine.filter { it.account == a.id }
    val rows = buildList {
        add(ClassicRow.Line("about", accountWords(a)))
        // As the bank shows it: everything in the account, and what can be used (less what the bank holds).
        add(ClassicRow.Line("balance", stringResource(R.string.finance_current_balance, money(FinanceMath.balance(a, all)))))
        add(ClassicRow.Line("available", stringResource(R.string.finance_available_balance, money(FinanceMath.shown(a, all))), tone = ClassicRow.GOOD))
        if (a.held > 0) add(ClassicRow.Line("held", stringResource(R.string.finance_held_why, money(a.held)), tone = ClassicRow.WARN))
        // Below zero only because what the bank holds is not covered yet: said plainly, not as a bare minus.
        if (a.held > 0 && FinanceMath.shown(a, all) < 0) add(ClassicRow.Line("held-why", stringResource(R.string.finance_held_not_covered,
            money(a.held), Dates.shown(a.openingDate.ifEmpty { Conditions.today() }))))
        val waiting = mine.count { it.status == FinanceEntry.WAITING }
        if (waiting > 0) {
            add(ClassicRow.Line("after", stringResource(R.string.finance_after_waiting, money(FinanceMath.shown(a, all, withWaiting = true)))))
            add(ClassicRow.Item("waiting", pluralStringResource(R.plurals.finance_waiting_here, waiting, waiting), null,
                stringResource(R.string.org_open), onClick = onWaiting))
        }
        add(ClassicRow.Line("year", stringResource(R.string.finance_this_year,
            amounts(FinanceMath.income(here, listOf(a), "$year-01-01", "$year-12-31")),
            amounts(FinanceMath.spending(here, listOf(a), "$year-01-01", "$year-12-31")))))
        // Transfers are rightly neither income nor spending, so "money in 0" alone would hide them (owner, 2026-11-02).
        val moves = mine.filter { it.type == FinanceEntry.TRANSFER && it.status == FinanceEntry.APPROVED && it.date.startsWith(year) }
        if (moves.isNotEmpty()) add(ClassicRow.Line("moved", stringResource(R.string.finance_moved_between,
            money(moves.filter { it.toAccount == a.id }.sumOf { it.amount }), money(moves.filter { it.account == a.id }.sumOf { it.amount }))))
        if (a.openingDate.isNotEmpty()) add(ClassicRow.Line("opening", stringResource(R.string.finance_started, money(a.opening), Dates.shown(a.openingDate))))
        add(ClassicRow.Heading("h-entries", pluralStringResource(R.plurals.finance_entries, mine.size, mine.size)))
        mine.forEach { e -> add(entryRow(e.id, e, s, stringResource(R.string.org_open)) { onEntry(e.id) }) }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(a.name) }, rows = rows, focusId = focusId)
}

/** Members offered as who was paid or who paid carry this before their id, apart from contacts. */
private const val MEMBER_CHOICE = "m:"

/** [entrySummary] outside a screen, with the name the entry was recorded with. */
private fun entrySummaryText(context: Context, e: FinanceEntry, s: FinanceSettings) = summaryText(context, e, s, e.contactName)

/** A receipt was shared into the app: what is it for? Money out, money in, or an entry without a receipt. */
@Composable
private fun SharedReceiptPage(onOut: () -> Unit, onIn: () -> Unit, onAttach: () -> Unit, onCancel: () -> Unit) {
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_shared_heading)) }, rows = listOf(
        ClassicRow.Line("about", stringResource(R.string.finance_shared_intro)),
        ClassicRow.Action("out", stringResource(R.string.finance_record_out), ClassicRow.FILLED, onClick = onOut),
        ClassicRow.Action("in", stringResource(R.string.finance_record_in), onClick = onIn),
        ClassicRow.Action("attach", stringResource(R.string.finance_shared_attach), onClick = onAttach),
        ClassicRow.Action("cancel", stringResource(R.string.finance_shared_cancel), onClick = onCancel)
    ))
}

/** Entries without a receipt, newest first, to attach the shared one to. */
@Composable
private fun AttachReceiptPage(entries: List<FinanceEntry>, anyEntries: Boolean, s: FinanceSettings, busy: Boolean, notice: Notice?,
                              onRecordOut: () -> Unit, onAttach: (FinanceEntry) -> Unit, onBack: () -> Unit) {
    val choose = stringResource(R.string.choice_choose)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        // No entry to attach to is not the same as every entry having a receipt (owner, 2026-11-02): say which, and offer to record one.
        if (entries.isEmpty()) {
            add(ClassicRow.Line("none", stringResource(if (anyEntries) R.string.finance_shared_none else R.string.finance_shared_no_entries), tone = ClassicRow.EMPTY))
            add(ClassicRow.Action("record-out", stringResource(R.string.finance_shared_record_instead), ClassicRow.FILLED, onClick = onRecordOut))
        }
        FinanceMath.sorted(entries).take(100).forEach { e -> add(ClassicRow.Item(e.id, entrySentence(e, s), null, choose) { if (!busy) onAttach(e) }) }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_shared_attach)) }, rows = rows)
}

/**
 * "Your money entries" (from Home), live: what to correct (anyone who records may), this person's
 * entries decided since they last looked (with the reason when rejected), and theirs waiting.
 */
@Composable
internal fun MyMoneyPage(m: mv.mns.ngo.data.MyMoney, s: FinanceSettings, returnTo: String?, onEntry: (String) -> Unit, onBack: () -> Unit) {
    val open = stringResource(R.string.org_open)
    val rows = buildList {
        if (m.isEmpty) add(ClassicRow.Line("none", stringResource(R.string.finance_mine_none), tone = ClassicRow.EMPTY))
        if (m.toCorrect.isNotEmpty()) {
            add(ClassicRow.Heading("h-correct", pluralStringResource(R.plurals.finance_mine_to_correct, m.toCorrect.size, m.toCorrect.size)))
            // The same rows as the list of entries (reviewer, build 306: not one long paragraph each).
            m.toCorrect.forEach { e -> add(entryRow(e.id, e, s, open) { onEntry(e.id) }) }
        }
        if (m.decided.isNotEmpty()) {
            add(ClassicRow.Heading("h-decided", stringResource(R.string.finance_mine_decided_heading)))
            m.decided.forEach { e -> add(entryRow(e.id, e, s, open) { onEntry(e.id) }) }
        }
        if (m.waiting.isNotEmpty()) {
            add(ClassicRow.Heading("h-waiting", pluralStringResource(R.plurals.finance_mine_waiting_others, m.waiting.size, m.waiting.size)))
            m.waiting.forEach { e -> add(entryRow(e.id, e, s, open) { onEntry(e.id) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_mine_heading)) }, rows = rows, focusId = returnTo)
}
