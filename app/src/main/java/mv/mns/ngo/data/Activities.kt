package mv.mns.ngo.data

import mv.mns.ngo.R
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import java.util.Locale

/**
 * One thing the organisation did or took part in on a day: a meeting, workshop, visit... Recorded
 * with choices more than typing, so everyone can do it, and so reports can be made from it later.
 * [kind]: a ready-made kind ("@meeting"...) or one the organisation added. [involvement]: HELD,
 * ATTENDED or TOOK_PART. [members]: member ids from the register (with their names, so the list
 * reads without loading members). [series]: a name shared by related sessions (for example the
 * sessions validating one law), so a report can show them as one item.
 */
data class Activity(
    val id: String,
    val date: String,
    val kind: String,
    val involvement: String,
    val title: String = "",
    val partners: List<String> = emptyList(),
    val place: String = "",
    val members: List<ActivityMember> = emptyList(),
    val guests: List<String> = emptyList(),
    val series: String = "",
    val notes: String = "",
    /** Answers to the organisation's own questions on the activity form, by field id. */
    val values: Map<String, Any> = emptyMap(),
    /**
     * The annual report's area it belongs to ("Awareness"), when the organisation asks it while recording (Set up
     * activities, off by default; owner, 2026-11-03); "" when not said: sorted at the year's end as before.
     */
    val area: String = "",
    /** How many people the activity reached, as a number (owner, 2026-11-16: an audience of 200 is not named one by one). */
    val reached: Reached? = null,
    /**
     * Guests who are in People (a volunteer, someone the organisation serves...), by id with their names (owner,
     * 2026-12-01: one person, linked everywhere), so their page lists the activity. Kept apart from [members], so
     * member counts stay members only; said with the [guests] everywhere ([guestNames]).
     */
    val people: List<ActivityMember> = emptyList(),
    /**
     * The meeting it was prepared from ("<group id>/<meeting id>"), or "": one activity per meeting, so it is never added
     * twice (reviewer, 2026-12-21); later changes to the meeting never change the activity.
     */
    val fromMeeting: String = ""
) {
    /** Every guest's name: those typed and those chosen from People. */
    val guestNames: List<String> get() = guests + people.map { it.name }

    companion object {
        const val HELD = "held"
        const val ATTENDED = "attended"
        const val TOOK_PART = "took_part"
        val INVOLVEMENTS = listOf(HELD, ATTENDED, TOOK_PART)
    }
}

data class ActivityMember(val id: String, val name: String)

/**
 * People an activity reached, counted or [estimate]d: a [total], and if the organisation keeps them, [parts] by its own
 * groups (Women, Men, Children...), in its order. A total left out is the parts added up.
 */
data class Reached(val total: Int = 0, val estimate: Boolean = false, val parts: List<Pair<String, Int>> = emptyList()) {
    val people: Int get() = if (total > 0) total else parts.sumOf { it.second }

