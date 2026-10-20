package mv.mns.ngo.ui.members

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonInput
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.readAsOne

/** The members register, as loaded from the server. */
sealed interface MembersList {
    data object Loading : MembersList
    data class Loaded(val list: List<Person>) : MembersList
    data class Problem(val message: Int) : MembersList
}

/**
 * The members register: current members, then former members, with a search by name. Every
 * member is a button that opens their details. [returnTo] is the member just opened, so focus
 * goes back to that row.
 */
@Composable
fun MembersListScreen(
    state: MembersList,
    canEdit: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: () -> Unit,
    onOpen: (Person) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    Page {
        Heading(stringResource(R.string.members_heading))
        if (canEdit) {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.members_add))
            }
        }
        if (notice != null) StatusText(stringResource(notice.text), notice.isError, Modifier.padding(horizontal = 4.dp))
        when (state) {
            MembersList.Loading -> StatusText(stringResource(R.string.working), isError = false)
            is MembersList.Problem -> Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusText(stringResource(state.message), isError = true)
                    Button(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.check_again))
                    }
                }
            }
            is MembersList.Loaded -> {
                val current = state.list.filter { it.current }
                val former = state.list.filter { !it.current }
                if (state.list.isNotEmpty()) {
                    TextInput(
                        value = query,
                        onValueChange = { query = it },
                        label = stringResource(R.string.members_search),
                        kind = InputKind.Words
                    )
                }
                val shownCurrent = PersonInput.matching(current, query)
                val shownFormer = PersonInput.matching(former, query)
                // Spoken when it changes, so a screen reader user hears how many match while typing.
                StatusText(
                    when {
                        state.list.isEmpty() -> stringResource(R.string.members_none)
                        query.isBlank() -> stringResource(R.string.members_count, current.size)
                        shownCurrent.isEmpty() && shownFormer.isEmpty() -> stringResource(R.string.members_no_match)
                        else -> stringResource(R.string.members_found, shownCurrent.size + shownFormer.size)
                    },
                    isError = false,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                if (shownCurrent.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.members_current))
                    PersonRows(shownCurrent, returnTo, onOpen)
                }
                if (shownFormer.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.members_former))
                    PersonRows(shownFormer, returnTo, onOpen)
                }
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_home))
        }
    }
}

@Composable
private fun PersonRows(list: List<Person>, returnTo: String?, onOpen: (Person) -> Unit) {
    val returnFocus = remember { FocusRequester() }
    val openLabel = stringResource(R.string.org_open)
    Section {
        list.forEachIndexed { index, person ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val contact = listOf(person.phone, person.email).filter { it.isNotBlank() }.joinToString(", ")
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (person.id == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                    .clickable(onClickLabel = openLabel, role = Role.Button) { onOpen(person) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(person.name, style = MaterialTheme.typography.titleMedium)
                if (contact.isNotEmpty()) {
                    Text(contact, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    LaunchedEffect(returnTo, list) {
        if (returnTo != null && list.any { it.id == returnTo }) runCatching { returnFocus.requestFocus() }
    }
}

/**
 * One member: a form for those who may change the register ([canEdit]), otherwise the details to
 * read. [existing] is null when adding a member. A former member is kept, never deleted.
 */
@Composable
fun MemberScreen(
    existing: Person?,
    canEdit: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (Person) -> Unit,
    onBack: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(existing?.phone.orEmpty()) }
    var email by rememberSaveable { mutableStateOf(existing?.email.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var current by rememberSaveable { mutableStateOf(existing?.current ?: true) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    val nameFocus = remember { InputFocus() }
    val phoneFocus = remember { InputFocus() }
    val emailFocus = remember { InputFocus() }
    val noteFocus = remember { InputFocus() }

    fun save() {
        nameError = PersonInput.nameProblem(name)
        emailError = PersonInput.emailProblem(email)
        when {
            nameError != null -> nameFocus.request()
            emailError != null -> emailFocus.request()
            else -> onSave(Person(existing?.id.orEmpty(), name, phone, email, note, current))
        }
    }

    Page {
        Heading(existing?.name ?: stringResource(R.string.members_add))
        if (canEdit) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextInput(name, { name = it; nameError = null }, stringResource(R.string.member_name),
                        kind = InputKind.Words, error = nameError?.let { stringResource(it) }, enabled = !busy,
                        focus = nameFocus, onNext = { phoneFocus.request(showKeyboard = true) })
                    TextInput(phone, { phone = it }, stringResource(R.string.member_phone),
                        kind = InputKind.Phone, enabled = !busy,
                        focus = phoneFocus, onNext = { emailFocus.request(showKeyboard = true) })
                    TextInput(email, { email = it; emailError = null }, stringResource(R.string.member_email),
                        kind = InputKind.Email, error = emailError?.let { stringResource(it) }, enabled = !busy,
                        focus = emailFocus, onNext = { noteFocus.request(showKeyboard = true) })
                    TextInput(note, { note = it }, stringResource(R.string.member_note),
                        help = stringResource(R.string.member_note_help), enabled = !busy,
                        focus = noteFocus, onDone = { save() })
                }
            }
            if (existing != null) {
                Section {
                    CheckRow(
                        title = stringResource(R.string.member_current_title),
                        description = stringResource(R.string.member_current_description),
                        checked = current,
                        enabled = !busy
                    ) { current = it }
                }
            }
            Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
            }
            when {
                busy -> StatusText(stringResource(R.string.working), isError = false)
                notice != null -> StatusText(stringResource(notice.text), notice.isError)
            }
        } else if (existing != null) {
            Section {
                Detail(stringResource(R.string.member_phone), existing.phone)
                Detail(stringResource(R.string.member_email), existing.email)
                Detail(stringResource(R.string.member_note), existing.note)
                Detail(
                    stringResource(R.string.member_status),
                    stringResource(if (existing.current) R.string.member_status_current else R.string.member_status_former)
                )
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_members))
        }
    }
}

/** A read-only detail, read as one item: "Phone: 7771234". Empty details say so. */
@Composable
private fun Detail(label: String, value: String) {
    val shown = value.ifBlank { stringResource(R.string.member_not_given) }
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .readAsOne("$label: $shown")
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(shown, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
    )
}
