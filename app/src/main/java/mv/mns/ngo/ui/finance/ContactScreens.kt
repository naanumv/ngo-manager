package mv.mns.ngo.ui.finance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * Who was paid and who paid: choosing them on an entry or a request, and the organisation's list of
 * them (Finance -> Contacts) to correct a name or remove one added by mistake.
 *
 * The choosing page is Android's own list (owner, build 115, Jieshuo: the Compose list read
 * "unchecked, unchecked" without names after scrolling back, once members made it long).
 */

/** What a contact says in lists: "Mohamed Ahmed, 7712345, Hithadhoo, member". */
@Composable
private fun shown(c: Contact): String =
    if (c.member.isNotEmpty()) "${c.described}, ${stringResource(R.string.finance_contact_is_member)}" else c.described

/**
 * Choosing who was paid (or who paid): the organisation's contacts and, for those who may see the
 * members list, its members, found by typing part of a name; namesakes are told apart by what was
 * saved with them. Someone new is added on a short page of their own with what tells them apart
 * (owner, 2026-10-27: two Mohamed Ahmeds on different islands). A member chosen becomes a contact
 * linked to their record. Contacts used last for this kind of money come first.
 */
@Composable
internal fun ContactPage(title: String, contacts: List<Contact>, selected: String, onPick: (String) -> Unit, onNew: (Contact) -> Unit,
                         onNone: () -> Unit, onCancel: () -> Unit,
                         /** Members of the register (when this person may see the list), found with the contacts. */
                         members: List<Contact> = emptyList(),
                         /** Contacts used lately for this kind of money, most recent first: offered first. */
                         recent: List<String> = emptyList()) {
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    val q = query.trim()
    // A member already linked to a contact is offered once, as that contact.
    val linked = contacts.map { it.member }.filter { it.isNotEmpty() }.toSet()
    val everyone = contacts.sortedBy { recent.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } } +
        members.filter { it.member !in linked }
    val found = everyone.filter { q.isEmpty() || it.described.contains(q, ignoreCase = true) }
    val namesakes = everyone.filter { it.name.equals(q, ignoreCase = true) }

    if (adding) {
        BackHandler { adding = false }
        NewContactPage(title, q, namesakes.isNotEmpty(), onAdd = { adding = false; onNew(it) }, onCancel = { adding = false })
        return
    }
    val chosen = stringResource(R.string.finance_contact_chosen)
    val choose = stringResource(R.string.choice_choose)
    val rows = buildList {
        if (q.isNotEmpty()) add(ClassicRow.Line("found", pluralStringResource(R.plurals.finance_contacts_found, found.size, found.size), live = true))
        found.forEach { c ->
            add(ClassicRow.Item(c.id, shown(c), chosen.takeIf { c.id == selected && selected.isNotEmpty() }, choose) {
                // Choosing a member makes a contact linked to their record, named as in the register.
                if (c in members) onNew(Contact("", c.name, member = c.member)) else onPick(c.id)
            })
        }
        if (q.isNotEmpty()) add(ClassicRow.Action("new", stringResource(R.string.finance_contact_new, q)) { adding = true })
        add(ClassicRow.Action("none", stringResource(R.string.finance_contact_none), onClick = onNone))
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = {
        FinanceHeading(title)
        TextInput(query, { query = it }, stringResource(R.string.finance_contact_search), kind = InputKind.Words,
            help = stringResource(R.string.finance_contact_search_help))
    }, rows = rows)
}

/** Adding someone new: their name and what tells them apart, asked for when someone has the same name. */
@Composable
private fun NewContactPage(title: String, start: String, hasNamesake: Boolean, onAdd: (Contact) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(start) }
    var detail by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf("") }
    Page(top = { FinanceHeading(title) }) {
        if (hasNamesake) StatusText(stringResource(R.string.finance_contact_namesake), isError = true, Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.finance_contact_name), kind = InputKind.Words)
                TextInput(detail, { detail = it }, stringResource(R.string.finance_contact_detail), help = stringResource(R.string.finance_contact_detail_help))
                TextInput(place, { place = it }, stringResource(R.string.finance_contact_place), kind = InputKind.Words)
            }
        }
        Button(onClick = { onAdd(Contact("", name.trim(), detail.trim(), place.trim())) },
            enabled = name.isNotBlank() && (!hasNamesake || detail.isNotBlank() || place.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_contact_add)) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** How many entries and requests name [c]. A contact nothing names may be removed. */
internal fun usesOf(c: Contact, all: List<FinanceEntry>, requests: List<MoneyRequest>): Int =
    all.count { it.contact == c.id } + requests.count { it.contact == c.id }

/**
 * Finance -> Contacts: everyone paid or paying, with how many entries name them; each opens to be
 * corrected (owner, 2026-11-01: a name added with a wrong spelling).
 */