    companion object {
        /** As stored: {total, estimate, parts: [{group, n}]} (a list, so a group's name is never a key). */
        fun write(r: Reached?): Map<String, Any>? = r?.let {
            mapOf("total" to it.total, "estimate" to it.estimate, "parts" to it.parts.map { (g, n) -> mapOf("group" to g, "n" to n) })
        }

        fun read(stored: Any?): Reached? = (stored as? Map<*, *>)?.let { m ->
            Reached((m["total"] as? Number)?.toInt() ?: 0, m["estimate"] == true,
                (m["parts"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { p ->
                    (p["group"] as? String)?.let { g -> g to ((p["n"] as? Number)?.toInt() ?: 0) }
                }.filter { it.second > 0 })
        }?.takeIf { it.people > 0 }
    }
}

/** Reading "People reached" as typed on the form. */
/** Who took part in activities, each person once. */
object TookPart {
    /**
     * How many members and how many guests took part in [activities]. Someone who came as a guest and is a member at
     * a later one of them is one person, counted as a member (owner, 2026-12-31: a 2025 guest who joined in 2026 was
     * counted twice in a report of both years).
     */
    fun count(activities: List<Activity>): Pair<Int, Int> {
        val members = activities.flatMap { it.members }.distinctBy { it.id.ifBlank { it.name.lowercase() } }
        val memberNames = members.map { simple(it.name) }.toSet()
        val guests = activities.flatMap { it.guestNames }.map(::simple).filter { it.isNotEmpty() && it !in memberNames }.distinct()
        return members.size to guests.size
    }

    private fun simple(name: String) = name.trim().lowercase().replace(Regex("\\s+"), " ")
}

object ReachInput {
    sealed interface Read {
        data class Fine(val reached: Reached?) : Read
        /** A text resource, and the group it is about ("" for the total). */
        data class Problem(val message: Int, val group: String = "") : Read
    }

    /**
     * [total] and each group's number as typed ("" for none). Nothing typed is no count. Parts adding up to more than
     * the total are refused: one of them is mistyped.
     */
    fun read(total: String, estimate: Boolean, parts: List<Pair<String, String>>): Read {
        fun number(t: String): Int? = t.trim().takeIf { it.isNotEmpty() }?.let { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: -1 }
        val t = number(total)
        if (t == -1) return Read.Problem(mv.mns.ngo.R.string.activity_reach_error_number)
        val counted = mutableListOf<Pair<String, Int>>()
        for ((group, typed) in parts) {
            val n = number(typed)
            if (n == -1) return Read.Problem(mv.mns.ngo.R.string.activity_reach_error_number, group)
            if (n != null && n > 0) counted += group to n
        }
        if (t != null && t > 0 && counted.sumOf { it.second } > t) return Read.Problem(mv.mns.ngo.R.string.activity_reach_error_more)
        val r = Reached(t ?: 0, estimate, counted)
        return Read.Fine(r.takeIf { it.people > 0 })
    }

    /** People reached across [activities], each activity once, and whether any number in it is an estimate. */
    fun total(activities: List<Activity>): Pair<Int, Boolean> =
        activities.mapNotNull { it.reached }.let { all -> all.sumOf { it.people } to all.any { it.estimate } }
}

/** The organisation's own lists for activities (settings/activities): kinds it added, and names it has used. */
data class ActivitySettings(
    val kinds: List<String> = emptyList(),
    val partners: List<String> = emptyList(),
    val places: List<String> = emptyList(),
    val guests: List<String> = emptyList(),
    /** The organisation's own questions, asked after the core ones (date, kind, partners...). */
    val form: MemberForm = MemberForm(emptyList()),
    /** Import activities is offered (to people who may record them) only while this is on. */
    val importOn: Boolean = false,
    /**
     * What each activity shows in the activities list, in this order (Set up activities): the
     * first part leads the row, the others follow it. Core parts are in [LIST_PARTS]; the
     * organisation's own questions by their field id.
     */
    val listParts: List<String> = DEFAULT_LIST_PARTS,
    /** Whether "Report area" is asked when recording an activity (the year-end sorting then becomes a short review). */
    val askArea: Boolean = false,
    /** Report areas used so far, most recent first: the list grows as new ones are typed. */
    val areas: List<String> = emptyList(),
    /**
     * The groups "People reached" is counted in (Set up activities; owner, 2026-11-16), in this order, for example Women
     * and Men, or Children and Adults. None: only the total is asked.
     */
    val reachGroups: List<String> = emptyList(),
    /** Partner names said to be different partners though written alike (their [PartnerNames.key]s), not offered again. */
    val partnersApart: List<String> = emptyList()
) {
    val allKinds: List<String> get() = READY_KINDS + kinds

    /** After saving [activity]: partners and places it used are remembered, most recent first. */
    fun remembering(activity: Activity): ActivitySettings = copy(
        partners = (activity.partners + partners).distinctBy { it.lowercase() }.take(MAX_REMEMBERED),
        places = (listOf(activity.place).filter { it.isNotBlank() } + places).distinctBy { it.lowercase() }.take(MAX_REMEMBERED),
        guests = (activity.guests + guests).distinctBy { it.lowercase() }.take(MAX_REMEMBERED),
        areas = (listOf(activity.area.trim()).filter { it.isNotBlank() } + areas).distinctBy { it.lowercase() }.take(MAX_REMEMBERED)
    )

    companion object {
        val READY_KINDS = listOf("@meeting", "@workshop", "@training", "@awareness", "@event", "@visit", "@other")
        const val PART_TITLE = "@title"
        const val PART_DATE = "@date"
        const val PART_KIND = "@kind"
        const val PART_INVOLVEMENT = "@involvement"
        const val PART_PARTNERS = "@partners"
        const val PART_PLACE = "@place"
        const val PART_PEOPLE = "@people"
        const val PART_SERIES = "@series"
        val LIST_PARTS = listOf(PART_TITLE, PART_DATE, PART_KIND, PART_INVOLVEMENT, PART_PARTNERS, PART_PLACE, PART_PEOPLE, PART_SERIES)
        /** As the list always showed it, so nothing changes until the organisation chooses. */
        val DEFAULT_LIST_PARTS = listOf(PART_DATE, PART_TITLE, PART_KIND, PART_INVOLVEMENT, PART_PARTNERS, PART_PEOPLE)
        const val MAX_REMEMBERED = 200
    }
}

/** Pure rules for activities, kept apart from the database so they can be tested. */
/**
 * Which activities the list shows (owner, 2026-11-16: filtered like the members list, with how many are shown).
 * Each condition is "" for any: a [year] ("2026"), a [month] ("01".."12", within the year or in every year), a
 * [kind], how the organisation was [involvement], a [partner] and a [series] (both by name, any capitals).
 */
data class ActivityFilter(
    val year: String = "",
    val month: String = "",
    val kind: String = "",
    val involvement: String = "",
    val partner: String = "",
    val series: String = ""
) {
    val isEmpty: Boolean get() = this == ActivityFilter()

    fun apply(all: List<Activity>): List<Activity> = all.filter { a ->
        (year.isEmpty() || a.date.take(4) == year) &&
            (month.isEmpty() || a.date.drop(5).take(2) == month) &&
            (kind.isEmpty() || a.kind == kind) &&
            (involvement.isEmpty() || a.involvement == involvement) &&
            (partner.isEmpty() || a.partners.any { it.trim().equals(partner.trim(), ignoreCase = true) }) &&
            (series.isEmpty() || a.series.trim().equals(series.trim(), ignoreCase = true))
    }

    companion object {
        /** The partners and series [all] name, each once (the first spelling kept), in alphabetical order, for choosing. */
        fun partnersIn(all: List<Activity>): List<String> = all.flatMap { it.partners }.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        fun seriesIn(all: List<Activity>): List<String> = all.map { it.series.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    }
}

/**
 * Partner names written differently for one partner ("Ministry of Health, Family and Welfare." and "Ministry of health
 * family & welfare"): found by a [key] that leaves out capitals, punctuation, "the" and "&", only to be shown together.
 */
object PartnerNames {
    fun key(name: String): String = name.lowercase(Locale.ROOT).replace("&", " and ").replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ")
        .trim().removePrefix("the ").replace(Regex("\\s+"), " ")

    /** Groups of two or more spellings, with how many activities use each, most used first; not those kept apart. */
    fun alike(all: List<Activity>, apart: List<String>): List<List<Pair<String, Int>>> {
        val uses = all.flatMap { it.partners.map(String::trim).filter(String::isNotEmpty).distinct() }.groupingBy { it }.eachCount()
        return uses.entries.groupBy { key(it.key) }.filterKeys { it.isNotEmpty() && it !in apart }.values
            .filter { it.size > 1 }
            .map { g -> g.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value } }
            .sortedBy { it.first().first.lowercase(Locale.ROOT) }
    }

    /** [partners] with every one of [from] made [to], each partner once. */
    fun renamed(partners: List<String>, from: List<String>, to: String): List<String> =
        partners.map { p -> if (from.any { it.trim() == p.trim() }) to else p }.distinctBy { it.trim().lowercase(Locale.ROOT) }
}

object ActivityRules {
    /**
     * Up to [limit] members who most often took part in activities like this one (the same kind,
     * or with one of the same partners; any activity while neither is chosen), most frequent
     * first, then the most recent. [leaveOut]: people already offered (office holders, chosen).
     */
    /** The latest activity of [series] (by name, any capitals), for starting the next one from who came. */
    fun lastInSeries(all: List<Activity>, series: String): Activity? =
        all.filter { it.series.trim().equals(series.trim(), ignoreCase = true) }.maxWithOrNull(compareBy<Activity> { it.date }.thenBy { it.id })

    fun oftenTakePart(all: List<Activity>, kind: String, partners: List<String>, leaveOut: Set<String>, limit: Int = 3): List<String> {
        val alike = all.filter { (kind.isEmpty() && partners.isEmpty()) || it.kind == kind || it.partners.any { p -> p in partners } }
        val times = mutableMapOf<String, Int>()
        val last = mutableMapOf<String, String>()
        alike.forEach { activity ->
            activity.members.map { it.id }.distinct().filter { it !in leaveOut }.forEach { id ->
                times[id] = (times[id] ?: 0) + 1
                if (activity.date > (last[id] ?: "")) last[id] = activity.date
            }
        }
        return times.keys.sortedWith(compareByDescending<String> { times[it] }.thenByDescending { last[it] }).take(limit)
    }

    /**
     * When adding an activity: the series the organisation is most likely continuing, from the
     * latest activity of the same kind with the same partner that belonged to a series. Offered,
     * never forced.
     */
    fun suggestedSeries(all: List<Activity>, kind: String, partners: List<String>): String? =
        all.filter { it.series.isNotBlank() && it.kind == kind && it.partners.any { p -> partners.any { q -> q.equals(p, ignoreCase = true) } } }
            .maxByOrNull { it.date }?.series

    /** The place last used with any of these partners, so it need not be chosen again. */
    fun suggestedPlace(all: List<Activity>, partners: List<String>): String? =
        all.filter { it.place.isNotBlank() && it.partners.any { p -> partners.any { q -> q.equals(p, ignoreCase = true) } } }
            .maxByOrNull { it.date }?.place

    /**
     * The report area most likely meant for a new activity: the latest one used with the same partner, else with the
     * same kind. Offered, never forced, like the series.
     */
    fun suggestedArea(all: List<Activity>, kind: String, partners: List<String>): String? {
        val withArea = all.filter { it.area.isNotBlank() }
        return withArea.filter { it.partners.any { p -> partners.any { q -> q.equals(p, ignoreCase = true) } } }.maxByOrNull { it.date }?.area
            ?: withArea.filter { kind.isNotEmpty() && it.kind == kind }.maxByOrNull { it.date }?.area
    }

    /** The title of the latest session in [series], for the next session of it. */
    fun suggestedTitle(all: List<Activity>, series: String): String? =
        all.filter { it.title.isNotBlank() && it.series.equals(series, ignoreCase = true) }.maxByOrNull { it.date }?.title

    /** Every series name used so far, most recent first. */
    fun seriesNames(all: List<Activity>): List<String> =
        all.sortedByDescending { it.date }.map { it.series }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }

    /** Newest first; on the same day, in the order they were recorded. */
    fun sorted(all: List<Activity>): List<Activity> = all.sortedByDescending { it.date }

    /** Activities whose title, partner, place, series, notes or people contain [query]. */
    fun matching(all: List<Activity>, query: String): List<Activity> {
        val q = query.trim()
        if (q.isEmpty()) return all
        return all.filter { a ->
            (listOf(a.title, a.place, a.series, a.notes) + a.partners + a.guestNames + a.members.map { it.name })
                .any { it.contains(q, ignoreCase = true) }
        }
    }

    /** A copy for doing the same again on [date]: same kind, partners, place, people and series. */
    fun repeat(activity: Activity, date: String): Activity = activity.copy(id = "", date = date, notes = "", fromMeeting = "")

    /**
     * A new activity prepared from a held meeting, filled in as far as the meeting says (owner, 2026-12-27; it was
     * date, title, place and partners only): kind Meeting; the members marked present, from every committee at a joint
     * meeting; others present as guests; and its decisions and what was discussed as the notes. Whoever adds it may
     * change any of it. [people]: everyone the meeting could mark, as (key, name); [decisions] and [discussed] are the
     * notes' two headings, in the app's language.
     */
    fun fromMeeting(m: Meeting, groupId: String, title: String, people: List<Pair<String, String>> = emptyList(),
                    decisions: String = "", discussed: String = ""): Activity {
        val names = people.toMap()
        val present = m.present.distinct().mapNotNull { key -> names[key]?.trim()?.takeIf { it.isNotEmpty() }?.let { key to it } }
        return Activity(
            id = "", date = m.date, kind = KIND_MEETING, involvement = Activity.HELD, title = m.title.ifBlank { title },
            partners = m.outsideOrgs, place = m.place, fromMeeting = "$groupId/${m.id}",
            members = present.filter { it.first.startsWith(MEMBER_KEY) }.map { (key, name) -> ActivityMember(key.removePrefix(MEMBER_KEY), name) },
            guests = present.filterNot { it.first.startsWith(MEMBER_KEY) }.map { it.second },
            notes = meetingNotes(m, decisions, discussed))
    }

    /** The decisions, then what was discussed, each numbered under its heading; "" when there is neither. */
    fun meetingNotes(m: Meeting, decisions: String, discussed: String): String = listOf(
        decisions to m.decisions.map { it.text },
        discussed to m.discussed.map { d -> listOf(d.title, d.notes).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(": ") }
    ).mapNotNull { (heading, lines) ->
        lines.map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
            ?.mapIndexed { i, line -> "${i + 1}. $line" }?.let { (listOf(heading) + it).joinToString("\n") }
    }.joinToString("\n\n")

    private const val KIND_MEETING = "@meeting"
    private const val MEMBER_KEY = "m:"
}

/**
 * A held meeting sent to Activities by one of its committee's people who cannot record activities (owner, 2026-12-27),
 * waiting, already filled in ([activity]), for those who record activities. Its id is the one its activity will have.
 */
data class ActivityRequest(val id: String, val activity: Activity, val groupName: String, val requestedBy: String, val requestedByEmail: String)

/** Reads and saves activities (organizations/{org}/activities) and their settings. */
class ActivitiesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun activities(orgId: String) = db.collection("organizations/$orgId/activities")
    // The kinds (set up with activities.setup) and the names remembered while recording
    // (activities.edit) are kept apart, so recording never needs the right to set up.
    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/activities")
    private fun namesDoc(orgId: String) = db.document("organizations/$orgId/settings/activityNames")

