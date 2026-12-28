package mv.mns.ngo.ui.access

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Feature
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleQuestionsSource
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.PersonEmails
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.data.SchoolClass

/**
 * Keeps every committee and class following each person's one record (owner, 2026-12-06: an email added to someone's
 * record, or access given to them, reaches whatever they belong to, however they were added). While the app is open
 * for someone who may change those places (committees: who manages the organisation; classes: who manages classes),
 * any change of an email in a record, of access, of a committee or of a class is followed a few seconds later
 * ([PersonEmails]). People's own answers are read by the owner only; others follow members' linked emails.
 */
@Composable
fun PeopleReachedKeeper(membership: Membership, actor: Actor) {
    val orgId = membership.orgId
    val keepsGroups = membership.can(Permission.ManageOrganisation.id)
    val keepsClasses = membership.has(Feature.Classes) && membership.can(Permission.ManageClasses.id)
    if (!keepsGroups && !keepsClasses && !membership.owner) return
    val seesLinks = membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id) || membership.can(Permission.ManageAccess.id)
    val seesAccess = membership.can(Permission.ViewAccess.id) || membership.can(Permission.ManageAccess.id)

    var links by remember(orgId) { mutableStateOf<Map<String, String>?>(if (seesLinks) null else emptyMap()) }
    var answers by remember(orgId) { mutableStateOf<Map<String, Map<String, Any>>?>(if (membership.owner) null else emptyMap()) }
    var form by remember(orgId) { mutableStateOf<MemberForm?>(null) }
    var everyone by remember(orgId) { mutableStateOf<List<AccessEntry>?>(if (seesAccess) null else emptyList()) }
    var positions by remember(orgId) { mutableStateOf<List<Position>?>(null) }
    var groups by remember(orgId) { mutableStateOf<List<Group>?>(if (keepsGroups) null else emptyList()) }
    var classes by remember(orgId) { mutableStateOf<List<SchoolClass>?>(if (keepsClasses) null else emptyList()) }
    val people = remember { PeopleSource() }
    val questions = remember { PeopleQuestionsSource() }
    val groupsSource = remember { GroupsSource() }
    val classesSource = remember { ClassesSource() }

    LaunchedEffect(orgId) { if (seesLinks) people.watchLinks(orgId).collect { a -> links = a.getOrNull() ?: links ?: emptyMap() } }
    LaunchedEffect(orgId) { if (membership.owner) questions.watchAll(orgId).collect { a -> answers = a.getOrNull() ?: answers ?: emptyMap() } }
    LaunchedEffect(orgId) { questions.watchForm(orgId).collect { a -> form = a.getOrNull() ?: form ?: MemberForm(emptyList()) } }
    LaunchedEffect(orgId) { if (seesAccess) AccessSource().watchList(orgId).collect { a -> everyone = a.getOrNull() ?: everyone ?: emptyList() } }
    LaunchedEffect(orgId) { PositionsSource().watchList(orgId).collect { a -> positions = a.getOrNull() ?: positions ?: emptyList() } }
    LaunchedEffect(orgId) { if (keepsGroups) groupsSource.watchList(orgId).collect { a -> groups = a.getOrNull() ?: groups ?: emptyList() } }
    LaunchedEffect(orgId) { if (keepsClasses) classesSource.watchAll(orgId).collect { a -> classes = a.getOrNull() ?: classes ?: emptyList() } }

    // The owner's app also links each email in People to its person (owner, 2026-12-07), as selfLinks links members:
    // their names as People keeps them, every group of people read.
    if (membership.owner) {
        var roleIds by remember(orgId) { mutableStateOf<List<String>?>(null) }
        var names by remember(orgId) { mutableStateOf<Map<String, String>?>(null) }
        var personLinks by remember(orgId) { mutableStateOf<Map<String, Pair<String, String>>?>(null) }
        val roles = remember { mv.mns.ngo.data.RolesSource() }
        val linksSource = remember { mv.mns.ngo.data.PersonLinksSource() }
        LaunchedEffect(orgId) { roles.watchRoles(orgId).collect { a -> a.getOrNull()?.let { r -> roleIds = (r.map { it.id } + mv.mns.ngo.data.BuiltInGroups.IDS).distinct() } } }
        LaunchedEffect(roleIds) {
            val ids = roleIds ?: return@LaunchedEffect
            kotlinx.coroutines.flow.combine(ids.map { roles.watchPeople(orgId, it) }) { all ->
                all.flatMap { it.getOrNull().orEmpty() }.associate { it.id to it.name }
            }.collect { names = it }
        }
        LaunchedEffect(orgId) { linksSource.watchAll(orgId).collect { a -> a.getOrNull()?.let { personLinks = it } } }
        // Everyone with access, by name, for New chat in Messages ([mv.mns.ngo.data.ChatNames]).
        var chatNames by remember(orgId) { mutableStateOf<Map<String, mv.mns.ngo.data.ChatName>?>(null) }
        val chatNamesSource = remember { mv.mns.ngo.data.ChatNamesSource() }
        LaunchedEffect(orgId) { chatNamesSource.watch(orgId).collect { a -> a.getOrNull()?.let { chatNames = it } } }
        // Members' names too (owner, 2026-12-28: members showed by their email), and the names classes keep by email.
        var memberNames by remember(orgId) { mutableStateOf<Map<String, String>?>(null) }
        LaunchedEffect(orgId) { people.watchList(orgId).collect { a -> a.getOrNull()?.let { list -> memberNames = list.associate { it.id to it.name } } } }
        LaunchedEffect(everyone, links, names, memberNames, personLinks, chatNames, classes, groups) {
            val e = everyone; val l = links; val n = names; val m = memberNames; val p = personLinks; val now = chatNames
            if (e == null || l == null || n == null || m == null || p == null || now == null || e.isEmpty()) return@LaunchedEffect
            // As committees and classes know people by email: their records and names, where the links do not say.
            val known = groups.orEmpty().flatMap { g -> g.people.mapNotNull { gp -> gp.email?.let { mv.mns.ngo.data.ChatNames.Known(it, gp.name, gp.memberId, gp.personId) } } } +
                classes.orEmpty().flatMap { it.teachers + it.students }.mapNotNull { c -> c.email?.let { mv.mns.ngo.data.ChatNames.Known(it, c.name, c.memberId, c.personId) } }
            kotlinx.coroutines.delay(SETTLE_MS)
            chatNamesSource.keep(orgId, mv.mns.ngo.data.ChatNames.wanted(e, p, l, m + n, known), now, actor)
        }
        LaunchedEffect(links, answers, form, names, personLinks) {
            val l = links; val a = answers; val f = form; val n = names; val now = personLinks
            if (l == null || a == null || f == null || n == null || now == null) return@LaunchedEffect
            kotlinx.coroutines.delay(SETTLE_MS)
            linksSource.keep(orgId, PersonEmails.peopleLinks(a, f, n, l.values.toSet()), now, actor)
        }
    }

    LaunchedEffect(links, answers, form, everyone, positions, groups, classes) {
        val l = links; val a = answers; val f = form; val e = everyone; val p = positions; val g = groups; val c = classes
        if (l == null || a == null || f == null || e == null || p == null || g == null || c == null) return@LaunchedEffect
        // Several changes at once (a record and its access, say) are followed together, once they have settled.
        kotlinx.coroutines.delay(SETTLE_MS)
        val emailsOf = PersonEmails.of(l, a, f)
        if (emailsOf.isEmpty()) return@LaunchedEffect
        if (keepsGroups && g.isNotEmpty()) groupsSource.keepReached(orgId, g, emailsOf, e, p, actor, membership.can(Permission.ManageAccess.id))
        if (keepsClasses && c.isNotEmpty()) classesSource.keepReached(orgId, c, emailsOf, e.filter { it.active }.map { it.email }.toSet(), actor)
    }
}

private const val SETTLE_MS = 3_000L
