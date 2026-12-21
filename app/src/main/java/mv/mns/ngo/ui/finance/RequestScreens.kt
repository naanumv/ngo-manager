package mv.mns.ngo.ui.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Budget
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceMath
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Money
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.ui.ChoiceButton
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** "Pay for us", "An advance", "Pay me back". */
@Composable
internal fun requestKindName(kind: String): String = stringResource(when (kind) {
    MoneyRequest.ADVANCE -> R.string.finance_request_advance
    MoneyRequest.CLAIM -> R.string.finance_request_claim
    else -> R.string.finance_request_pay
})

/** "Waiting for approval", "Approved", "Not approved: ...", "Done". */
@Composable
internal fun requestStatusWords(r: MoneyRequest): String = when (r.status) {
    FinanceEntry.WAITING -> stringResource(R.string.finance_status_waiting)
    FinanceEntry.APPROVED -> stringResource(R.string.finance_status_approved)
    MoneyRequest.CLOSED -> stringResource(R.string.finance_request_closed)
    else -> listOf(stringResource(R.string.finance_status_not_approved), r.notApprovedReason).filter { it.isNotBlank() }.joinToString(": ")
}

/**
 * A request said as one sentence, its state first so it is heard while swiping (as entries):
 * "Approved. 27 Oct 2026. Ali asks for an advance of 500.00: event supplies for Awareness Camp 1."
 */
@Composable
internal fun requestSentence(r: MoneyRequest, currency: String): String = listOf(
    requestStatusWords(r),
    Dates.shown(r.date),
    stringResource(R.string.finance_request_sentence, r.byName.ifBlank { r.by }, requestKindName(r.kind), "${Money.shown(r.amount)} $currency".trim(), r.about)
).filter { it.isNotBlank() }.joinToString(". ")

/** Requests, chosen by their state: waiting, approved (to pay), not approved, done, or all. */
@Composable
internal fun RequestsPage(requests: List<MoneyRequest>, status: String, currency: String, canAsk: Boolean, returnTo: String?,
                          onStatus: (String) -> Unit, onRequest: (String) -> Unit, onAsk: () -> Unit, onBack: () -> Unit, backLabel: Int) {
    val shown = requests.filter { status.isEmpty() || it.status == status }.sortedByDescending { it.date }
    val rows = buildList {
        if (canAsk) add(ClassicRow.Action("ask", stringResource(R.string.finance_ask), ClassicRow.FILLED, onClick = onAsk))
        add(ClassicRow.Choice("status", stringResource(R.string.finance_filter_status), listOf(
            "" to stringResource(R.string.finance_filter_any),
            FinanceEntry.WAITING to stringResource(R.string.finance_status_waiting),
            FinanceEntry.APPROVED to stringResource(R.string.finance_request_to_pay),
            FinanceEntry.NOT_APPROVED to stringResource(R.string.finance_status_not_approved),
            MoneyRequest.CLOSED to stringResource(R.string.finance_request_closed)), status, onStatus))
        add(ClassicRow.Line("found", pluralStringResource(R.plurals.finance_requests_found, shown.size, shown.size), live = true))
        shown.forEach { r -> add(ClassicRow.Item(r.id, requestSentence(r, currency), null, stringResource(R.string.org_open)) { onRequest(r.id) }) }
        add(ClassicRow.Action("back", stringResource(backLabel), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_requests)) }, rows = rows, focusId = returnTo)
}

/**
 * One request: what was asked, its approval, and what was done for it: paid so far, or for an
 * advance what was given, spent and given back, and what the person still holds.
 */
