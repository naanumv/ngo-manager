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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.ApprovalRule
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.FinanceAccount
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.Money
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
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
    onBack: () -> Unit
) {
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val done = { backFrom = part; part = null }

    part?.let { open ->
        BackHandler(enabled = !busy, onBack = done)
        when {
            open == NEW_ACCOUNT || open.startsWith(ACCOUNT) -> {
                val existing = s.accounts.firstOrNull { ACCOUNT + it.id == open }
                AccountEditPage(existing, s.accounts.filter { it.id != existing?.id }, used = all.any { it.account == existing?.id || it.toAccount == existing?.id },
                    busy, notice,
                    onSave = { a ->
                        onSave(s.copy(accounts = if (existing == null) s.accounts + a else s.accounts.map { if (it.id == a.id) a else it }), a.name)
                        backFrom = ACCOUNT + a.id; part = null
                    },
                    onCancel = done)
            }
            open == INCOME || open == SPENDING -> KindsPage(open == INCOME, s, busy,
                onSave = { after -> onSave(after, ""); done() }, onCancel = done)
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
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Heading("h-accounts", stringResource(R.string.finance_setup_accounts)))
        s.accounts.forEach { a -> add(ClassicRow.Item(ACCOUNT + a.id, a.name, accountWords(a).removePrefix(a.name).removePrefix(", "), openLabel) { part = ACCOUNT + a.id }) }
        add(ClassicRow.Action(NEW_ACCOUNT, stringResource(R.string.finance_account_add), if (s.accounts.isEmpty()) ClassicRow.FILLED else ClassicRow.OUTLINED,
            enabled = !busy) { part = NEW_ACCOUNT })
        add(ClassicRow.Heading("h-kinds", stringResource(R.string.finance_setup_kinds)))
        add(ClassicRow.Item(INCOME, stringResource(R.string.finance_kinds_income), s.offeredIncomeKinds.map { kindName(it) }.joinToString(", "), openLabel) { part = INCOME })
        add(ClassicRow.Item(SPENDING, stringResource(R.string.finance_kinds_spending), s.offeredSpendingKinds.map { kindName(it) }.joinToString(", "), openLabel) { part = SPENDING })
        add(ClassicRow.Heading("h-approval", stringResource(R.string.finance_setup_approval)))
        listOf(FinanceEntry.OUT to R.string.finance_money_out, FinanceEntry.IN to R.string.finance_money_in,
            FinanceEntry.TRANSFER to R.string.finance_transfers).forEach { (type, title) ->
            add(ClassicRow.Item(type, stringResource(title), ruleWords(s.ruleFor(type)), openLabel) { part = type })
        }
        add(ClassicRow.Toggle("not-own", stringResource(R.string.finance_not_own_setting), stringResource(R.string.finance_not_own_setting_help),
            s.notOwn, !busy) { onSave(s.copy(notOwn = it), "") })
        add(ClassicRow.Line("approvers", stringResource(R.string.finance_approvers_help)))
        // The ways of asking for money: each organisation turns on those it uses, and can change later.
        add(ClassicRow.Heading("h-asking", stringResource(R.string.finance_setup_asking)))
        add(ClassicRow.Line("asking-help", stringResource(R.string.finance_setup_asking_help)))
        add(ClassicRow.Toggle("requests-on", stringResource(R.string.finance_request_pay), stringResource(R.string.finance_request_pay_help),
            s.requestsOn, !busy) { onSave(s.copy(requestsOn = it), "") })
        add(ClassicRow.Toggle("advances-on", stringResource(R.string.finance_request_advance), stringResource(R.string.finance_request_advance_help),
            s.advancesOn, !busy) { onSave(s.copy(advancesOn = it), "") })
        add(ClassicRow.Toggle("claims-on", stringResource(R.string.finance_request_claim), stringResource(R.string.finance_request_claim_help),
            s.claimsOn, !busy) { onSave(s.copy(claimsOn = it), "") })
        if (s.asking) add(ClassicRow.Item(REQUESTS, stringResource(R.string.finance_requests), ruleWords(s.approveRequest), openLabel) { part = REQUESTS })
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
    onCancel: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var cash by rememberSaveable { mutableStateOf(existing?.cash ?: false) }
    var bank by rememberSaveable { mutableStateOf(existing?.bank.orEmpty()) }
    var number by rememberSaveable { mutableStateOf(existing?.number.orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: "MVR") }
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
            DropDownChoice(stringResource(R.string.finance_account_currency), (CURRENCIES + currency).distinct().map { it to it }, currency, !busy) { currency = it }
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(opening, { opening = it }, stringResource(R.string.finance_account_opening), kind = InputKind.Number, enabled = !busy,
                    help = stringResource(R.string.finance_account_opening_help),
                    error = if (checked && openingValue == null) stringResource(R.string.finance_error_amount) else null)
            }
            DateChoice(stringResource(R.string.finance_account_opening_date), openingDate, enabled = !busy) { picked -> picked?.let { openingDate = it } }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(held, { held = it }, stringResource(R.string.finance_account_held), kind = InputKind.Number, enabled = !busy,
                    help = stringResource(R.string.finance_account_held_help),
                    error = if (checked && heldValue == null) stringResource(R.string.finance_error_amount) else null)
            }
        }
        if (existing != null) {
            Section { CheckRow(stringResource(R.string.finance_account_closed_check), stringResource(R.string.finance_account_closed_help), closed, !busy) { closed = it } }
        }
        if (used) StatusText(stringResource(R.string.finance_account_used), isError = false, Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            checked = true
            if (nameError == null && openingValue != null && heldValue != null) {
                onSave(FinanceAccount(existing?.id ?: FinanceAccount.newId(), name.trim(), cash, if (cash) "" else bank.trim(), if (cash) "" else number.trim(),
                    currency, openingValue, openingDate, heldValue, closed))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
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

private val CURRENCIES = listOf("MVR", "USD", "EUR", "GBP", "INR", "LKR", "AED", "SAR")
private const val ACCOUNT = "account-"
private const val NEW_ACCOUNT = "new-account"
private const val INCOME = "income"
private const val SPENDING = "spending"
private const val REQUESTS = "requests"

/**
 * Bringing in entries kept before the app, from an Excel or CSV file (owner, 2026-10-27: BVISM's
 * cash books): the account they belong to, the file, then what was read (and which lines could
 * not be) before anything is saved. An "Opening balance" line can become the account's start.
 */
@Composable
internal fun FinanceImportPage(
    s: FinanceSettings,
    actorEmail: String,
    actorName: String,
    busy: Boolean,
    notice: Notice?,
    onImport: (List<mv.mns.ngo.data.FinanceImport.Row>, FinanceAccount?) -> Unit,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var account by rememberSaveable { mutableStateOf(s.openAccounts.firstOrNull()?.id.orEmpty()) }
    var table by remember { mutableStateOf<List<List<String>>?>(null) }
    var unreadable by remember { mutableStateOf(false) }
    var useOpening by rememberSaveable { mutableStateOf(true) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            table = if (mv.mns.ngo.data.Xlsx.isXlsx(bytes)) mv.mns.ngo.data.Xlsx.read(bytes) else mv.mns.ngo.data.Table.parse(bytes.toString(Charsets.UTF_8))
            unreadable = false
        }.onFailure { unreadable = true; table = null }
    }
    val a = s.account(account)
    val check = table?.let { mv.mns.ngo.data.FinanceImport.check(it, account, mv.mns.ngo.data.Actor("", actorEmail), actorName) }
    Page(top = { FinanceHeading(stringResource(R.string.finance_import)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, Modifier.padding(horizontal = 4.dp)) }
        Text(stringResource(R.string.finance_import_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            DropDownChoice(stringResource(R.string.finance_import_account), s.openAccounts.map { it.id to it.name }, account, !busy) { account = it }
        }
        Button(onClick = { chooseFile.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.finance_import_choose))
        }
        if (unreadable) StatusText(stringResource(R.string.import_file_unreadable), isError = true, Modifier.padding(horizontal = 4.dp))
        check?.let { c ->
            if (c.missing.isNotEmpty()) {
                StatusText(stringResource(R.string.finance_import_missing, c.missing.joinToString(", ")), isError = true, Modifier.padding(horizontal = 4.dp))
            } else {
                val cur = a?.currency.orEmpty()
                val inTotal = c.ready.filter { it.entry.type != FinanceEntry.OUT }.sumOf { it.entry.amount }
                val outTotal = c.ready.filter { it.entry.type == FinanceEntry.OUT }.sumOf { it.entry.amount }
                StatusText(stringResource(R.string.finance_import_ready, c.ready.size, "${Money.shown(inTotal)} $cur".trim(), "${Money.shown(outTotal)} $cur".trim()),
                    isError = false, Modifier.padding(horizontal = 4.dp))
                if (c.problems.isNotEmpty()) StatusText(stringResource(R.string.finance_import_problems, c.problems.joinToString(", ")), isError = true,
                    Modifier.padding(horizontal = 4.dp))
                c.opening?.let { (amount, day) ->
                    Section {
                        CheckRow(stringResource(R.string.finance_import_opening, "${Money.shown(amount)} $cur".trim(), mv.mns.ngo.ui.Dates.shown(day)),
                            stringResource(R.string.finance_import_opening_help), useOpening, !busy) { useOpening = it }
                    }
                }
                if (c.ready.isNotEmpty()) {
                    Button(onClick = {
                        onImport(c.ready, c.opening?.takeIf { useOpening }?.let { (amount, day) -> a?.copy(opening = amount, openingDate = day) })
                    }, enabled = !busy && a != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.finance_import_go, c.ready.size))
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_back)) }
    }
}
