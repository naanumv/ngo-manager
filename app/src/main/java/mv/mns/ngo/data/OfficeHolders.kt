package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Someone holding one of the organisation's positions, since [since] ("2026-10-26"). */
data class OfficeHolder(
    val email: String,
    val positionId: String,
    val position: String,
    val name: String,
    val memberId: String? = null,
    val since: String = ""
)

/** The office holders now, and everyone who held a position before (with from and to). */
data class OfficeHolders(val now: List<OfficeHolder> = emptyList(), val past: List<PastHolder> = emptyList())

/** Someone who held a position: who, which, from when to when. */
data class PastHolder(val email: String, val positionId: String, val position: String, val name: String, val memberId: String?, val from: String, val to: String)

/**
 * Who holds which position (organizations/{org}/settings/officeHolders), and who held one before.
 * Positions belong to People with access, which only access managers may read, so this short list
 * is kept for everyone in the organisation: members see who is President, who is in a committee
 * by their position, and the history of who served when (the annual report and service records
 * use it). Kept up to date by access managers' phones whenever People with access or the
 * positions change (see [keepUpToDate]).
 */
class OfficeHoldersSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/officeHolders")

    /** Holders now and before, live. */
    fun watchAll(orgId: String): Flow<Result<OfficeHolders>> = doc(orgId).watch { snapshot -> read(snapshot.data.orEmpty()) }

    /** Member id -> position name, for those holders who are in the members register. */
    fun watch(orgId: String): Flow<Result<Map<String, String>>> = watchAll(orgId).map { answer ->
        answer.map { all -> all.now.mapNotNull { h -> h.memberId?.let { it to h.position } }.toMap() }
    }

    /**
     * Works the holders out from [everyone] and [positions] and saves them only when they differ
     * from [now], so opening People with access costs nothing when nothing changed. Someone who
     * no longer holds a position they held moves to the past, with today as the end. [names]:
     * email -> member's name, when known. Best effort: a failure leaves the earlier list.
     */
    suspend fun keepUpToDate(
        orgId: String,
        everyone: List<AccessEntry>,
        positions: List<Position>,
        names: Map<String, String>,
        now: OfficeHolders?,
        actor: Actor,
        today: String = Conditions.today()
    ) {
        runCatching {
            val before = now ?: OfficeHolders()
            val holders = everyone.filter { it.active && it.position != null }.mapNotNull { entry ->
                val position = positions.firstOrNull { it.id == entry.position } ?: return@mapNotNull null
                val earlier = before.now.firstOrNull { it.email == entry.email && it.positionId == position.id }
                val member = earlier?.memberId
                    ?: db.document("organizations/$orgId/selfLinks/${entry.email}").get(Source.SERVER).await().getString("member")
                OfficeHolder(entry.email, position.id, position.name, names[entry.email] ?: earlier?.name ?: entry.email, member,
                    earlier?.since ?: today)
            }
            val after = next(before, holders, everyone.map { it.email }.toSet(), today)
            if (after != before) {
                doc(orgId).set(write(after) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
        }
    }

    /**
     * [gone] taken off the list of those who held a position before: added by mistake (a test account replaced, a
     * wrong person corrected), as they never held it and would be counted at meetings in their dates (owner,
     * 2026-12-30). Those who may manage access only; kept in the history.
     */
    suspend fun removePast(orgId: String, gone: PastHolder, actor: Actor): ActionResult = try {
        db.runTransaction { t ->
            val now = read(t.get(doc(orgId)).data.orEmpty())
            t.set(doc(orgId), write(now.copy(past = now.past - gone)) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }.await()
        db.collection("organizations/$orgId/auditLog").document().set(historyEntry(actor, "access", "position.pastRemoved", "${gone.name}, ${gone.position}")).await()
        ActionResult.Done
    } catch (e: Exception) {
        ActionResult.Problem(messageForDatabaseError(e))
    }

    internal companion object {
        /**
         * The holders after a change: [holders] now; someone who no longer holds a position they
         * held moves to the past, ending [today]. Not so for entries from before positions were
         * kept by id (no positionId), nor for an email no longer among [known] at all (removed or
         * corrected as added by mistake, so it never served): those are simply replaced.
         */
        fun next(before: OfficeHolders, holders: List<OfficeHolder>, known: Set<String>, today: String): OfficeHolders {
            val left = before.now.filter { old -> old.positionId.isNotEmpty() && old.email in known &&
                holders.none { it.email == old.email && it.positionId == old.positionId } }
                .map { PastHolder(it.email, it.positionId, it.position, it.name, it.memberId, it.since, today) }
            return OfficeHolders(holders, left + before.past)
        }

        fun write(h: OfficeHolders): Map<String, Any?> = mapOf(
            "holders" to h.now.map {
                mapOf("email" to it.email, "positionId" to it.positionId, "position" to it.position, "name" to it.name,
                    "member" to it.memberId, "since" to it.since)
            },
            "past" to h.past.map {
                mapOf("email" to it.email, "positionId" to it.positionId, "position" to it.position, "name" to it.name,
                    "member" to it.memberId, "from" to it.from, "to" to it.to)
            }
        )

        fun read(d: Map<String, Any?>): OfficeHolders {
            fun maps(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
            fun text(m: Map<String, Any?>, key: String) = m[key] as? String ?: ""
            return OfficeHolders(
                // Lists saved before positions were kept by id still name the member and the position.
                now = maps(d["holders"]).map { m ->
                    OfficeHolder(text(m, "email"), text(m, "positionId"), text(m, "position"), text(m, "name").ifEmpty { text(m, "email") },
                        m["member"] as? String, text(m, "since"))
                },
                past = maps(d["past"]).map { m ->
                    PastHolder(text(m, "email"), text(m, "positionId"), text(m, "position"), text(m, "name"), m["member"] as? String,
                        text(m, "from"), text(m, "to"))
                }
            )
        }
    }
}
