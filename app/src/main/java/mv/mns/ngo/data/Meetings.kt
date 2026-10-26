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
    val followUps: List<FollowUp> = emptyList()
) {
    companion object {
        const val ORDINARY = "ordinary"
        const val SPECIAL = "special"
        const val ANNUAL = "annual"
        const val OTHER = "other"
        val KINDS = listOf(ORDINARY, SPECIAL, ANNUAL, OTHER)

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

/** A meeting coming up for a group, for Home. */
data class ComingMeeting(val groupId: String, val groupName: String, val meeting: Meeting)

/** A group's meetings, newest first, and recording them; see [Meeting]. */
class MeetingsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun meetings(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/meetings")

    /** The group's meetings, live, newest first. */
    fun watchList(orgId: String, groupId: String): Flow<Result<List<Meeting>>> =
        meetings(orgId, groupId).orderBy("date", Query.Direction.DESCENDING).watch { snapshot ->
            snapshot.documents.map { read(it.id, it.data.orEmpty()) }
        }

    /** The group's meetings from [today] on that are not yet held (notices), soonest first. */
    fun watchComing(orgId: String, group: Group, today: String): Flow<Result<List<ComingMeeting>>> =
        meetings(orgId, group.id).whereGreaterThanOrEqualTo("date", today).watch { snapshot ->
            snapshot.documents.map { read(it.id, it.data.orEmpty()) }.filter { !it.held }
                .sortedWith(compareBy({ it.date }, { it.time })).map { ComingMeeting(group.id, group.name, it) }
        }

    /** Records a meeting, or saves changes to one, with a history entry naming the group and the date. */
    suspend fun save(orgId: String, group: Group, meeting: Meeting, isNew: Boolean, actor: Actor): ActionResult = try {
        // Offline, a write would be queued silently and finish later; ask the server first.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        db.batch()
            .set(meetings(orgId, group.id).document(meeting.id), write(meeting) + mapOf(
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (isNew) "meeting.added" else "meeting.changed", group.name, listOf(meeting.date)))
            .commit().await()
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
            "followUps" to m.followUps.map { mapOf("id" to it.id, "what" to it.what, "who" to it.who, "due" to it.due, "done" to it.done) }
        )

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
                }
            )
        }
    }
}
