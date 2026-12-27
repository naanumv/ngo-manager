package mv.mns.ngo.ui.finance

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.ApprovalRule
import mv.mns.ngo.data.BankHolder
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Money
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * Set up finance (finance.setup): the accounts, the kinds of income and spending, and when entries
 * need approval. Every way of working is a setting, so it fits any organisation and can change
 * later without touching what was recorded.
 */
@Composable
internal fun FinanceSetupArea(
    s: FinanceSettings,
    all: List<FinanceEntry>,
    busy: Boolean,
    notice: Notice?,
    /** Saves the set-up; the words say what changed, for the history. */
    onSave: (FinanceSettings, String) -> Unit,
    onBack: () -> Unit,
    /** Contacts and members, to choose the people in the bank roles from. */
    contacts: List<mv.mns.ngo.data.Contact> = emptyList(),
    members: List<mv.mns.ngo.data.Contact> = emptyList(),
    /** The meetings shared with everyone, to choose the decision behind a bank role from. */
    meetings: (@Composable () -> List<mv.mns.ngo.data.SharedMeeting>?)? = null,
    /** Still trying the app (real use not started): an account with entries can be removed with them. */
    trying: Boolean = false,
    /** Removes an account (the set-up without it) and the ids of its entries removed with it. */
    onRemoveAccount: ((FinanceSettings, FinanceAccount, List<String>) -> Unit)? = null
) {
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var questionFocus by rememberSaveable { mutableStateOf<String?>(null) }
    val done = { backFrom = part; part = null }

    part?.let { open ->
        BackHandler(enabled = !busy, onBack = done)
        when {
            open == NEW_ACCOUNT || open.startsWith(ACCOUNT) -> {
                val existing = s.accounts.firstOrNull { ACCOUNT + it.id == open }
                val its = existing?.let { a -> all.filter { it.account == a.id || it.toAccount == a.id } }.orEmpty()
                AccountEditPage(existing, s.accounts.filter { it.id != existing?.id }, used = its.isNotEmpty(),
                    busy, notice,
                    onSave = { a ->
                        onSave(s.copy(accounts = if (existing == null) s.accounts + a else s.accounts.map { if (it.id == a.id) a else it }), a.name)
                        backFrom = ACCOUNT + a.id; part = null
                    },
                    onCancel = done,
                    entries = its.size,
                    balance = existing?.let { mv.mns.ngo.data.FinanceMath.balance(it, all) } ?: 0L,
                    trying = trying,
                    onRemove = if (existing != null && onRemoveAccount != null && (its.isEmpty() || trying)) ({
                        onRemoveAccount(s.copy(accounts = s.accounts.filter { it.id != existing.id }), existing, its.map { it.id })
                        backFrom = NEW_ACCOUNT; part = null
                    }) else null)
            }
            open == BILLS -> BillRulePage(s, busy, notice, onSave = { over ->
                // The rule counts from the day it is set, so earlier payments are not asked for a bill.
                onSave(s.copy(billOver = over, billFrom = when {
                    over == 0L -> ""
                    s.billOver == 0L -> Conditions.today()
                    else -> s.billFrom
                }), "")
                done()
            }, onCancel = done)
            open == BANK -> BankRolesPage(s, busy, notice, questionFocus,
                onHolder = { id, role -> questionFocus = id; part = BANK_HOLDER + role + ":" + id.orEmpty() },
                onRule = { questionFocus = "rule"; part = BANK_RULE },
                onBack = done)
            open.startsWith(BANK_HOLDER) -> {
                val (role, id) = open.removePrefix(BANK_HOLDER).split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                val existing = s.bankHolders.firstOrNull { it.id == id }
                val back = { part = BANK }
                BackHandler(enabled = !busy, onBack = back)
                BankHolderPage(existing, role, s, contacts, members, busy,
                    onSave = { h ->
                        onSave(s.copy(bankHolders = if (existing == null) s.bankHolders + h else s.bankHolders.map { if (it.id == h.id) h else it }), "")
                        questionFocus = h.id; part = BANK
                    },
                    onRemove = existing?.let { e -> { onSave(s.copy(bankHolders = s.bankHolders.filter { it.id != e.id }), ""); questionFocus = null; part = BANK } },
                    onCancel = back, meetings = meetings)
            }
            open == BANK_RULE -> {
                BackHandler(enabled = !busy) { part = BANK }
                BankRulePage(s, busy, onSave = { rule -> onSave(s.copy(bankRule = rule), ""); part = BANK }, onCancel = { part = BANK })
            }
            open == INCOME || open == SPENDING -> KindsPage(open == INCOME, s, busy,
                onSave = { after -> onSave(after, ""); done() }, onCancel = done)
            open == QUESTIONS -> FinanceQuestionsPage(s, busy, notice, focusField = questionFocus,
                onField = { field -> part = FIELD + (field?.id ?: "") },
                onMove = { field, by -> questionFocus = field.id; onSave(s.copy(questions = s.questions.move(field.id, by)), "") },
                onBack = done)
            open.startsWith(FIELD) -> {
                val existing = s.questions.field(open.removePrefix(FIELD))
                val back = { questionFocus = existing?.id; part = QUESTIONS }
                BackHandler(enabled = !busy, onBack = back)
                mv.mns.ngo.ui.members.FieldEditScreen(
                    form = s.questions, existing = existing, canMoveAnswers = false, busy = busy, notice = notice,
                    onSave = { field ->
                        onSave(s.copy(questions = s.questions.withField(field)), "")
                        questionFocus = field.id.takeIf { !field.retired }
                        part = QUESTIONS
                    },
                    onCancel = back,
                    forMembers = false,
                    requiredHelp = R.string.finance_question_required_help,
                    fixed = financeConditions(s))
            }
            else -> ApprovalPage(open, if (open == REQUESTS) s.approveRequest else s.ruleFor(open), busy,
                onSave = { rule ->
                    onSave(when (open) {
                        FinanceEntry.OUT -> s.copy(approveOut = rule)
                        FinanceEntry.TRANSFER -> s.copy(approveTransfer = rule)
                        REQUESTS -> s.copy(approveRequest = rule)
                        else -> s.copy(approveIn = rule)
                    }, "")
                    done()
                }, onCancel = done)
        }
        return
    }

    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Heading("h-accounts", stringResource(R.string.finance_setup_accounts)))
        s.accounts.forEach { a -> add(ClassicRow.Item(ACCOUNT + a.id, a.name, accountWords(a).removePrefix(a.name).removePrefix(", "), openLabel) { part = ACCOUNT + a.id }) }
        add(ClassicRow.Action(NEW_ACCOUNT, stringResource(R.string.finance_account_add), if (s.accounts.isEmpty()) ClassicRow.FILLED else ClassicRow.OUTLINED,
            enabled = !busy) { part = NEW_ACCOUNT })
        add(ClassicRow.Heading("h-kinds", stringResource(R.string.finance_setup_kinds)))
        add(ClassicRow.Item(INCOME, stringResource(R.string.finance_kinds_income), s.offeredIncomeKinds.map { kindName(it) }.joinToString(", "), openLabel) { part = INCOME })
        add(ClassicRow.Item(SPENDING, stringResource(R.string.finance_kinds_spending), s.offeredSpendingKinds.map { kindName(it) }.joinToString(", "), openLabel) { part = SPENDING })
        // The organisation's own questions on money in and out, built like the member and activity forms.
        add(ClassicRow.Item(QUESTIONS, stringResource(R.string.finance_questions), s.questions.inUse.map { it.label }.joinToString(", ")
            .ifBlank { stringResource(R.string.finance_questions_none) }, openLabel) { part = QUESTIONS })
        add(ClassicRow.Heading("h-budgets", stringResource(R.string.finance_setup_budgets)))
        add(ClassicRow.Toggle("budget-required", stringResource(R.string.finance_budget_required), stringResource(R.string.finance_budget_required_help),
            s.budgetRequired, !busy) { onSave(s.copy(budgetRequired = it), "") })
        // From which year: earlier years keep event names next to the budgets their decisions passed.
        if (s.budgetRequired) {
            val thisYear = Conditions.today().take(4).toInt()
            add(ClassicRow.Choice("budget-from", stringResource(R.string.finance_budget_from_year),
                listOf("" to stringResource(R.string.finance_budget_from_any)) + (thisYear + 1 downTo thisYear - 5).map { it.toString() to it.toString() },
                s.budgetFrom) { onSave(s.copy(budgetFrom = it), "") })
        }
        add(ClassicRow.Heading("h-approval", stringResource(R.string.finance_setup_approval)))
        approvalItems.forEach { (type, title) ->
            add(ClassicRow.Item(type, stringResource(title), ruleWords(s.ruleFor(type)), openLabel) { part = type })
        }
        // Requests sit with the other approvals, offered only while a way of asking for money is on.
        if (s.asking) add(ClassicRow.Item(REQUESTS, stringResource(R.string.finance_requests), ruleWords(s.approveRequest), openLabel) { part = REQUESTS })
        add(ClassicRow.Toggle("not-own", stringResource(R.string.finance_not_own_setting), stringResource(R.string.finance_not_own_setting_help),
            s.notOwn, !busy) { onSave(s.copy(notOwn = it), "") })
        add(ClassicRow.Line("approvers", stringResource(R.string.finance_approvers_help)))
        // The ways of asking for money: each organisation turns on those it uses, and can change later.
        add(ClassicRow.Heading("h-asking", stringResource(R.string.finance_setup_asking)))
        add(ClassicRow.Line("asking-help", stringResource(R.string.finance_setup_asking_help)))
        add(ClassicRow.Toggle("requests-on", stringResource(R.string.finance_setup_pay_on), stringResource(R.string.finance_request_pay_help),
            s.requestsOn, !busy) { onSave(s.copy(requestsOn = it), "") })
        add(ClassicRow.Toggle("advances-on", stringResource(R.string.finance_setup_advance_on), stringResource(R.string.finance_request_advance_help),
            s.advancesOn, !busy) { onSave(s.copy(advancesOn = it), "") })
        add(ClassicRow.Toggle("claims-on", stringResource(R.string.finance_setup_claim_on), stringResource(R.string.finance_request_claim_help),
            s.claimsOn, !busy) { onSave(s.copy(claimsOn = it), "") })
        // Bills and papers (owner, 2026-11-14): payments above an amount need a bill or invoice; never blocking.
        add(ClassicRow.Heading("h-bills", stringResource(R.string.finance_papers)))
        add(ClassicRow.Item(BILLS, stringResource(R.string.finance_bill_rule),
            if (s.billOver == 0L) stringResource(R.string.finance_bill_rule_none)
            else stringResource(R.string.finance_bill_rule_above, Money.shown(s.billOver), Dates.shown(s.billFrom)), openLabel) { part = BILLS })
        // Who does what in the bank: an optional part, off by default, for organisations that keep it.
        add(ClassicRow.Heading("h-bank", stringResource(R.string.bank_roles)))
        add(ClassicRow.Toggle("bank-on", stringResource(R.string.bank_roles_on), stringResource(R.string.bank_roles_on_help),
            s.bankRolesOn, !busy) { onSave(s.copy(bankRolesOn = it), "") })
        if (s.bankRolesOn) add(ClassicRow.Item(BANK, stringResource(R.string.bank_roles),
            BankHolder.ROLES.map { r -> "${bankRoleName(r)}: ${s.bankHolders.count { it.role == r && it.holds(Conditions.today(), it.account) }}" }.joinToString(", "),
            openLabel) { questionFocus = null; part = BANK })
        // Importing past entries is offered only when turned on, as for members and activities.
        add(ClassicRow.Heading("h-import", stringResource(R.string.finance_import)))
        add(ClassicRow.Toggle("import-on", stringResource(R.string.finance_import_on), stringResource(R.string.finance_import_on_help),
            s.importOn, !busy) { onSave(s.copy(importOn = it), "") })
        if (s.importOn) add(ClassicRow.Choice("undo-days", stringResource(R.string.finance_undo_days),
            mv.mns.ngo.data.FinanceImports.UNDO_CHOICES.map { d -> d.toString() to when (d) {
                0 -> stringResource(R.string.finance_undo_never)
                7 -> stringResource(R.string.finance_undo_week)
                30 -> stringResource(R.string.finance_undo_month)
                else -> pluralStringResource(R.plurals.finance_undo_days_n, d, d)
            } }, s.undoDays.toString()) { onSave(s.copy(undoDays = it.toInt()), "") })
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.finance_setup)) }, rows = rows, focusId = backFrom)
}

