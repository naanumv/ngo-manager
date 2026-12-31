package mv.mns.ngo.ui.fees

import mv.mns.ngo.ui.forWords
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.Feature
import mv.mns.ngo.data.Fee
import mv.mns.ngo.data.FeeMath
import mv.mns.ngo.data.FeePayment
import mv.mns.ngo.data.FeeSettings
import mv.mns.ngo.data.FeeStanding
import mv.mns.ngo.data.FeesSource
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.FinanceSource
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** Where one is in Fees. */
private sealed interface Place {
    data object List : Place
    data class Member(val id: String) : Place
    data class Record(val person: String, val fee: String) : Place
    data object Setup : Place
    /** A fee being set up: its id, or "" for a new one. */
    data class EditFee(val id: String) : Place
}

/**
 * Fees (owner, 2026-12-19): for those who record payments, everyone's standing (those behind first, or everyone), each
 * member's fee card with their payments, recording a payment (with the same money in Finance, where they may record
 * money), and, for those who set fees up, the fees themselves. One place for it all; members see their own card in
 * My details.
 */
@Composable
fun FeesArea(
    membership: Membership,
    actor: Actor,
    myName: String,
    onBack: () -> Unit,
    source: FeesSource = FeesSource(),
    people: PeopleSource = PeopleSource(),
    finance: FinanceSource = FinanceSource()
) {
    val orgId = membership.orgId
    val setsUp = membership.can(Permission.SetUpFees.id)
    val withFinance = membership.has(Feature.Finance) && membership.can(Permission.RecordFinance.id)
    var settings by remember { mutableStateOf<FeeSettings?>(null) }
    var payments by remember { mutableStateOf<List<FeePayment>>(emptyList()) }
    var persons by remember { mutableStateOf<List<Person>?>(null) }
    var form by remember { mutableStateOf<MemberForm?>(null) }
    var financeSettings by remember { mutableStateOf<FinanceSettings?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(orgId) { source.watchSettings(orgId).collect { r -> r.fold({ settings = it; problem = null }, { problem = mv.mns.ngo.data.messageForDatabaseError(it) }) } }
    LaunchedEffect(orgId) { source.watchAll(orgId).collect { r -> r.getOrNull()?.let { payments = it } } }
    LaunchedEffect(orgId) { people.watchList(orgId).collect { r -> r.getOrNull()?.let { persons = it } } }
    LaunchedEffect(orgId) { people.watchForm(orgId).collect { r -> r.getOrNull()?.let { form = it } } }
    LaunchedEffect(orgId, withFinance) { if (withFinance) finance.watchSettings(orgId).collect { r -> r.getOrNull()?.let { financeSettings = it } } }

    var place by remember { mutableStateOf<Place>(Place.List) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    fun go(to: Place) { notice = null; place = to }
    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit = {}) {
        busy = true
        notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> { then(); notice = Notice(success, isError = false) }
                is ActionResult.Problem -> notice = Notice(r.message)
            }
            busy = false
        }
    }
    val today = Conditions.today()
    val s = settings ?: FeeSettings()
    val kindOf = { p: Person -> form?.categories?.let { f -> p.listValues[f.id] as? String }.orEmpty() }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            FeesListPage(s, persons, payments, kindOf, today, problem, notice, setsUp, returnTo,
                onOpen = { returnTo = it; go(Place.Member(it)) },
                onSetup = { returnTo = SETUP; go(Place.Setup) },
                onBack = onBack)
        }
        is Place.Member -> {
            BackHandler { returnTo = shown.id; go(Place.List) }
            if (persons == null) return
            val person = persons?.firstOrNull { it.id == shown.id }
            if (person == null) { LaunchedEffect(Unit) { go(Place.List) }; return }
            var cancelling by remember { mutableStateOf<FeePayment?>(null) }
            MemberFeesPage(person, s, payments.filter { it.person == person.id }, kindOf(person), today, notice, busy, returnTo,
                onRecord = { feeId -> returnTo = "record-$feeId"; go(Place.Record(person.id, feeId)) },
                onCancel = { cancelling = it },
                onBack = { returnTo = shown.id; go(Place.List) })
            cancelling?.let { p ->
                CancelPaymentDialog(onCancel = { reason ->
                    cancelling = null
                    run(R.string.fees_cancelled_done, { source.cancel(orgId, p, reason, actor, "${p.personName}: ${s.fee(p.fee)?.name.orEmpty()}") })
                }, onDismiss = { cancelling = null })
            }
        }
        is Place.Record -> {
            BackHandler { go(Place.Member(shown.person)) }
            if (persons == null || settings == null) return
            val person = persons?.firstOrNull { it.id == shown.person }
            val fee = s.fee(shown.fee)
            if (person == null || fee == null) { LaunchedEffect(Unit) { go(Place.List) }; return }
            val standing = FeeMath.standing(fee, payments.filter { it.person == person.id }, person.joinedOn, person.leftOn, today)
            RecordPaymentPage(person, fee, s.currency, standing, today, financeSettings.takeIf { withFinance }, busy, notice,
                onSave = { payment, account ->
                    val entry = account?.let { acc ->
                        val e = FinanceEntry(id = "", type = FinanceEntry.IN, date = payment.date, account = acc,
                            lines = listOf(EntryLine(payment.amount, kind = "@membership", purpose = fee.name)),
                            note = person.name, recordedBy = actor.email, recordedByName = myName)
                        e.copy(status = FinanceMath.statusFor(financeSettings ?: FinanceSettings(), e))
                    }
                    run(R.string.fees_recorded, {
                        source.record(orgId, payment.copy(person = person.id, personName = person.name, fee = fee.id,
                            recordedBy = actor.email, recordedByName = myName), actor, "${person.name}: ${fee.name}", entry, finance)
                    }, then = { returnTo = "record-${fee.id}"; place = Place.Member(person.id) })
                },
                onBack = { go(Place.Member(shown.person)) })
        }
        Place.Setup -> {
            BackHandler { returnTo = SETUP; go(Place.List) }
            FeeSetupPage(s, busy, notice, returnTo,
                onCurrency = { c -> run(R.string.fees_saved, { source.saveSettings(orgId, s.copy(currency = c), actor, c) }) },
                onOpen = { id -> returnTo = "fee-$id"; go(Place.EditFee(id)) },
                onBack = { returnTo = SETUP; go(Place.List) })
        }
        is Place.EditFee -> {
            BackHandler { go(Place.Setup) }
            val before = s.fee(shown.id)
            FeeEditPage(before, form, today, busy, notice,
                onSave = { fee ->
                    val saved = if (before == null) s.copy(fees = s.fees + fee.copy(id = "f" + System.currentTimeMillis().toString(36)))
                        else s.copy(fees = s.fees.map { if (it.id == fee.id) fee else it })
                    run(R.string.fees_saved, { source.saveSettings(orgId, saved, actor, fee.name) }, then = { place = Place.Setup })
                },
                onBack = { go(Place.Setup) })
        }
    }
}

