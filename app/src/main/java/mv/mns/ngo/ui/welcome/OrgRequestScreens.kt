package mv.mns.ngo.ui.welcome

import mv.mns.ngo.ui.forWords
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.OrgRequest
import mv.mns.ngo.data.OrgRequestInput
import mv.mns.ngo.data.OrgRequestsSource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * On the sign-in screen, for someone whose organisation is not in the app yet (owner, 2026-11-10): they sign in
 * with the future owner's Google account (so the email is proven) and send a request to the platform admin.
 */
@Composable
fun RegisterOrganisationSection(busy: Boolean, onRegister: () -> Unit) {
    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.org_request_heading), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.org_request_intro), style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = onRegister, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.org_request_start))
            }
        }
    }
}

/**
 * Signed in, in no organisation yet, asking to register one: the form, or the request's answer, live. When it is
 * approved the person's organisation opens by itself (the signed-in area sees the new access).
 */
@Composable
fun OrgRequestArea(person: SignedInPerson, onSignOut: () -> Unit, source: OrgRequestsSource = OrgRequestsSource()) {
    var mine by remember { mutableStateOf<OrgRequest?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Notice?>(null) }
    // After a decline: the form again, filled in as it was sent.
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(person.uid) {
        source.watchMine(person.uid).collect { answer ->
            answer.fold({ mine = it; loaded = true }, { problem = Notice(messageForDatabaseError(it)); loaded = true })
        }
    }
    val request = mine
    when {
        !loaded -> Page { StatusText(stringResource(R.string.working), isError = false) }
        request == null || (request.status == OrgRequest.DECLINED && editing) ->
            OrgRequestForm(person, request, source, problem, onSent = { editing = false }, onSignOut = onSignOut)
        else -> OrgRequestAnswer(request, onSendAgain = { editing = true }, onSignOut = onSignOut)
    }
}