@Composable
internal fun RequestPage(
    r: MoneyRequest,
    s: FinanceSettings,
    all: List<FinanceEntry>,
    currency: String,
    busy: Boolean,
    notice: Notice?,
    canApprove: Boolean,
    whyNotMe: Int?,
    mine: Boolean,
    canRecord: Boolean,
    /** Approves, with the moves between budget lines chosen to cover it (made only by the approval that completes it). */
    onApprove: (List<mv.mns.ngo.data.LineMove>) -> Unit,
    onNotApprove: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onPay: () -> Unit,
    onGiveAdvance: () -> Unit,
    onSpendAdvance: () -> Unit,
    onReturnAdvance: () -> Unit,
    onClose: () -> Unit,
    onEntry: (String) -> Unit,
    onBack: () -> Unit,
    /** The budgets, so a request waiting for approval says what is left in its budget. */
    budgets: List<mv.mns.ngo.data.Budget> = emptyList(),
    /** Whether this person's approval would complete it: only then can they cover it from other lines. */
    approvalCompletes: Boolean = false,
    /** Its quotation, bills and other papers (see [paperRows]). */
    papers: List<ClassicRow> = emptyList()
) {
    var removing by remember { mutableStateOf(false) }
    // Covering a line it asks more of than is left, from the budget's other lines (owner, 2026-11-14): chosen here by
    // whoever gives the last approval, and made with that approval.
    var moves by remember(r.id) { mutableStateOf<List<mv.mns.ngo.data.LineMove>>(emptyList()) }
    var covering by remember(r.id) { mutableStateOf<Pair<String, String>?>(null) }
    fun partOn(budgetId: String, lineId: String) = r.lines.filter { it.budget == budgetId && it.budgetLine == lineId }.sumOf { it.amount }
    covering?.let { (budgetId, lineId) ->
        val b = budgets.firstOrNull { it.id == budgetId }
        if (b != null) {
            BackHandler { covering = null }
            val others = moves.filter { !(it.budget == b.id && it.to == lineId) }
            val short = partOn(b.id, lineId) + FinanceMath.spentExcept(b, lineId, all, "") - FinanceMath.plannedWith(b, lineId, others)
            val spare = b.lines.filter { it.id != lineId }.associate { l ->
                l.id to (FinanceMath.plannedWith(b, l.id, others) - FinanceMath.spentExcept(b, l.id, all, "") - partOn(b.id, l.id)).coerceAtLeast(0)
            }
            CoverPage(b, lineId, short, spare, onDone = { chosen -> moves = others + chosen; covering = null }, onCancel = { covering = null },
                help = R.string.finance_request_cover_help)
            return
        }
    }
    // The lines it asks more of than they have left, while the budget as a whole has room (a line can be covered only from the others).
    val short = if (!(canApprove && approvalCompletes)) emptyList() else r.lines.filter { it.budget.isNotEmpty() && it.budgetLine.isNotEmpty() }
        .map { it.budget to it.budgetLine }.distinct().mapNotNull { (budgetId, lineId) ->
            val b = budgets.firstOrNull { it.id == budgetId } ?: return@mapNotNull null
            val name = b.lines.firstOrNull { it.id == lineId }?.name ?: return@mapNotNull null
            val others = moves.filter { !(it.budget == b.id && it.to == lineId) }
            val lineShort = partOn(b.id, lineId) + FinanceMath.spentExcept(b, lineId, all, "") - FinanceMath.plannedWith(b, lineId, others)
            val wholeRoom = b.total - FinanceMath.spentExcept(b, null, all, "") - r.lines.filter { it.budget == b.id }.sumOf { it.amount }
            if (lineShort > 0 && wholeRoom >= 0) Triple(b.id, lineId, name) else null
        }
    fun money(v: Long) = "${Money.shown(v)} $currency".trim()
    val budgetLines = if (r.status == FinanceEntry.WAITING) budgetStates(r.lines, budgets, all) else emptyList()
    val linked = FinanceMath.sorted(all.filter { it.request == r.id })
    val paid = FinanceMath.paid(r, all)
    val held = FinanceMath.held(r, all)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("sentence", requestSentence(r, currency)))
        // What happens next, in one line, so whoever asked or approves knows where it stands.
        nextStep(r, canRecord)?.let { add(ClassicRow.Line("next", stringResource(it))) }
        if (r.approvedBy.isNotEmpty()) add(ClassicRow.Line("approved-by", stringResource(R.string.finance_approved_by, r.approvedBy.joinToString(", "))))
        r.lines.forEachIndexed { index, line ->
            add(ClassicRow.Line("line-$index", listOf(money(line.amount), kindName(line.kind), line.purpose).filter { it.isNotBlank() }.joinToString(", ")))
        }
        if (r.contactName.isNotBlank() && r.kind == MoneyRequest.REQUEST) add(ClassicRow.Line("to", stringResource(R.string.finance_request_pay_to, r.contactName)))
        if (r.note.isNotBlank()) add(ClassicRow.Line("note", r.note))
        addAll(papers)
        budgetLines.forEachIndexed { index, words -> add(ClassicRow.Line("budget-$index", words)) }
        if (canApprove) {
            short.forEach { (budgetId, lineId, name) ->
                add(ClassicRow.Action("cover-$budgetId-$lineId", stringResource(R.string.finance_request_cover, name), enabled = !busy) { covering = budgetId to lineId })
            }
            if (moves.isNotEmpty()) {
                val words = moves.map { m ->
                    val b = budgets.firstOrNull { it.id == m.budget }
                    fun lineName(id: String) = b?.lines?.firstOrNull { it.id == id }?.name.orEmpty()
                    listOfNotNull(b?.name, stringResource(R.string.finance_move_words, money(m.amount), lineName(m.from), lineName(m.to))).joinToString(": ")
                }
                add(ClassicRow.Line("moves", stringResource(R.string.finance_entry_moves, words.joinToString(". ")), live = true))
                add(ClassicRow.Action("moves-off", stringResource(R.string.finance_cover_remove), enabled = !busy) { moves = emptyList() })
            }
            add(ClassicRow.Action("approve", stringResource(R.string.finance_approve), ClassicRow.FILLED, enabled = !busy) { onApprove(moves) })
            add(ClassicRow.Action("not-approve", stringResource(R.string.finance_not_approve), enabled = !busy, onClick = onNotApprove))
        } else whyNotMe?.let { add(ClassicRow.Line("not-mine", stringResource(it))) }
        if (r.status == FinanceEntry.APPROVED || r.status == MoneyRequest.CLOSED) {
            // What was done for it, so anyone sees whether it was used as approved.
            if (r.kind == MoneyRequest.ADVANCE) {
                add(ClassicRow.Line("given", stringResource(R.string.finance_advance_given, money(paid), money(r.amount))))
                if (paid > 0) add(ClassicRow.Line("held", stringResource(R.string.finance_advance_holds, r.byName.ifBlank { r.by }, money(held)), live = true))
            } else {
                add(ClassicRow.Line("paid", stringResource(R.string.finance_request_paid, money(paid), money(r.amount))))
            }
        }
        if (canRecord && r.status == FinanceEntry.APPROVED) {
            when (r.kind) {
                MoneyRequest.ADVANCE -> {
                    if (paid < r.amount) add(ClassicRow.Action("give", stringResource(R.string.finance_advance_give), ClassicRow.FILLED, enabled = !busy, onClick = onGiveAdvance))
                    if (paid > 0) {
                        add(ClassicRow.Action("spend", stringResource(R.string.finance_advance_spend), enabled = !busy, onClick = onSpendAdvance))
                        if (held > 0) add(ClassicRow.Action("return", stringResource(R.string.finance_advance_return), enabled = !busy, onClick = onReturnAdvance))
                    }
                }
                MoneyRequest.CLAIM -> if (paid < r.amount) add(ClassicRow.Action("pay", stringResource(R.string.finance_claim_pay), ClassicRow.FILLED, enabled = !busy, onClick = onPay))
                else -> add(ClassicRow.Action("pay", stringResource(R.string.finance_request_record_payment), ClassicRow.FILLED, enabled = !busy, onClick = onPay))
            }
            // Done when paid; an advance when nothing is left with the person.
            if (paid > 0 && (r.kind != MoneyRequest.ADVANCE || held == 0L)) {
                add(ClassicRow.Action("close", stringResource(R.string.finance_request_close), enabled = !busy, onClick = onClose))
            }
        }
        if (mine && (r.status == FinanceEntry.WAITING || r.status == FinanceEntry.NOT_APPROVED)) {
            add(ClassicRow.Action("change", stringResource(R.string.finance_request_change), enabled = !busy, onClick = onChange))
            if (!removing) add(ClassicRow.Action("remove", stringResource(R.string.finance_request_remove), enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("remove-confirm", stringResource(R.string.finance_request_remove_confirm), error = true, live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.finance_remove_yes), ClassicRow.DANGER, enabled = !busy) { removing = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.cancel)) { removing = false })
            }
        }
        if (linked.isNotEmpty()) {
            add(ClassicRow.Heading("h-entries", pluralStringResource(R.plurals.finance_entries, linked.size, linked.size)))
            linked.forEach { e -> add(ClassicRow.Item(e.id, entrySentence(e, s), null, stringResource(R.string.org_open)) { onEntry(e.id) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_requests_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(requestKindName(r.kind)) }, rows = rows)
}

private data class AskLine(val amount: String, val kind: String, val purpose: String, val budget: String = "", val budgetLine: String = "")

/**
 * Asking for money: which way (as the organisation allows), what for, how much of which kind for
 * which event or budget line, and (paying a shop) who. It then waits for approval.
 */
@Composable
internal fun RequestForm(
    start: MoneyRequest,
    s: FinanceSettings,
    contacts: List<Contact>,
    purposes: List<String>,
    budgets: List<Budget>,
    busy: Boolean,
    notice: Notice?,
    members: List<Contact> = emptyList(),
    newContactId: () -> String,
    onSave: (MoneyRequest, Contact?) -> Unit,
    onCancel: () -> Unit,
    /** Every entry, so a line linked to a budget says what it leaves there (only for those who may see budgets: [budgets] is empty otherwise). */
    all: List<FinanceEntry> = emptyList()
) {
    val kinds = listOfNotNull(MoneyRequest.REQUEST.takeIf { s.requestsOn }, MoneyRequest.ADVANCE.takeIf { s.advancesOn }, MoneyRequest.CLAIM.takeIf { s.claimsOn })
    var kind by rememberSaveable { mutableStateOf(start.kind.takeIf { it in kinds } ?: kinds.firstOrNull() ?: MoneyRequest.REQUEST) }
    var about by rememberSaveable { mutableStateOf(start.about) }
    var note by rememberSaveable { mutableStateOf(start.note) }
    var contactId by rememberSaveable { mutableStateOf(start.contact) }
    var newContact by remember { mutableStateOf<Contact?>(null) }
    var lines by remember { mutableStateOf(start.lines.ifEmpty { listOf(EntryLine(0)) }.map { AskLine(Money.typed(it.amount), it.kind, it.purpose, it.budget, it.budgetLine) }) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    val currency = s.openAccounts.firstOrNull()?.currency.orEmpty()

    when {
        picking == "contact" -> {
            BackHandler { picking = null }
            ContactPage(stringResource(R.string.finance_request_pay_to_label), contacts, contactId,
                onPick = { contactId = it; newContact = null; picking = null },
                onNew = { c -> newContact = c.copy(id = newContactId()); contactId = ""; picking = null },
                onNone = { contactId = ""; newContact = null; picking = null },
                onCancel = { picking = null },
                members = members)
            return
        }
        picking?.startsWith("purpose-") == true -> {
            val index = picking!!.removePrefix("purpose-").toInt()
            val line = lines.getOrNull(index)
            BackHandler { picking = null }
            PurposePage(purposes.filter { p -> budgets.none { it.name.equals(p, ignoreCase = true) } }, budgets,
                if (line?.budget?.isNotEmpty() == true) BUDGET + line.budget else line?.purpose.orEmpty(),
                onPick = { p ->
                    val budget = budgets.firstOrNull { BUDGET + it.id == p }
                    lines = lines.mapIndexed { i, l ->
                        if (i != index) l
                        else if (budget != null) l.copy(purpose = budget.name, budget = budget.id,
                            budgetLine = budget.lines.firstOrNull { it.kind.isNotEmpty() && it.kind == l.kind }?.id.orEmpty())
                        else l.copy(purpose = p, budget = "", budgetLine = "")
                    }
                    picking = null
                },
                onCancel = { picking = null })
            return
        }
    }

    val parsed = lines.map { Money.parse(it.amount) }
    val total = parsed.sumOf { it ?: 0L }
    val chosen = newContact ?: contacts.firstOrNull { it.id == contactId }
    fun problems() = about.isBlank() || parsed.any { it == null || it <= 0 } || lines.any { it.kind.isEmpty() }

    Page(top = { FinanceHeading(stringResource(if (start.id.isEmpty()) R.string.finance_ask else R.string.finance_request_change)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            if (kinds.size > 1) {
                DropDownChoice(stringResource(R.string.finance_request_kind), kinds.map { it to requestKindName(it) }, kind, !busy) { kind = it }
                StatusText(stringResource(when (kind) {
                    MoneyRequest.ADVANCE -> R.string.finance_request_advance_help
                    MoneyRequest.CLAIM -> R.string.finance_request_claim_help
                    else -> R.string.finance_request_pay_help
                }), isError = false, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.padding(16.dp)) {
                TextInput(about, { about = it }, stringResource(R.string.finance_request_about), enabled = !busy,
                    help = stringResource(R.string.finance_request_about_help),
                    error = if (checked && about.isBlank()) stringResource(R.string.finance_error_request_about) else null)
            }
            if (kind == MoneyRequest.REQUEST) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChoiceButton(stringResource(R.string.finance_request_pay_to_label), chosen?.described ?: start.contactName.ifBlank { stringResource(R.string.field_not_chosen) },
                    !busy, error = null) { picking = "contact" }
            }
        }
        lines.forEachIndexed { index, line -> key(index) {
            if (lines.size > 1) SectionTitle(stringResource(R.string.finance_line_heading, index + 1))
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(line.amount, { v -> lines = lines.mapIndexed { i, l -> if (i == index) l.copy(amount = v) else l } },
                        stringResource(R.string.finance_amount, currency).trim(), kind = InputKind.Number, enabled = !busy,
                        error = if (checked && (parsed[index] ?: 0) <= 0) stringResource(R.string.finance_error_amount) else null)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.finance_kind), s.offeredSpendingKinds.map { it to kindName(it) }, line.kind.ifEmpty { null }, !busy,
                    error = if (checked && line.kind.isEmpty()) stringResource(R.string.finance_error_kind) else null) { k ->
                    val b = budgets.firstOrNull { it.id == line.budget }
                    lines = lines.mapIndexed { i, l ->
                        if (i != index) l else l.copy(kind = k, budgetLine = l.budgetLine.ifEmpty { b?.lines?.firstOrNull { it.kind == k }?.id.orEmpty() })
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChoiceButton(stringResource(R.string.finance_purpose), line.purpose.ifBlank { stringResource(R.string.finance_purpose_none) }, !busy, error = null) {
                    picking = "purpose-$index"
                }
                budgets.firstOrNull { it.id == line.budget }?.let { b ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // What each line has left, as when recording a payment (owner, 2026-11-14). Only those who may see
                    // budgets get here: for anyone else the budgets are not loaded, so no figures are shown to them.
                    DropDownChoice(stringResource(R.string.finance_budget_line), listOf("" to stringResource(R.string.finance_budget_line_none)) +
                        b.lines.map { l ->
                            val left = b.planned(l.id) - FinanceMath.spentExcept(b, l.id, all, "")
                            l.id to (if (left >= 0) stringResource(R.string.finance_line_left, l.name, Money.shown(left))
                                else stringResource(R.string.finance_line_over, l.name, Money.shown(-left)))
                        }, line.budgetLine, !busy) { chosenLine ->
                        lines = lines.mapIndexed { i, l -> if (i == index) l.copy(budgetLine = chosenLine) else l }
                    }
                    // What the request would leave there (its lines on the same budget line counted together); more than
                    // is left is said, never refused: whoever approves decides, and may cover it from other lines.
                    val lineId = line.budgetLine.takeIf { it.isNotEmpty() && b.lines.any { l -> l.id == it } }
                    val planned = lineId?.let { b.planned(it) } ?: b.total
                    val here = lines.take(index + 1).filter { it.budget == b.id && (lineId == null || it.budgetLine == lineId) }
                        .sumOf { Money.parse(it.amount) ?: 0L }
                    val left = planned - FinanceMath.spentExcept(b, lineId, all, "") - here
                    val what = lineId?.let { id -> b.lines.first { it.id == id }.name } ?: b.name
                    StatusText(if (left >= 0) stringResource(R.string.finance_left_after, what, Money.shown(left))
                        else stringResource(R.string.finance_request_over, what, Money.shown(-left)), isError = left < 0,
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                if (lines.size > 1 && !busy) {
                    TextButton(onClick = { lines = lines.filterIndexed { i, _ -> i != index } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.finance_line_remove, index + 1))
                    }
                }
            }
        } }
        // At most MOST_PARTS parts (the database rules add them up one by one).
        if (lines.size >= mv.mns.ngo.data.FinanceMath.MOST_PARTS) StatusText(stringResource(R.string.finance_parts_most,
            mv.mns.ngo.data.FinanceMath.MOST_PARTS), isError = false, Modifier.padding(horizontal = 4.dp))
        else OutlinedButton(onClick = { lines = lines + AskLine("", "", lines.lastOrNull()?.purpose.orEmpty(), lines.lastOrNull()?.budget.orEmpty()) },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_line_add)) }
        if (lines.size > 1) StatusText(stringResource(R.string.finance_total_of_lines, "${Money.shown(total)} $currency".trim()), isError = false,
            Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(note, { note = it }, stringResource(R.string.finance_note), kind = InputKind.Lines, enabled = !busy)
            }
        }
        StatusText(stringResource(if (s.approveRequest.needs(total)) R.string.finance_request_will_wait else R.string.finance_will_count), isError = false,
            Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            checked = true
            if (!problems()) {
                val c = if (kind == MoneyRequest.REQUEST) newContact ?: chosen else null
                onSave(start.copy(kind = kind, about = about.trim(), note = note.trim(), contact = c?.id.orEmpty(),
                    contactName = if (kind == MoneyRequest.REQUEST) c?.name ?: start.contactName.takeIf { contactId == start.contact }.orEmpty() else start.byName,
                    lines = lines.mapIndexed { i, l -> EntryLine(parsed[i] ?: 0, l.kind, l.purpose.trim(), l.budget, l.budgetLine) }),
                    if (kind == MoneyRequest.REQUEST) newContact else null)
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (start.id.isEmpty()) R.string.finance_request_send else R.string.finance_save))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** The next step of a request, for its page: who does what now (null when done). */
private fun nextStep(r: MoneyRequest, canRecord: Boolean): Int? = when (r.status) {
    FinanceEntry.WAITING -> R.string.finance_request_next_waiting
    FinanceEntry.APPROVED -> when {
        !canRecord -> R.string.finance_request_next_approved
        r.kind == MoneyRequest.ADVANCE -> R.string.finance_request_next_advance
        else -> R.string.finance_request_next_pay
    }
    FinanceEntry.NOT_APPROVED -> R.string.finance_request_next_not_approved
    else -> null
}
