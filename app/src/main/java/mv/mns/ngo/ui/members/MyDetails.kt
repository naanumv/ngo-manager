package mv.mns.ngo.ui.members

import mv.mns.ngo.ui.forWords
import mv.mns.ngo.ui.shown
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ChangeRequest
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PhotosSource
import mv.mns.ngo.data.Seen
import mv.mns.ngo.data.SelfChanges
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.data.Skill
import mv.mns.ngo.data.SkillsSource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.readAsOne
import mv.mns.ngo.ui.spoken

/** What a suggestion changes, said plainly: "Phone: 7771234 → 7779999; Email: a@b.mv added". */
@Composable
fun changeSummary(form: MemberForm, beforeName: String, before: Map<String, Any>, changes: Map<String, Any>): String =
    changes.map { (id, value) ->
        if (id == ChangeRequest.NAME) return@map stringResource(R.string.import_change_replaced, stringResource(R.string.member_name), beforeName, value.toString())
        if (id == ChangeRequest.PHOTO) return@map stringResource(R.string.photo_new)
        val field = form.field(id) ?: return@map ""
        val new = shownValue(field, value)
        val old = shownValue(field, before[id])
        when {
            new == null -> stringResource(R.string.change_removed, field.shown, old.orEmpty())
            old == null -> stringResource(R.string.import_change_added, field.shown, new)
            else -> stringResource(R.string.import_change_replaced, field.shown, old, new)
        }
    }.filter { it.isNotEmpty() }.joinToString("; ")

/**
 * "My details" (from the Menu): a member's own record as the member form, sent for approval
 * instead of saved. Suggestions still waiting are said at the top of the result.
 */
@Composable
fun MyDetailsArea(self: SelfServiceSource, people: PeopleSource, membership: Membership, actor: Actor, memberId: String, onBack: () -> Unit,
                  /** Whether they sign documents; others see their signature only if they already have one, to take it off. */
                  signs: Boolean = true,
                  skillsSource: SkillsSource = SkillsSource(), photosSource: PhotosSource = PhotosSource()) {
    var form by remember { mutableStateOf<MemberForm?>(null) }
    var record by remember { mutableStateOf<Pair<Person, Map<String, Any>>?>(null) }
    var waiting by remember { mutableStateOf<List<ChangeRequest>>(emptyList()) }
    var answered by remember { mutableStateOf<List<ChangeRequest>>(emptyList()) }
    val context = LocalContext.current
    var problem by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var editing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val orgId = membership.orgId
    // One's skills (owner, 2026-12-18): listed by the member, no approval needed; a skill opens its own page.
    var skills by remember { mutableStateOf<List<Skill>>(emptyList()) }
    var skillPage by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(orgId, memberId) { skillsSource.watch(orgId, memberId).collect { answer -> answer.getOrNull()?.let { skills = it } } }
    // One's photo (owner, 2026-12-18), where the organisation has photos; a new one is sent for approval like other changes.
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var photoPage by rememberSaveable { mutableStateOf(false) }
    val photosOn = form?.photos == true
    LaunchedEffect(orgId, memberId, photosOn) {
        if (photosOn) photosSource.watch(orgId, memberId).collect { answer -> answer.getOrNull().let { photo = it } }
    }

    // Live (data/Live.kt): an approval or a change by someone responsible shows here at once.
    LaunchedEffect(orgId, memberId) { people.watchForm(orgId).collect { answer -> answer.getOrNull()?.let { form = it } } }
    LaunchedEffect(orgId, memberId) {
        self.watchMyRecord(orgId, memberId).collect { answer ->
            answer.fold({ record = it; problem = null }, { problem = messageForDatabaseError(it) })
        }
    }
    LaunchedEffect(orgId, memberId) { self.watchMine(orgId, actor.email).collect { answer -> answer.getOrNull()?.let { waiting = it } } }
    LaunchedEffect(orgId, memberId) {
        self.watchDecided(orgId, actor.email).collect { answer ->
            answer.getOrNull()?.let { answered = it.take(ANSWERED_SHOWN) }
            // Seen now, so "Waiting for you" on Home stops mentioning these answers.
            Seen.now(context, orgId, actor.email)
        }
    }

    val shownForm = form
    val shownRecord = record
    if (editing && shownForm != null && shownRecord != null) {
        val (person, values) = shownRecord
        BackHandler(enabled = !busy) { editing = false }
        MemberEditScreen(
            form = shownForm, existing = person, existingValues = values, busy = busy, notice = notice, selfService = true,
            onSave = { name, _, answers, _ ->
                val changes = SelfChanges.between(shownForm, person.name, name, values, answers)
                if (changes.isEmpty()) {
                    notice = Notice(R.string.my_details_nothing, isError = false)
                } else {
                    busy = true
                    notice = null
                    scope.launch {
                        when (val result = self.suggest(orgId, memberId, person.name, changes, actor)) {
                            ActionResult.Done -> { notice = Notice(R.string.my_details_sent, isError = false); editing = false }
                            is ActionResult.Problem -> notice = Notice(result.message)
                        }
                        busy = false
                    }
                }
            },
            onCancel = { editing = false }
        )
        return
    }

    val recordName = shownRecord?.first?.name
    if (photoPage && shownForm != null && recordName != null) {
        MyPhotoPage(orgId, memberId, recordName, photo, waiting = waiting.any { ChangeRequest.PHOTO in it.changes },
            rules = shownForm.photoRules, approval = shownForm.photoApproval, actor = actor, self = self, photos = photosSource,
            onDone = { photoPage = false })
        return
    }
    val openSkill = skillPage
    if (openSkill != null && recordName != null) {
        if (openSkill == ADD_SKILL) AddSkillPage(orgId, memberId, recordName, skills, actor, skillsSource, onDone = { skillPage = null })
        else skills.firstOrNull { it.name == openSkill }?.let { skill ->
            SkillPage(orgId, memberId, recordName, skills, skill, isNew = false, actor, skillsSource, onDone = { skillPage = null })
        } ?: LaunchedEffect(openSkill) { skillPage = null } // removed meanwhile (from another phone)
        return
    }

    BackHandler(onBack = onBack)
    Page(top = { Heading(stringResource(R.string.my_details_heading)) }) {
        if (notice != null) StatusText(notice!!.spoken(), notice!!.isError, Modifier.padding(horizontal = 4.dp))
        when {
            problem != null -> StatusText(stringResource(problem!!), isError = true)
            shownForm == null || shownRecord == null -> StatusText(stringResource(R.string.working), isError = false)
            else -> {
                val (person, values) = shownRecord
                Section {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).readAsOne(person.name,
                            stringResource(if (person.current) R.string.member_status_current else R.string.member_status_former))
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        if (shownForm.photos) Avatar(photo, person.name, 112.dp, modifier = Modifier.padding(bottom = 8.dp))
                        Text(person.name, style = MaterialTheme.typography.titleLarge.forWords(person.name))
                        Text(stringResource(if (person.current) R.string.member_status_current else R.string.member_status_former),
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (shownForm.photos) OutlinedButton(onClick = { notice = null; photoPage = true }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(if (photo != null) R.string.my_photo_change else R.string.my_photo_add))
                }
                // One's member card (owner, 2026-12-18): read aloud, shown or shared where membership is asked for.
                MemberCardSection(memberCardOf(membership.name.orEmpty(), person, values, shownForm, photo),
                    mv.mns.ngo.ui.documents.rememberOrgLook(orgId)) { notice = it }
                // One's signature (owner, 2026-12-20), for the documents one signs.
                MySignatureSection(orgId, person.name, actor, signs)
                // One's fee card (owner, 2026-12-19), where the organisation takes fees.
                if (membership.has(mv.mns.ngo.data.Feature.Fees))
                    mv.mns.ngo.ui.fees.MyFeesSection(orgId, memberId, shownForm.categories?.let { f -> values[f.id] as? String }.orEmpty(),
                        person.joinedOn, person.leftOn, myName = person.name, orgName = membership.name.orEmpty())
                DetailsList(shownForm, values)
                if (waiting.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.my_details_waiting_heading))
                    waiting.forEach { request -> key(request.id) {
                        StatusText(changeSummary(shownForm, person.name, values, request.changes), isError = false, Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
                if (answered.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.my_details_answered_heading))
                    answered.forEach { request -> key(request.id) {
                        val what = changedNames(shownForm, request.changes)
                        Text(
                            stringResource(if (request.status == ChangeRequest.APPROVED) R.string.my_details_approved else R.string.my_details_not_approved, what),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        )
                        }
                    }
                }
                Button(onClick = { notice = null; editing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.my_details_suggest))
                }
                MySkillsSection(skills, enabled = !busy, onOpen = { skillPage = it }, onAdd = { skillPage = ADD_SKILL })
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.menu_close))
        }
    }
}

