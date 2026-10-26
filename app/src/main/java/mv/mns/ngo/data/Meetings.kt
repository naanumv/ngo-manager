package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * A meeting of a group (organizations/{org}/groups/{group}/meetings/{meeting}): when and where, what
 * was on the agenda, who was there, the decisions, and the minutes. A group's meetings are its own
 * work: its people see them, and others only as the group's monitors, or the group above when the
 * group shares its work (the database rules decide). The annual report counts them, with the
 * number present and the decisions.
 */
data class Meeting(
    val id: String,
    /** "2026-10-26". */
    val date: String,
    /** "18:30" or "" when not said. */
    val time: String = "",
    /** [ORDINARY], [SPECIAL], [ANNUAL] (the annual general meeting) or [OTHER]. */
    val kind: String = ORDINARY,
    /**
     * Whether it has taken place. A meeting not yet held is its notice: when, where and the agenda,
     * shown to the group's people as coming up; attendance, decisions and minutes come after.
     */
    val held: Boolean = true,
    val title: String = "",
    val place: String = "",
    /** Agenda items, in order. */
    val agenda: List<String> = emptyList(),
    /** Who was there: the group's people by [GroupPerson.key]. */
    val present: List<String> = emptyList(),
    /** Others who came (guests, observers), by name. */
    val guests: List<String> = emptyList(),
    /** Decisions taken, in order. */
    val decisions: List<String> = emptyList(),
    /** The minutes, as written. */
    val minutes: String = "",
    /** What was agreed to be done, by whom and when, followed up until done. */
    val followUps: List<FollowUp> = emptyList(),
    /**
     * An official meeting is counted in the annual report and may be shared; an informal one is a
     * working discussion that stays inside the group. Meetings recorded before this was asked
     * were official.
     */
    val official: Boolean = true,
    /** The link to join a meeting held online (any service), or "". */
    val link: String = "",
    /** Who outside the group reads it once held: [ONLY_GROUP] or [EVERYONE]; official meetings only. */
    val audience: String = ONLY_GROUP,
    /** How many were in the group when it was recorded (for "7 of 9 present"); 0 when not known. */
    val total: Int = 0
) {
    /** Whether others outside the group read it now: held, official and shared with everyone. */
    val sharedWithEveryone: Boolean get() = held && official && audience == EVERYONE

    /** The [link] when it can be opened (starts with https:// or http://), else null. */
    val joinLink: String? get() = link.trim().takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }

    companion object {
        const val ORDINARY = "ordinary"
        const val SPECIAL = "special"
        const val ANNUAL = "annual"
        const val OTHER = "other"
        val KINDS = listOf(ORDINARY, SPECIAL, ANNUAL, OTHER)
        const val ONLY_GROUP = ""
        const val EVERYONE = "@all"

        /** Lines typed one per line, without empty ones: agenda items, decisions, guests. */
        fun lines(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }
}

