package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * A group the organisation makes for itself: a committee (Executive committee, Report committee),
 * a team (Volunteers), anything; nothing about groups is named in the code. People with access are
 * put in groups, and a group's [permissions] reach everyone in it, like a position's.
 */
data class Group(val id: String, val name: String, val description: String = "", val permissions: List<String> = emptyList()) {
    companion object {
        fun newId(): String = "grp" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * Working out everyone's permissions after positions, groups or who is in them change. What a
 * person can do is saved on their access entry (the database rules read only that), so each such
 * change rewrites the entries it reaches. Kept apart from the database so it can be tested.
 */
object Roles {
    /**
     * The entries to save: each person in [everyoneAfter] (as they should be: their position and
     * groups) whose saved access differs from [everyoneBefore]. Their personal extras stay. When a
     * position or group is removed, what it gave becomes personal, so nobody silently loses access
     * ("Who can do what" shows it). Owners can do everything: only their groups are kept. Nobody
     * changes their own access ([actorEmail] is left as they are; the rules agree).
     */
    fun updates(
        everyoneBefore: List<AccessEntry>,
        everyoneAfter: List<AccessEntry>,
        positionsBefore: List<Position>,
        positionsAfter: List<Position>,
        groupsBefore: List<Group>,
        groupsAfter: List<Group>,
        actorEmail: String
    ): List<AccessEntry> {
        val positionIds = positionsAfter.map { it.id }.toSet()
        val groupIds = groupsAfter.map { it.id }.toSet()
        return everyoneAfter.mapNotNull { wanted ->
            val before = everyoneBefore.firstOrNull { it.email == wanted.email } ?: return@mapNotNull null
            if (wanted.email == actorEmail) return@mapNotNull null
            // Only people with a position or in a group are reached (also keeps a save small).
            if (before.position == null && wanted.position == null && before.groups.isEmpty() && wanted.groups.isEmpty()) return@mapNotNull null
            val groups = wanted.groups.filter { it in groupIds }.distinct()
            if (before.owner) return@mapNotNull if (groups != before.groups) before.copy(groups = groups) else null
            var extras = before.personal(positionsBefore, groupsBefore)
            val positionGone = wanted.position != null && wanted.position !in positionIds
            if (positionGone) extras = extras + positionsBefore.firstOrNull { it.id == wanted.position }?.permissions.orEmpty()
            groupsBefore.filter { it.id in before.groups && it.id !in groupIds }.forEach { extras = extras + it.permissions }
            val now = wanted.copy(position = wanted.position.takeIf { !positionGone }, groups = groups)
                .withRoles(positionsAfter, groupsAfter, extras.distinct())
            val same = now.permissions.toSet() == before.permissions.toSet() && now.position == before.position &&
                now.groups == before.groups && before.extras != null
            if (same) null else now
        }
    }
}

/** The organisation's groups (organizations/{org}/settings/groups), changed with org.manage and access.manage. */
class GroupsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/groups")

    /** The groups, live, in the organisation's order. */
    fun watchList(orgId: String): Flow<Result<List<Group>>> = doc(orgId).watch { snapshot ->
        @Suppress("UNCHECKED_CAST")
        (snapshot.get("groups") as? List<Map<String, Any?>>).orEmpty().mapNotNull {
            val id = it["id"] as? String ?: return@mapNotNull null
            Group(id, it["name"] as? String ?: "", it["description"] as? String ?: "",
                (it["permissions"] as? List<*>).orEmpty().filterIsInstance<String>())
        }
    }

    /**
     * Saves the groups ([after]) and who is in them ([everyoneAfter]), and everyone's permissions
     * that this changes (see [Roles.updates]), all at once, with one history entry naming the
     * group ([about]) and the people whose permissions changed.
     */
    suspend fun save(
        orgId: String,
        before: List<Group>,
        after: List<Group>,
        everyoneBefore: List<AccessEntry>,
        everyoneAfter: List<AccessEntry>,
        positions: List<Position>,
        actor: Actor,
        about: String,
        removed: Boolean = false
    ): ActionResult = try {
        // Offline, a write would be queued silently and finish later; ask the server first.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val batch = db.batch()
        batch.set(doc(orgId), mapOf(
            "groups" to after.map { mapOf("id" to it.id, "name" to it.name, "description" to it.description, "permissions" to it.permissions) },
            "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp()
        ))
        val updates = Roles.updates(everyoneBefore, everyoneAfter, positions, positions, before, after, actor.email)
        updates.forEach { batch.update(db.document("organizations/$orgId/accounts/${it.email}"), roleFields(it, actor)) }
        batch.set(db.collection("organizations/$orgId/auditLog").document(),
            historyEntry(actor, "member", if (removed) "group.removed" else "group.saved", about, updates.map { it.email }))
        batch.commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}

/** The fields of an access entry that positions and groups change. */
internal fun roleFields(entry: AccessEntry, actor: Actor): Map<String, Any?> = mapOf(
    "permissions" to if (entry.owner) emptyList() else entry.permissions,
    "extras" to if (entry.owner) emptyList() else entry.extras.orEmpty(),
    "position" to entry.position,
    "groups" to entry.groups,
    "updatedBy" to actor.uid,
    "updatedAt" to FieldValue.serverTimestamp()
)