@Composable
internal fun ContactsPage(contacts: List<Contact>, all: List<FinanceEntry>, requests: List<MoneyRequest>, focusId: String?,
                          busy: Boolean, notice: Notice?, onOpen: (String) -> Unit, onRemoveUnused: (List<Contact>) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf(false) }
    // Contacts nothing names (an undone import's, from before imports kept their number): offered for removal together, asked first.
    val unused = contacts.filter { usesOf(it, all, requests) == 0 }
    val q = query.trim()
    val found = contacts.filter { q.isEmpty() || it.described.contains(q, ignoreCase = true) }
    val change = stringResource(R.string.access_change)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (q.isNotEmpty()) add(ClassicRow.Line("found", pluralStringResource(R.plurals.finance_contacts_found, found.size, found.size), live = true))
        if (contacts.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_contacts_empty)))
        if (unused.isNotEmpty() && q.isEmpty()) {
            if (!removing) add(ClassicRow.Action("unused", pluralStringResource(R.plurals.finance_contacts_unused, unused.size, unused.size), enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("unused-sure", stringResource(R.string.finance_contacts_unused_sure, unused.joinToString(", ") { it.described }), error = true, live = true))
                add(ClassicRow.Action("unused-yes", pluralStringResource(R.plurals.finance_contacts_unused_yes, unused.size, unused.size), ClassicRow.DANGER, enabled = !busy) {
                    removing = false; onRemoveUnused(unused) })
                add(ClassicRow.Action("unused-keep", stringResource(R.string.finance_contacts_unused_keep)) { removing = false })
            }
        }
        found.forEach { c ->
            val uses = usesOf(c, all, requests)
            add(ClassicRow.Item(c.id, shown(c), pluralStringResource(R.plurals.finance_contact_uses, uses, uses), change) { onOpen(c.id) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = {
        FinanceHeading(stringResource(R.string.finance_contacts))
        TextInput(query, { query = it }, stringResource(R.string.finance_contact_search), kind = InputKind.Words,
            help = stringResource(R.string.finance_contacts_search_help))
    }, rows = rows, focusId = if (removing) "unused-sure" else focusId)
}

/**
 * Correcting one contact: name, what tells them apart, where. Entries keep the name they were
 * recorded with. "Remove, added by mistake" only while no entry or request names them.
 */
@Composable
internal fun ContactEditPage(c: Contact, uses: Int, busy: Boolean, notice: Notice?, onSave: (Contact, Boolean) -> Unit, onRemove: () -> Unit, onCancel: () -> Unit,
                             money: List<Pair<String, String>> = emptyList(), moneySummary: String? = null,
                             /** How many of their payments a name would correct (written otherwise, see [FinanceMath.namedOtherwise]). */
                             namedOtherwise: (String) -> Int = { 0 }) {
    var name by rememberSaveable(c.id) { mutableStateOf(c.name) }
    var detail by rememberSaveable(c.id) { mutableStateOf(c.detail) }
    var place by rememberSaveable(c.id) { mutableStateOf(c.place) }
    var wellWisher by rememberSaveable(c.id) { mutableStateOf(c.wellWisher) }
    var confirming by rememberSaveable(c.id) { mutableStateOf(false) }
    // On by default: a name is corrected to be right everywhere.
    var alsoPayments by rememberSaveable(c.id) { mutableStateOf(true) }
    val toCorrect = if (name.isBlank()) 0 else namedOtherwise(name)
    Page(top = { FinanceHeading(c.name) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        if (c.member.isNotEmpty()) Text(stringResource(R.string.finance_contact_member_help), modifier = Modifier.padding(horizontal = 4.dp))
        // Their money first, as a summary; each entry when opened (owner, 2026-11-11), as on a member's page.
        if (money.isNotEmpty()) {
            var showMoney by rememberSaveable(c.id) { mutableStateOf(mv.mns.ngo.ui.Display.sectionsOpen) }
            SectionTitle(pluralStringResource(R.plurals.member_money_heading, money.size, money.size))
            moneySummary?.let { Text(it, modifier = Modifier.padding(horizontal = 4.dp)) }
            OutlinedButton(onClick = { showMoney = !showMoney }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (showMoney) R.string.section_hide_entries else R.string.section_show_entries))
            }
            if (showMoney) money.forEach { (id, words) -> Text(words, modifier = Modifier.padding(horizontal = 4.dp).testTag("money-$id")) }
            SectionTitle(stringResource(R.string.finance_contact_details))
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.finance_contact_name), kind = InputKind.Words, enabled = !busy)
                TextInput(detail, { detail = it }, stringResource(R.string.finance_contact_detail), help = stringResource(R.string.finance_contact_detail_help), enabled = !busy)
                TextInput(place, { place = it }, stringResource(R.string.finance_contact_place), kind = InputKind.Words, enabled = !busy)
            }
        }
        Section {
            mv.mns.ngo.ui.CheckRow(stringResource(R.string.finance_contact_well_wisher), stringResource(R.string.finance_contact_well_wisher_help), wellWisher, !busy) { wellWisher = it }
        }
        // Their payments written with another spelling (also when the contact was corrected before and they were not).
        if (toCorrect > 0) Section {
            mv.mns.ngo.ui.CheckRow(pluralStringResource(R.plurals.finance_contact_rename_payments, toCorrect, toCorrect),
                stringResource(R.string.finance_contact_rename_payments_help), alsoPayments, !busy) { alsoPayments = it }
        }
        Button(onClick = { onSave(c.copy(name = name.trim(), detail = detail.trim(), place = place.trim(), wellWisher = wellWisher), alsoPayments && toCorrect > 0) },
            enabled = !busy && name.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_save)) }
        Text(pluralStringResource(R.plurals.finance_contact_uses, uses, uses), modifier = Modifier.padding(horizontal = 4.dp))
        if (uses == 0) {
            if (!confirming) {
                OutlinedButton(onClick = { confirming = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.finance_contact_remove))
                }
            } else {
                StatusText(stringResource(R.string.finance_contact_remove_sure, c.name), isError = true, Modifier.padding(horizontal = 4.dp))
                Button(onClick = onRemove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.finance_contact_remove_yes))
                }
            }
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
