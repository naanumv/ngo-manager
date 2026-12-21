package mv.mns.ngo.ui.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.BankHolder
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.ui.ChoiceButton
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
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * Bank roles (agreed with the owner 2026-11-02): who makes payments in internet banking, who approves
 * them in the bank, and who signs cheques, as the organisation's meeting decided; each with dates, so a
 * payment offers the people in that role on its date and a change of term needs no retyping. An optional
 * part of Finance (Set up finance), off by default. The decision's rule is said as a reminder, never
 * blocking: the bank itself decides what it lets through.
 */

@Composable
internal fun bankRoleName(role: String): String = stringResource(when (role) {
    BankHolder.MAKER -> R.string.bank_role_maker
    BankHolder.APPROVER -> R.string.bank_role_approver
    else -> R.string.bank_role_signatory
})

/** "From 11 Apr 2025, until 31 Dec 2026. Decided at meeting 4. Main account." */
@Composable
private fun holderDetail(h: BankHolder, s: FinanceSettings): String = listOfNotNull(
    when {
        h.from.isNotEmpty() && h.until.isNotEmpty() -> stringResource(R.string.bank_from_until, Dates.shown(h.from), Dates.shown(h.until))
        h.from.isNotEmpty() -> stringResource(R.string.bank_from, Dates.shown(h.from))
        h.until.isNotEmpty() -> stringResource(R.string.bank_until, Dates.shown(h.until))
        else -> null
    },
    h.decision.takeIf { it.isNotBlank() }?.let { stringResource(R.string.bank_decided_at, it) },
    h.account.takeIf { it.isNotEmpty() }?.let { s.account(it)?.name }
).joinToString(" ")

/** The people in each bank role, each opening to change; adding one per role; the decision's rule. */
@Composable
internal fun BankRolesPage(s: FinanceSettings, busy: Boolean, notice: Notice?, returnTo: String?,
                           onHolder: (id: String?, role: String) -> Unit, onRule: () -> Unit, onBack: () -> Unit) {
    val change = stringResource(R.string.access_change)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.bank_roles_intro)))
        BankHolder.ROLES.forEach { role ->
            add(ClassicRow.Heading("h-$role", bankRoleName(role)))
            // Those in the role now first, then past terms, newest first.
            s.bankHolders.filter { it.role == role }.sortedWith(compareBy<BankHolder> { it.until.isNotEmpty() }.thenByDescending { it.from })
                .forEach { h -> add(ClassicRow.Item(h.id, h.name, holderDetail(h, s), change) { onHolder(h.id, role) }) }
            add(ClassicRow.Action("add-$role", stringResource(R.string.bank_add, bankRoleName(role)), enabled = !busy) { onHolder(null, role) })
        }
        add(ClassicRow.Heading("h-rule", stringResource(R.string.bank_rule)))
        add(ClassicRow.Item("rule", s.bankRule.ifBlank { stringResource(R.string.bank_rule_none) }, null, change, onClick = onRule))
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = { FinanceHeading(stringResource(R.string.bank_roles)) }, rows = rows, focusId = returnTo)
}

/**
 * Someone in a bank role: the role, the person (a member or a contact, found by name, or someone new), from
 * and until when, the meeting that decided it, and the account when the bank sets roles per account.
 */
