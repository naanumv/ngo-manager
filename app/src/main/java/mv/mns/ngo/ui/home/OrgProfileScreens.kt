package mv.mns.ngo.ui.home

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.Achievement
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.MemberCounts
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OrgProfile
import mv.mns.ngo.data.OrgProfileSource
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.members.Heading
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * The organisation's profile (owner, 2026-12-20), opened from Home: what it is for (mission, vision), who it is (names,
 * founded, registration, address and contacts), how many members it has (in each category) and what it has achieved.
 * Every member sees it; those who run the organisation change it.
 */
@Composable
fun OrgProfileArea(membership: Membership, actor: Actor, onBack: () -> Unit, source: OrgProfileSource = OrgProfileSource()) {
    val orgId = membership.orgId
    var profile by remember(orgId) { mutableStateOf<OrgProfile?>(null) }
    LaunchedEffect(orgId) { source.watch(orgId).collect { a -> profile = a.getOrNull() ?: profile ?: OrgProfile() } }
    // Those who may list members keep the counts up to date, so every member sees numbers, never names.
    val canList = membership.can(Permission.ListPeople.id)
    var register by remember(orgId) { mutableStateOf<List<Person>?>(null) }
    var form by remember(orgId) { mutableStateOf<MemberForm?>(null) }
    LaunchedEffect(orgId) { if (canList) PeopleSource().watchList(orgId).collect { a -> a.getOrNull()?.let { register = it } } }
    LaunchedEffect(orgId) { if (canList) PeopleSource().watchForm(orgId).collect { a -> a.getOrNull()?.let { form = it } } }
    val countsNow = register?.let { r -> form?.let { f -> MemberCounts.of(r, f, Conditions.today()) } }
    LaunchedEffect(countsNow, profile?.counts) {
        val kept = profile ?: return@LaunchedEffect
        if (countsNow != null) source.keepCounts(orgId, countsNow, kept.counts, actor)
    }
    val canChange = membership.can(Permission.ManageOrganisation.id)
    var editing by rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shown = profile
    if (editing && canChange && shown != null) {
        OrgProfileEditPage(shown.withRegisteredName(membership.name.orEmpty()), busy, notice,
            onSave = { changed ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.save(orgId, changed, actor)) {
                        ActionResult.Done -> { editing = false; notice = Notice(R.string.org_profile_saved, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onCancel = { editing = false; notice = null })
        return
    }
    OrgProfilePage(membership.name.orEmpty(), shown, countsNow ?: shown?.counts, canChange, notice, onChange = { notice = null; editing = true }, onBack = onBack)
}

@Composable
internal fun OrgProfilePage(name: String, profile: OrgProfile?, counts: MemberCounts?, canChange: Boolean, notice: Notice?,
                            onChange: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken())) }
        if (profile == null) add(ClassicRow.Line("loading", stringResource(R.string.org_profile_loading)))
        else {
            // Its names in the other languages, each with its language, then any other names it is known by.
            val here = mv.mns.ngo.Languages.current()
            mv.mns.ngo.Languages.supported.filter { it.tag != here }.forEach { language ->
                profile.nameIn(language.tag)?.let { add(ClassicRow.Line("name-${language.tag}", it, label = language.nativeName)) }
            }
            if (profile.shortName.isNotBlank()) add(ClassicRow.Line("short-name", profile.shortName, label = stringResource(R.string.org_profile_short_name)))
            if (profile.otherNames.isNotBlank()) add(ClassicRow.Line("names", profile.otherNames.lines().filter { it.isNotBlank() }.joinToString(". "),
                label = stringResource(R.string.org_profile_also_known)))
            if (profile.mission.isNotBlank()) { add(ClassicRow.Heading("h-mission", stringResource(R.string.org_profile_mission))); add(ClassicRow.Line("mission", profile.mission)) }
            if (profile.vision.isNotBlank()) { add(ClassicRow.Heading("h-vision", stringResource(R.string.org_profile_vision))); add(ClassicRow.Line("vision", profile.vision)) }
            val about = listOfNotNull(
                profile.founded.takeIf { it.isNotBlank() }?.let { stringResource(R.string.org_profile_founded_line, it) },
                profile.registration.takeIf { it.isNotBlank() }?.let { stringResource(R.string.org_profile_registration_line, it) },
                profile.address.takeIf { it.isNotBlank() }?.let { stringResource(R.string.org_profile_address_line, it) },
                profile.contacts.takeIf { it.isNotBlank() }?.lines()?.filter { it.isNotBlank() }?.joinToString(", "))
            if (about.isNotEmpty()) {
                add(ClassicRow.Heading("h-about", stringResource(R.string.org_profile_about)))
                about.forEachIndexed { i, line -> add(ClassicRow.Line("about-$i", line)) }
            }
            // Members: how many, and in each category (counted by those who may list members; numbers only).
            if (counts != null && counts.on.isNotEmpty()) {
                add(ClassicRow.Heading("h-members", stringResource(R.string.org_profile_members)))
                add(ClassicRow.Line("members", pluralStringResource(R.plurals.org_profile_members_count, counts.total, counts.total)))
                counts.byCategory.forEach { (category, n) -> add(ClassicRow.Line("cat-$category", stringResource(R.string.org_profile_category_count, category, n))) }
            }
            if (profile.achievements.isNotEmpty()) {
                add(ClassicRow.Heading("h-achievements", stringResource(R.string.org_profile_achievements)))
                profile.achievements.forEach { a ->
                    add(ClassicRow.Line("ach-${a.id}", listOf(a.title, a.date, a.about).filter { it.isNotBlank() }.joinToString(". ")))
                }
            }
            if (profile.isEmpty && (counts == null || counts.on.isEmpty()))
                add(ClassicRow.Line("empty", stringResource(if (canChange) R.string.org_profile_empty_manager else R.string.org_profile_empty), tone = ClassicRow.EMPTY))
        }
        if (canChange && profile != null) add(ClassicRow.Action("change", stringResource(R.string.org_profile_change), ClassicRow.FILLED, onClick = onChange))
        add(ClassicRow.Action("back", stringResource(R.string.org_profile_back), onClick = onBack))
    }
    // The heading in the app's language when the organisation gave its name in it.
    val shownName = profile?.nameIn(mv.mns.ngo.Languages.current()) ?: name
    ClassicPage(top = { Heading(shownName.ifBlank { stringResource(R.string.org_unnamed) }) }, rows = rows, focusId = "notice".takeIf { notice != null })
}