    /** Every activity, live. */
    fun watchList(orgId: String): Flow<Result<List<Activity>>> = activities(orgId).watch { snapshot -> snapshot.documents.map { activityOf(it) } }

    private fun activityOf(doc: DocumentSnapshot): Activity {
        @Suppress("UNCHECKED_CAST")
        return Activity(
            id = doc.id,
            date = doc.getString("date").orEmpty(),
            kind = doc.getString("kind").orEmpty(),
            involvement = doc.getString("involvement") ?: Activity.HELD,
            title = doc.getString("title").orEmpty(),
            partners = (doc.get("partners") as? List<*>).orEmpty().filterIsInstance<String>(),
            place = doc.getString("place").orEmpty(),
            members = (doc.get("members") as? List<Map<String, Any?>>).orEmpty().mapNotNull { m ->
                (m["id"] as? String)?.let { ActivityMember(it, m["name"] as? String ?: "") }
            },
            guests = (doc.get("guests") as? List<*>).orEmpty().filterIsInstance<String>(),
            series = doc.getString("series").orEmpty(),
            notes = doc.getString("notes").orEmpty(),
            values = (doc.get("values") as? Map<String, Any>).orEmpty(),
            area = doc.getString("area").orEmpty(),
            reached = Reached.read(doc.get("reached")),
            people = (doc.get("people") as? List<Map<String, Any?>>).orEmpty().mapNotNull { m ->
                (m["id"] as? String)?.let { ActivityMember(it, m["name"] as? String ?: "") }
            },
            fromMeeting = doc.getString("fromMeeting").orEmpty()
        )
    }

