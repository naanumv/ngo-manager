package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * A date known only as far as it is known: "2019" (a year), "2019-03" (a month) or "2019-03-01"
 * (a day). Older service is often known only from an annual report, so the app never asks for
 * more than people know.
 */
object FlexDate {
    const val DAY = "day"
    const val MONTH = "month"
    const val YEAR = "year"

    fun precision(value: String): String = when (value.length) {
        4 -> YEAR
        7 -> MONTH
        else -> DAY
    }

    /** [value] cut to [precision]: "2019-03-01" as a month is "2019-03". */
    fun cut(value: String, precision: String): String = when (precision) {
        YEAR -> value.take(4)
        MONTH -> value.take(7)
        else -> value
    }

    /** Sorts like a date: "2019" before "2019-03" before "2019-03-01". */
    fun sortKey(value: String): String = when (value.length) {
        4 -> "$value-00-00"
        7 -> "$value-00"
        else -> value
    }
}

/**
 * Service entered by hand, for what happened before the app recorded it (from old annual reports):
 * a position held, a committee served on, or anything else worth a reference. [from] and [to] are
 * [FlexDate]s; [to] empty means still serving. [source] says where it was found.
 */
data class ServiceEntry(
    val id: String,
    val title: String,
    val place: String = "",
    val from: String = "",
    val to: String = "",
    val source: String = ""
) {
    companion object {
        fun newId(): String = "s" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** What was entered by hand about a member's service (people/{id}/private/service). */
data class ServiceRecord(
    /** When they became a member, as far as known ([FlexDate]); "" when not entered. */
    val memberSince: String = "",
    val entries: List<ServiceEntry> = emptyList()
)

/**
 * One line of a member's service record, from whatever knows it: the app's own records (positions
 * held, committees, activities) or what was entered by hand. [from] and [to] are [FlexDate]s.
 */
data class ServiceLine(val kind: String, val title: String, val place: String, val from: String, val to: String, val byHand: Boolean) {
    companion object {
        const val JOINED = "joined"
        const val POSITION = "position"
        const val GROUP = "group"
        const val ACTIVITY = "activity"
        const val OTHER = "other"

        /**
         * A member's whole service record, in date order: when they joined (entered, or when the
         * register first had them), the positions they held (office holders now and before), the
         * committees and teams they served on, the activities they took part in, and what was
         * entered by hand.
         */
        fun recordOf(
            memberId: String,
            record: ServiceRecord,
            registeredOn: String?,
            holders: OfficeHolders,
            groups: List<Group>,
            activities: List<Activity>,
            orgName: String
        ): List<ServiceLine> = buildList {
            (record.memberSince.ifEmpty { registeredOn.orEmpty() }).takeIf { it.isNotEmpty() }?.let {
                add(ServiceLine(JOINED, orgName, orgName, it, "", record.memberSince.isNotEmpty()))
            }
            holders.now.filter { it.memberId == memberId }.forEach { add(ServiceLine(POSITION, it.position, orgName, it.since, "", false)) }
            holders.past.filter { it.memberId == memberId }.forEach { add(ServiceLine(POSITION, it.position, orgName, it.from, it.to, false)) }
            groups.forEach { g ->
                g.people.filter { it.memberId == memberId }.forEach { p ->
                    add(ServiceLine(GROUP, g.positions.firstOrNull { it.id == p.position }?.name.orEmpty(), g.name,
                        p.since.ifEmpty { g.termStartedOn }, "", false))
                }
                g.past.filter { it.memberId == memberId }.forEach { add(ServiceLine(GROUP, it.position, g.name, it.from, it.to, false)) }
            }
            // An activity's [place] is its kind ("@meeting"), said by the screen in the person's language.
            activities.filter { a -> a.members.any { it.id == memberId } }
                .forEach { a -> add(ServiceLine(ACTIVITY, a.title, a.kind, a.date, a.date, false)) }
            record.entries.forEach { add(ServiceLine(OTHER, it.title, it.place, it.from, it.to, true)) }
        }.sortedBy { FlexDate.sortKey(it.from) }
    }
}

/** The hand-entered part of members' service records; read with member details, changed with people.edit. */
class ServiceSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String, memberId: String) = db.document("organizations/$orgId/people/$memberId/private/service")

    fun watch(orgId: String, memberId: String): Flow<Result<ServiceRecord>> = doc(orgId, memberId).watch { read(it.data.orEmpty()) }

    /** Saves the record, with a history entry naming the member. */
    suspend fun save(orgId: String, member: Person, record: ServiceRecord, actor: Actor): ActionResult = try {
        db.batch()
            .set(doc(orgId, member.id), write(record) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "service.changed", member.name))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    internal companion object {
        fun write(r: ServiceRecord): Map<String, Any?> = mapOf(
            "memberSince" to r.memberSince,
            "entries" to r.entries.map { mapOf("id" to it.id, "title" to it.title, "place" to it.place, "from" to it.from, "to" to it.to, "source" to it.source) }
        )

        fun read(d: Map<String, Any?>): ServiceRecord = ServiceRecord(
            memberSince = d["memberSince"] as? String ?: "",
            entries = (d["entries"] as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>().mapNotNull { m ->
                (m["id"] as? String)?.let {
                    ServiceEntry(it, m["title"] as? String ?: "", m["place"] as? String ?: "", m["from"] as? String ?: "",
                        m["to"] as? String ?: "", m["source"] as? String ?: "")
                }
            }
        )
    }
}
