package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * A position in the organisation (Treasurer, Secretary...), defined by the organisation itself, with
 * the permissions people in it usually need. Choosing a position for someone ticks those
 * permissions; they can still be changed for that person. [id] is permanent, so renaming a
 * position keeps everyone in it.
 */
data class Position(val id: String, val name: String, val permissions: List<String>) {
    companion object {
        fun newId(): String = "pos" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** The organisation's positions (organizations/{org}/settings/positions), changed with org.manage. */
class PositionsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/positions")

    suspend fun list(orgId: String): Result<List<Position>> = runCatching {
        @Suppress("UNCHECKED_CAST")
        (doc(orgId).get(Source.SERVER).await().get("positions") as? List<Map<String, Any?>>).orEmpty().mapNotNull {
            val id = it["id"] as? String ?: return@mapNotNull null
            Position(id, it["name"] as? String ?: "", (it["permissions"] as? List<*>).orEmpty().filterIsInstance<String>())
        }
    }

    /**
     * Saves the positions. With [applyTo], the people in [changed] get its permissions too (except
     * owners, who have everything, and the person saving, who cannot change their own access).
     * The activity history names the position and the people whose permissions were updated.
     */
    suspend fun save(
        orgId: String,
        after: List<Position>,
        changed: Position?,
        applyTo: List<AccessEntry>,
        actor: Actor,
        /** People whose position was removed: it is taken off their entry; their permissions stay. */
        clearFrom: List<AccessEntry> = emptyList(),
        removedName: String? = null
    ): ActionResult = try {
        val updated = mutableListOf<String>()
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val batch = db.batch()
        batch.set(doc(orgId), mapOf(
            "positions" to after.map { mapOf("id" to it.id, "name" to it.name, "permissions" to it.permissions) },
            "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp()
        ))
        if (changed != null) {
            applyTo.filter { !it.owner && it.email != actor.email }.forEach { entry ->
                batch.update(db.document("organizations/$orgId/accounts/${entry.email}"), mapOf(
                    "permissions" to changed.permissions, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                ))
                updated += entry.email
            }
        }
        clearFrom.filter { it.email != actor.email }.forEach { entry ->
            batch.update(db.document("organizations/$orgId/accounts/${entry.email}"), mapOf(
                "position" to null, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            ))
        }
        batch.set(db.collection("organizations/$orgId/auditLog").document(),
            if (removedName != null) historyEntry(actor, "member", "position.removed", removedName)
            else historyEntry(actor, "member", "position.saved", changed?.name, updated))
        batch.commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
