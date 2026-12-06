package mv.mns.ngo.ui.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.BuiltInGroups
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleRole
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.data.RolesSource
import mv.mns.ngo.data.seesRole
import mv.mns.ngo.ui.shown

/**
 * Someone in People who is not a member, as other parts of the app offer them: their name, their roles' names, still in
 * one; [roleIds]: their groups, so a picker shows those of its own group first (Guests for an activity's guests).
 */
data class OtherPerson(val id: String, val name: String, val roles: String, val current: Boolean, val roleIds: Set<String> = emptySet())

/**
 * The organisation's groups, live, with the built-in ones each area records into (Guests, "Paid or paying") named in
 * the app's words until the organisation renames them. Every place that lists or gives groups reads them from here.
 */
@Composable
fun rememberPeopleRoles(membership: Membership, reload: Int = 0): List<PeopleRole> {
    val source = remember { RolesSource() }
    var stored by remember(membership.orgId) { mutableStateOf<List<PeopleRole>>(emptyList()) }
    LaunchedEffect(membership.orgId, reload) { source.watchRoles(membership.orgId).collect { a -> a.getOrNull()?.let { stored = it } } }
    return BuiltInGroups.with(stored, membership, stringResource(R.string.group_guests), stringResource(R.string.group_payees),
        stringResource(R.string.group_students), stringResource(R.string.group_outside))
}

/**
 * The people in roles (volunteers, people served...) who are not members, live, for the roles this person was given
 * and the group their own work adds people to (Guests for activities, "Paid or paying" for money):
 * what Finance and Activities offer beside the members, so the same person is linked everywhere (owner, 2026-12-01).
 * [memberIds]: the members already offered, left out here. Empty while loading or when no role is seen.
 */
@Composable
fun rememberOthersInPeople(membership: Membership, memberIds: Set<String>, reload: Int = 0): Map<String, OtherPerson> {
    val source = remember { RolesSource() }
    val roles = rememberPeopleRoles(membership, reload)
    var people by remember { mutableStateOf<Map<String, List<RolePerson>>>(emptyMap()) }
    // The groups this person was given, and the one their own work adds people to (to choose from there too).
    val seen = roles.filter { it.on && (membership.seesRole(it) || BuiltInGroups.recordsInto(membership, it.id)) }
    LaunchedEffect(membership.orgId, seen.map { it.id }, reload) {
        if (seen.isEmpty()) { people = emptyMap(); return@LaunchedEffect }
        kotlinx.coroutines.flow.combine(seen.map { r -> source.watchPeople(membership.orgId, r.id) }) { it.toList() }.collect { answers ->
            if (answers.all { it.isSuccess }) people = seen.map { it.id }.zip(answers.map { it.getOrThrow() }).toMap()
        }
    }
    return remember(seen, people, memberIds) { OthersInPeople.of(seen, people, memberIds) }
}

object OthersInPeople {
    /** Each person once, with every role of theirs (in the roles' order), members left out. */
    fun of(roles: List<PeopleRole>, people: Map<String, List<RolePerson>>, memberIds: Set<String>): Map<String, OtherPerson> =
        roles.flatMap { r -> people[r.id].orEmpty().map { it to r } }
            .filter { (p, _) -> p.id !in memberIds }
            .groupBy { it.first.id }
            .mapValues { (id, list) ->
                OtherPerson(id, list.first().first.name, list.joinToString(", ") { it.second.name }, list.any { it.first.current },
                    list.map { it.second.id }.toSet())
            }
}

/**
 * What tells members apart where people are chosen (owner, 2026-12-03: two members of the same name, "I don't know who
 * I'm selecting"): by id, each member's member number (the members' set-up "member number" question), read from the
 * list for everyone when it is shown there, otherwise only for those whose names are the same; and for any of them
 * still alike, the first question of the members list whose answers differ. Nothing for anyone else (their groups say
 * where they are from). Live, as every screen.
 */
@Composable
fun rememberMembersApart(orgId: String, members: List<mv.mns.ngo.data.Person>, form: mv.mns.ngo.data.MemberForm?): Map<String, String> {
    val numberField = form?.memberNumber
    val namesakes = remember(members) {
        members.groupBy { it.name.trim().lowercase().replace(Regex("\\s+"), " ") }.values.filter { it.size > 1 }.flatten()
    }
    val needPrivate = numberField != null && !numberField.inList && namesakes.isNotEmpty()
    val ids = remember(namesakes, needPrivate) { if (needPrivate) namesakes.map { it.id } else emptyList() }
    var privateNumbers by remember(orgId) { mutableStateOf<Map<String, Map<String, Any>>>(emptyMap()) }
    LaunchedEffect(ids) {
        if (ids.isNotEmpty()) mv.mns.ngo.data.PeopleSource().watchAnswers(orgId, ids).collect { a -> a.getOrNull()?.let { privateNumbers = it } }
    }
    val numberWord = stringResource(R.string.member_number_said)
    return remember(members, form, privateNumbers, namesakes, numberWord) {
        fun text(v: Any?) = mv.mns.ngo.data.FormField.answerText(v)?.trim()?.ifEmpty { null }
        val number = members.associate { p ->
            p.id to numberField?.let { f -> text(p.listValues[f.id] ?: privateNumbers[p.id]?.get(f.id)) }?.let { numberWord.format(it) }
        }
        // Namesakes still alike: the first question shown in the list whose answers differ between them.
        val inList = form?.inUse.orEmpty().filter { it.inList && !it.sensitive && it.id != numberField?.id }
        val more = namesakes.groupBy { it.name.trim().lowercase().replace(Regex("\\s+"), " ") }.values.flatMap { same ->
            if (same.map { number[it.id] }.distinct().size == same.size) emptyList()
            else {
                val f = inList.firstOrNull { f -> same.map { text(it.listValues[f.id]) }.distinct().size > 1 }
                if (f == null) emptyList() else same.mapNotNull { p -> text(p.listValues[f.id])?.let { p.id to "${f.shown}: $it" } }
            }
        }.toMap()
        members.associate { p -> p.id to listOfNotNull(number[p.id], more[p.id]).joinToString(", ") }.filterValues { it.isNotEmpty() }
    }
}