private const val SETUP = "setup"
private const val BEHIND = "behind"
private const val EVERYONE = "everyone"

/** "100.00 MVR". */
internal fun money(amount: Long, currency: String) = listOf(Money.shown(amount), currency).filter { it.isNotBlank() }.joinToString(" ")

/** "100.00 MVR a month", "20.00 MVR once". */
@Composable
internal fun feeRate(fee: Fee, currency: String): String = stringResource(when (fee.period) {
    Fee.WEEKLY -> R.string.fees_rate_weekly
    Fee.YEARLY -> R.string.fees_rate_yearly
    Fee.ONCE -> R.string.fees_rate_once
    else -> R.string.fees_rate_monthly
}, money(fee.amount, currency))

/** "3 months", "1 week", "2 years", "once". */
@Composable
internal fun periodsSaid(fee: Fee, n: Int): String = when (fee.period) {
    Fee.WEEKLY -> pluralStringResource(R.plurals.fees_weeks, n, n)
    Fee.YEARLY -> pluralStringResource(R.plurals.fees_years, n, n)
    Fee.ONCE -> stringResource(R.string.fees_period_once)
    else -> pluralStringResource(R.plurals.fees_months, n, n)
}

/** Where a member stands with a fee, in one sentence: paid up (to when), or behind (by how much, from when). */
@Composable
internal fun standingSaid(st: FeeStanding, currency: String): String = when {
    st.due == 0 && st.paidUntil.isEmpty() -> stringResource(R.string.fees_not_due_yet)
    st.behind -> stringResource(R.string.fees_owes, periodsSaid(st.fee, st.unpaid.size), money(st.owed, currency),
        Dates.shown(FeeMath.periodStart(st.fee, st.unpaid.first())))
    st.fee.period == Fee.ONCE -> stringResource(R.string.fees_paid_once)
    else -> stringResource(R.string.fees_paid_until, Dates.shown(st.paidUntil))
}