@Composable
internal fun BankHolderPage(existing: BankHolder?, role: String, s: FinanceSettings, contacts: List<Contact>, members: List<Contact>,
                            busy: Boolean, onSave: (BankHolder) -> Unit, onRemove: (() -> Unit)?, onCancel: () -> Unit,
                            /** The meetings shared with everyone, read only while choosing the decision (as budgets do). */
                            meetings: (@Composable () -> List<mv.mns.ngo.data.SharedMeeting>?)? = null) {
    var chosenRole by rememberSaveable { mutableStateOf(existing?.role ?: role) }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var member by rememberSaveable { mutableStateOf(existing?.member.orEmpty()) }
    var contact by rememberSaveable { mutableStateOf(existing?.contact.orEmpty()) }
    var from by rememberSaveable { mutableStateOf(existing?.from.orEmpty()) }
    var until by rememberSaveable { mutableStateOf(existing?.until.orEmpty()) }
    var decision by rememberSaveable { mutableStateOf(existing?.decision.orEmpty()) }
    var account by rememberSaveable { mutableStateOf(existing?.account.orEmpty()) }
    var decisionMeeting by rememberSaveable { mutableStateOf(existing?.decisionMeeting.orEmpty()) }
    var pickingDecision by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    if (picking) {
        BackHandler { picking = false }
        // The same search as on a payment: contacts and members; someone new is named there.
        ContactPage(stringResource(R.string.bank_person), contacts, contact,
            onPick = { id -> contacts.firstOrNull { it.id == id }?.let { c -> name = c.name; contact = c.id; member = c.member }; picking = false },
            onNew = { c -> name = c.name; member = c.member; contact = ""; picking = false },
            onNone = { picking = false }, onCancel = { picking = false }, members = members)
        return
    }
    if (pickingDecision && meetings != null) {
        BackHandler { pickingDecision = false }
        val chooseWords = stringResource(R.string.finance_decision_words)
        DecisionPickPage(meetings(), decisionMeeting, title = stringResource(R.string.bank_decision_meeting),
            onPick = { m, words ->
                decision = String.format(chooseWords, listOf(m.groupName, m.number).filter { it.isNotBlank() }.joinToString(" "),
                    mv.mns.ngo.ui.Dates.shown(m.date), words)
                decisionMeeting = m.id; pickingDecision = false
            },
            onNone = { decisionMeeting = ""; pickingDecision = false }, onCancel = { pickingDecision = false })
        return
    }
    val banks = s.openAccounts.filter { !it.cash }
    Page(top = { FinanceHeading(stringResource(if (existing == null) R.string.bank_add_heading else R.string.bank_change_heading)) }) {
        if (busy) StatusText(stringResource(R.string.working), isError = false, paragraph)
        Section {
            DropDownChoice(stringResource(R.string.bank_role), BankHolder.ROLES.map { it to bankRoleName(it) }, chosenRole, !busy) { chosenRole = it }
            ChoiceButton(stringResource(R.string.bank_person), name.ifBlank { stringResource(R.string.member_not_given) }, !busy, null, Modifier) { picking = true }
        }
        Section {
            DateChoice(stringResource(R.string.bank_from_label), from.ifEmpty { null }, !busy, null) { from = it.orEmpty() }
            DateChoice(stringResource(R.string.bank_until_label), until.ifEmpty { null }, !busy, null) { until = it.orEmpty() }
        }
        Section {
            // Chosen from the meeting's recorded decision; typed only when that meeting is not in the app.
            if (meetings != null) ChoiceButton(stringResource(R.string.bank_decision_meeting),
                if (decisionMeeting.isNotEmpty()) decision else stringResource(R.string.field_not_chosen), !busy, null, Modifier) { pickingDecision = true }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(decision, { decision = it; decisionMeeting = "" }, stringResource(R.string.bank_decision), enabled = !busy, help = stringResource(R.string.bank_decision_help))
            }
            // Most banks set roles for the organisation as a whole; some per account.
            if (banks.size > 1) DropDownChoice(stringResource(R.string.bank_account), listOf("" to stringResource(R.string.bank_every_account)) +
                banks.map { it.id to it.name }, account, !busy) { account = it }
        }
        Button(onClick = { onSave(BankHolder(existing?.id ?: BankHolder.newId(), chosenRole, name.trim(), member, contact, from, until, decision.trim(), account,
            decisionMeeting.takeIf { decision.isNotBlank() }.orEmpty())) },
            enabled = !busy && name.isNotBlank() && (from.isEmpty() || until.isEmpty() || from <= until),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        if (from.isNotEmpty() && until.isNotEmpty() && from > until) StatusText(stringResource(R.string.bank_dates_wrong), isError = true, paragraph)
        if (onRemove != null) {
            if (!removing) OutlinedButton(onClick = { removing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.bank_remove))
            } else {
                StatusText(stringResource(R.string.bank_remove_sure), isError = true, paragraph)
                Button(onClick = onRemove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.bank_remove_yes)) }
            }
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** The decision's rule, said as a reminder on payments ("At least 2 approvers besides the one who makes it"). */
@Composable
internal fun BankRulePage(s: FinanceSettings, busy: Boolean, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var rule by rememberSaveable { mutableStateOf(s.bankRule) }
    Page(top = { FinanceHeading(stringResource(R.string.bank_rule)) }) {
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(rule, { rule = it }, stringResource(R.string.bank_rule), kind = InputKind.Lines, enabled = !busy, help = stringResource(R.string.bank_rule_help))
            }
        }
        Button(onClick = { onSave(rule.trim()) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** What a payment says about the bank: how it was paid and by whom. */
internal data class BankAnswers(val paid: String, val madeBy: String, val approvedBy: List<String>, val signedBy: List<String>)

/**
 * On a payment from a bank account, while bank roles are on: internet banking or a cheque, then who made
 * and approved it in the bank, or who signed the cheque, from the people in those roles on its date (names
 * already saved stay offered). The rule is said as a reminder; nothing here stops saving.
 */
@Composable
internal fun BankQuestions(s: FinanceSettings, date: String, account: String, a: BankAnswers, enabled: Boolean, onChange: (BankAnswers) -> Unit) {
    fun people(role: String, keep: List<String>) = (s.bankHolders.filter { it.role == role && it.holds(date, account) }.map { it.name } + keep)
        .filter { it.isNotBlank() }.distinct()
    Section {
        RadioChoices(stringResource(R.string.bank_how_paid), listOf(FinanceEntry.BANK_ONLINE to stringResource(R.string.bank_online),
            FinanceEntry.BANK_CHEQUE to stringResource(R.string.bank_cheque)), a.paid, enabled) { onChange(a.copy(paid = it)) }
        when (a.paid) {
            FinanceEntry.BANK_ONLINE -> {
                val makers = people(BankHolder.MAKER, listOf(a.madeBy))
                DropDownChoice(stringResource(R.string.bank_made_by), listOf("" to stringResource(R.string.field_not_chosen)) + makers.map { it to it },
                    a.madeBy, enabled) { onChange(a.copy(madeBy = it)) }
                MultiDropDownChoice(stringResource(R.string.bank_approved_by), people(BankHolder.APPROVER, a.approvedBy).map { it to it },
                    a.approvedBy.toSet(), enabled) { chosen -> onChange(a.copy(approvedBy = people(BankHolder.APPROVER, a.approvedBy).filter { it in chosen })) }
            }
            FinanceEntry.BANK_CHEQUE -> MultiDropDownChoice(stringResource(R.string.bank_signed_by), people(BankHolder.SIGNATORY, a.signedBy).map { it to it },
                a.signedBy.toSet(), enabled) { chosen -> onChange(a.copy(signedBy = people(BankHolder.SIGNATORY, a.signedBy).filter { it in chosen })) }
        }
        if (s.bankRule.isNotBlank() && a.paid.isNotEmpty()) {
            Text(stringResource(R.string.bank_rule_reminder, s.bankRule), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
        }
    }
}

/** "Paid in internet banking: made by Ali, approved in the bank by Aminath and Hassan." or the cheque's signatures; null when not said. */
@Composable
internal fun bankWords(e: FinanceEntry): String? = when (e.bankPaid) {
    FinanceEntry.BANK_ONLINE -> listOfNotNull(stringResource(R.string.bank_online),
        e.bankMadeBy.takeIf { it.isNotBlank() }?.let { stringResource(R.string.bank_made_by_words, it) },
        e.bankApprovedBy.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.bank_approved_by_words, it.joinToString(", ")) }).joinToString(". ") + "."
    FinanceEntry.BANK_CHEQUE -> listOfNotNull(stringResource(R.string.bank_cheque),
        e.bankSignedBy.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.bank_signed_by_words, it.joinToString(", ")) }).joinToString(". ") + "."
    else -> null
}
