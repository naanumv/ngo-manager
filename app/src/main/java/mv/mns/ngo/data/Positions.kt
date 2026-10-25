package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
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

    /** The positions, live. */
    fun watchList(orgId: String): Flow<Result<List<Position>>> = doc(orgId).watch { snapshot ->
        @Suppress("UNCHECKED_CAST")
        (snapshot.get("positions") as? List<Map<String, Any?>>).orEmpty().mapNotNull {
            val id = it["id"] as? String ?: return@mapNotNull null
            Position(id, it["name"] as? String ?: "", (it["permissions"] as? List<*>).orEmpty().filterIsInstance<String>())
        }
    }

    /**
     * Saves the positions and keeps everyone in them up to date: each person's permissions are
     * their position's plus their own extras ([AccessEntry.withPosition]), so a change to a
     * position reaches its people without touching what was given to them personally. When a
     * position is removed, its permissions become personal for the people who had it, so nobody
     * silently loses access; "Who can do what" shows them. Owners have everything and are not
     * changed; nobody can change their own access, so the person saving is left as they are.
     */
    suspend fun save(
        orgId: String,
        before: List<Position>,
        after: List<Position>,
        everyone: List<AccessEntry>,
        actor: Actor,
        about: String?,
        removed: Boolean = false
    ): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val batch = db.batch()
        batch.set(doc(orgId), mapOf(
            "positions" to after.map { mapOf("id" to it.id, "name" to it.name, "permissions" to it.permissions) },
            "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp()
        ))
        val updated = mutableListOf<String>()
        for (entry in everyone.filter { it.position != null && !it.owner && it.email != actor.email }) {
            val extras = entry.personal(before)
            val gone = after.none { it.id == entry.position }
            val now = if (gone) entry.copy(position = null).withPosition(after, (entry.permissions).distinct())
                else entry.withPosition(after, extras)
            if (now.permissions.toSet() == entry.permissions.toSet() && now.position == entry.position && entry.extras != null) continue
            batch.update(db.document("organizations/$orgId/accounts/${entry.email}"), mapOf(
                "permissions" to now.permissions, "extras" to now.extras.orEmpty(), "position" to now.position,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            ))
            if (now.permissions.toSet() != entry.permissions.toSet()) updated += entry.email
        }
        batch.set(db.collection("organizations/$orgId/auditLog").document(),
            historyEntry(actor, "member", if (removed) "position.removed" else "position.saved", about, updated))
        batch.commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
