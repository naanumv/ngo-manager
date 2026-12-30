package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.flow.Flow

/**
 * Inviting from outside the committee (owner, 2026-12-30: "Taking part" chooses People's groups, the students and a
 * quiz's participants, not only committees; universal for any organisation). Each kind of group invited is a source:
 * - [roleSource] a group in People (volunteers, guests, people from outside...), by those who may see it there, or by
 *   anyone planning for a committee at the top;
 * - [STUDENTS] the students of the classes, members or not (the classes know them), also by those who manage classes;
 * - [quizSource] those who took part in a quiz, by those who run quizzes.
 * The people are worked out when invited and kept on the meeting ([Meeting.invitedPeople], [Meeting.invitedEmails]);
 * those who use the app see an invitation on Home ([MeetingInvite]): when, where and what about, never the committee's
 * own record. The database rules check each source against the person inviting.
 */
object MeetingInvites {
    const val STUDENTS = "students"
    private const val ROLE = "role:"
    private const val QUIZ = "quiz:"
    /** The most groups one meeting invites, and people it keeps (the database checks both). */
    const val MOST_SOURCES = 5
    const val MOST_PEOPLE = 500

    fun roleSource(roleId: String) = ROLE + roleId
    fun quizSource(quizId: String) = QUIZ + quizId
    fun roleOf(source: String): String? = source.removePrefix(ROLE).takeIf { source.startsWith(ROLE) }
    fun quizOf(source: String): String? = source.removePrefix(QUIZ).takeIf { source.startsWith(QUIZ) }

    /** Whether ids used in sources are of the shape the database accepts (letters, digits, "_" and "-"). */
    fun usable(source: String): Boolean = source == STUDENTS || Regex("(role|quiz):[A-Za-z0-9_-]+").matches(source)

    /**
     * Whether someone with [m]'s permissions may invite [source] to a meeting of a committee ([atTop]: with no committee
     * above it), as the database rules decide.
     */
    fun mayInvite(m: Membership, source: String, atTop: Boolean): Boolean {
        fun seesRole(r: String) = m.can(PeopleRole.viewPermissionOf(r)) || m.can(PeopleRole.editPermissionOf(r)) || m.can("people.role.$r.sensitive")
        return m.owner || when {
            source == STUDENTS -> atTop || m.can(Permission.ManageClasses.id) || seesRole(BuiltInGroups.STUDENTS)
            roleOf(source) != null -> atTop || seesRole(roleOf(source)!!)
            quizOf(source) != null -> m.can(Permission.ManageQuizzes.id)
            else -> false
        }
    }

    /** One person invited: their key at the meeting (as attendance keeps it), name and email when they use the app. */
    data class Invitee(val key: String, val name: String, val email: String? = null)

    /**
     * Those of [groups] (each a source's people), each person once: the same person in two groups (a student who is also
     * a volunteer) is invited once, under the first key met, and never anyone already in the committee ([inCommittee]:
     * keys and emails), who is marked with it. Up to [MOST_PEOPLE].
     */
    fun people(groups: List<List<Invitee>>, inCommittee: Set<String>): List<Invitee> {
        val seen = mutableSetOf<String>()
        return groups.flatten().filter { p ->
            val ids = listOfNotNull(p.key, p.email?.lowercase()?.let { "e:$it" }, p.email?.lowercase())
            if (ids.any { it in inCommittee || it in seen }) false else { seen += ids; true }
        }.take(MOST_PEOPLE)
    }

    fun doc(db: FirebaseFirestore, orgId: String, groupId: String, meetingId: String): DocumentReference =
        db.document("organizations/$orgId/meetingInvites/${groupId}_$meetingId")

    /** The invitation as those invited read it (the database checks its day, title and whether held against the meeting). */
    fun write(group: Group, m: Meeting): Map<String, Any?> = mapOf(
        "group" to group.id, "groupName" to group.name, "meeting" to m.id, "sources" to m.invited,
        "date" to m.date, "time" to m.time, "endTime" to m.endTime, "title" to m.title,
        "place" to (if (m.where == Meeting.ONLINE) "" else m.place), "link" to (if (m.where == Meeting.IN_PERSON) "" else m.link),
        "agenda" to m.agenda.take(50), "held" to m.held, "notHeld" to m.notHeld, "emails" to m.invitedEmails)

    /** Writes [m]'s invitation in the same step as the meeting, or takes it off when it no longer invites anyone. */
    fun keep(batch: WriteBatch, db: FirebaseFirestore, orgId: String, group: Group, m: Meeting, actor: Actor, wasInvited: Boolean) {
        val ref = doc(db, orgId, group.id, m.id)
        if (m.invited.isNotEmpty()) batch.set(ref, write(group, m) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        else if (wasInvited) batch.delete(ref)
    }

    /** The invitations of the person signed in with [email], live, soonest first. */
    fun watchMine(db: FirebaseFirestore, orgId: String, email: String): Flow<Result<List<MeetingInvite>>> =
        db.collection("organizations/$orgId/meetingInvites").whereArrayContains("emails", email.lowercase()).watch { s ->
            s.documents.map { read(it.data.orEmpty()) }.sortedWith(compareBy<MeetingInvite> { it.date }.thenBy { it.time })
        }

    fun read(d: Map<String, Any?>): MeetingInvite {
        fun str(k: String) = d[k] as? String ?: ""
        return MeetingInvite(str("group"), str("groupName"), str("meeting"), str("date"), str("time"), str("endTime"), str("title"),
            str("place"), str("link"), (d["agenda"] as? List<*>).orEmpty().filterIsInstance<String>(), d["held"] == true, d["notHeld"] == true)
    }
}

/** A meeting this person is invited to, as they see it: whose, when, where and what about. */
data class MeetingInvite(val group: String, val groupName: String, val meeting: String, val date: String, val time: String,
                         val endTime: String, val title: String, val place: String, val link: String, val agenda: List<String>,
                         val held: Boolean, val notHeld: Boolean) {
    /** Coming up as a meeting is ([Meeting.comingUp]): not held, not called off, and not over. */
    fun comingUp(today: String, now: String = ""): Boolean =
        Meeting("", date, time, held = held, endTime = endTime, notHeld = notHeld).comingUp(today, now)
}
