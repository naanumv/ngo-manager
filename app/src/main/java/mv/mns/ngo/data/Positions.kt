package mv.mns.ngo.data

import mv.mns.ngo.R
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
data class Position(
    val id: String,
    val name: String,
    val permissions: List<String>,
    /**
     * Usually chairs / plans the meetings of a group it is part of (owner, 2026-10-27): when the
     * position is added to a group, the group's set-up starts with it chosen. Only a start: the
     * group's set-up alone decides, and may choose otherwise.
     */
    val chairsMeetings: Boolean = false,
    val plansMeetings: Boolean = false,
    /** Its name in other languages ([OtherNames]): "ރައީސް" beside "President". */
    val names: Map<String, String> = emptyMap()
) {
    /** Its name in [language], else its main name. */
    fun nameIn(language: String): String = OtherNames.shown(name, names, language)

    companion object {
        fun newId(): String = "pos" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** The organisation's positions (organizations/{org}/settings/positions), changed with org.manage. */
class PositionsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/positions")

    /** The positions, live. */
    fun watchList(orgId: String): Flow<Result<List<Position>>> = doc(orgId).watch { read(it) }

    /** The positions a stored document holds. */
    private fun read(snapshot: com.google.firebase.firestore.DocumentSnapshot): List<Position> {
        @Suppress("UNCHECKED_CAST")
        return (snapshot.get("positions") as? List<Map<String, Any?>>).orEmpty().mapNotNull {
            val id = it["id"] as? String ?: return@mapNotNull null
            Position(id, it["name"] as? String ?: "", (it["permissions"] as? List<*>).orEmpty().filterIsInstance<String>(),
                it["chairsMeetings"] == true, it["plansMeetings"] == true, OtherNames.read(it["names"]))
        }
    }

    /**
     * Saves the positions and keeps everyone in them up to date: each person's permissions are
     * their position's and groups' plus their own extras ([Roles.updates]), so a change to a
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
        removed: Boolean = false,
        groups: List<Group> = emptyList(),
        /** The position as its page was opened (null: a new one); saved only if it is still stored so. */
        expected: Position? = null
    ): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val updates = Roles.updates(everyone, before, after, groups, groups, actor.email)
        val history = db.collection("organizations/$orgId/auditLog").document()
        val reached = updates.filter { now -> everyone.first { it.email == now.email }.permissions.toSet() != now.permissions.toSet() }
        // Checked inside the save (reviewer, 2026-12-21): the positions as stored must still be those this change was
        // made from, and each person it changes as they were; otherwise nothing is saved ([AccessConflict]).
        db.runTransaction { tx ->
            val stored = read(tx.get(doc(orgId)))
            val accounts = updates.map { db.document("organizations/$orgId/accounts/${it.email}") }
            val versions = accounts.zip(updates).map { (account, person) ->
                tx.get(account).getString("auditId") to everyone.first { it.email == person.email }.version
            }
            if (Conflicts.positions(stored, before, expected, versions)) throw AccessConflict()
            tx.set(doc(orgId), mapOf(
                "positions" to after.map { mapOf("id" to it.id, "name" to it.name, "permissions" to it.permissions,
                    "chairsMeetings" to it.chairsMeetings, "plansMeetings" to it.plansMeetings, "names" to OtherNames.write(it.names)) },
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            accounts.zip(updates).forEach { (account, person) -> tx.update(account, roleFields(person, actor, history.id)) }
            tx.set(history, historyEntry(actor, "member", if (removed) "position.removed" else "position.saved", about, reached.map { it.email }) +
                ("records" to updates.map { "accounts/${it.email}" }))
        }.await()
        ActionResult.Done
    } catch (error: Exception) {
        if (error.causedBy<AccessConflict>()) ActionResult.Problem(R.string.access_conflict)
        else ActionResult.Problem(messageForDatabaseError(error))
    }
}