@Composable
private fun OrgRequestForm(
    person: SignedInPerson,
    before: OrgRequest?,
    source: OrgRequestsSource,
    loadProblem: Notice?,
    onSent: () -> Unit,
    onSignOut: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(before?.name.orEmpty()) }
    var registration by rememberSaveable { mutableStateOf(before?.registration.orEmpty()) }
    var ownerName by rememberSaveable { mutableStateOf(before?.ownerName ?: person.name.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(before?.phone.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(before?.notes.orEmpty()) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var ownerError by remember { mutableStateOf<Int?>(null) }
    var phoneError by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf(loadProblem) }
    val nameFocus = remember { InputFocus() }
    val ownerFocus = remember { InputFocus() }
    val phoneFocus = remember { InputFocus() }
    val scope = rememberCoroutineScope()
    // The platform's own questions (owner, 2026-12-18), as the platform admins set them, with their conditions.
    var form by remember { mutableStateOf(mv.mns.ngo.data.MemberForm(emptyList())) }
    LaunchedEffect(Unit) { mv.mns.ngo.data.PlatformSource().watchRequestForm().collect { a -> a.getOrNull()?.let { form = it } } }
    val answers = remember { androidx.compose.runtime.mutableStateMapOf<String, Any?>().apply { putAll(before?.answers.orEmpty()) } }
    val answerErrors = remember { androidx.compose.runtime.mutableStateMapOf<String, Int>() }
    val answerFocus = remember { mutableMapOf<String, InputFocus>() }
    val asked = form.inUse.filter { form.shows(it, answers) }

    Page(top = { PageTitle(stringResource(R.string.org_request_heading)) }) {
        Text(stringResource(R.string.org_request_form_intro, person.email), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(name, { name = it; nameError = null }, stringResource(R.string.org_request_name),
                    kind = InputKind.Words, error = nameError?.let { stringResource(it) }, enabled = !busy, focus = nameFocus)
                TextInput(registration, { registration = it }, stringResource(R.string.org_request_registration_label),
                    help = stringResource(R.string.org_request_registration_help), enabled = !busy)
                TextInput(ownerName, { ownerName = it; ownerError = null }, stringResource(R.string.org_request_owner_name),
                    kind = InputKind.Words, error = ownerError?.let { stringResource(it) }, enabled = !busy, focus = ownerFocus)
                TextInput(phone, { phone = it; phoneError = null }, stringResource(R.string.org_request_phone_label),
                    kind = InputKind.Phone, error = phoneError?.let { stringResource(it) }, enabled = !busy, focus = phoneFocus)
                TextInput(notes, { notes = it }, stringResource(R.string.org_request_notes), kind = InputKind.Lines, enabled = !busy)
            }
        }
        if (asked.isNotEmpty()) mv.mns.ngo.ui.SectionTitle(stringResource(R.string.org_request_more_heading))
        asked.forEach { field ->
            Section {
                Column(Modifier.padding(vertical = 8.dp)) {
                    val options = form.options(field, answers)
                    val error = answerErrors[field.id]?.let { stringResource(it) }
                    // A long list (or the countries) chosen by searching, on its own page, as everywhere in the app.
                    if (field.type == mv.mns.ngo.data.FieldType.Country || (field.type == mv.mns.ngo.data.FieldType.Choice &&
                            options.size > mv.mns.ngo.data.FormField.SHORT_LIST)) Column(Modifier.padding(horizontal = 16.dp)) {
                        mv.mns.ngo.ui.DropDownChoice(if (field.required) stringResource(R.string.field_required_label, field.shown) else field.shown,
                            options.map { it to field.shownChoice(it) }, answers[field.id] as? String, !busy, error = error, search = true) {
                            answers[field.id] = it; answerErrors.remove(field.id) }
                    } else mv.mns.ngo.ui.members.FieldAnswer(field, options, answers[field.id], error, !busy, answerFocus.getOrPut(field.id) { InputFocus() },
                        Modifier, onPick = {}) { answers[field.id] = it; answerErrors.remove(field.id) }
                }
            }
        }
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    nameError = OrgRequestInput.nameProblem(name)
                    ownerError = OrgRequestInput.ownerNameProblem(ownerName)
                    phoneError = OrgRequestInput.phoneProblem(phone)
                    answerErrors.clear()
                    asked.forEach { f -> mv.mns.ngo.data.FieldInput.problem(f, answers[f.id])?.let { answerErrors[f.id] = it } }
                    when {
                        nameError != null -> nameFocus.request()
                        ownerError != null -> ownerFocus.request()
                        phoneError != null -> phoneFocus.request()
                        answerErrors.isNotEmpty() -> asked.firstOrNull { it.id in answerErrors }?.let { answerFocus[it.id]?.request() }
                        else -> {
                            busy = true
                            notice = null
                            scope.launch {
                                when (val result = source.send(person.uid, person.email,
                                    OrgRequest(person.uid, person.email, name, registration, ownerName, phone, notes,
                                        answers = asked.associate { it.id to mv.mns.ngo.data.FieldInput.stored(it, answers[it.id]) }
                                            .filterValues { it != null }.mapValues { it.value!! }))) {
                                    ActionResult.Done -> onSent()
                                    is ActionResult.Problem -> notice = Notice(result.message)
                                }
                                busy = false
                            }
                        }
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.org_request_send))
                }
                when {
                    busy -> StatusText(stringResource(R.string.working), isError = false)
                    notice != null -> notice?.let { StatusText(it.spoken(), it.isError) }
                }
            }
        }
        OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.sign_out))
        }
    }
}

@Composable
internal fun OrgRequestAnswer(request: OrgRequest, onSendAgain: () -> Unit, onSignOut: () -> Unit) {
    Page(top = {
        PageTitle(stringResource(when (request.status) {
            OrgRequest.DECLINED -> R.string.org_request_declined_heading
            OrgRequest.APPROVED -> R.string.org_request_approved_heading
            else -> R.string.org_request_waiting_heading
        }))
    }) {
        Text(
            when (request.status) {
                OrgRequest.DECLINED -> stringResource(R.string.org_request_declined_body, request.name, request.reason)
                OrgRequest.APPROVED -> stringResource(R.string.org_request_approved_body, request.name)
                else -> stringResource(R.string.org_request_waiting_body, request.name)
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        if (request.status == OrgRequest.DECLINED) {
            Button(onClick = onSendAgain, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.org_request_send_again))
            }
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.sign_out))
        }
    }
}

@Composable
private fun PageTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}
