package mv.mns.ngo.ui.meetings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import mv.mns.ngo.R
import mv.mns.ngo.data.BuiltInGroups
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.MeetingInvites
import mv.mns.ngo.data.MeetingInvites.Invitee
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizSource
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.data.RolesSource
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.seesRole

/**
 * What a meeting's planner may invite from outside the committee (owner, 2026-12-30), passed down from the committee's
 * page: who is planning ([membership]), whether the committee has none above it ([atTop]), and the emails of members
 * who use the app as far as this person may know them ([emailOfMember], member id to email), so those invited see the
 * invitation on Home.
 */
data class InviteSetup(val membership: Membership, val atTop: Boolean, val emailOfMember: Map<String, String> = emptyMap())

/** One group that may be invited: its source ([MeetingInvites]), its name as shown, and its people now. */
data class InviteChoice(val source: String, val name: String, val people: List<Invitee>)

/**
 * The groups [setup]'s planner may invite, each with its people, live: the groups in People they may see (Students
 * apart), the students of the classes running now (members or not, from the classes for those who manage them, and
 * People's Students for those who see it there), and those who took part in each quiz (for those who run quizzes).
 * A group appears once its people are read, so a choice never invites an empty list by mistake.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable
fun rememberInviteChoices(setup: InviteSetup): List<InviteChoice> {
    val m = setup.membership
    val orgId = m.orgId
    val roles = mv.mns.ngo.ui.people.rememberPeopleRoles(m)
    fun may(source: String) = MeetingInvites.usable(source) && MeetingInvites.mayInvite(m, source, setup.atTop)
    // Only groups whose people this person reads: the database gives a group's people to those who see it.
    val seenRoles = roles.filter { r -> r.on && (m.seesRole(r) || BuiltInGroups.recordsInto(m, r.id)) && may(MeetingInvites.roleSource(r.id)) }
    val rolesSource = remember { RolesSource() }
    var rolePeople by remember { mutableStateOf<Map<String, List<RolePerson>>>(emptyMap()) }
    LaunchedEffect(orgId, seenRoles.map { it.id }) {
        if (seenRoles.isEmpty()) { rolePeople = emptyMap(); return@LaunchedEffect }
        combine(seenRoles.map { r -> rolesSource.watchPeople(orgId, r.id) }) { it.toList() }.collect { answers ->
            rolePeople = seenRoles.map { it.id }.zip(answers).mapNotNull { (id, a) -> a.getOrNull()?.let { id to it } }.toMap()
        }
    }
    // The classes' students, for those who manage classes (the database gives them the students of every class).
    val readsClasses = m.can(Permission.ManageClasses.id) && may(MeetingInvites.STUDENTS)
    var students by remember { mutableStateOf<List<ClassPerson>?>(null) }
    LaunchedEffect(orgId, readsClasses) {
        if (!readsClasses) { students = null; return@LaunchedEffect }
        val classes = ClassesSource()
        // A class added or ended while the form is open changes whose rosters are read.
        classes.watchAll(orgId).flatMapLatest { a ->
            val running = a.getOrNull().orEmpty().filter { running(it) }
            if (running.isEmpty()) flowOf(emptyList()) else combine(running.map { c -> classes.watchRoster(orgId, c.id) }) { rosters ->
                rosters.flatMap { it.getOrNull().orEmpty() }.filter { it.leftOn.isEmpty() }
            }
        }.collect { students = it }
    }
    // Each quiz's participants (those who answered), for those who run quizzes.
    val runsQuizzes = m.can(Permission.ManageQuizzes.id)
    var quizzes by remember { mutableStateOf<List<Pair<Quiz, List<Invitee>>>>(emptyList()) }
    LaunchedEffect(orgId, runsQuizzes) {
        if (!runsQuizzes) { quizzes = emptyList(); return@LaunchedEffect }
        val source = QuizSource()
        source.watchAll(orgId).flatMapLatest { a ->
            val asked = a.getOrNull().orEmpty().filter { it.status != Quiz.DRAFT && may(MeetingInvites.quizSource(it.id)) }
            if (asked.isEmpty()) flowOf(emptyList()) else combine(asked.map { q -> source.watchAnswers(orgId, q.id) }) { answers ->
                asked.zip(answers).map { (q, ans) ->
                    q to ans.getOrNull().orEmpty().map { Invitee(keyOfEmail(it.email, setup.emailOfMember), it.name, it.email.lowercase()) }
                }
            }
        }.collect { quizzes = it }
    }
    val memberOfEmail = setup.emailOfMember.entries.associate { (id, email) -> email.lowercase() to id }
    val studentsName = stringResource(R.string.group_students)
    return remember(seenRoles, rolePeople, students, quizzes, setup) {
        buildList {
            seenRoles.filter { it.id != BuiltInGroups.STUDENTS }.forEach { r ->
                rolePeople[r.id]?.let { add(InviteChoice(MeetingInvites.roleSource(r.id), r.name, InviteChoices.ofRole(it, setup.emailOfMember))) }
            }
            // Students once: from the classes and from People, each person once (a member student is in both).
            val fromRole = seenRoles.firstOrNull { it.id == BuiltInGroups.STUDENTS }?.let { rolePeople[it.id] }
            // Offered once every list it is made from is read, so saving never invites only part of them.
            val studentsRead = (!readsClasses || students != null) &&
                (seenRoles.none { it.id == BuiltInGroups.STUDENTS } || fromRole != null) && (readsClasses || fromRole != null)
            if (may(MeetingInvites.STUDENTS) && studentsRead) {
                add(InviteChoice(MeetingInvites.STUDENTS, seenRoles.firstOrNull { it.id == BuiltInGroups.STUDENTS }?.name ?: studentsName,
                    MeetingInvites.people(listOf(InviteChoices.ofClasses(students.orEmpty(), setup.emailOfMember, memberOfEmail),
                        InviteChoices.ofRole(fromRole.orEmpty(), setup.emailOfMember)), emptySet())))
            }
            quizzes.forEach { (q, people) -> add(InviteChoice(MeetingInvites.quizSource(q.id), q.title, people)) }
        }
    }
}

private fun running(c: SchoolClass): Boolean = c.joinedInto == null && (c.endsOn.isEmpty() || c.endsOn >= Conditions.today())

/** A member's key when their email is a member's, otherwise their email's (as a committee keeps people by email). */
private fun keyOfEmail(email: String, emailOfMember: Map<String, String>): String =
    emailOfMember.entries.firstOrNull { it.value.equals(email, ignoreCase = true) }?.let { GroupPerson.keyFor(it.key, null, "") }
        ?: GroupPerson.keyFor(null, email.lowercase(), "")

object InviteChoices {
    /** A People group's people still in it: a member under their member key (as attendance keeps members), others by their person id. */
    fun ofRole(people: List<RolePerson>, emailOfMember: Map<String, String>): List<Invitee> = people.filter { it.current }.map { p ->
        if (p.member) Invitee(GroupPerson.keyFor(p.id, null, p.name), p.name, emailOfMember[p.id]?.lowercase())
        else Invitee(ClassPerson.keyForPerson(p.id), p.name)
    }

    /** The classes' students, each once: a member under their member key, a person in People under theirs, others by their class key. */
    fun ofClasses(students: List<ClassPerson>, emailOfMember: Map<String, String>, memberOfEmail: Map<String, String>): List<Invitee> =
        students.map { p ->
            val member = p.memberId ?: p.email?.lowercase()?.let { memberOfEmail[it] }
            val key = when {
                member != null -> GroupPerson.keyFor(member, null, p.name)
                p.personId != null -> ClassPerson.keyForPerson(p.personId)
                else -> p.key
            }
            Invitee(key, p.name, (p.email ?: member?.let { emailOfMember[it] })?.lowercase())
        }.distinctBy { it.key }
}
