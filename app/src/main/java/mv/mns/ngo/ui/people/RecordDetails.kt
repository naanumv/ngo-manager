package mv.mns.ngo.ui.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import mv.mns.ngo.data.Everyone
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleAnswers
import mv.mns.ngo.data.PeopleQuestionsSource
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.members.shownValue
import mv.mns.ngo.ui.shown

/**
 * A person's details as their one record in People keeps them (owner, 2026-12-06: "one person, one central record"),
 * for another tool linked to them (a Finance contact): each question asked of [groups] (and a member's own, for
 * [memberId]) with its answer, live. Only what this person may read: the database refuses the rest, and sensitive
 * answers are never read here. Empty while loading or when nothing may be read.
 */
@Composable
fun rememberRecordDetails(membership: Membership, personId: String, memberId: String?, groups: Collection<String>): List<Pair<String, String>> {
    val orgId = membership.orgId
    val questions = remember { PeopleQuestionsSource() }
    val people = remember { PeopleSource() }
    var peopleForm by remember(orgId) { mutableStateOf<MemberForm?>(null) }
    var memberForm by remember(orgId) { mutableStateOf<MemberForm?>(null) }
    var answers by remember(personId) { mutableStateOf<Map<String, Any>>(emptyMap()) }
    var memberValues by remember(memberId) { mutableStateOf<Map<String, Any>>(emptyMap()) }
    val seesMemberDetails = membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id)
    LaunchedEffect(orgId) { questions.watchForm(orgId).collect { a -> a.getOrNull()?.let { peopleForm = it } } }
    LaunchedEffect(orgId, memberId) { if (memberId != null) people.watchForm(orgId).collect { a -> a.getOrNull()?.let { memberForm = it } } }
    LaunchedEffect(orgId, personId) { questions.watch(orgId, personId).collect { a -> answers = a.getOrNull()?.values.orEmpty() } }
    LaunchedEffect(orgId, memberId, seesMemberDetails) {
        if (memberId != null && seesMemberDetails) people.watchAnswers(orgId, listOf(memberId)).collect { a -> a.getOrNull()?.get(memberId)?.let { memberValues = it } }
    }
    val pf = peopleForm ?: return emptyList()
    val form = PeopleAnswers.withShared(pf, memberForm)
    val mf = memberForm
    val ownFields: List<FormField> = if (memberId == null || mf == null) emptyList() else if (seesMemberDetails) mf.inUse else mf.listFields
    val asked = PeopleAnswers.askedFor(form, groups + listOfNotNull(Everyone.MEMBERS.takeIf { memberId != null }))
        .filter { f -> !f.sensitive && mf?.field(f.id) == null }
    val values = answers + memberValues.filterValues { it.toString().isNotBlank() }
    val whole = MemberForm(mf?.fields.orEmpty() + form.fields.filter { f -> mf?.field(f.id) == null })
    return (ownFields + asked).distinctBy { it.id }.filter { whole.shows(it, values) }
        .mapNotNull { f -> shownValue(f, values[f.id])?.let { f.shown to it } }
}
