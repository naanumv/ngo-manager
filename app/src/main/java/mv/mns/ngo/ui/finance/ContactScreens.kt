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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Contact
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.shownChoice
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

/**
 * What a contact says in lists: "Mohamed Ahmed, 7712345, Hithadhoo, member" ("former member" once they left, when known),
 * or the roles of someone in People who is not a member ("Volunteers"; [others] by id, as far as this person may see).
 */
@Composable
private fun shown(c: Contact, people: Map<String, Person> = emptyMap(), others: Map<String, String> = emptyMap()): String = when {
    c.linkedTo.isEmpty() -> c.described
    c.member.isEmpty() -> "${c.described}, ${others[c.person] ?: stringResource(R.string.finance_contact_in_people)}"
    people[c.member]?.current == false -> "${c.described}, ${stringResource(R.string.finance_contact_is_former_member)}"
    else -> "${c.described}, ${stringResource(R.string.finance_contact_is_member)}"
}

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
                         recent: List<String> = emptyList(),
                         /** The roles of people in People who are not members, by id (see [shown]). */
                         others: Map<String, String> = emptyMap()) {
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    val q = query.trim()
    // Someone already linked to a contact is offered once, as that contact.
    val linked = contacts.map { it.linkedTo }.filter { it.isNotEmpty() }.toSet()
    val everyone = contacts.sortedBy { recent.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } } +
        members.filter { it.linkedTo !in linked }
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
            add(ClassicRow.Item(c.id, shown(c, others = others), chosen.takeIf { c.id == selected && selected.isNotEmpty() }, choose) {
                // Choosing someone in the register makes a contact linked to them, named as there.
                if (c in members) onNew(Contact("", c.name, member = c.member, person = c.person)) else onPick(c.id)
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
    }, rows = rows, findable = false)
}

/** Adding someone new: their name and what tells them apart, asked for when someone has the same name. */
@Composable
private fun NewContactPage(title: String, start: String, hasNamesake: Boolean, onAdd: (Contact) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(start) }
    var detail by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf("") }
    // A person (not a shop or organisation) is kept in People when saved, linked, so the same person is one everywhere.
    val keepsPeople = LocalKeepsNewPeople.current
    var isPerson by rememberSaveable { mutableStateOf(false) }
    // The questions asked of Paid or paying in People (owner, 2026-12-06), each shown for a person or a shop or company as
    // set up: a person's answers go on their record in People, a shop's stay with the contact.
    val form = LocalPayeeQuestions.current
    val answers = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Any?>() }
    val fieldErrors = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    val fieldFocus = androidx.compose.runtime.remember { mutableMapOf<String, mv.mns.ngo.ui.InputFocus>() }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val kind = mapOf(mv.mns.ngo.data.FixedCondition.PAYEE_KIND to if (isPerson) mv.mns.ngo.data.FixedCondition.PERSON else mv.mns.ngo.data.FixedCondition.COMPANY)
    val asked = if (keepsPeople) form.inUse.filter { form.shows(it, answers + kind) } else emptyList()
    picking?.let { id -> form.field(id) }?.let { field ->
        androidx.activity.compose.BackHandler { picking = null }
        mv.mns.ngo.ui.ChoicePage(field.shown, form.options(field, answers + kind).map { it to field.shownChoice(it) }, answers[field.id] as? String,
            if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answers[field.id] = it.ifEmpty { null }; fieldErrors.remove(field.id); picking = null }, onCancel = { picking = null })
        return
    }
    Page(top = { FinanceHeading(title) }) {
        if (hasNamesake) StatusText(stringResource(R.string.finance_contact_namesake), isError = true, Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.finance_contact_name), kind = InputKind.Words)
                TextInput(detail, { detail = it }, stringResource(R.string.finance_contact_detail), help = stringResource(R.string.finance_contact_detail_help))
                TextInput(place, { place = it }, stringResource(R.string.finance_contact_place), kind = InputKind.Words)
            }
        }
        if (keepsPeople) Section {
            mv.mns.ngo.ui.CheckRow(stringResource(R.string.finance_contact_is_person), stringResource(R.string.finance_contact_is_person_help), isPerson) { isPerson = it }
        }
        if (asked.isNotEmpty()) {
            SectionTitle(stringResource(R.string.finance_contact_questions))
            asked.forEach { field ->
                Section {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        mv.mns.ngo.ui.members.FieldAnswer(field = field, options = form.options(field, answers + kind), value = answers[field.id],
                            error = fieldErrors[field.id]?.let { stringResource(it) }, enabled = true,
                            focus = fieldFocus.getOrPut(field.id) { mv.mns.ngo.ui.InputFocus() }, pickModifier = Modifier,
                            onPick = { picking = field.id }) { answers[field.id] = it; fieldErrors.remove(field.id) }
                    }
                }
            }
        }
        // Left unticked where asked: a shop, company or office, so sorting contacts does not ask about it again.
        Button(onClick = {
            fieldErrors.clear()
            asked.forEach { f -> mv.mns.ngo.data.FieldInput.problem(f, answers[f.id])?.let { fieldErrors[f.id] = it } }
            if (fieldErrors.isEmpty()) {
                val values = asked.associate { it.id to mv.mns.ngo.data.FieldInput.stored(it, answers[it.id]) }.filterValues { it != null }.mapValues { it.value!! }
                onAdd(Contact("", name.trim(), detail.trim(), place.trim(), person = if (keepsPeople && isPerson) Contact.NEW_PERSON else "",
                    notPerson = keepsPeople && !isPerson, values = values))
            } else asked.firstOrNull { it.id in fieldErrors }?.let { fieldFocus[it.id]?.request() }
        },
            enabled = name.isNotBlank() && (!hasNamesake || detail.isNotBlank() || place.isNotBlank()),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.finance_contact_add)) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** Whether a new contact said to be a person is kept in People at once (Finance provides it for those who may). */