@Composable
internal fun FeesListPage(
    s: FeeSettings, persons: List<Person>?, payments: List<FeePayment>, kindOf: (Person) -> String, today: String,
    problem: Int?, notice: Notice?, setsUp: Boolean, returnTo: String?,
    onOpen: (String) -> Unit, onSetup: () -> Unit, onBack: () -> Unit
) {
    var show by rememberSaveable { mutableStateOf(BEHIND) }
    val byPerson = remember(payments) { payments.groupBy { it.person } }
    // Each member's standing with every fee for their kind; former members only while they still owe.
    val rowsData = persons.orEmpty().map { p ->
        val st = s.forKind(kindOf(p)).map { FeeMath.standing(it, byPerson[p.id].orEmpty(), p.joinedOn, p.leftOn, today) }
        Triple(p, st, st.sumOf { it.owed })
    }.filter { (p, _, owed) -> p.current || owed > 0 }.sortedBy { it.first.name.lowercase() }
    val behind = rowsData.filter { it.third > 0 }
    val listed = if (show == BEHIND) behind else rowsData
    val open = stringResource(R.string.org_open)
    ClassicPage(top = { FeesHeading(stringResource(R.string.fees_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        problem?.let { add(ClassicRow.Line("problem", stringResource(it), error = true, live = true)) }
        when {
            noFees(s) -> {
                add(ClassicRow.Line("none", stringResource(if (setsUp) R.string.fees_none_setup else R.string.fees_none), tone = ClassicRow.EMPTY))
            }
            persons == null -> add(ClassicRow.Line("working", stringResource(R.string.working), tone = ClassicRow.WAIT))
            else -> {
                add(ClassicRow.Line("summary", if (behind.isEmpty()) stringResource(R.string.fees_all_paid)
                    else pluralStringResource(R.plurals.fees_behind_summary, behind.size, behind.size, money(behind.sumOf { it.third }, s.currency)),
                    tone = if (behind.isEmpty()) ClassicRow.GOOD else ClassicRow.WARN))
                add(ClassicRow.Choice("show", stringResource(R.string.fees_show), listOf(
                    BEHIND to stringResource(R.string.fees_show_behind), EVERYONE to stringResource(R.string.fees_show_everyone)), show) { show = it })
                if (listed.isEmpty()) add(ClassicRow.Line("empty", stringResource(R.string.fees_nobody_behind), tone = ClassicRow.EMPTY))
                listed.forEach { (p, st, _) ->
                    add(ClassicRow.Item(p.id, p.name, st.map { standingLine(it, s.currency) }.joinToString(". ").ifEmpty { stringResource(R.string.fees_none_for_kind) },
                        open) { onOpen(p.id) })
                }
            }
        }
        if (setsUp) add(ClassicRow.Action(SETUP, stringResource(R.string.fees_setup), ClassicRow.FILLED) { onSetup() })
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home)) { onBack() })
    }, focusId = returnTo)
}