/** Changing the profile: its words, then its achievements, each added, changed or taken off; saved together. */
@Composable
internal fun OrgProfileEditPage(start: OrgProfile, busy: Boolean, notice: Notice?, onSave: (OrgProfile) -> Unit, onCancel: () -> Unit) {
    var p by remember { mutableStateOf(start) }
    BackHandler(enabled = !busy, onBack = onCancel)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    // A short heading (reviewer, 2026-12-21: the organisation's full name made it three lines); the name is on the page before.
    Page(top = { Heading(stringResource(R.string.org_profile_edit_heading)) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Its name in each of the app's languages, as a person's name is given in each (owner, 2026-12-21).
                mv.mns.ngo.Languages.supported.forEach { language ->
                    TextInput(p.names[language.tag].orEmpty(), { typed -> p = p.copy(names = p.names + (language.tag to typed.take(OrgProfile.NAME_LIMIT))) },
                        stringResource(R.string.org_profile_name_in, language.nativeName), enabled = !busy)
                }
                TextInput(p.shortName, { p = p.copy(shortName = it.take(OrgProfile.SHORT_NAME_LIMIT)) }, stringResource(R.string.org_profile_short_name),
                    help = stringResource(R.string.org_profile_short_name_help), enabled = !busy)
                TextInput(p.otherNames, { p = p.copy(otherNames = it) }, stringResource(R.string.org_profile_also_known), kind = InputKind.Lines,
                    help = stringResource(R.string.org_profile_also_known_help), enabled = !busy)
                TextInput(p.mission, { p = p.copy(mission = it.take(OrgProfile.TEXT_LIMIT)) }, stringResource(R.string.org_profile_mission), kind = InputKind.Lines, enabled = !busy)
                TextInput(p.vision, { p = p.copy(vision = it.take(OrgProfile.TEXT_LIMIT)) }, stringResource(R.string.org_profile_vision), kind = InputKind.Lines, enabled = !busy)
                TextInput(p.founded, { p = p.copy(founded = it) }, stringResource(R.string.org_profile_founded), help = stringResource(R.string.org_profile_founded_help), enabled = !busy)
                TextInput(p.registration, { p = p.copy(registration = it) }, stringResource(R.string.org_profile_registration), enabled = !busy)
                TextInput(p.address, { p = p.copy(address = it) }, stringResource(R.string.org_profile_address), kind = InputKind.Lines, enabled = !busy)
                TextInput(p.contacts, { p = p.copy(contacts = it) }, stringResource(R.string.org_profile_contacts), kind = InputKind.Lines,
                    help = stringResource(R.string.org_profile_contacts_help), enabled = !busy)
            }
        }
        SectionTitle(stringResource(R.string.org_profile_achievements))
        p.achievements.forEachIndexed { i, a ->
            androidx.compose.runtime.key(a.id) {
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        fun change(c: Achievement) { p = p.copy(achievements = p.achievements.toMutableList().also { it[i] = c }) }
                        TextInput(a.title, { change(a.copy(title = it)) }, stringResource(R.string.org_profile_achievement_title, i + 1), enabled = !busy)
                        TextInput(a.date, { change(a.copy(date = it)) }, stringResource(R.string.org_profile_achievement_when), enabled = !busy)
                        TextInput(a.about, { change(a.copy(about = it)) }, stringResource(R.string.org_profile_achievement_about), kind = InputKind.Lines, enabled = !busy)
                        OutlinedButton(onClick = { p = p.copy(achievements = p.achievements.filter { it.id != a.id }) }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.org_profile_achievement_remove, a.title.ifBlank { (i + 1).toString() }))
                        }
                    }
                }
            }
        }
        if (p.achievements.size < OrgProfile.MOST_ACHIEVEMENTS) OutlinedButton(onClick = { p = p.copy(achievements = p.achievements + Achievement(Achievement.newId(), "")) },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.org_profile_achievement_add)) }
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        Button(onClick = { onSave(p.copy(achievements = p.achievements.filter { it.title.isNotBlank() })) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.org_profile_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
