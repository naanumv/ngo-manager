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
    if (!keepsGroups && !keepsClasses) return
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