    /** The id of the activity prepared from [meeting] ("<group id>/<meeting id>"), as the database requires it. */
    fun fromMeetingId(meeting: String): String = "meeting_" + meeting.replace('/', '_')

    private fun requests(orgId: String) = db.collection("organizations/$orgId/activityRequests")

    /** Meetings sent to Activities and waiting to be added, live (for those who record activities). */
    fun watchRequests(orgId: String): Flow<Result<List<ActivityRequest>>> = requests(orgId).watch { snapshot ->
        snapshot.documents.map { d ->
            @Suppress("UNCHECKED_CAST")
            ActivityRequest(d.id, Activity(id = "", date = d.getString("date").orEmpty(), kind = d.getString("kind").orEmpty(),
                involvement = d.getString("involvement") ?: Activity.HELD, title = d.getString("title").orEmpty(),
                partners = (d.get("partners") as? List<*>).orEmpty().filterIsInstance<String>(), place = d.getString("place").orEmpty(),
                members = (d.get("members") as? List<Map<String, Any?>>).orEmpty().mapNotNull { m ->
                    (m["id"] as? String)?.let { ActivityMember(it, m["name"] as? String ?: "") } },
                guests = (d.get("guests") as? List<*>).orEmpty().filterIsInstance<String>(), notes = d.getString("notes").orEmpty(),
                fromMeeting = d.getString("fromMeeting").orEmpty()),
                d.getString("groupName").orEmpty(), d.getString("requestedBy").orEmpty(), d.getString("requestedByEmail").orEmpty())
        }.sortedBy { it.activity.date }
    }