/** No fees set yet (stopped ones count as none). */
private fun noFees(s: FeeSettings) = s.fees.none { !it.stopped }

/** "Membership: paid up to 30 May 2027". */
@Composable
private fun standingLine(st: FeeStanding, currency: String) = st.fee.name + ": " + standingSaid(st, currency)

@Composable
internal fun MemberFeesPage(
    person: Person, s: FeeSettings, mine: List<FeePayment>, kind: String, today: String, notice: Notice?, busy: Boolean, returnTo: String?,
    onRecord: (String) -> Unit, onCancel: (FeePayment) -> Unit, onBack: () -> Unit
) {
    // Their kind's fees, and any other fee they paid before (a kind changed, a fee stopped): its payments stay readable.
    val fees = (s.forKind(kind) + mine.mapNotNull { p -> s.fee(p.fee) }).distinctBy { it.id }
    val open = stringResource(R.string.fees_cancel_open)
    ClassicPage(top = { FeesHeading(person.name) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        if (fees.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.fees_none_for_kind), tone = ClassicRow.EMPTY))
        fees.forEach { fee ->
            val st = FeeMath.standing(fee, mine, person.joinedOn, person.leftOn, today)
            add(ClassicRow.Heading("h-${fee.id}", fee.name))
            add(ClassicRow.Line("rate-${fee.id}", feeRate(fee, s.currency) + ". " + standingSaid(st, s.currency),
                tone = if (st.behind) ClassicRow.WARN else ClassicRow.GOOD))
            if (st.behind || (!fee.stopped && st.nextPeriod >= 0))
                add(ClassicRow.Action("record-${fee.id}", stringResource(R.string.fees_record_for, fee.name), ClassicRow.FILLED, enabled = !busy) { onRecord(fee.id) })
        }
        add(ClassicRow.Heading("payments", stringResource(R.string.fees_payments)))
        if (mine.isEmpty()) add(ClassicRow.Line("no-payments", stringResource(R.string.fees_no_payments)))
        mine.forEach { p ->
            val fee = s.fee(p.fee)
            val line = stringResource(R.string.fees_payment_line, money(p.amount, s.currency), Dates.shown(p.date), fee?.name.orEmpty(),
                fee?.let { periodsSaid(it, p.periods) }.orEmpty(), Dates.shown(p.from))
            val detail = if (p.cancelled) stringResource(R.string.fees_payment_cancelled, p.cancelReason)
                else listOfNotNull(stringResource(R.string.fees_recorded_by, p.recordedByName.ifEmpty { p.recordedBy }),
                    p.note.ifBlank { null }, if (p.financeEntry.isNotEmpty()) stringResource(R.string.fees_in_finance) else null).joinToString(". ")
            add(ClassicRow.Item("pay-${p.id}", line, detail, if (p.cancelled) null else open, onClick = if (p.cancelled || busy) null else ({ onCancel(p) })))
        }
        add(ClassicRow.Action("back", stringResource(R.string.fees_back_to_list)) { onBack() })
    }, focusId = returnTo)
}

@Composable
private fun CancelPaymentDialog(onCancel: (String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fees_cancel_title)) },
        text = { TextInput(reason, { reason = it }, stringResource(R.string.fees_cancel_reason), help = stringResource(R.string.fees_cancel_help)) },
        confirmButton = { Button(onClick = { onCancel(reason) }, enabled = reason.isNotBlank()) { Text(stringResource(R.string.fees_cancel_yes)) } },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.fees_cancel_no)) } }
    )
}