/** "Not needed", "Needed from 1,000.00", "Needed, by 2 people". */
@Composable
private fun ruleWords(r: ApprovalRule): String = if (!r.on) stringResource(R.string.finance_approval_off) else listOfNotNull(
    if (r.from > 0) stringResource(R.string.finance_approval_from, Money.shown(r.from)) else stringResource(R.string.finance_approval_always),
    if (r.needed > 1) stringResource(R.string.finance_approval_people, r.needed) else null
).joinToString(", ")

/** Adding or changing an account: what it is, how much it started with and from when, and what the bank holds. */
@Composable
private fun AccountEditPage(
    existing: FinanceAccount?,
    others: List<FinanceAccount>,
    used: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (FinanceAccount) -> Unit,
    onCancel: () -> Unit,
    /** How many entries use it, and its balance: an account with money in it is closed only once that is moved out. */
    entries: Int = 0,
    balance: Long = 0,
    trying: Boolean = false,
    /** Offered when it has no entries, or while trying the app (then its entries go with it). */
    onRemove: (() -> Unit)? = null
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var removing by remember { mutableStateOf(false) }
    var cash by rememberSaveable { mutableStateOf(existing?.cash ?: false) }
    var bank by rememberSaveable { mutableStateOf(existing?.bank.orEmpty()) }
    var number by rememberSaveable { mutableStateOf(existing?.number.orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: Currencies.first(others)) }
    var opening by rememberSaveable { mutableStateOf(existing?.opening?.let { Money.typed(it) }.orEmpty()) }
    var openingDate by rememberSaveable { mutableStateOf(existing?.openingDate ?: Conditions.today()) }
    var held by rememberSaveable { mutableStateOf(existing?.held?.let { Money.typed(it) }.orEmpty()) }
    var closed by rememberSaveable { mutableStateOf(existing?.closed ?: false) }
    var checked by remember { mutableStateOf(false) }
    val nameError = when {
        name.isBlank() -> R.string.finance_error_account_name
        others.any { it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.finance_error_account_exists
        else -> null
    }
    val openingValue = if (opening.isBlank()) 0L else Money.parse(opening)
    val heldValue = if (held.isBlank()) 0L else Money.parse(held)
    Page(top = { FinanceHeading(existing?.name ?: stringResource(R.string.finance_account_add)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.finance_account_name), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.finance_account_name_help), error = if (checked) nameError?.let { stringResource(it) } else null)
            }
            CheckRow(stringResource(R.string.finance_account_cash), stringResource(R.string.finance_account_cash_help), cash, !busy) { cash = it }
            if (!cash) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(bank, { bank = it }, stringResource(R.string.finance_account_bank), kind = InputKind.Words, enabled = !busy)
                    TextInput(number, { number = it }, stringResource(R.string.finance_account_number), enabled = !busy)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.finance_account_currency), Currencies.choices(others, currency), currency, !busy) { currency = it }
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(opening, { opening = it }, stringResource(R.string.finance_account_opening), kind = InputKind.Number, enabled = !busy,
                    help = stringResource(R.string.finance_account_opening_help),
                    error = if (checked && openingValue == null) stringResource(R.string.finance_error_amount) else null)
            }
            DateChoice(stringResource(R.string.finance_account_opening_date), openingDate.ifEmpty { null }, enabled = !busy) { picked -> picked?.let { openingDate = it } }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(held, { held = it }, stringResource(R.string.finance_account_held), kind = InputKind.Number, enabled = !busy,
                    help = stringResource(R.string.finance_account_held_help),
                    error = if (checked && heldValue == null) stringResource(R.string.finance_error_amount) else null)
            }
        }
        // Closing keeps its history in past reports; its money is moved out first, as a bank closes an account at 0.
        val stillHolds = existing != null && closed && !existing.closed && balance != 0L
        if (existing != null) {
            Section { CheckRow(stringResource(R.string.finance_account_closed_check), stringResource(R.string.finance_account_closed_help), closed, !busy) { closed = it } }
            if (stillHolds) StatusText(stringResource(R.string.finance_account_close_move_first, "${Money.shown(balance)} $currency".trim()), isError = true,
                Modifier.padding(horizontal = 4.dp))
        }
        if (used) StatusText(stringResource(R.string.finance_account_used), isError = false, Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            checked = true
            if (nameError == null && openingValue != null && heldValue != null && !stillHolds) {
                onSave(FinanceAccount(existing?.id ?: FinanceAccount.newId(), name.trim(), cash, if (cash) "" else bank.trim(), if (cash) "" else number.trim(),
                    currency, openingValue, openingDate, heldValue, closed))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
        if (existing != null) {
            SectionTitle(stringResource(R.string.finance_account_remove_heading))
            // What removing means here, said before the button: no entries; with its entries while trying; else close it.
            Text(when {
                entries == 0 -> stringResource(R.string.finance_account_remove_empty)
                trying -> pluralStringResource(R.plurals.finance_account_remove_trying, entries, entries)
                else -> pluralStringResource(R.plurals.finance_account_remove_close, entries, entries)
            }, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            if (onRemove != null) {
                if (!removing) {
                    OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (entries == 0) stringResource(R.string.finance_account_remove, existing.name)
                            else pluralStringResource(R.plurals.finance_account_remove_with, entries, existing.name, entries))
                    }
                } else {
                    StatusText(stringResource(R.string.finance_account_remove_sure, existing.name), isError = true, Modifier.padding(horizontal = 4.dp))
                    Button(onClick = { removing = false; onRemove() }, enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_account_remove_yes)) }
                    OutlinedButton(onClick = { removing = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.finance_account_remove_keep))
                    }
                }
            }
        }
    }
}