    /** Whether this person has sent [meeting] ("<group id>/<meeting id>") and it still waits, live; null until known. */
    fun watchMyRequest(orgId: String, meeting: String): Flow<Result<Boolean>> =
        requests(orgId).document(fromMeetingId(meeting)).watch { it.exists() }

    /** Sends a held meeting's prepared [activity] to those who record activities, in [byName]'s name, with its history entry. */
    suspend fun sendRequest(orgId: String, activity: Activity, groupName: String, byName: String, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            val data = hashMapOf<String, Any>(
                "date" to activity.date, "kind" to activity.kind, "involvement" to activity.involvement, "title" to activity.title.trim(),
                "partners" to activity.partners, "place" to activity.place.trim(),
                "members" to activity.members.map { mapOf("id" to it.id, "name" to it.name) }, "guests" to activity.guests,
                "notes" to activity.notes.trim(), "fromMeeting" to activity.fromMeeting, "groupName" to groupName.trim(),
                "requestedBy" to byName.trim().take(200), "requestedByEmail" to actor.email,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
            db.batch().apply {
                set(requests(orgId).document(fromMeetingId(activity.fromMeeting)), data)
                set(db.collection("organizations/$orgId/auditLog").document(),
                    historyEntry(actor, "member", "activity.requested", activity.title.ifBlank { activity.date }))
            }.commit().await()
            ActionResult.Done
        }

    /** Lets a waiting meeting go without adding it (those who record activities), with its history entry. */
    suspend fun dropRequest(orgId: String, request: ActivityRequest, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch().apply {
            delete(requests(orgId).document(request.id))
            set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "activity.request_dropped", request.activity.title.ifBlank { request.activity.date }))
        }.commit().await()
        ActionResult.Done
    }

    /** Whether an activity was prepared from [meeting] ("<group id>/<meeting id>"), live: false when none, null until read. */
    fun watchFromMeeting(orgId: String, meeting: String): Flow<Result<Boolean>> =
        activities(orgId).whereEqualTo("fromMeeting", meeting).limit(1).watch { snapshot -> !snapshot.isEmpty }

    /** The activities one member took part in (found by memberIds, which every save keeps). */
    fun watchForMember(orgId: String, memberId: String): Flow<Result<List<Activity>>> =
        activities(orgId).whereArrayContains("memberIds", memberId).watch { snapshot -> snapshot.documents.map { activityOf(it) } }

    /**
     * Guests typed by name in past activities, kept in People in Guests at last (owner, 2026-12-01: "bring in past
     * guests"): one person for each name in [names], and every activity naming them now links that person instead.
     */
    suspend fun keepPastGuests(orgId: String, names: List<String>, all: List<Activity>, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val wanted = names.map { it.trim() }.filter { it.isNotEmpty() }.associateBy { it.lowercase() }
        val ids = wanted.mapValues { db.collection("organizations/$orgId/people").document().id }
        val firstDay = wanted.keys.associateWith { key -> all.filter { a -> a.guests.any { it.trim().lowercase() == key } }.minOfOrNull { it.date }.orEmpty() }
        val writes = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
        wanted.forEach { (key, name) ->
            writes += { b -> b.set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.GUESTS}/people/${ids.getValue(key)}"), mapOf(
                "name" to name, "status" to "current", "member" to false, "since" to firstDay[key].orEmpty(), "until" to "",
                "values" to emptyMap<String, Any>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())) }
        }
        all.filter { a -> a.guests.any { it.trim().lowercase() in wanted } }.forEach { a ->
            val moving = a.guests.filter { it.trim().lowercase() in wanted }
            val people = (a.people + moving.map { ActivityMember(ids.getValue(it.trim().lowercase()), it.trim()) }).distinctBy { it.id }
            writes += { b -> b.update(activities(orgId).document(a.id), mapOf(
                "guests" to a.guests - moving.toSet(),
                "people" to people.map { mapOf("id" to it.id, "name" to it.name) }, "peopleIds" to people.map { it.id },
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())) }
        }
        writes.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { it(this) } }.commit().await() }
        db.collection("organizations/$orgId/auditLog").document()
            .set(historyEntry(actor, "member", "guests.kept", wanted.size.toString())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** The activities anyone in the register took part in: as a member, or as a guest chosen from People. Newest first. */
    fun watchForPerson(orgId: String, id: String): Flow<Result<List<Activity>>> =
        combine(watchForMember(orgId, id),
            activities(orgId).whereArrayContains("peopleIds", id).watch { snapshot -> snapshot.documents.map { activityOf(it) } }) { a, b ->
            runCatching { (a.getOrThrow() + b.getOrThrow()).distinctBy { it.id }.sortedByDescending { it.date } }
        }

    /** Kinds, the activity form and the remembered names, live (two documents, watched together). */
    fun watchSettings(orgId: String): Flow<Result<ActivitySettings>> =
        combine(settingsDoc(orgId).watch { it }, namesDoc(orgId).watch { it }) { doc, names ->
            runCatching { settingsOf(doc.getOrThrow(), names.getOrThrow()) }
        }

    private fun settingsOf(doc: DocumentSnapshot, names: DocumentSnapshot): ActivitySettings {
        // Names recorded before they had their own place are still read from the settings.
        fun list(key: String) = ((names.get(key) ?: doc.get(key)) as? List<*>).orEmpty().filterIsInstance<String>()
        return ActivitySettings(
            kinds = (doc.get("kinds") as? List<*>).orEmpty().filterIsInstance<String>(),
            partners = list("partners"), places = list("places"), guests = list("guests"),
            form = MemberForm(FormFields.fromStored(doc.get("fields"))),
            importOn = doc.getBoolean("importOn") == true,
            listParts = (doc.get("listParts") as? List<*>)?.filterIsInstance<String>()?.takeIf { it.isNotEmpty() } ?: ActivitySettings.DEFAULT_LIST_PARTS,
            askArea = doc.getBoolean("askArea") == true,
            areas = list("areas"),
            partnersApart = (names.get("partnersApart") as? List<*>).orEmpty().filterIsInstance<String>(),
            reachGroups = (doc.get("reachGroups") as? List<*>).orEmpty().filterIsInstance<String>()
        )
    }

    /** Adds ([activity] id empty) or changes an activity, remembers its partner and place, and records it in the history. */
    suspend fun save(orgId: String, activity: Activity, settings: ActivitySettings, actor: Actor): ActionResult = attempt(orgId, actor) {
        // One activity per meeting (reviewer, 2026-12-27): prepared from a meeting, it has the meeting's own id, so two
        // people adding it at once write one record, never two; the database keeps that id and that link.
        val ref = when {
            activity.id.isNotEmpty() -> activities(orgId).document(activity.id)
            activity.fromMeeting.isNotEmpty() -> activities(orgId).document(fromMeetingId(activity.fromMeeting))
            else -> activities(orgId).document()
        }
        val after = settings.remembering(activity)
        val data = mapOf(
                "date" to activity.date,
                "kind" to activity.kind,
                "involvement" to activity.involvement,
                "title" to activity.title.trim(),
                "partners" to activity.partners,
                "place" to activity.place.trim(),
                "members" to activity.members.map { mapOf("id" to it.id, "name" to it.name) },
                // Lets a member's page find their activities with one search.
                "memberIds" to activity.members.map { it.id },
                "guests" to activity.guests,
                "people" to activity.people.map { mapOf("id" to it.id, "name" to it.name) },
                // Lets a person's page in People find the activities they were a guest at.
                "peopleIds" to activity.people.map { it.id },
                "series" to activity.series.trim(),
                "notes" to activity.notes.trim(),
                "values" to activity.values,
                "area" to activity.area.trim(),
                "reached" to Reached.write(activity.reached),
                "fromMeeting" to activity.fromMeeting,
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        val names = if (after == settings) null else mapOf(
                "partners" to after.partners, "places" to after.places, "guests" to after.guests, "areas" to after.areas,
                "partnersApart" to after.partnersApart,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            )
        val history = historyEntry(actor, "member", if (activity.id.isEmpty()) "activity.added" else "activity.changed",
            activity.title.ifBlank { activity.date })
        val log = db.collection("organizations/$orgId/auditLog").document()
        if (activity.id.isEmpty() && activity.fromMeeting.isNotEmpty()) {
            // Added from a meeting: read and written as one step, so if a colleague adds it at the same moment, one of
            // the two finds it there and is told so, instead of writing over it (reviewer, 2026-12-27).
            // A request to add it, if one waits, goes with it.
            val request = requests(orgId).document(fromMeetingId(activity.fromMeeting))
            val added = db.runTransaction { t ->
                if (t.get(ref).exists()) false
                else { t.set(ref, data); names?.let { t.set(namesDoc(orgId), it) }; t.set(log, history); t.delete(request); true }
            }.await()
            if (!added) return@attempt ActionResult.Problem(R.string.meeting_in_activities)
        } else db.batch().apply {
            set(ref, data)
            names?.let { set(namesDoc(orgId), it) }
            set(log, history)
        }.commit().await()
        ActionResult.Done
    }

    /**
     * Adds checked activities ([ActivityImport]) in batches, remembers their partners, places and
     * guests, and records one history entry with how many were imported.
     */
    suspend fun importActivities(orgId: String, rows: List<ActivityRow>, settings: ActivitySettings, actor: Actor,
                                 /** Guests are kept in People in Guests ([BuiltInGroups.GUESTS]) and linked, one person per name. */
                                 keepGuests: Boolean = false): ImportResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        var names = settings
        // One person per guest name across the whole file (the same name twice is the same guest; People can join or part them).
        val guestIds = mutableMapOf<String, String>()
        rows.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { row ->
                val a = if (!keepGuests || row.activity.guests.isEmpty()) row.activity else {
                    // A name several people in People have stays as written, to be chosen on the activity, never a new one.
                    val people = row.activity.guests.filter { it !in row.sameNamed }.map { name ->
                        val key = name.trim().lowercase()
                        val id = guestIds.getOrPut(key) {
                            db.collection("organizations/$orgId/people").document().id.also { id ->
                                batch.set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.GUESTS}/people/$id"), mapOf(
                                    "name" to name.trim(), "status" to "current", "member" to false, "since" to row.activity.date, "until" to "",
                                    "values" to emptyMap<String, Any>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                            }
                        }
                        ActivityMember(id, name.trim())
                    }
                    row.activity.copy(guests = row.activity.guests.filter { it in row.sameNamed }, people = (row.activity.people + people).distinctBy { it.id })
                }
                names = names.remembering(a)
                batch.set(activities(orgId).document(), mapOf(
                    "date" to a.date, "kind" to a.kind, "involvement" to a.involvement, "title" to a.title,
                    "partners" to a.partners, "place" to a.place,
                    "members" to a.members.map { mapOf("id" to it.id, "name" to it.name) }, "memberIds" to a.members.map { it.id },
                    "guests" to a.guests, "series" to a.series, "notes" to a.notes, "values" to a.values, "area" to a.area,
                    "people" to a.people.map { mapOf("id" to it.id, "name" to it.name) }, "peopleIds" to a.people.map { it.id },
                    "reached" to Reached.write(a.reached), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            batch.commit().await()
        }
        db.batch()
            .set(namesDoc(orgId), mapOf("partners" to names.partners, "places" to names.places, "guests" to names.guests, "areas" to names.areas,
                "partnersApart" to names.partnersApart,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "activities.imported", rows.size.toString()))
            .commit().await()
        ImportResult(rows.size, emptyList(), null)
    } catch (error: Exception) {
        ImportResult(0, emptyList(), messageForDatabaseError(error))
    }

    /**
     * One partner written several ways becomes one name (owner, 2026-11-16: the person chooses, nothing is merged by
     * itself): every activity naming one of [from] names [to] instead, in batches, and the remembered names follow.
     */
    suspend fun renamePartner(orgId: String, from: List<String>, to: String, all: List<Activity>, settings: ActivitySettings, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            val changed = all.mapNotNull { a -> PartnerNames.renamed(a.partners, from, to).takeIf { it != a.partners }?.let { a to it } }
            changed.chunked(400).forEach { chunk ->
                db.batch().apply {
                    chunk.forEach { (a, partners) ->
                        update(activities(orgId).document(a.id), mapOf("partners" to partners, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                }.commit().await()
            }
            val names = settings.copy(partners = PartnerNames.renamed(settings.partners, from, to))
            db.batch()
                .set(namesDoc(orgId), mapOf("partners" to names.partners, "places" to names.places, "guests" to names.guests, "areas" to names.areas,
                    "partnersApart" to names.partnersApart, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                .set(db.collection("organizations/$orgId/auditLog").document(),
                    historyEntry(actor, "member", "activity.partner_renamed", to, listOf(changed.size.toString())))
                .commit().await()
            ActionResult.Done
        }

    /** Names written alike that are different partners: remembered, so they are not offered again. */
    suspend fun keepPartnersApart(orgId: String, key: String, settings: ActivitySettings, actor: Actor): ActionResult = attempt(orgId, actor) {
        val names = settings.copy(partnersApart = (settings.partnersApart + key).distinct())
        namesDoc(orgId).set(mapOf("partners" to names.partners, "places" to names.places, "guests" to names.guests, "areas" to names.areas,
            "partnersApart" to names.partnersApart, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    }

    /** Removes an activity recorded by mistake, with a history entry. */
    suspend fun delete(orgId: String, activity: Activity, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(activities(orgId).document(activity.id))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "activity.deleted", activity.title.ifBlank { activity.date }))
            .commit().await()
        ActionResult.Done
    }

    /** Saves the activities set-up: the organisation's own kinds, its own questions, and whether import is offered. */
    suspend fun saveSetup(orgId: String, before: ActivitySettings, after: ActivitySettings, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(settingsDoc(orgId), mapOf(
                "kinds" to after.kinds, "fields" to FormFields.toStored(after.form.fields), "importOn" to after.importOn,
                "listParts" to after.listParts, "askArea" to after.askArea, "reachGroups" to after.reachGroups,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "activity.kinds", null,
                MemberForm.changes(before.form.copy(importOn = before.importOn), after.form.copy(importOn = after.importOn)) +
                    listOfNotNull("@kinds".takeIf { before.kinds != after.kinds }, "@list".takeIf { before.listParts != after.listParts },
                        "@area".takeIf { before.askArea != after.askArea }, "@reach".takeIf { before.reachGroups != after.reachGroups })))
            .commit().await()
        ActionResult.Done
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}

/** Guest names typed in activities, not kept in People yet: each name once (as first written), with how many activities name it. */
object PastGuests {
    fun of(all: List<Activity>): List<Pair<String, Int>> =
        all.flatMap { a -> a.guests.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() } }
            .groupBy { it.lowercase() }.map { (_, same) -> same.first() to same.size }.sortedBy { it.first.lowercase() }
}