@Composable
internal fun RecordPaymentPage(
    person: Person, fee: Fee, currency: String, standing: FeeStanding, today: String, financeSettings: FinanceSettings?,
    busy: Boolean, notice: Notice?, onSave: (FeePayment, String?) -> Unit, onBack: () -> Unit
) {
    val once = fee.period == Fee.ONCE
    // What is owed, at least one period: the usual payment, changed when someone pays ahead or only part.
    var periodsText by rememberSaveable { mutableStateOf(maxOf(1, standing.unpaid.size).toString()) }
    var date by rememberSaveable { mutableStateOf(today) }
    var note by rememberSaveable { mutableStateOf("") }
    val accounts = financeSettings?.openAccounts.orEmpty()
    var toFinance by rememberSaveable { mutableStateOf(accounts.isNotEmpty()) }
    var account by rememberSaveable { mutableStateOf(accounts.firstOrNull()?.id) }
    val periods = if (once) 1 else periodsText.trim().toIntOrNull()
    val periodsOk = periods != null && periods in 1..FeeMath.MOST_PERIODS
    val first = standing.nextPeriod.coerceAtLeast(0)
    Page(top = { FeesHeading(stringResource(R.string.fees_record_heading)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        Text(stringResource(R.string.fees_record_about, person.name, fee.name, feeRate(fee, currency)), style = MaterialTheme.typography.bodyLarge)
        Text(standingSaid(standing, currency), style = MaterialTheme.typography.bodyLarge)
        if (!once) TextInput(periodsText, { periodsText = it }, stringResource(when (fee.period) {
            Fee.WEEKLY -> R.string.fees_how_many_weeks
            Fee.YEARLY -> R.string.fees_how_many_years
            else -> R.string.fees_how_many_months
        }), kind = InputKind.Number, error = if (periodsOk) null else stringResource(R.string.fees_periods_error, FeeMath.MOST_PERIODS))
        if (periodsOk) {
            val n = periods!!
            Section {
                Text(stringResource(R.string.fees_covers, if (once) Dates.shown(fee.startsOn) else Dates.shown(FeeMath.periodStart(fee, first)),
                    Dates.shown(FeeMath.periodEnd(fee, first + n - 1)), money(FeeMath.cost(fee, n), currency)),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            }
        }
        DateChoice(stringResource(R.string.fees_paid_on), date) { date = it ?: today }
        TextInput(note, { note = it }, stringResource(R.string.fees_note), help = stringResource(R.string.fees_note_help))
        if (accounts.isNotEmpty()) {
            CheckRow(stringResource(R.string.fees_also_finance), stringResource(R.string.fees_also_finance_detail), toFinance) { toFinance = it }
            if (toFinance) DropDownChoice(stringResource(R.string.fees_account), accounts.map { it.id to "${it.name} (${it.currency})" }, account) { account = it }
        }
        Button(onClick = {
            val n = periods ?: return@Button
            onSave(FeePayment(id = "", person = "", personName = "", fee = fee.id, from = FeeMath.periodStart(fee, first), periods = n,
                amount = FeeMath.cost(fee, n), date = date, note = note), if (toFinance) account else null)
        }, enabled = !busy && periodsOk && fee.amount > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.fees_record_save))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

@Composable
internal fun FeeSetupPage(s: FeeSettings, busy: Boolean, notice: Notice?, returnTo: String?,
                         onCurrency: (String) -> Unit, onOpen: (String) -> Unit, onBack: () -> Unit) {
    var currency by rememberSaveable(s.currency) { mutableStateOf(s.currency) }
    Page(top = { FeesHeading(stringResource(R.string.fees_setup)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        TextInput(currency, { currency = it.take(10) }, stringResource(R.string.fees_currency), help = stringResource(R.string.fees_currency_help))
        if (currency.trim() != s.currency) OutlinedButton(onClick = { onCurrency(currency.trim()) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.fees_currency_save)) }
        SectionTitle(stringResource(R.string.fees_the_fees))
        if (s.fees.isEmpty()) Text(stringResource(R.string.fees_setup_none), style = MaterialTheme.typography.bodyLarge)
        s.fees.forEach { fee ->
            val who = if (fee.kinds.isEmpty()) stringResource(R.string.fees_for_everyone) else stringResource(R.string.fees_for_kinds, fee.kinds.joinToString(", "))
            OutlinedButton(onClick = { onOpen(fee.id) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(listOfNotNull(fee.name, feeRate(fee, s.currency), who, if (fee.stopped) stringResource(R.string.fees_stopped) else null).joinToString(". "))
            }
        }
        Button(onClick = { onOpen("") }, enabled = !busy && s.fees.size < 30, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.fees_add))
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.fees_back_to_list)) }
    }
}

@Composable
internal fun FeeEditPage(before: Fee?, form: MemberForm?, today: String, busy: Boolean, notice: Notice?,
                        onSave: (Fee) -> Unit, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(before?.name.orEmpty()) }
    var amountText by rememberSaveable { mutableStateOf(before?.let { Money.typed(it.amount) }.orEmpty()) }
    var period by rememberSaveable { mutableStateOf(before?.period ?: Fee.MONTHLY) }
    var startsOn by rememberSaveable { mutableStateOf(before?.startsOn ?: today) }
    var kinds by rememberSaveable { mutableStateOf(before?.kinds.orEmpty()) }
    var forSome by rememberSaveable { mutableStateOf(before?.kinds?.isNotEmpty() == true) }
    var stoppedOn by rememberSaveable { mutableStateOf(before?.stoppedOn.orEmpty()) }
    var tried by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText)?.takeIf { it > 0 }
    val choices = form?.categories?.choices.orEmpty()
    val categoryInList = form?.categories?.inList == true
    val nameOk = name.isNotBlank() && name.length <= 80
    val kindsOk = !forSome || kinds.isNotEmpty()
    // The date a fee starts sets each period's day; once payments exist it stays (their periods would move).
    val startLocked = before != null
    Page(top = { FeesHeading(stringResource(if (before == null) R.string.fees_add else R.string.fees_change)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        TextInput(name, { name = it }, stringResource(R.string.fees_name), help = stringResource(R.string.fees_name_help),
            error = if (tried && !nameOk) stringResource(R.string.fees_name_error) else null)
        TextInput(amountText, { amountText = it }, stringResource(R.string.fees_amount), kind = InputKind.Number,
            error = if (tried && amount == null) stringResource(R.string.fees_amount_error) else null)
        RadioChoices(stringResource(R.string.fees_how_often), listOf(
            Fee.WEEKLY to stringResource(R.string.fees_every_week), Fee.MONTHLY to stringResource(R.string.fees_every_month),
            Fee.YEARLY to stringResource(R.string.fees_every_year), Fee.ONCE to stringResource(R.string.fees_once_only)),
            period, enabled = !startLocked) { period = it }
        DateChoice(stringResource(R.string.fees_starts_on), startsOn, enabled = !startLocked) { startsOn = it ?: today }
        if (startLocked) Text(stringResource(R.string.fees_start_locked), style = MaterialTheme.typography.bodyMedium)
        RadioChoices(stringResource(R.string.fees_who_pays), listOf(
            EVERYONE to stringResource(R.string.fees_for_everyone), "some" to stringResource(R.string.fees_for_some)),
            if (forSome) "some" else EVERYONE) { forSome = it == "some" }
        if (forSome) {
            if (choices.isEmpty()) StatusText(stringResource(R.string.fees_no_kinds), isError = true)
            else {
                MultiDropDownChoice(stringResource(R.string.fees_kinds), choices.map { it to it }, kinds.toSet()) { kinds = choices.filter { c -> c in it } }
                if (!categoryInList) StatusText(stringResource(R.string.fees_kind_not_in_list), isError = true)
            }
        }
        if (before != null) CheckRow(stringResource(R.string.fees_stop), stoppedOn.ifEmpty { null }?.let { stringResource(R.string.fees_stopped_on, Dates.shown(it)) }
            ?: stringResource(R.string.fees_stop_detail), stoppedOn.isNotEmpty()) { stoppedOn = if (it) before.stoppedOn.ifEmpty { today } else "" }
        Button(onClick = {
            tried = true
            if (nameOk && amount != null && kindsOk && FeeMath.valid(startsOn))
                onSave(Fee(before?.id.orEmpty(), name.trim(), amount, period, startsOn, if (forSome) kinds else emptyList(), stoppedOn))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.fees_save)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

@Composable
internal fun FeesHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/**
 * A member's own fee card (owner, 2026-12-19), in My details: each fee for their kind, where they stand, and every
 * payment they made, each with its receipt to keep or share as a PDF with the organisation's letterhead (owner,
 * 2026-12-28: "my receipts"). Shown only where the organisation takes fees.
 */
@Composable
fun MyFeesSection(orgId: String, personId: String, kind: String, joinedOn: String, leftOn: String, myName: String = "", orgName: String = "",
                  source: FeesSource = FeesSource()) {
    var settings by remember { mutableStateOf<FeeSettings?>(null) }
    var mine by remember { mutableStateOf<List<FeePayment>>(emptyList()) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(orgId) { source.watchSettings(orgId).collect { r -> r.getOrNull()?.let { settings = it } } }
    LaunchedEffect(orgId, personId) { source.watchFor(orgId, personId).collect { r -> r.getOrNull()?.let { mine = it } } }
    val s = settings ?: return
    val fees = s.forKind(kind)
    if (fees.isEmpty() && mine.isEmpty()) return
    val today = Conditions.today()
    SectionTitle(stringResource(R.string.fees_my_heading))
    fees.forEach { fee ->
        val st = FeeMath.standing(fee, mine, joinedOn, leftOn, today)
        StatusText(fee.name + ". " + feeRate(fee, s.currency) + ". " + standingSaid(st, s.currency), isError = st.behind, Modifier.padding(horizontal = 4.dp))
    }
    notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
    val receiptTitle = stringResource(R.string.fees_receipt_title)
    mine.filter { !it.cancelled }.forEach { p ->
        val fee = s.fee(p.fee) ?: return@forEach
        val line = stringResource(R.string.fees_payment_line, money(p.amount, s.currency), Dates.shown(p.date), fee.name, periodsSaid(fee, p.periods), Dates.shown(p.from))
        val lines = listOf(
            stringResource(R.string.fees_receipt_number, p.id.takeLast(8).uppercase()),
            stringResource(R.string.fees_receipt_from, p.personName.ifBlank { myName }),
            stringResource(R.string.fees_receipt_amount, money(p.amount, s.currency)),
            stringResource(R.string.fees_receipt_covers, fee.name, periodsSaid(fee, p.periods), Dates.shown(p.from)),
            stringResource(R.string.fees_receipt_paid_on, Dates.shown(p.date)),
            stringResource(R.string.fees_recorded_by, p.recordedByName.ifEmpty { p.recordedBy }))
        Text(line, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        OutlinedButton(onClick = {
            scope.launch {
                val look = runCatching { mv.mns.ngo.data.LookSource().watch(orgId).first().getOrNull() }.getOrNull() ?: mv.mns.ngo.data.OrgLook()
                notice = runCatching { feeReceiptPdf(receiptTitle, lines, look, orgName) }.fold(
                    { mv.mns.ngo.ui.ShareFile.share(context, it, "receipt-${p.date}-${p.id.takeLast(6)}.pdf", "application/pdf") }, { Notice(R.string.export_failed) })
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.fees_receipt_pdf, Dates.shown(p.date))) }
    }
}

/** A fee payment's receipt as a PDF: the organisation's letterhead, then the receipt's lines. */
internal fun feeReceiptPdf(title: String, lines: List<String>, look: mv.mns.ngo.data.OrgLook, orgName: String): ByteArray {
    val rtl = lines.joinToString("").any { it in '\u0780'..'\u07BF' }
    return mv.mns.ngo.ui.documents.DocumentPdf.make(look, mv.mns.ngo.data.DocDesign(), orgName, rtl) {
        title(title)
        lines.forEach { text(it, 12f, after = 8f) }
    }
}