/** The kinds of income or spending: ready-made ones turned on or off, and the organisation's own, one per line. */
@Composable
private fun KindsPage(income: Boolean, s: FinanceSettings, busy: Boolean, onSave: (FinanceSettings) -> Unit, onCancel: () -> Unit) {
    val ready = if (income) FinanceSettings.READY_INCOME else FinanceSettings.READY_SPENDING
    var offered by remember { mutableStateOf(ready.filter { it !in s.hiddenKinds }.toSet()) }
    var own by rememberSaveable { mutableStateOf((if (income) s.incomeKinds else s.spendingKinds).joinToString("\n")) }
    Page(top = { FinanceHeading(stringResource(if (income) R.string.finance_kinds_income else R.string.finance_kinds_spending)) }) {
        Section {
            MultiDropDownChoice(stringResource(R.string.finance_kinds_ready), ready.map { it to kindName(it) }, offered, !busy) { offered = it }
            Column(Modifier.padding(16.dp)) {
                TextInput(own, { own = it }, stringResource(R.string.finance_kinds_own), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.finance_kinds_own_help))
            }
        }
        Button(onClick = {
            val mine = own.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            val hidden = s.hiddenKinds.filter { it !in ready } + ready.filter { it !in offered }
            onSave(if (income) s.copy(incomeKinds = mine, hiddenKinds = hidden) else s.copy(spendingKinds = mine, hiddenKinds = hidden))
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * The organisation's own questions on money in and money out (a project code, a receipt number
 * from the shop, "paid by cheque?"...): every kind of answer and condition, as on the member and
 * activity forms. Retired questions keep their answers.
 */
@Composable
private fun FinanceQuestionsPage(s: FinanceSettings, busy: Boolean, notice: Notice?, focusField: String?,
                                 onField: (mv.mns.ngo.data.FormField?) -> Unit, onMove: (mv.mns.ngo.data.FormField, Int) -> Unit, onBack: () -> Unit) {
    BackHandler(enabled = !busy, onBack = onBack)
    Page(top = { FinanceHeading(stringResource(R.string.finance_questions)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        Text(stringResource(R.string.finance_questions_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (s.questions.inUse.isNotEmpty()) mv.mns.ngo.ui.members.FieldRows(s.questions, busy, focusField, onField, onMove, forMembers = false,
            fixed = financeConditions(s))
        Button(onClick = { onField(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.activity_add_question))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_back)) }
    }
}

/**
 * What a question on money in and out can depend on besides the other questions: whether the entry
 * is money in or money out, and its kind (both kinds of money, each said with which it is).
 */
@Composable
private fun financeConditions(s: FinanceSettings): List<mv.mns.ngo.data.FixedCondition> = listOf(
    mv.mns.ngo.data.FixedCondition(FinanceEntry.ASK_TYPE, stringResource(R.string.finance_condition_type), listOf(
        FinanceEntry.IN to stringResource(R.string.finance_money_in), FinanceEntry.OUT to stringResource(R.string.finance_money_out))),
    mv.mns.ngo.data.FixedCondition(FinanceEntry.ASK_KIND, stringResource(R.string.finance_condition_kind),
        s.offeredIncomeKinds.map { it to stringResource(R.string.finance_condition_kind_in, kindName(it)) } +
            s.offeredSpendingKinds.map { it to stringResource(R.string.finance_condition_kind_out, kindName(it)) })
)

/** When money out, money in or transfers need approval: always, from an amount, and by how many people. */
@Composable
private fun ApprovalPage(type: String, start: ApprovalRule, busy: Boolean, onSave: (ApprovalRule) -> Unit, onCancel: () -> Unit) {
    var on by rememberSaveable { mutableStateOf(start.on) }
    var from by rememberSaveable { mutableStateOf(Money.typed(start.from)) }
    var needed by rememberSaveable { mutableStateOf(start.needed.coerceAtLeast(1)) }
    val fromValue = if (from.isBlank()) 0L else Money.parse(from)
    Page(top = { FinanceHeading(stringResource(R.string.finance_approval_of, stringResource(when (type) {
        FinanceEntry.OUT -> R.string.finance_money_out
        FinanceEntry.TRANSFER -> R.string.finance_transfers
        REQUESTS -> R.string.finance_requests
        else -> R.string.finance_money_in
    }))) }) {
        // One line saying what this covers, and that it is the organisation's own approval, not the bank's.
        Text(stringResource(when (type) {
            FinanceEntry.OUT -> R.string.finance_approval_about_out
            FinanceEntry.TRANSFER -> R.string.finance_approval_about_transfer
            REQUESTS -> R.string.finance_approval_about_requests
            else -> R.string.finance_approval_about_in
        }), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            CheckRow(stringResource(R.string.finance_approval_needed), stringResource(R.string.finance_approval_needed_help), on, !busy) { on = it }
            if (on) {
                Column(Modifier.padding(16.dp)) {
                    TextInput(from, { from = it }, stringResource(R.string.finance_approval_from_label), kind = InputKind.Number, enabled = !busy,
                        help = stringResource(R.string.finance_approval_from_help),
                        error = if (fromValue == null) stringResource(R.string.finance_error_amount) else null)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.finance_approval_how_many), (1..3).map { it.toString() to it.toString() }, needed.toString(), !busy) {
                    needed = it.toInt()
                }
            }
        }
        StatusText(stringResource(R.string.finance_approvers_help), isError = false, Modifier.padding(horizontal = 4.dp))
        Button(onClick = { if (fromValue != null) onSave(ApprovalRule(on, if (on) fromValue else 0, needed)) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/**
 * The currencies an account can be kept in: every currency the phone knows, not a fixed list (independent review,
 * 2026-11-17: the app is for organisations anywhere). Those already used, and the phone's own, come first.
 */
internal object Currencies {
    /** For a new account: the currency of the organisation's other accounts, else the phone's country's, else US dollars. */
    fun first(others: List<FinanceAccount>): String = others.firstOrNull { !it.closed }?.currency
        ?: runCatching { java.util.Currency.getInstance(java.util.Locale.getDefault()).currencyCode }.getOrNull()
        ?: "USD"

    /** "MVR, Maldivian Rufiyaa": the ones in use and the phone's first, then all by code. */
    fun choices(others: List<FinanceAccount>, current: String): List<Pair<String, String>> {
        val all = java.util.Currency.getAvailableCurrencies().map { it.currencyCode }.sorted()
        val near = (listOf(current) + others.map { it.currency } + listOf(first(emptyList()))).filter { it.isNotBlank() }
        return (near + all).distinct().map { code -> code to words(code) }
    }

    private fun words(code: String): String = runCatching {
        val name = java.util.Currency.getInstance(code).getDisplayName(java.util.Locale.getDefault())
        if (name.isBlank() || name == code) code else "$code, $name"
    }.getOrDefault(code)
}
private const val ACCOUNT = "account-"
private const val NEW_ACCOUNT = "new-account"
private const val INCOME = "income"
private const val SPENDING = "spending"
private const val REQUESTS = "requests"
private const val QUESTIONS = "questions"
private const val BANK = "bank"
private const val BILLS = "bills"
private const val BANK_HOLDER = "bank-holder:"
private const val BANK_RULE = "bank-rule"
/** A question being changed: FIELD + its id, or FIELD alone for a new one. */
private const val FIELD = "field:"

/** The approval items on Set up finance, each named so it is clear what it covers. */
private val approvalItems = listOf(
    FinanceEntry.OUT to R.string.finance_approval_item_out,
    FinanceEntry.IN to R.string.finance_approval_item_in,
    FinanceEntry.TRANSFER to R.string.finance_approval_item_transfer
)

/**
 * Importing entries kept before the app (an old cash book) from an Excel or CSV file or pasted
 * rows, step by step like the members import: prepare the table, add it, check, then import.
 * Nothing is saved before the check. An "Opening balance" line can become the account's start.
 */
@Composable
internal fun FinanceImportPage(
    s: FinanceSettings,
    actorEmail: String,
    actorName: String,
    busy: Boolean,
    notice: Notice?,
    /** Whether this person may change the account's start (Set up finance); else the file's opening balance is only said. */
    canSetStart: Boolean,
    /** What is already in the books, so rows already there, budgets and contacts are recognised. */
    all: List<FinanceEntry>,
    budgets: List<mv.mns.ngo.data.Budget>,
    contacts: List<mv.mns.ngo.data.Contact>,
    /** Members of the register (for those who may see the list): a name one member has is linked to them. */
    members: List<mv.mns.ngo.data.Contact> = emptyList(),
    /** Whether this person may move money between budget lines (a line the import takes over can be covered here). */
    canBudget: Boolean = false,
    /** The rows, the account's start from the file, and the moves between lines chosen here: (budget id, move). */
    onImport: (List<mv.mns.ngo.data.FinanceImport.Row>, FinanceAccount?, List<Pair<String, mv.mns.ngo.data.BudgetMove>>, mv.mns.ngo.data.AuditPack.Read?) -> Unit,
    onBack: () -> Unit,
    /**
     * The budget form, opened from "Make it a budget" with the name and dates filled in, then back to this page (null:
     * this person may not make budgets). Saved, the rows naming it link to it when checked again.
     */
    budgetForm: (@Composable (mv.mns.ngo.data.Budget, () -> Unit) -> Unit)? = null,
    /** "What to import" (entries or budgets), at the top of the page, for those who may import both. */
    chooser: @Composable () -> Unit = {},
    /** Whether new contacts who are people are kept in People too (asked here, before importing). */
    keepsPeople: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var account by rememberSaveable { mutableStateOf(s.openAccounts.firstOrNull()?.id.orEmpty()) }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    // An audit pack chosen as the file: each account's entries, read for the account chosen, and its receipts and papers.
    var pack by remember { mutableStateOf<mv.mns.ngo.data.AuditPack.Read?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    // A problem row being fixed in the app (its line number), and the row to put focus on after.
    var fixing by remember { mutableStateOf<Int?>(null) }
    var focusLine by remember { mutableStateOf<Int?>(null) }
    var useOpening by rememberSaveable { mutableStateOf(true) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            pack = mv.mns.ngo.data.AuditPack.read(bytes)
            fileTable = if (pack != null) null
                else if (mv.mns.ngo.data.Xlsx.isXlsx(bytes)) mv.mns.ngo.data.Xlsx.read(bytes) else mv.mns.ngo.data.Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            table = null
            status = if (pack != null) null else R.string.import_file_chosen
        }.onFailure { fileTable = null; pack = null; fileName = null; status = R.string.import_file_unreadable }
    }
    val a = s.account(account)
    // From a pack: the chosen account's file, so changing the account above reads that account's entries.
    val chosenFile = pack?.let { p -> a?.let { p.fileFor(it) } } ?: fileTable
    // Rows paid in cash ("Mode: Cash") go to the cash account, when there is one other than the chosen account.
    val cash = s.openAccounts.firstOrNull { it.cash && it.id != account }?.id
    // Old categories with the name of one of the organisation's kinds are that kind; others are matched below.
    val kinds = (s.offeredIncomeKinds + s.offeredSpendingKinds).distinct()
    // Ready-made kinds by their words in every language the app offers, so a file made in another language reads the same.
    val kindNames = kinds.associateBy { kindName(it).lowercase() } +
        kinds.flatMap { k -> READY_FINANCE_KINDS[k]?.let { id -> mv.mns.ngo.ui.inEveryLanguage(id).map { it.lowercase() to k } }.orEmpty() }
    var matched by remember { mutableStateOf(mapOf<String, String>()) }
    // Columns the import does not know, matched by the person to what they hold ("" leaves one out).
    var columnsMatched by remember { mutableStateOf(mapOf<String, String>()) }
    // Shared names answered: who each one is (never guessed), before importing.
    var who by remember { mutableStateOf(mapOf<Int, String>()) }
    // Payments whose budget line is not clear from the kind: the line chosen for each (never guessed).
    var lineIs by remember { mutableStateOf(mapOf<Int, String>()) }
    // Lines the import takes over, covered from another line of the same budget: "budget/line" -> the line it comes from.
    var coverFrom by remember { mutableStateOf(mapOf<String, String>()) }
    // A budget being made from a name in the Budget column, and the names kept as event names.
    var making by remember { mutableStateOf<mv.mns.ngo.data.Budget?>(null) }
    var keptAsNames by remember { mutableStateOf(setOf<String>()) }
    // Names that are an existing budget written differently: the name (lower case) -> that budget.
    var budgetIs by remember { mutableStateOf(mapOf<String, String>()) }
    // New contacts ticked or unticked as people on their own page (name in lower case -> a person), over the first guess.
    var personIs by remember { mutableStateOf(mapOf<String, Boolean>()) }
    var choosingPeople by remember { mutableStateOf(false) }
    // Rows maybe already in the books (another remark) ticked to import all the same.
    var includeMaybe by remember { mutableStateOf(setOf<Int>()) }
    var backFromPeople by remember { mutableStateOf(0) }
    fun checked(with: Map<String, String>, cols: Map<String, String>) = table?.let {
        mv.mns.ngo.data.FinanceImport.check(it, account, mv.mns.ngo.data.Actor("", actorEmail), actorName,
            cashAccount = cash, existing = all, budgets = budgets, contacts = contacts, questions = s.questions, kindNames = kindNames, matched = with,
            members = members, accounts = s.accounts, columns = cols, whoIs = who, lineIs = lineIs, budgetRequired = s.budgetRequired, budgetFrom = s.budgetFrom, budgetIs = budgetIs,
            keptAsNames = keptAsNames.map { it.lowercase() }.toSet(), includeMaybe = includeMaybe, approvedAtOnce = canSetStart)
    }
    val check = checked(matched, columnsMatched)
    making?.let { prefill ->
        if (budgetForm != null) {
            BackHandler { making = null }
            budgetForm(prefill) { making = null }
            return
        }
    }
    val newContacts = if (keepsPeople) check?.let { mv.mns.ngo.data.FinanceImport.newContacts(it.ready, contacts) }.orEmpty() else emptyList()
    fun isPerson(n: mv.mns.ngo.data.FinanceImport.NewContact) = personIs[n.name.lowercase()] ?: n.startsAsPerson
    if (choosingPeople) {
        val done: () -> Unit = { choosingPeople = false; backFromPeople += 1 }
        BackHandler(onBack = done)
        NewPeoplePage(newContacts.map { it.name to isPerson(it) }, onTick = { name, on -> personIs = personIs + (name.lowercase() to on) }, onDone = done)
        return
    }
    // Every old category that matches no kind by name, and every unknown column, still listed once matched.
    val unmatched = checked(emptyMap(), columnsMatched)?.newCategories.orEmpty()
    val unknownColumns = checked(matched, emptyMap())?.unknownColumns.orEmpty()
    // The columns it reads, shown and copied: the usual ones, then the organisation's own questions.
    val columns = mv.mns.ngo.data.FinanceImport.COLUMN_NAMES + s.questions.inUse.map { it.label }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    // Fixing one problem row: the row as a small form; saved, it goes back in the table, which is checked again.
    val fixingRow = fixing
    val t = table
    if (fixingRow != null && t != null && check != null) {
        val headerAt = check.headerAt
        val rowAt = fixingRow - 1
        val rowProblems = check.problems.filter { it.line == fixingRow }
        // A problem about a column the file does not have (no Budget or Contact column): the column is added, so it can be answered here.
        val header0 = t.getOrNull(headerAt).orEmpty()
        val added = rowProblems.mapNotNull { it.args.firstOrNull() }.filter { name -> header0.none { it.trim().equals(name, ignoreCase = true) } }.distinct()
        val header = header0 + added
        // "Which budget?": that year's budgets to choose from.
        val budgetYear = rowProblems.firstOrNull { it.message == R.string.finance_import_problem_budget }?.args?.getOrNull(1)
        mv.mns.ngo.ui.members.RowFixPage(
            line = fixingRow,
            header = header,
            cells = t.getOrNull(rowAt).orEmpty().let { it + List((header0.size - it.size).coerceAtLeast(0)) { "" } } + added.map { "" },
            problems = rowProblems,
            inputFor = { i ->
                val year = budgetYear
                if (year != null && rowProblems.any { p -> p.message == R.string.finance_import_problem_budget && header.getOrNull(i).equals(p.args.firstOrNull(), ignoreCase = true) })
                    mv.mns.ngo.ui.members.FixInput.Choice(budgets.filter { it.year == year }.map { it.name })
                else mv.mns.ngo.ui.members.FixInput.Text
            },
            onSave = { cells ->
                // Added columns go into the whole table (empty for the other rows), so it is read the same way again.
                table = t.mapIndexed { i, row ->
                    when (i) {
                        rowAt -> cells
                        headerAt -> header
                        else -> if (added.isEmpty()) row else row + List((header0.size - row.size).coerceAtLeast(0)) { "" } + added.map { "" }
                    }
                }
                // Focus goes to the next row still to fix.
                focusLine = check.problems.map { it.line }.distinct().firstOrNull { it > fixingRow }
                fixing = null
            },
            onCancel = { focusLine = fixingRow; fixing = null },
            dateColumns = header.indices.filter { header[it].trim().lowercase() in listOf("date", "day") }.toSet())
        return
    }
    Page(top = { FinanceHeading(stringResource(R.string.finance_import)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        chooser()
        Text(stringResource(R.string.finance_import_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.import_prepare_heading))
        Text(stringResource(R.string.finance_import_columns), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Text(stringResource(R.string.import_your_columns, columns.joinToString(", ")), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Text(stringResource(R.string.finance_import_rows), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Text(stringResource(R.string.finance_import_pack_hint), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        OutlinedButton(onClick = {
            clipboard.setText(androidx.compose.ui.text.AnnotatedString(mv.mns.ngo.data.Table.line(columns)))
            status = R.string.import_columns_copied
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_copy_columns)) }
        mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.finance(), "Cash book", stringResource(R.string.import_what_entries))

        SectionTitle(stringResource(R.string.import_add_heading))
        Section {
            DropDownChoice(stringResource(R.string.finance_account_open_label), s.openAccounts.map { it.id to it.name }, account, !busy) { account = it; table = null }
        }
        if (fileName == null) {
            Button(onClick = { chooseFile.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream", "application/zip",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_choose_file)) }
            TextInput(pasted, { pasted = it; table = null }, stringResource(R.string.import_paste), kind = InputKind.Lines,
                help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            Text(stringResource(R.string.import_file_name, fileName.orEmpty()), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            TextButton(onClick = { fileName = null; fileTable = null; pack = null; table = null; status = null }, enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.import_remove_file)) }
        }
        status?.let { StatusText(stringResource(it), isError = it == R.string.import_file_unreadable, paragraph) }
        pack?.let { p ->
            val names = p.files.keys.joinToString(", ")
            if (chosenFile == null) StatusText(stringResource(R.string.finance_import_pack_no_account, a?.name.orEmpty(), names), isError = true, paragraph)
            else StatusText(stringResource(R.string.finance_import_pack_chosen, names), isError = false, paragraph)
        }
        Button(onClick = { status = null; table = chosenFile ?: mv.mns.ngo.data.Table.parse(pasted) },
            enabled = !busy && (chosenFile != null || (pack == null && pasted.isNotBlank())),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_check)) }

        check?.let { c ->
            SectionTitle(stringResource(R.string.import_check_heading))
            // Columns it does not know: each matched to what it holds, or left out (never guessed).
            if (unknownColumns.isNotEmpty()) {
                Text(stringResource(R.string.finance_import_unknown_columns), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val targets = mv.mns.ngo.data.FinanceImport.COLUMN_NAMES + s.questions.inUse.map { it.label }
                        unknownColumns.forEach { name ->
                            val key = name.lowercase()
                            DropDownChoice(stringResource(R.string.finance_import_column_is, name),
                                listOf("" to stringResource(R.string.finance_import_column_leave)) + targets.map { it to it },
                                columnsMatched[key] ?: "", !busy) { chosen -> columnsMatched = columnsMatched + (key to chosen) }
                        }
                    }
                }
            }
            if (c.missing.isNotEmpty()) {
                StatusText(stringResource(R.string.finance_import_missing, c.missing.joinToString(", ")), isError = true, paragraph)
            } else {
                val cur = a?.currency.orEmpty()
                val (inTotal, outTotal) = mv.mns.ngo.data.FinanceImport.totals(c.ready, account)
                StatusText(stringResource(R.string.finance_import_ready, c.ready.size, "${Money.shown(inTotal)} $cur".trim(), "${Money.shown(outTotal)} $cur".trim()),
                    isError = false, paragraph)
                // Only those who set up finance bring entries straight into the books; anyone else's wait for approval.
                if (!canSetStart) StatusText(stringResource(R.string.finance_import_waits), isError = false, paragraph)
                // From an audit pack: the receipts and papers that go back on these payments.
                pack?.filesFor(c.ready.map { it.group.trim() }.toSet())?.takeIf { it > 0 }?.let { n ->
                    StatusText(pluralStringResource(R.plurals.finance_import_pack_files, n, n), isError = false, paragraph)
                }
                // Names in the Budget column that are no budget yet: made a budget here, or kept as event names.
                val notBudgets = c.notBudgets.filterKeys { it !in keptAsNames }
                if (notBudgets.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.finance_import_not_budgets))
                    Text(stringResource(if (budgetForm != null) R.string.finance_import_not_budgets_intro else R.string.finance_import_not_budgets_view),
                        style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                    // Payments that must belong to a budget wait for theirs to be made; said so they are not missed.
                    if (c.waitingForBudget.isNotEmpty()) StatusText(pluralStringResource(R.plurals.finance_import_waiting_budget,
                        c.waitingForBudget.size, c.waitingForBudget.size), isError = true, paragraph)
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            notBudgets.forEach { (name, days) ->
                                val years = days.map { it.take(4) }.distinct().sorted().joinToString(", ")
                                Text(pluralStringResource(R.plurals.finance_import_not_budget_rows, days.size, name, days.size, years),
                                    style = MaterialTheme.typography.bodyLarge)
                                if (budgetForm != null) {
                                    OutlinedButton(onClick = {
                                        making = mv.mns.ngo.data.Budget(mv.mns.ngo.data.Budget.newId(), name, from = days.min(), to = days.max())
                                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                        Text(stringResource(R.string.finance_make_budget_named, name))
                                    }
                                    TextButton(onClick = { keptAsNames = keptAsNames + name }, enabled = !busy,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                        Text(stringResource(R.string.finance_keep_event_name, name))
                                    }
                                }
                                // A typing slip: the name is one of the budgets already made, chosen here (never guessed).
                                if (budgets.isNotEmpty()) {
                                    DropDownChoice(stringResource(R.string.finance_import_budget_is, name),
                                        listOf("" to stringResource(R.string.finance_import_budget_is_none)) +
                                            budgets.sortedWith(compareByDescending<mv.mns.ngo.data.Budget> { it.year }.thenBy { it.name.lowercase() })
                                                .map { it.id to listOf(it.name, it.year).filter { p -> p.isNotBlank() }.joinToString(", ") },
                                        "", !busy) { chosen -> if (chosen.isNotEmpty()) budgetIs = budgetIs + (name.lowercase() to chosen) }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
                // Each problem row with "Fix row N": fixed here, never by editing the file again.
                if (c.problems.isNotEmpty()) {
                    StatusText(pluralStringResource(R.plurals.finance_import_problem_rows, c.problems.map { it.line }.distinct().size,
                        c.problems.map { it.line }.distinct().size), isError = true, paragraph)
                    mv.mns.ngo.ui.members.ProblemRows(c.problems, onFix = { fixing = it }, focusLine = focusLine)
                }
                if (c.beforeStart.isNotEmpty()) StatusText(stringResource(R.string.finance_import_before_start, c.beforeStart.joinToString(", ")),
                    isError = true, paragraph)
                if (c.duplicates.isNotEmpty()) StatusText(stringResource(R.string.finance_import_duplicates, c.duplicates.joinToString(", ")), isError = false, paragraph)
                // Maybe already in the books with another remark: each left out unless ticked (owner, 2026-12-06).
                if (c.maybe.isNotEmpty()) {
                    StatusText(pluralStringResource(R.plurals.finance_import_maybe, c.maybe.size, c.maybe.size), isError = false, paragraph)
                    Section {
                        c.maybe.entries.sortedBy { it.key }.forEach { (line, there) ->
                            mv.mns.ngo.ui.CheckRow(stringResource(R.string.finance_import_maybe_row, line, there.ifBlank { "…" }), null, line in includeMaybe) { on ->
                                includeMaybe = if (on) includeMaybe + line else includeMaybe - line
                            }
                        }
                    }
                }
                if (c.joined.isNotEmpty()) StatusText(pluralStringResource(R.plurals.finance_import_joined, c.joined.size, c.joined.size,
                    c.joined.joinToString("; ") { rows -> rows.joinToString(", ") }), isError = false, paragraph)
                // Names several people share: who each one is, chosen here before importing (as the activities import asks).
                if (c.namesakes.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.finance_import_who_heading))
                    Text(stringResource(R.string.finance_import_who_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val memberWord = stringResource(R.string.finance_contact_is_member)
                            c.namesakes.forEach { (line, people) ->
                                val key = line
                                // The whole row first, so it is clear which entry this is.
                                val row = c.payment(line)
                                val name = row?.contactName.orEmpty()
                                if (row != null) Text(stringResource(R.string.finance_import_who_row, line, mv.mns.ngo.ui.Dates.shown(row.date),
                                    "${Money.shown(row.amount)} ${a?.currency.orEmpty()}".trim(), row.note.ifBlank { "-" }),
                                    style = MaterialTheme.typography.bodyLarge)
                                DropDownChoice(stringResource(R.string.finance_import_who_is_row, line, name),
                                    listOf("" to stringResource(R.string.finance_import_who_unlinked)) +
                                        people.map { p ->
                                            if (p.member.isNotEmpty() && p.id == p.member) mv.mns.ngo.data.FinanceImport.AS_MEMBER + p.member to "${p.described}, $memberWord"
                                            else mv.mns.ngo.data.FinanceImport.AS_CONTACT + p.id to (if (p.member.isNotEmpty()) "${p.described}, $memberWord" else p.described)
                                        } +
                                        (mv.mns.ngo.data.FinanceImport.NEW_PERSON to stringResource(R.string.finance_import_who_new)),
                                    who[key] ?: "", !busy) { chosen -> who = if (chosen.isEmpty()) who - key else who + (key to chosen) }
                            }
                        }
                    }
                    if (c.unclearNames.isNotEmpty()) StatusText(stringResource(R.string.finance_import_unclear, c.unclearNames.joinToString(", ")), isError = false, paragraph)
                }
                // Payments whose line is not clear from their kind: which line each goes to, asked row by row.
                if (c.whichLine.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.finance_import_line_heading))
                    Text(stringResource(R.string.finance_import_line_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // The parts of one payment next to each other (owner, 2026-11-11: a second part written at the end of
                            // the file was asked about far from its first), each saying which part it is.
                            c.whichLine.entries.sortedWith(compareBy({ (line, _) -> c.joined.firstOrNull { line in it }?.first() ?: line }, { it.key }))
                                .forEach { (line, budgetId) ->
                                val b = budgets.firstOrNull { it.id == budgetId } ?: return@forEach
                                val row = c.part(line)
                                val payment = c.joined.firstOrNull { line in it }
                                val about = row?.let {
                                    stringResource(R.string.finance_import_who_row, line, mv.mns.ngo.ui.Dates.shown(it.date),
                                        "${Money.shown(it.amount)} ${a?.currency.orEmpty()}".trim(), it.note.ifBlank { "-" })
                                }
                                val part = payment?.let { rows -> stringResource(R.string.finance_import_part_of, rows.indexOf(line) + 1, rows.size,
                                    rows.filter { it != line }.joinToString(", ")) }
                                // The row's own words end with a full stop before the part, so the remark's numbers ("batch 1 - 1
                                // vana") are not read as the part's (owner, 2026-11-11: it read "inaamu Part 2 of 2").
                                if (about != null) Text(if (part == null) about else "${about.trimEnd().let { if (it.endsWith(".")) it else "$it." }} $part",
                                    style = MaterialTheme.typography.bodyLarge)
                                DropDownChoice(stringResource(R.string.finance_import_line_is_row, line, b.name),
                                    listOf("" to stringResource(R.string.finance_import_line_none)) + b.lines.map { it.id to it.name },
                                    lineIs[line] ?: "", !busy) { chosen -> lineIs = if (chosen.isEmpty()) lineIs - line else lineIs + (line to chosen) }
                            }
                        }
                    }
                }
                // Lines this import takes over their plans: said before importing, each coverable from another line.
                val over = mv.mns.ngo.data.FinanceMath.overLines(budgets, all, c.ready.map { it.entry })
                if (over.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.finance_import_over_heading))
                    Text(stringResource(if (canBudget) R.string.finance_import_over_intro else R.string.finance_import_over_intro_view),
                        style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            over.forEach { o ->
                                val key = "${o.budget.id}/${o.line.id}"
                                val words = stringResource(R.string.finance_import_over_line, o.line.name, o.budget.name, Money.shown(o.over))
                                if (!canBudget) { Text(words, style = MaterialTheme.typography.bodyLarge); return@forEach }
                                // Lines of the same budget with enough left once this import is in.
                                val after = all + c.ready.map { it.entry }
                                val enough = o.budget.lines.filter { l -> l.id != o.line.id &&
                                    o.budget.planned(l.id) - mv.mns.ngo.data.FinanceMath.spent(o.budget, l.id, after) >= o.over }
                                DropDownChoice(words + ". " + stringResource(R.string.finance_import_cover_from),
                                    listOf("" to stringResource(R.string.finance_import_cover_leave)) + enough.map { l ->
                                        l.id to stringResource(R.string.finance_line_left, l.name,
                                            Money.shown(o.budget.planned(l.id) - mv.mns.ngo.data.FinanceMath.spent(o.budget, l.id, after))) },
                                    coverFrom[key]?.takeIf { id -> enough.any { it.id == id } } ?: "", !busy) { chosen ->
                                    coverFrom = if (chosen.isEmpty()) coverFrom - key else coverFrom + (key to chosen) }
                            }
                        }
                    }
                }
                if (unmatched.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.finance_import_categories))
                    Text(stringResource(R.string.finance_import_categories_help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            unmatched.forEach { category ->
                                val key = category.lowercase()
                                DropDownChoice(stringResource(R.string.finance_import_category, category),
                                    listOf("" to stringResource(R.string.finance_import_category_own)) + kinds.map { it to kindName(it) },
                                    matched[key] ?: "", !busy) { chosen -> matched = if (chosen.isEmpty()) matched - key else matched + (key to chosen) }
                            }
                        }
                    }
                }
                if (c.skipped > 0) StatusText(pluralStringResource(R.plurals.finance_import_skipped, c.skipped, c.skipped), isError = false, paragraph)
                c.opening?.let { (amount, day) ->
                    if (canSetStart) Section {
                        CheckRow(stringResource(R.string.finance_import_opening, "${Money.shown(amount)} $cur".trim(), mv.mns.ngo.ui.Dates.shown(day)),
                            stringResource(R.string.finance_import_opening_help), useOpening, !busy) { useOpening = it }
                    } else StatusText(stringResource(R.string.finance_import_opening_setup, "${Money.shown(amount)} $cur".trim(), mv.mns.ngo.ui.Dates.shown(day)),
                        isError = false, paragraph)
                }
                // New contacts: which are people, decided on a page of ticks before importing (owner, 2026-12-01: "an
                // easy view", never editing the file). The file's Person column, or a guess from the name, ticks them first.
                if (newContacts.isNotEmpty()) {
                    val people = newContacts.count { isPerson(it) }
                    SectionTitle(stringResource(R.string.finance_import_people_heading))
                    Text(pluralStringResource(R.plurals.finance_import_people_summary, newContacts.size, newContacts.size, people, newContacts.size - people),
                        style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                    OutlinedButton(onClick = { choosingPeople = true }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(focus)) {
                        Text(stringResource(R.string.finance_import_people_check))
                    }
                    LaunchedEffect(backFromPeople) { if (backFromPeople > 0) runCatching { focus.requestFocus() } }
                }
                if (c.ready.isNotEmpty()) {
                    Button(onClick = {
                        // The covering moves, recorded with the import as moves between lines (who, when and why).
                        val moves = if (!canBudget) emptyList() else mv.mns.ngo.data.FinanceMath.overLines(budgets, all, c.ready.map { it.entry }).mapNotNull { o ->
                            coverFrom["${o.budget.id}/${o.line.id}"]?.let { from ->
                                o.budget.id to mv.mns.ngo.data.BudgetMove(from, o.line.id, o.over, context.getString(R.string.finance_import_cover_reason),
                                    actorName, mv.mns.ngo.data.Conditions.today())
                            }
                        }
                        val people = newContacts.filter { isPerson(it) }.map { it.name.lowercase() }.toSet()
                        onImport(mv.mns.ngo.data.FinanceImport.decided(c.ready, people), c.opening?.takeIf { canSetStart && useOpening }?.let { (amount, day) -> a?.copy(opening = amount, openingDate = day) }, moves, pack)
                    }, enabled = !busy && a != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.finance_import_go, c.ready.size))
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_back)) }
    }
}

/**
 * "Which new contacts are people?" on importing money: each new contact with a tick, ticked for a person (kept in
 * People, in Paid or paying, and linked) and not for a shop, company or office (kept in Contacts only).
 */
@Composable
internal fun NewPeoplePage(contacts: List<Pair<String, Boolean>>, onTick: (String, Boolean) -> Unit, onDone: () -> Unit) {
    val people = contacts.count { it.second }
    val shop = stringResource(R.string.finance_sort_looks_body)
    val rows = buildList {
        add(ClassicRow.Line("intro", stringResource(R.string.finance_import_people_intro)))
        add(ClassicRow.Line("count", pluralStringResource(R.plurals.finance_import_people_summary, contacts.size, contacts.size, people, contacts.size - people), live = true))
        contacts.forEach { (name, on) ->
            add(ClassicRow.Toggle("p-" + name.lowercase(), name, shop.takeIf { mv.mns.ngo.data.ContactKinds.looksLikeBody(name) }, on, true) { onTick(name, it) })
        }
    }
    // Done stays at the top, out of the list: after checking a long list it is one step away (owner, 2026-12-01).
    ClassicPage(top = {
        FinanceHeading(stringResource(R.string.finance_import_people_heading))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_import_people_done)) }
    }, rows = rows)
}

/**
 * The bill rule (owner, 2026-11-14): payments of money out above an amount need a bill or invoice, from the day it is
 * set. Never blocking: such a payment is saved, and whoever approves it is told it has none.
 */
@Composable
private fun BillRulePage(s: FinanceSettings, busy: Boolean, notice: Notice?, onSave: (Long) -> Unit, onCancel: () -> Unit) {
    var amount by rememberSaveable { mutableStateOf(Money.typed(s.billOver)) }
    var checked by rememberSaveable { mutableStateOf(false) }
    val parsed = if (amount.isBlank()) 0L else Money.parse(amount)
    Page(top = { FinanceHeading(stringResource(R.string.finance_bill_rule)) }) {
        Text(stringResource(R.string.finance_bill_rule_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(amount, { amount = it }, stringResource(R.string.finance_bill_rule_amount), kind = InputKind.Number, enabled = !busy,
                    help = stringResource(R.string.finance_bill_rule_amount_help),
                    error = if (checked && (parsed == null || parsed < 0)) stringResource(R.string.finance_error_amount) else null)
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = { checked = true; if (parsed != null && parsed >= 0) onSave(parsed) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
