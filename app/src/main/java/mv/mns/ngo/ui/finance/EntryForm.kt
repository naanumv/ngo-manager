package mv.mns.ngo.ui.finance

import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.shown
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
import androidx.compose.runtime.mutableStateMapOf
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
import mv.mns.ngo.ui.ChoiceButton
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** A line as typed: the amount stays text until saved, so half-typed amounts are kept. */
private data class LineDraft(val amount: String, val kind: String, val purpose: String, val budget: String = "", val budgetLine: String = "",
                             val label: String = "")

/**
 * Recording money in, money out, a transfer or a refund (or changing one). Only what that kind of
 * entry needs is asked; most answers are chosen, not typed: the account, the kind, who (from the
 * organisation's contacts, or someone new with what tells them apart), and the event or project
 * (from those used before). A payment covering different things is split into lines.
 */
@Composable
internal fun EntryForm(
    start: FinanceEntry,
    s: FinanceSettings,
    contacts: List<Contact>,
    /** Events and projects named before, most recent first. */
    purposes: List<String>,
    /** Open budgets: a line can be linked to one, and to one of its lines. */
    budgets: List<Budget>,
    /** Every entry, so a payment linked to a budget says what it leaves there. */
    all: List<FinanceEntry>,
    busy: Boolean,
    notice: Notice?,
    /** Members of the register to choose as who was paid or who paid (see [ContactPage]). */
    members: List<Contact> = emptyList(),
    /** A receipt shared into the app, already attached to this new entry. */
    startReceipt: ByteArray? = null,
    newContactId: () -> String,
    onSave: (FinanceEntry, Contact?, ReceiptChange?) -> Unit,
    onCancel: () -> Unit
) {
    val type = start.type
    var receipt by remember { mutableStateOf<ReceiptChange?>(startReceipt?.let { ReceiptChange.New(it) }) }
    var date by rememberSaveable { mutableStateOf(start.date) }
    var account by rememberSaveable { mutableStateOf(start.account) }
    var toAccount by rememberSaveable { mutableStateOf(start.toAccount) }
    var toAmount by rememberSaveable { mutableStateOf(Money.typed(start.toAmount)) }
    var contactId by rememberSaveable { mutableStateOf(start.contact) }
    var newContact by remember { mutableStateOf<Contact?>(null) }
    var reference by rememberSaveable { mutableStateOf(start.reference) }
    var note by rememberSaveable { mutableStateOf(start.note) }
    // Who made and approved it in the bank, or signed the cheque (bank roles, when the organisation keeps them).
    var bank by remember { mutableStateOf(BankAnswers(start.bankPaid, start.bankMadeBy, start.bankApprovedBy, start.bankSignedBy)) }
    var lines by remember { mutableStateOf(start.lines.ifEmpty { listOf(EntryLine(0)) }.map {
        LineDraft(Money.typed(it.amount), it.kind, it.purpose, it.budget, it.budgetLine, it.label)
    }) }
    // Split (owner, 2026-11-14): the payment's total as it was when split, shared out between the lines; [restLine]
    // takes what is left of it until its own amount is typed. A payment already in parts starts with its sum.
    var splitTotal by remember { mutableStateOf(if (start.lines.size > 1) Money.typed(start.lines.sumOf { it.amount }) else null) }
    var restLine by remember { mutableStateOf<Int?>(null) }
    fun shared(changed: List<LineDraft>): List<LineDraft> {
        val amounts = mv.mns.ngo.data.SplitShares.withRest(changed.map { it.amount }, splitTotal?.let { Money.parse(it) }, restLine)
        return changed.mapIndexed { i, l -> l.copy(amount = amounts[i]) }
    }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    // What the receipt says, shown to confirm before it fills the form (owner, 2026-11-10).
    var readFound by remember { mutableStateOf<Pair<mv.mns.ngo.data.ReceiptReading.Found, List<String>>?>(null) }
    // A shared receipt is read once, when the form opens; never again on coming back from the preview.
    var autoReadDone by rememberSaveable { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    // Moves between budget lines this payment asks for, to cover a part bigger than its line has left.
    var lineMoves by remember { mutableStateOf(start.lineMoves) }
    // The organisation's own questions (Set up finance), answered like the member and activity forms; not on transfers.
    val form = s.questions
    val answers = rememberSaveable(saver = mv.mns.ngo.ui.members.answersSaver) {
        mutableStateMapOf<String, Any?>().apply { start.values.forEach { (id, value) -> put(id, mv.mns.ngo.ui.members.asAnswer(value)) } }
    }
    val fieldErrors = remember { mutableStateMapOf<String, Int>() }
    val fieldFocus = remember { mutableMapOf<String, InputFocus>() }
    fun answer(field: mv.mns.ngo.data.FormField, value: Any?) {
        answers[field.id] = value
        fieldErrors.remove(field.id)
        // A choice the new answer no longer offers (an island of another atoll) is cleared.
        repeat(form.inUse.size) {
            form.inUse.filter { it.choicesFrom != null }.forEach { other ->
                val chosen = answers[other.id] as? String
                if (!chosen.isNullOrEmpty() && chosen !in form.options(other, answers)) answers.remove(other.id)
            }
        }
    }
    // The entry answers by itself whether it is money in or out and its kinds, for questions asked only then.
    val withEntry = answers.toMap() + mapOf(FinanceEntry.ASK_TYPE to start.type, FinanceEntry.ASK_KIND to lines.map { it.kind }.toSet())
    val asked = if (start.type == FinanceEntry.TRANSFER) emptyList() else form.inUse.filter { form.shows(it, withEntry) }
    val firstAmount = remember { InputFocus() }

    val chosenContact = newContact ?: contacts.firstOrNull { it.id == contactId }
    val contactShown = chosenContact?.described ?: start.contactName.ifBlank { null }

    picking?.takeIf { it.startsWith(PICK_COVER) }?.let { p ->
        val index = p.removePrefix(PICK_COVER).toInt()
        val line = lines.getOrNull(index)
        val b = budgets.firstOrNull { it.id == line?.budget }
        if (line != null && b != null && line.budgetLine.isNotEmpty()) {
            BackHandler { picking = null }
            val here = lines.filter { it.budget == b.id && it.budgetLine == line.budgetLine }.sumOf { Money.parse(it.amount) ?: 0L }
            val others = lineMoves.filter { !(it.budget == b.id && it.to == line.budgetLine) }
            val short = here + FinanceMath.spentExcept(b, line.budgetLine, all, start.id) - FinanceMath.plannedWith(b, line.budgetLine, others)
            // What every other line can spare: its plan (after other moves) less what it has spent and what this payment spends there.
            val spare = b.lines.filter { it.id != line.budgetLine }.associate { l ->
                l.id to (FinanceMath.plannedWith(b, l.id, others) - FinanceMath.spentExcept(b, l.id, all, start.id) -
                    lines.filter { it.budget == b.id && it.budgetLine == l.id }.sumOf { Money.parse(it.amount) ?: 0L }).coerceAtLeast(0)
            }
            CoverPage(b, line.budgetLine, short, spare,
                onDone = { moves -> lineMoves = others + moves; picking = null },
                onCancel = { picking = null })
            return
        }
    }
    readFound?.let { (found, text) ->
        BackHandler { readFound = null }
        ReceiptFillPage(found, text, moneyOut = type != FinanceEntry.IN,
            onFill = { fill ->
                fill.date?.let { date = it }
                fill.reference?.let { reference = it }
                fill.remark?.let { note = it }
                // Split already: the receipt gives the payment's total, shared out again; otherwise the one amount.
                fill.amount?.let { a ->
                    if (splitTotal != null) { splitTotal = Money.typed(a); lines = shared(lines) }
                    else lines = lines.mapIndexed { i, l -> if (i == 0) l.copy(amount = Money.typed(a)) else l }
                }
                fill.person?.let { name ->
                    // The contact when exactly one has that name; nobody of that name becomes a new contact the form
                    // shows (and the person can change). Several, or a member of the register: left to choose, never guessed.
                    fun named(list: List<Contact>) = list.filter { it.name.trim().equals(name.trim(), ignoreCase = true) }
                    val sameContacts = named(contacts)
                    val sameMembers = named(members)
                    if (sameContacts.size == 1 && sameMembers.isEmpty()) { contactId = sameContacts.single().id; newContact = null }
                    else if (sameContacts.isEmpty() && sameMembers.isEmpty()) { newContact = Contact(newContactId(), name); contactId = "" }
                }
                readFound = null
            },
            onCancel = { readFound = null })
        return
    }
    // Choosing who, or the event or project, or a long list of choices, on a page of its own.
    picking?.takeIf { it.startsWith(PICK_FIELD) }?.let { form.field(it.removePrefix(PICK_FIELD)) }?.let { field ->
        val options = if (field.type == mv.mns.ngo.data.FieldType.Country) mv.mns.ngo.ui.Countries.all() else form.options(field, answers).map { it to field.shownChoice(it) }
        BackHandler { picking = null }
        mv.mns.ngo.ui.ChoicePage(field.shown, options, answers[field.id] as? String, if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answer(field, it.ifEmpty { null }); picking = null },
            onCancel = { picking = null })
        return
    }
    when {
        picking == PICK_CONTACT -> {
            BackHandler { picking = null }
            ContactPage(stringResource(contactLabel(type)), contacts, contactId,
                onPick = { id -> contactId = id; newContact = null; picking = null },
                onNew = { c -> newContact = c.copy(id = newContactId()); contactId = ""; picking = null },
                onNone = { contactId = ""; newContact = null; picking = null },
                onCancel = { picking = null },
                members = members,
                recent = FinanceMath.recentContacts(all, type, lines.firstOrNull()?.kind.orEmpty()))
            return
        }
        picking?.startsWith(PICK_LABEL) == true -> {
            val index = picking!!.removePrefix(PICK_LABEL).toInt()
            BackHandler { picking = null }
            PurposePage(FinanceMath.labels(all), emptyList(), lines.getOrNull(index)?.label.orEmpty(),
                onPick = { p -> lines = lines.mapIndexed { i, l -> if (i == index) l.copy(label = p) else l }; picking = null },
                onCancel = { picking = null },
                title = stringResource(R.string.finance_label), searchLabel = stringResource(R.string.finance_label_search),
                noneText = stringResource(R.string.finance_label_none))
            return
        }
        picking?.startsWith(PICK_PURPOSE) == true -> {
            val index = picking!!.removePrefix(PICK_PURPOSE).toInt()
            BackHandler { picking = null }
            val line = lines.getOrNull(index)
            PurposePage(purposes.filter { p -> budgets.none { it.name.equals(p, ignoreCase = true) } }, budgets,
                if (line?.budget?.isNotEmpty() == true) BUDGET + line.budget else line?.purpose.orEmpty(),
                onPick = { p ->
                    // A budget: its name, and the line of the same kind when there is one.
                    val budget = budgets.firstOrNull { BUDGET + it.id == p }
                    lines = lines.mapIndexed { i, l ->
                        if (i != index) l
                        else if (budget != null) l.copy(purpose = budget.name, budget = budget.id,
                            budgetLine = lineFor(budget, l.kind, type))
                        else l.copy(purpose = p, budget = "", budgetLine = "")
                    }
                    picking = null
                },
                onCancel = { picking = null })
            return
        }
    }

    val from = s.account(account)
    val to = s.account(toAccount)
    val accountOptions = s.accounts.filter { !it.closed || it.id == account || it.id == toAccount }.map { it.id to it.name }
    val kinds = (if (type == FinanceEntry.IN) s.offeredIncomeKinds else s.offeredSpendingKinds).let { offered ->
        offered + lines.map { it.kind }.filter { it.isNotEmpty() && it !in offered }
    }
    val parsed = lines.map { Money.parse(it.amount) }
    val total = parsed.sumOf { it ?: 0L }
    val differentCurrency = type == FinanceEntry.TRANSFER && from != null && to != null && from.currency != to.currency
    // Payments must name their budget when the organisation works so (Set up finance); money in never needs one.
    val needsBudget = s.budgetRequired && type == FinanceEntry.OUT && budgets.isNotEmpty() && date.take(4) >= s.budgetFrom

    fun problems(): List<Int> = buildList {
        if (from == null) add(R.string.finance_error_account)
        if (type == FinanceEntry.TRANSFER && (to == null || toAccount == account)) add(R.string.finance_error_to_account)
        // Who was paid, or who gave it: always known in the books (owner, 2026-12-31: a payment saved with no one);
        // a giver not known is recorded as such, as the organisation already does ("Anonymous donor").
        if (type != FinanceEntry.TRANSFER && contactShown == null) add(contactError(type))
        if (parsed.any { it == null || it <= 0 }) add(R.string.finance_error_amount)
        splitTotal?.takeIf { lines.size > 1 }?.let { t ->
            val whole = Money.parse(t)
            if (whole == null || whole <= 0) add(R.string.finance_error_split_total)
            else if (mv.mns.ngo.data.SplitShares.left(whole, lines.map { it.amount }) != 0L) add(R.string.finance_error_split_left)
        }
        if (type != FinanceEntry.TRANSFER && lines.any { it.kind.isEmpty() }) add(R.string.finance_error_kind)
        if (needsBudget && lines.any { it.budget.isEmpty() }) add(R.string.finance_error_budget)
        if (differentCurrency && (Money.parse(toAmount) ?: 0) <= 0) add(R.string.finance_error_arrived)
        asked.forEach { field -> mv.mns.ngo.data.FieldInput.problem(field, answers[field.id])?.let { add(it) } }
    }
    // How far this payment would take its budgets over their whole plans: it then always waits for approval.
    val over = FinanceMath.overBudget(start.copy(lines = lines.mapIndexed { i, l -> EntryLine(parsed[i] ?: 0, l.kind, l.purpose, l.budget, l.budgetLine, l.label) }),
        budgets, all)
    val wouldWait = s.ruleFor(type).needs(total) || over > 0 || lineMoves.isNotEmpty()

    Page(top = {
        FinanceHeading(stringResource(if (start.id.isEmpty()) formTitle(type) else R.string.finance_change_heading))
    }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            DateChoice(stringResource(R.string.finance_date), date, enabled = !busy) { picked -> picked?.let { date = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(accountLabel(type)), accountOptions, account, !busy,
                error = if (checked && from == null) stringResource(R.string.finance_error_account) else null) { account = it }
            if (type == FinanceEntry.TRANSFER) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.finance_to_account), accountOptions, toAccount, !busy,
                    error = if (checked && (to == null || toAccount == account)) stringResource(R.string.finance_error_to_account) else null) { toAccount = it }
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ChoiceButton(stringResource(contactLabel(type)), contactShown ?: stringResource(R.string.field_not_chosen), !busy,
                    error = if (checked && contactShown == null) stringResource(contactError(type)) else null) {
                    picking = PICK_CONTACT
                }
            }
        }

        // The payment's total, shared out between the lines below.
        val splitWhole = splitTotal?.let { Money.parse(it) }
        if (lines.size > 1 && splitTotal != null) Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(splitTotal.orEmpty(), { v -> splitTotal = v; lines = shared(lines) },
                    stringResource(R.string.finance_split_total, from?.currency.orEmpty()).trim(), kind = InputKind.Number, enabled = !busy,
                    help = stringResource(R.string.finance_split_total_help),
                    error = if (checked && (splitWhole ?: 0) <= 0) stringResource(R.string.finance_error_split_total) else null)
            }
        }
        lines.forEachIndexed { index, line -> key(index) {
            val several = lines.size > 1
            if (several) SectionTitle(stringResource(R.string.finance_line_heading, index + 1))
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(line.amount, { v ->
                        // Typed by hand: this line no longer takes the rest; the line that does follows.
                        if (index == restLine) restLine = null
                        lines = shared(lines.mapIndexed { i, l -> if (i == index) l.copy(amount = v) else l })
                    },
                        stringResource(R.string.finance_amount, from?.currency.orEmpty()).trim(), kind = InputKind.Number, enabled = !busy,
                        error = if (checked && (parsed[index] ?: 0) <= 0) stringResource(R.string.finance_error_amount) else null,
                        focus = if (index == 0) firstAmount else null)
                }
                if (type != FinanceEntry.TRANSFER) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.finance_kind), kinds.map { it to kindName(it) }, line.kind.ifEmpty { null }, !busy,
                        error = if (checked && line.kind.isEmpty()) stringResource(R.string.finance_error_kind) else null) { k ->
                        // Linked to a budget with no line chosen yet: the line of this kind.
                        val b = budgets.firstOrNull { it.id == line.budget }
                        lines = lines.mapIndexed { i, l ->
                            if (i != index) l else l.copy(kind = k, budgetLine = l.budgetLine.ifEmpty { b?.lines?.firstOrNull { it.kind == k }?.id.orEmpty() })
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChoiceButton(stringResource(R.string.finance_purpose), line.purpose.ifBlank { stringResource(R.string.finance_purpose_none) },
                        !busy, error = if (checked && needsBudget && line.budget.isEmpty()) stringResource(R.string.finance_error_budget) else null) {
                        picking = PICK_PURPOSE + index
                    }
                    // What it belongs to across budgets and years ("T-shirt fundraising"), next to its budget.
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChoiceButton(stringResource(R.string.finance_label), line.label.ifBlank { stringResource(R.string.finance_label_none) }, !busy, error = null) {
                        picking = PICK_LABEL + index
                    }
                    budgets.firstOrNull { it.id == line.budget }?.let { b ->
                        // Money in counts as money raised for the budget: lines are spending plans, so no line is asked.
                        // A budget with one line uses it without asking (owner, 2026-11-02).
                        if (b.lines.size > 1 && type != FinanceEntry.IN) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropDownChoice(stringResource(R.string.finance_budget_line), listOf("" to stringResource(R.string.finance_budget_line_none)) +
                                b.lines.map { l ->
                                    // What each line has left, said before choosing it.
                                    val left = b.planned(l.id) - FinanceMath.spentExcept(b, l.id, all, start.id)
                                    l.id to (if (left >= 0) stringResource(R.string.finance_line_left, l.name, Money.shown(left))
                                        else stringResource(R.string.finance_line_over, l.name, Money.shown(-left)))
                                }, line.budgetLine, !busy) { chosen ->
                                lines = lines.mapIndexed { i, l -> if (i == index) l.copy(budgetLine = chosen) else l }
                            }
                        }
                        // What the payment leaves in its line (or the budget), said while recording; going over is a warning, never a block.
                        if (type == FinanceEntry.OUT) {
                            val lineId = line.budgetLine.takeIf { it.isNotEmpty() && b.lines.any { l -> l.id == it } }
                            val planned = lineId?.let { FinanceMath.plannedWith(b, it, lineMoves) } ?: b.total
                            val here = lines.take(index + 1).filter { it.budget == b.id && (lineId == null || it.budgetLine == lineId) }
                                .sumOf { Money.parse(it.amount) ?: 0L }
                            val left = planned - FinanceMath.spentExcept(b, lineId, all, start.id) - here
                            val what = lineId?.let { id -> b.lines.first { it.id == id }.name } ?: b.name
                            val coming = lineMoves.filter { it.budget == b.id && it.to == lineId }
                            if (coming.isNotEmpty()) StatusText(stringResource(R.string.finance_covered, coming.map { m ->
                                stringResource(R.string.finance_move_words, Money.shown(m.amount), b.lines.firstOrNull { it.id == m.from }?.name.orEmpty(), what)
                            }.joinToString(", ")), isError = false, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            // The budget before this payment: planned, spent (approved) and this payment, then what is left.
                            val spent = FinanceMath.spentExcept(b, lineId, all, start.id)
                            StatusText(stringResource(R.string.finance_budget_preview, what, Money.shown(planned), Money.shown(spent), Money.shown(here)),
                                isError = false, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), live = false)
                            StatusText(if (left >= 0) stringResource(R.string.finance_left_after, what, Money.shown(left))
                                else stringResource(R.string.finance_over_after, what, Money.shown(-left)), isError = left < 0,
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            // Other payments waiting for approval there: not spent yet, said apart, with what would be left if they are approved too.
                            val waiting = FinanceMath.waitingExcept(b, lineId, all, start.id)
                            if (waiting > 0) {
                                val afterAll = left - waiting
                                StatusText(if (afterAll >= 0) stringResource(R.string.finance_budget_waiting_left, what, Money.shown(waiting), Money.shown(afterAll))
                                    else stringResource(R.string.finance_budget_waiting_over, what, Money.shown(waiting), Money.shown(-afterAll)),
                                    isError = false, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), live = false)
                            }
                            // A line short while the budget as a whole is not: offer to cover it from the other lines (a virement, approved with the payment).
                            if (lineId != null && left < 0 && over == 0L && !busy) {
                                OutlinedButton(onClick = { picking = PICK_COVER + index }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 52.dp)) {
                                    Text(stringResource(R.string.finance_cover))
                                }
                            }
                            if (coming.isNotEmpty() && !busy) {
                                TextButton(onClick = { lineMoves = lineMoves - coming.toSet() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.finance_cover_remove))
                                }
                            }
                        }
                    }
                }
                if (several && !busy) {
                    TextButton(onClick = {
                        val left = lines.filterIndexed { i, _ -> i != index }
                        restLine = mv.mns.ngo.data.SplitShares.restAfterRemoving(restLine, index)
                        if (left.size == 1) {
                            // One line again: it is the whole payment.
                            lines = left.map { l -> splitTotal?.takeIf { Money.parse(it) != null }?.let { l.copy(amount = it) } ?: l }
                            splitTotal = null
                            restLine = null
                        } else lines = shared(left)
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.finance_line_remove, index + 1))
                    }
                }
            }
        } }
        // One payment covering different things (a mixed bill, paying back someone's expenses).
        if (type == FinanceEntry.OUT || type == FinanceEntry.REFUND) {
            // At most MOST_PARTS parts (the database rules add them up one by one).
            if (lines.size >= mv.mns.ngo.data.FinanceMath.MOST_PARTS) StatusText(stringResource(R.string.finance_parts_most,
                mv.mns.ngo.data.FinanceMath.MOST_PARTS), isError = false, Modifier.padding(horizontal = 4.dp))
            else OutlinedButton(onClick = {
                // The first split keeps the amount typed (or read from the receipt) as the payment's total; the new
                // line takes what is left of it.
                if (splitTotal == null) splitTotal = lines.first().amount
                lines = lines + LineDraft("", "", lines.lastOrNull()?.purpose.orEmpty())
                restLine = lines.lastIndex
                lines = shared(lines)
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_line_add)) }
            if (lines.size > 1) {
                val whole = splitWhole
                val left = whole?.let { mv.mns.ngo.data.SplitShares.left(it, lines.map { l -> l.amount }) }
                val currency = from?.currency.orEmpty()
                fun money(v: Long) = "${Money.shown(v)} $currency".trim()
                StatusText(when {
                    whole == null || left == null -> stringResource(R.string.finance_total_of_lines, money(total))
                    left == 0L -> stringResource(R.string.finance_split_all_shared, money(whole))
                    left > 0 -> stringResource(R.string.finance_split_left, money(left), money(whole))
                    else -> stringResource(R.string.finance_split_more, money(-left), money(whole))
                }, isError = left != null && left != 0L, Modifier.padding(horizontal = 4.dp))
            }
            // The bill rule: said while recording, so the bill is added on the payment's page after saving.
            if (type == FinanceEntry.OUT && s.billOver > 0 && total > s.billOver) StatusText(
                stringResource(R.string.finance_needs_bill_form, "${Money.shown(s.billOver)} ${from?.currency.orEmpty()}".trim()),
                isError = false, Modifier.padding(horizontal = 4.dp))
        }
        if (differentCurrency) {
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(toAmount, { toAmount = it }, stringResource(R.string.finance_arrived, to?.currency.orEmpty()), kind = InputKind.Number,
                        enabled = !busy, help = stringResource(R.string.finance_arrived_help),
                        error = if (checked && (Money.parse(toAmount) ?: 0) <= 0) stringResource(R.string.finance_error_arrived) else null)
                }
            }
        }
        if (asked.isNotEmpty()) {
            SectionTitle(stringResource(R.string.activity_more_heading))
            asked.forEach { field ->
                Section {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        mv.mns.ngo.ui.members.FieldAnswer(
                            field = field,
                            options = form.options(field, answers),
                            value = answers[field.id],
                            error = fieldErrors[field.id]?.let { stringResource(it) },
                            enabled = !busy,
                            focus = fieldFocus.getOrPut(field.id) { InputFocus() },
                            pickModifier = Modifier,
                            onPick = { picking = PICK_FIELD + field.id }
                        ) { answer(field, it) }
                    }
                }
            }
        }
        val asksBank = s.bankRolesOn && type == FinanceEntry.OUT && from != null && !from.cash
        if (asksBank) {
            SectionTitle(stringResource(R.string.bank_in_the_bank))
            BankQuestions(s, date, account, bank, !busy) { bank = it }
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(reference, { reference = it }, stringResource(R.string.finance_reference), enabled = !busy,
                    help = stringResource(R.string.finance_reference_help))
                TextInput(note, { note = it }, stringResource(R.string.finance_note), kind = InputKind.Lines, enabled = !busy)
            }
        }
        // A transfer between the organisation's own accounts needs no receipt.
        if (type != FinanceEntry.TRANSFER) {
            SectionTitle(stringResource(R.string.finance_receipt))
            ReceiptPicker(start.receipt, receipt, !busy, onChange = { receipt = it },
                onRead = { found, text -> readFound = found to text },
                autoRead = startReceipt != null && start.id.isEmpty() && !autoReadDone, onAutoRead = { autoReadDone = true })
        }
        // Said before saving, so nobody is surprised that it does not count yet.
        StatusText(if (over > 0) stringResource(R.string.finance_will_wait_over, "${Money.shown(over)} ${from?.currency.orEmpty()}".trim())
            else if (lineMoves.isNotEmpty()) stringResource(R.string.finance_will_wait_moves)
            else stringResource(if (wouldWait) R.string.finance_will_wait else R.string.finance_will_count), isError = over > 0,
            Modifier.padding(horizontal = 4.dp))
        if (checked && problems().isNotEmpty()) {
            StatusText(pluralStringResource(R.plurals.finance_problems, problems().size, problems().size), isError = true, Modifier.padding(horizontal = 4.dp))
        }
        Button(onClick = {
            checked = true
            fieldErrors.clear()
            asked.forEach { field -> mv.mns.ngo.data.FieldInput.problem(field, answers[field.id])?.let { fieldErrors[field.id] = it } }
            if (problems().isEmpty()) {
                val c = newContact ?: chosenContact
                onSave(start.copy(
                    date = date, account = account,
                    toAccount = if (type == FinanceEntry.TRANSFER) toAccount else "",
                    toAmount = if (differentCurrency) Money.parse(toAmount) ?: 0 else 0,
                    contact = if (type == FinanceEntry.TRANSFER) "" else c?.id.orEmpty(),
                    contactName = if (type == FinanceEntry.TRANSFER) "" else c?.name ?: start.contactName.takeIf { contactId == start.contact }.orEmpty(),
                    reference = reference.trim(), note = note.trim(),
                    // Only what belongs to how it was paid is kept (a cheque has no maker in internet banking).
                    bankPaid = if (asksBank) bank.paid else start.bankPaid,
                    bankMadeBy = if (!asksBank) start.bankMadeBy else if (bank.paid == FinanceEntry.BANK_ONLINE) bank.madeBy else "",
                    bankApprovedBy = if (!asksBank) start.bankApprovedBy else if (bank.paid == FinanceEntry.BANK_ONLINE) bank.approvedBy else emptyList(),
                    bankSignedBy = if (!asksBank) start.bankSignedBy else if (bank.paid == FinanceEntry.BANK_CHEQUE) bank.signedBy else emptyList(),
                    lines = lines.mapIndexed { i, l ->
                        if (type == FinanceEntry.TRANSFER) EntryLine(parsed[i] ?: 0)
                        else EntryLine(parsed[i] ?: 0, l.kind, l.purpose.trim(), l.budget,
                            // Money in has no line; a one-line budget's line is filled in (also for entries changed later).
                            budgets.firstOrNull { it.id == l.budget }?.let { b -> if (l.budgetLine.isEmpty() || type == FinanceEntry.IN) lineFor(b, l.kind, type) else l.budgetLine }
                                ?: l.budgetLine, l.label.trim())
                    },
                    receipt = when (receipt) {
                        is ReceiptChange.New -> true
                        ReceiptChange.Removed -> false
                        null -> start.receipt
                    },
                    // Only the questions asked now; answers to retired questions stay as they were.
                    overBudget = over,
                    // Only moves for budgets and lines the payment still uses.
                    lineMoves = lineMoves.filter { m -> lines.any { it.budget == m.budget && it.budgetLine == m.to } },
                    values = start.values.filterKeys { id -> form.field(id)?.retired == true } +
                        asked.associate { it.id to mv.mns.ngo.data.FieldInput.stored(it, answers[it.id]) }.filterValues { it != null }.mapValues { it.value!! }
                ), newContact, receipt)
            } else if (fieldErrors.isNotEmpty()) {
                asked.firstOrNull { it.id in fieldErrors && it.id in fieldFocus }?.let { fieldFocus[it.id]?.request() }
            } else if (parsed.firstOrNull().let { it == null || it <= 0 }) firstAmount.request()
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.finance_save))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