/**
 * Suggestions waiting for approval, each with the member, what would change ("from → to") and
 * Approve or Reject. Approving saves the change as any change by hand, recording who asked.
 */
@Composable
fun RequestsScreen(
    form: MemberForm,
    requests: List<Triple<ChangeRequest, Person, Map<String, Any>>>?,
    busy: Boolean,
    notice: Notice?,
    onDecide: (Triple<ChangeRequest, Person, Map<String, Any>>, Boolean) -> Unit,
    /** Opened from Home, so Back says where it really goes. */
    fromHome: Boolean = false,
    onBack: () -> Unit
) {
    Page(top = { Heading(stringResource(R.string.requests_heading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        when {
            requests == null -> StatusText(stringResource(R.string.working), isError = false)
            requests.isEmpty() -> StatusText(stringResource(R.string.requests_none), isError = false, Modifier.padding(horizontal = 4.dp))
            else -> requests.forEach { item -> key(item.first.id) {
                val (request, person, before) = item
                SectionTitle(person.name)
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.requests_asked_by, request.email), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(changeSummary(form, person.name, before, request.changes), style = MaterialTheme.typography.bodyLarge)
                        // A new photo is approved by looking at it (its rules are in Set up members).
                        (request.changes[ChangeRequest.PHOTO] as? com.google.firebase.firestore.Blob)?.let { blob ->
                            val bytes = remember(request.id) { blob.toBytes() }
                            Avatar(bytes, person.name, 160.dp, description = stringResource(R.string.photo_new_of, person.name),
                                modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally))
                        }
                        Button(onClick = { onDecide(item, true) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.requests_approve_named, person.name))
                        }
                        OutlinedButton(onClick = { onDecide(item, false) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.requests_reject_named, person.name))
                        }
                    }
                }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (fromHome) R.string.back_to_home else R.string.back_to_members))
        }
    }
}

/** Which skill page is open on My profile when adding one (a skill's own name never starts with "+"). */
private const val ADD_SKILL = "+add"

/** How many answered suggestions My details lists: the latest are what a member wants to know. */
private const val ANSWERED_SHOWN = 5

/** The names of what a suggestion changed, for example "Phone, Island". */
@Composable
private fun changedNames(form: MemberForm, changes: Map<String, Any>): String {
    val name = stringResource(R.string.member_name)
    val photo = stringResource(R.string.photo_word)
    return changes.keys.mapNotNull { id ->
        when (id) {
            ChangeRequest.NAME -> name
            ChangeRequest.PHOTO -> photo
            else -> form.field(id)?.shown
        }
    }.joinToString(", ")
}