internal val LocalKeepsNewPeople = androidx.compose.runtime.compositionLocalOf { false }

/** The questions asked of Paid or paying in People, not sensitive, for a new contact (Finance provides them). */
internal val LocalPayeeQuestions = androidx.compose.runtime.compositionLocalOf { mv.mns.ngo.data.MemberForm(emptyList()) }

/** How many entries and requests name [c]. A contact nothing names may be removed. */
internal fun usesOf(c: Contact, all: List<FinanceEntry>, requests: List<MoneyRequest>): Int =
    all.count { it.contact == c.id } + requests.count { it.contact == c.id }

/**
 * Finance -> Contacts: everyone paid or paying, with how many entries name them; each opens to be
 * corrected (owner, 2026-11-01: a name added with a wrong spelling).
 */
@Composable
internal fun ContactsPage(contacts: List<Contact>, all: List<FinanceEntry>, requests: List<MoneyRequest>, focusId: String?,
                          busy: Boolean, notice: Notice?, onOpen: (String) -> Unit, onRemoveUnused: (List<Contact>) -> Unit, onBack: () -> Unit,
                          /** The register's members by id (for those who may see it), to say member or former member. */
                          people: Map<String, Person> = emptyMap(),
                          /** Contacts with a member's name, not linked yet (see [mv.mns.ngo.data.ContactMembers.sameNamed]). */
                          sameNamed: Map<String, List<Person>> = emptyMap(),
                          /** The roles of people in People who are not members, by id (see [shown]). */
                          others: Map<String, String> = emptyMap(),
                          /** Opens "Which of your contacts are people?", for those who keep people in People; null: not offered. */
                          onSortPeople: (() -> Unit)? = null) {
    var query by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf(false) }
    // Only the contacts that may be members, to check one by one (owner, 2026-11-15: someone paid joins later).
    var checking by rememberSaveable { mutableStateOf(false) }
    val toCheck = contacts.filter { it.id in sameNamed }
    // Contacts nothing names (an undone import's, from before imports kept their number): offered for removal together, asked first.
    val unused = contacts.filter { usesOf(it, all, requests) == 0 }
    val q = query.trim()
    val found = (if (checking && toCheck.isNotEmpty()) toCheck else contacts).filter { q.isEmpty() || it.described.contains(q, ignoreCase = true) }
    val change = stringResource(R.string.access_change)
    val maybeMember = stringResource(R.string.finance_contact_maybe_member)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (q.isNotEmpty()) add(ClassicRow.Line("found", pluralStringResource(R.plurals.finance_contacts_found, found.size, found.size), live = true))
        if (contacts.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.finance_contacts_empty), tone = ClassicRow.EMPTY))
        if (unused.isNotEmpty() && q.isEmpty()) {
            if (!removing) add(ClassicRow.Action("unused", pluralStringResource(R.plurals.finance_contacts_unused, unused.size, unused.size), enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("unused-sure", stringResource(R.string.finance_contacts_unused_sure, unused.joinToString(", ") { it.described }), error = true, live = true))
                add(ClassicRow.Action("unused-yes", pluralStringResource(R.plurals.finance_contacts_unused_yes, unused.size, unused.size), ClassicRow.DANGER, enabled = !busy) {
                    removing = false; onRemoveUnused(unused) })
                add(ClassicRow.Action("unused-keep", stringResource(R.string.finance_contacts_unused_keep)) { removing = false })
            }
        }
        // Contacts kept before People (a person or a shop, not said): sorted once, the person deciding each.
        val unsorted = contacts.count { it.linkedTo.isEmpty() && !it.notPerson }
        if (onSortPeople != null && unsorted > 0 && q.isEmpty())
            add(ClassicRow.Action("sort-people", pluralStringResource(R.plurals.finance_contacts_sort, unsorted, unsorted), onClick = onSortPeople))
        if (toCheck.isNotEmpty() && q.isEmpty()) {
            if (!checking) add(ClassicRow.Action("check-members", pluralStringResource(R.plurals.finance_contacts_maybe_members, toCheck.size, toCheck.size)) { checking = true })
            else {
                add(ClassicRow.Line("checking", stringResource(R.string.finance_contacts_checking_help), live = true))
                add(ClassicRow.Action("show-all", stringResource(R.string.finance_contacts_show_all)) { checking = false })
            }
        }
        found.forEach { c ->
            val uses = usesOf(c, all, requests)
            val usesWords = pluralStringResource(R.plurals.finance_contact_uses, uses, uses)
            add(ClassicRow.Item(c.id, shown(c, people, others), if (c.id in sameNamed) "$usesWords. $maybeMember" else usesWords, change) { onOpen(c.id) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), onClick = onBack))
    }
    ClassicPage(top = {
        FinanceHeading(stringResource(R.string.finance_contacts))
        TextInput(query, { query = it }, stringResource(R.string.finance_contact_search), kind = InputKind.Words,
            help = stringResource(R.string.finance_contacts_search_help))
    }, rows = rows, focusId = if (removing) "unused-sure" else if (checking) "checking" else focusId, findable = false)
}