private fun formTitle(type: String) = when (type) {
    FinanceEntry.IN -> R.string.finance_money_in
    FinanceEntry.TRANSFER -> R.string.finance_transfer
    FinanceEntry.REFUND -> R.string.finance_refund
    else -> R.string.finance_money_out
}

private fun accountLabel(type: String) = when (type) {
    FinanceEntry.OUT -> R.string.finance_paid_from
    FinanceEntry.TRANSFER -> R.string.finance_from_account
    else -> R.string.finance_received_into
}

private fun contactError(type: String) = when (type) {
    FinanceEntry.OUT -> R.string.finance_error_paid_to
    FinanceEntry.REFUND -> R.string.finance_error_refunded_by
    else -> R.string.finance_error_received_from
}

private fun contactLabel(type: String) = when (type) {
    FinanceEntry.OUT -> R.string.finance_paid_to
    FinanceEntry.REFUND -> R.string.finance_refunded_by
    else -> R.string.finance_received_from
}

/** Choosing the event or project a line was for (a budget, one named before, a new one typed, or none), or its label. */
@Composable
internal fun PurposePage(purposes: List<String>, budgets: List<Budget>, selected: String, onPick: (String) -> Unit, onCancel: () -> Unit,
                         title: String = stringResource(R.string.finance_purpose), searchLabel: String = stringResource(R.string.finance_purpose_search),
                         noneText: String = stringResource(R.string.finance_purpose_none)) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = budgets.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }.map { BUDGET + it.id to it.name } +
        purposes.filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }.map { it to it }
    Page(top = { FinanceHeading(title) }) {
        TextInput(query, { query = it }, searchLabel, kind = InputKind.Words,
            help = stringResource(R.string.finance_purpose_search_help))
        if (query.isNotBlank() && found.none { it.second.equals(query.trim(), ignoreCase = true) }) {
            Button(onClick = { onPick(query.trim()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.finance_purpose_use, query.trim()))
            }
        }
        if (found.isNotEmpty()) Section { RadioChoices(label = null, options = found, selected = selected, onSelect = onPick) }
        OutlinedButton(onClick = { onPick("") }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(noneText) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

private const val PICK_CONTACT = "contact"
private const val PICK_PURPOSE = "purpose-"
private const val PICK_LABEL = "label-"
/** A long list of choices for one of the organisation's own questions: PICK_FIELD + its id. */
private const val PICK_FIELD = "field-"
/** Covering a part's line from the budget's other lines: PICK_COVER + the part's index. */
private const val PICK_COVER = "cover-"
/** A budget among the choices of event or project. */
internal const val BUDGET = "@budget:"

/**
 * Covering a part bigger than its line has left from the budget's other lines, as professional
 * budgets do (a virement): how much from each line, from one or several, each saying what it can
 * spare. The first amounts are filled in from the lines with most to spare. The moves are made
 * only when the payment (or the request, by whoever approves it) is approved.
 */
@Composable
internal fun CoverPage(b: Budget, lineId: String, short: Long, spare: Map<String, Long>, onDone: (List<mv.mns.ngo.data.LineMove>) -> Unit,
                       onCancel: () -> Unit, help: Int = R.string.finance_cover_help) {
    val lineName = b.lines.firstOrNull { it.id == lineId }?.name.orEmpty()
    val givers = b.lines.filter { it.id != lineId }.sortedByDescending { spare[it.id] ?: 0 }
    var typed by remember {
        var need = short
        mutableStateOf(givers.associate { l ->
            val take = minOf(need, spare[l.id] ?: 0).coerceAtLeast(0); need -= take
            l.id to Money.typed(take)
        })
    }
    var checked by remember { mutableStateOf(false) }
    val values = typed.mapValues { (_, v) -> if (v.isBlank()) 0L else Money.parse(v) }
    val sum = values.values.sumOf { it ?: 0 }
    val ok = values.values.all { it != null } && sum == short && givers.all { (values[it.id] ?: 0) <= (spare[it.id] ?: 0) }
    Page(top = { FinanceHeading(stringResource(R.string.finance_cover_heading, Money.shown(short), lineName)) }) {
        Text(stringResource(help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                givers.forEach { l ->
                    TextInput(typed[l.id].orEmpty(), { v -> typed = typed + (l.id to v) },
                        stringResource(R.string.finance_cover_from, l.name, Money.shown(spare[l.id] ?: 0)), kind = InputKind.Number,
                        error = if (checked && ((values[l.id] ?: -1) < 0 || (values[l.id] ?: 0) > (spare[l.id] ?: 0))) stringResource(R.string.finance_error_amount) else null)
                }
            }
        }
        StatusText(stringResource(R.string.finance_cover_sum, Money.shown(sum), Money.shown(short)), isError = checked && !ok, Modifier.padding(horizontal = 4.dp))
        if (checked && !ok) StatusText(stringResource(R.string.finance_cover_error, Money.shown(short)), isError = true, Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            checked = true
            if (ok) onDone(givers.mapNotNull { l -> values[l.id]?.takeIf { it > 0 }?.let { mv.mns.ngo.data.LineMove(b.id, l.id, lineId, it) } })
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_cover_done)) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** The budget line a part of [kind] goes to on [budget] ([FinanceMath.lineOf], the same as the import and linking). */
private fun lineFor(budget: Budget, kind: String, type: String = FinanceEntry.OUT): String = FinanceMath.lineOf(budget, kind, type)