/** Something a meeting agreed to do: what, who does it, by when, and whether it is done. */
data class FollowUp(val id: String, val what: String, val who: String = "", val due: String = "", val done: Boolean = false) {
    companion object {
        fun newId(): String = "f" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * How many of a group must be present for its decisions to count. [percent]: [value] is a share
 * of everyone in the group ("half": 50); otherwise a number of people. 0: no quorum is set.
 */
data class Quorum(val value: Int = 0, val percent: Boolean = true) {
    /** How many must be present out of [total]; 0 when no quorum is set. */
    fun needed(total: Int): Int = when {
        value <= 0 -> 0
        percent -> (total * value + 99) / 100
        else -> value
    }
}

/** A group's meeting, with the group's name, for Home (coming up, and latest). */
data class GroupMeeting(val groupId: String, val groupName: String, val meeting: Meeting)

/** A meeting held lately, for Home: "Hingaa committee: met on 26 Oct 2026. 7 of 9 present. 3 decisions." */
data class LatestMeeting(val groupId: String, val groupName: String, val meetingId: String, val date: String, val time: String,
    val present: Int, val total: Int, val decisions: Int)

/** What Home shows of meetings: those coming up in this person's groups, and the latest held. */
object HomeMeetings {
    /** Notices of meetings from [today] on in this person's groups, soonest first, at most [count]. */
    fun coming(mine: List<GroupMeeting>, today: String, count: Int): List<GroupMeeting> =
        mine.filter { !it.meeting.held && it.meeting.date >= today }
            .sortedWith(compareBy({ it.meeting.date }, { it.meeting.time })).take(count)

    /**
     * The latest held meetings, newest first, at most [count]: those of this person's own groups
     * ([mine]) and those shared with everyone, each once.
     */
    fun latest(mine: List<GroupMeeting>, shared: List<SharedMeeting>, count: Int): List<LatestMeeting> =
        (mine.filter { it.meeting.held }.map { g ->
            val m = g.meeting
            LatestMeeting(g.groupId, g.groupName, m.id, m.date, m.time, m.present.size, m.total, m.decisions.size)
        } + shared.filter { s -> mine.none { it.meeting.id == s.id } }.map { s ->
            LatestMeeting(s.groupId, s.groupName, s.id, s.date, s.time, s.present.size, s.total, s.decisions.size)
        }).sortedWith(compareByDescending<LatestMeeting> { it.date }.thenByDescending { it.time }).take(count)
}

/**
 * What a group shares of a held official meeting with everyone in the organisation
 * (organizations/{org}/sharedMeetings/{meeting}): when and where, who came and the decisions, as
 * NGOs publish them. The minutes and follow-ups stay with the group.
 */
data class SharedMeeting(
    val id: String,
    val groupId: String,
    val groupName: String,
    val date: String,
    val time: String = "",
    val kind: String = Meeting.ORDINARY,
    val title: String = "",
    val place: String = "",
    /** The names of those present. */
    val present: List<String> = emptyList(),
    val total: Int = 0,
    val decisions: List<String> = emptyList()
)

/** A group's meetings, newest first, and recording them; see [Meeting]. */
class MeetingsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun meetings(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/meetings")

    /** The group's meetings, live, newest first. */
    fun watchList(orgId: String, groupId: String): Flow<Result<List<Meeting>>> =
        meetings(orgId, groupId).orderBy("date", Query.Direction.DESCENDING).watch { snapshot ->
            snapshot.documents.map { read(it.id, it.data.orEmpty()) }
        }

    /** The group's meetings dated from [since] on ("2026-09-26"): coming ones and recently held ones, for Home. */
    fun watchRecent(orgId: String, group: Group, since: String): Flow<Result<List<GroupMeeting>>> =
        meetings(orgId, group.id).whereGreaterThanOrEqualTo("date", since).watch { snapshot ->
            snapshot.documents.map { GroupMeeting(group.id, group.name, read(it.id, it.data.orEmpty())) }
        }

    private fun shared(orgId: String) = db.collection("organizations/$orgId/sharedMeetings")

    /** What [groupId] has shared with everyone, live (for those outside the group). */
    fun watchShared(orgId: String, groupId: String): Flow<Result<List<SharedMeeting>>> =
        shared(orgId).whereEqualTo("groupId", groupId).watch { snapshot ->
            snapshot.documents.map { readShared(it.id, it.data.orEmpty()) }.sortedWith(compareByDescending<SharedMeeting> { it.date }.thenByDescending { it.time })
        }

    /** The newest meetings shared with everyone, from every group (for Home). */
    fun watchLatestShared(orgId: String, count: Long): Flow<Result<List<SharedMeeting>>> =
        shared(orgId).orderBy("date", Query.Direction.DESCENDING).limit(count).watch { snapshot ->
            snapshot.documents.map { readShared(it.id, it.data.orEmpty()) }
        }

    /**
     * Records a meeting, or saves changes to one, with a history entry naming the group and the
     * date. What is shared with everyone ([presentNames], the decisions) is written or taken back
     * with it, in the same step, so the two never disagree.
     */
    suspend fun save(orgId: String, group: Group, meeting: Meeting, isNew: Boolean, presentNames: List<String>, actor: Actor): ActionResult = try {
        // Offline, a write would be queued silently and finish later; ask the server first.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val stamp = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        val batch = db.batch()
            .set(meetings(orgId, group.id).document(meeting.id), write(meeting) + stamp)
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (isNew) "meeting.added" else "meeting.changed", group.name, listOf(meeting.date)))
        if (meeting.sharedWithEveryone) batch.set(shared(orgId).document(meeting.id), writeShared(sharedOf(meeting, group, presentNames)) + stamp)
        else if (!isNew) batch.delete(shared(orgId).document(meeting.id))
        batch.commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** A new meeting's id, made before saving so the page can keep it. */
    fun newId(orgId: String, groupId: String): String = meetings(orgId, groupId).document().id

    internal companion object {
        fun write(m: Meeting): Map<String, Any?> = mapOf(
            "date" to m.date, "time" to m.time, "kind" to m.kind, "held" to m.held,
            "title" to m.title, "place" to m.place, "agenda" to m.agenda,
            "present" to m.present, "guests" to m.guests, "decisions" to m.decisions, "minutes" to m.minutes,
            "followUps" to m.followUps.map { mapOf("id" to it.id, "what" to it.what, "who" to it.who, "due" to it.due, "done" to it.done) },
            "official" to m.official, "link" to m.link, "audience" to m.audience, "total" to m.total
        )

        /** What [m] shares with everyone: never the minutes or the follow-ups. */
        fun sharedOf(m: Meeting, group: Group, presentNames: List<String>) = SharedMeeting(m.id, group.id, group.name, m.date, m.time,
            m.kind, m.title, m.place, presentNames, m.total, m.decisions)

        fun writeShared(s: SharedMeeting): Map<String, Any?> = mapOf(
            "groupId" to s.groupId, "groupName" to s.groupName, "audience" to Meeting.EVERYONE,
            "date" to s.date, "time" to s.time, "kind" to s.kind, "title" to s.title, "place" to s.place,
            "present" to s.present, "total" to s.total, "decisions" to s.decisions
        )

        fun readShared(id: String, d: Map<String, Any?>): SharedMeeting {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            return SharedMeeting(id, d["groupId"] as? String ?: "", d["groupName"] as? String ?: "", d["date"] as? String ?: "",
                d["time"] as? String ?: "", d["kind"] as? String ?: Meeting.ORDINARY, d["title"] as? String ?: "",
                d["place"] as? String ?: "", strings(d["present"]), (d["total"] as? Number)?.toInt() ?: 0, strings(d["decisions"]))
        }

        fun read(id: String, d: Map<String, Any?>): Meeting {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            return Meeting(
                id = id,
                date = d["date"] as? String ?: "",
                time = d["time"] as? String ?: "",
                kind = d["kind"] as? String ?: Meeting.ORDINARY,
                // Meetings recorded before notices existed were all held.
                held = d["held"] as? Boolean ?: true,
                title = d["title"] as? String ?: "",
                place = d["place"] as? String ?: "",
                agenda = strings(d["agenda"]),
                present = strings(d["present"]),
                guests = strings(d["guests"]),
                decisions = strings(d["decisions"]),
                minutes = d["minutes"] as? String ?: "",
                followUps = (d["followUps"] as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>().mapNotNull { f ->
                    (f["id"] as? String)?.let {
                        FollowUp(it, f["what"] as? String ?: "", f["who"] as? String ?: "", f["due"] as? String ?: "", f["done"] == true)
                    }
                },
                official = d["official"] as? Boolean ?: true,
                link = d["link"] as? String ?: "",
                audience = d["audience"] as? String ?: Meeting.ONLY_GROUP,
                total = (d["total"] as? Number)?.toInt() ?: 0
            )
        }
    }
}