/**
 * Correcting one contact: name, what tells them apart, where. Entries keep the name they were
 * recorded with. "Remove, added by mistake" only while no entry or request names them.
 */
@Composable
internal fun ContactEditPage(c: Contact, uses: Int, busy: Boolean, notice: Notice?, onSave: (Contact, Boolean) -> Unit, onRemove: () -> Unit, onCancel: () -> Unit,
                             money: List<Pair<String, String>> = emptyList(), moneySummary: String? = null,
                             /** How many of their payments a name would correct (written otherwise, see [FinanceMath.namedOtherwise]). */
                             namedOtherwise: (String) -> Int = { 0 },
                             /** A member of the register by id (null: not known, or not seen by this person). */
                             personOf: (String) -> Person? = { null },
                             /** Members with this contact's name who may be the same person (asked, never linked by itself). */
                             sameNamed: List<Person> = emptyList(),
                             /** The members to choose from for "This is a member" (as the choosing page offers them). */
                             memberChoices: List<Contact> = emptyList(),
                             /** "No, someone else": not asked about this member again. */
                             onNotThem: (Person) -> Unit = {},
                             /** Someone in People who is not a member, by id: their name and roles (null: not known, or not seen). */
                             otherOf: (String) -> Pair<String, String>? = { null },
                             /** The groups this person may add people to (id to name), offered for a contact linked to no one. */
                             addTo: List<Pair<String, String>> = emptyList(),
                             onAddTo: (String) -> Unit = {},
                             /** Their details from their one record in People (question to answer), when linked and readable. */
                             recordDetails: List<Pair<String, String>> = emptyList(),
                             /** Opens their record in People (null: not linked, or this person may not see People). */
                             onOpenRecord: (() -> Unit)? = null,
                             /** Paid or paying's questions: answered here for a shop, company or office (kept with the contact). */
                             questions: mv.mns.ngo.data.MemberForm = mv.mns.ngo.data.MemberForm(emptyList())) {
    var name by rememberSaveable(c.id) { mutableStateOf(c.name) }
    var detail by rememberSaveable(c.id) { mutableStateOf(c.detail) }
    var place by rememberSaveable(c.id) { mutableStateOf(c.place) }
    var wellWisher by rememberSaveable(c.id) { mutableStateOf(c.wellWisher) }
    var confirming by rememberSaveable(c.id) { mutableStateOf(false) }
    // On by default: a name is corrected to be right everywhere.
    var alsoPayments by rememberSaveable(c.id) { mutableStateOf(true) }
    val toCorrect = if (name.isBlank()) 0 else namedOtherwise(name)
    // The member this contact is: changed here, kept with Save (with the register's name, offered on their payments too).
    var memberId by rememberSaveable(c.id) { mutableStateOf(c.member) }
    // Or someone in People who is not a member (a volunteer...): one link or the other, never both.
    var personId by rememberSaveable(c.id) { mutableStateOf(c.person) }
    var picking by rememberSaveable(c.id) { mutableStateOf(false) }
    // A shop, company or office: its answers to Paid or paying's questions, kept with the contact (owner, 2026-12-06).
    val answers = androidx.compose.runtime.remember(c.id) { androidx.compose.runtime.mutableStateMapOf<String, Any?>().apply { putAll(c.values) } }
    val fieldErrors = androidx.compose.runtime.remember(c.id) { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    var pickingField by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val company = mapOf(mv.mns.ngo.data.FixedCondition.PAYEE_KIND to mv.mns.ngo.data.FixedCondition.COMPANY)
    pickingField?.let { id -> questions.field(id) }?.let { field ->
        BackHandler { pickingField = null }
        mv.mns.ngo.ui.ChoicePage(field.shown, questions.options(field, answers + company).map { it to field.shownChoice(it) }, answers[field.id] as? String,
            if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answers[field.id] = it.ifEmpty { null }; fieldErrors.remove(field.id); pickingField = null }, onCancel = { pickingField = null })
        return
    }
    fun link(p: Person) { memberId = p.id; personId = ""; name = p.name }
    fun linkTo(id: String) {
        personOf(id)?.let { link(it); return }
        otherOf(id)?.let { (n, _) -> personId = id; memberId = ""; name = n }
    }
    if (picking) {
        BackHandler { picking = false }
        MemberChoicePage(c.name, memberChoices, onPick = { id -> linkTo(id); picking = false }, onCancel = { picking = false })
        return
    }
    val member = memberId.takeIf { it.isNotEmpty() }?.let(personOf)
    val other = personId.takeIf { it.isNotEmpty() }?.let(otherOf)
    Page(top = { FinanceHeading(c.name) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        // Who they are in the register: linked (member or former member), may be (same name, asked), or not.
        when {
            memberId.isNotEmpty() || personId.isNotEmpty() -> {
                Text(when {
                    personId.isNotEmpty() -> other?.let { (n, roles) -> stringResource(R.string.finance_contact_person_is, n, roles) }
                        ?: stringResource(R.string.finance_contact_person_help)
                    member == null -> stringResource(R.string.finance_contact_member_help)
                    member.current -> stringResource(R.string.finance_contact_member_is, member.name)
                    member.leftOn.isNotEmpty() -> stringResource(R.string.finance_contact_former_member_on, member.name, mv.mns.ngo.ui.Dates.shown(member.leftOn))
                    else -> stringResource(R.string.finance_contact_former_member, member.name)
                }, modifier = Modifier.padding(horizontal = 4.dp))
                if (memberId != c.member || personId != c.person) StatusText(stringResource(R.string.finance_contact_linked_save), isError = false, Modifier.padding(horizontal = 4.dp))
                else {
                    // One person, one record (owner, 2026-12-06): their phone, island and the rest as People keeps them.
                    if (recordDetails.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.finance_contact_from_record))
                        Section {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                recordDetails.forEach { (q, a) -> Text(stringResource(R.string.finance_contact_record_line, q, a), style = MaterialTheme.typography.bodyLarge) }
                            }
                        }
                    }
                    onOpenRecord?.let { open ->
                        Button(onClick = open, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.finance_contact_open_record))
                        }
                    }
                }
                OutlinedButton(onClick = { memberId = ""; personId = "" }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.finance_contact_unlink))
                }
            }
            else -> {
                if (c.linkedTo.isNotEmpty()) StatusText(stringResource(R.string.finance_contact_unlinked_save), isError = false, Modifier.padding(horizontal = 4.dp))
                sameNamed.forEach { p ->
                    Section {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Their joining date helps tell namesakes apart.
                            val joined = p.joinedOn.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.finance_contact_joined_on, mv.mns.ngo.ui.Dates.shown(it)) }
                            Text(stringResource(R.string.finance_contact_same_as, listOfNotNull(p.name, joined).joinToString(" ")))
                            Button(onClick = { link(p) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(stringResource(R.string.finance_contact_same_yes))
                            }
                            OutlinedButton(onClick = { onNotThem(p) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(stringResource(R.string.finance_contact_same_no))
                            }
                        }
                    }
                }
                if (memberChoices.isNotEmpty()) OutlinedButton(onClick = { picking = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(if (memberChoices.any { it.person.isNotEmpty() }) R.string.finance_contact_is_someone else R.string.finance_contact_is_a_member))
                }
                // Someone not kept anywhere yet (not a shop): kept in People, in a group of the organisation's, and
                // linked, so their details are filled in there (owner, 2026-12-01).
                if (addTo.isNotEmpty() && c.linkedTo.isEmpty() && c.id.isNotEmpty()) mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.finance_contact_add_to_people),
                    addTo, null, !busy, onSelect = onAddTo)
            }
        }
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
                // Linked to someone, their details live on their record; here only what is Finance's alone (a bank account).
                val linked = memberId.isNotEmpty() || personId.isNotEmpty()
                TextInput(detail, { detail = it }, stringResource(R.string.finance_contact_detail),
                    help = stringResource(if (linked) R.string.finance_contact_detail_linked_help else R.string.finance_contact_detail_help), enabled = !busy)
                if (!linked || place.isNotBlank()) TextInput(place, { place = it }, stringResource(R.string.finance_contact_place), kind = InputKind.Words, enabled = !busy)
            }
        }
        // A shop, company or office (not linked to anyone): Paid or paying's questions for it, answered here.
        val ownAsked = if (memberId.isEmpty() && personId.isEmpty() && c.notPerson) questions.inUse.filter { questions.shows(it, answers + company) } else emptyList()
        if (ownAsked.isNotEmpty()) {
            SectionTitle(stringResource(R.string.finance_contact_questions))
            ownAsked.forEach { field -> androidx.compose.runtime.key(field.id) {
                Section {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        mv.mns.ngo.ui.members.FieldAnswer(field = field, options = questions.options(field, answers + company), value = answers[field.id],
                            error = fieldErrors[field.id]?.let { stringResource(it) }, enabled = !busy,
                            focus = androidx.compose.runtime.remember(field.id) { mv.mns.ngo.ui.InputFocus() }, pickModifier = Modifier,
                            onPick = { pickingField = field.id }) { answers[field.id] = it; fieldErrors.remove(field.id) }
                    }
                }
            } }
        }
        Section {
            mv.mns.ngo.ui.CheckRow(stringResource(R.string.finance_contact_well_wisher), stringResource(R.string.finance_contact_well_wisher_help), wellWisher, !busy) { wellWisher = it }
        }
        // Their payments written with another spelling (also when the contact was corrected before and they were not).
        if (toCorrect > 0) Section {
            mv.mns.ngo.ui.CheckRow(pluralStringResource(R.plurals.finance_contact_rename_payments, toCorrect, toCorrect),
                stringResource(R.string.finance_contact_rename_payments_help), alsoPayments, !busy) { alsoPayments = it }
        }
        Button(onClick = {
            fieldErrors.clear()
            ownAsked.forEach { f -> mv.mns.ngo.data.FieldInput.problem(f, answers[f.id])?.let { fieldErrors[f.id] = it } }
            if (fieldErrors.isEmpty()) {
                // Answers to questions not shown now (another condition) stay as they were.
                val values = c.values.filterKeys { k -> ownAsked.none { it.id == k } } +
                    ownAsked.associate { it.id to mv.mns.ngo.data.FieldInput.stored(it, answers[it.id]) }.filterValues { it != null }.mapValues { it.value!! }
                onSave(c.copy(name = name.trim(), detail = detail.trim(), place = place.trim(), wellWisher = wellWisher, member = memberId, person = personId,
                    notMembers = c.notMembers - memberId, values = values), alsoPayments && toCorrect > 0)
            }
        },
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

/**
 * "This is a member": choosing the member a contact is, found by typing part of a name, namesakes told apart by what the
 * members list shows. Android's own list, as the choosing page for payments.
 */
@Composable
private fun MemberChoicePage(contactName: String, choices: List<Contact>, onPick: (String) -> Unit, onCancel: () -> Unit) {
    var query by rememberSaveable { mutableStateOf(contactName) }
    val q = query.trim()
    val found = choices.filter { q.isEmpty() || it.described.contains(q, ignoreCase = true) }
    val choose = stringResource(R.string.choice_choose)
    val rows = buildList {
        add(ClassicRow.Line("found", pluralStringResource(R.plurals.finance_members_found, found.size, found.size), live = true))
        found.forEach { m -> add(ClassicRow.Item(m.linkedTo, m.described, null, choose) { onPick(m.linkedTo) }) }
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = {
        FinanceHeading(stringResource(if (choices.any { it.person.isNotEmpty() }) R.string.finance_contact_which_person else R.string.finance_contact_which_member, contactName))
        TextInput(query, { query = it }, stringResource(R.string.finance_member_search), kind = InputKind.Words)
    }, rows = rows, findable = false)
}

/**
 * "Which of your contacts are people?" (owner, 2026-12-01): every contact linked to no one, each with a tick. Names that
 * look like a shop, company or other body start unticked, the others ticked; the person corrects any. One that may be
 * a member is listed apart, to check in Contacts first. Keeping puts the ticked ones in People, in Paid or paying, linked.
 */
@Composable
internal fun SortContactsPage(contacts: List<Contact>, sameNamed: Set<String>, busy: Boolean, notice: Notice?,
                              onKeep: (people: List<Contact>, notPeople: List<Contact>) -> Unit, onBack: () -> Unit) {
    // Only those not sorted yet: one said to be a shop or company is not asked about again.
    val candidates = contacts.filter { it.linkedTo.isEmpty() && !it.notPerson && it.id !in sameNamed }.sortedBy { it.name.lowercase() }
    var ticked by rememberSaveable { mutableStateOf(candidates.filter { !mv.mns.ngo.data.ContactKinds.looksLikeBody(it.name) }.map { it.id }) }
    val chosen = candidates.filter { it.id in ticked }
    val bodyWords = stringResource(R.string.finance_sort_looks_body)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.finance_sort_intro)))
        candidates.forEach { c ->
            add(ClassicRow.Toggle(c.id, c.described, bodyWords.takeIf { mv.mns.ngo.data.ContactKinds.looksLikeBody(c.name) }, c.id in ticked, !busy) { on ->
                ticked = if (on) ticked + c.id else ticked - c.id
            })
        }
        val maybe = contacts.filter { it.linkedTo.isEmpty() && !it.notPerson && it.id in sameNamed }
        if (maybe.isNotEmpty()) {
            add(ClassicRow.Heading("h-maybe", stringResource(R.string.finance_sort_maybe_members)))
            maybe.forEach { add(ClassicRow.Line("maybe-" + it.id, it.described)) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.finance_back), enabled = !busy, onClick = onBack))
    }
    // The button stays at the top, out of the list: after checking a long list it is one step away (owner, 2026-12-01).
    ClassicPage(top = {
        FinanceHeading(stringResource(R.string.finance_sort_heading))
        Button(onClick = { onKeep(chosen, candidates.filter { it.id !in ticked }) }, enabled = !busy && candidates.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.finance_sort_save, chosen.size, candidates.size - chosen.size))
        }
    }, rows = rows)
}
