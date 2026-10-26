package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.UUID

/** A position inside a group (Chair, Secretary, Student representative), with what it can do in the app. */
data class GroupPosition(val id: String, val name: String, val permissions: List<String> = emptyList()) {
    companion object {
        fun newId(): String = "gp" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * Someone in a group: a member from the register ([memberId]), someone with app access, or
 * someone from outside known only by [name]. App permissions reach them only through an [email]
 * they sign in with.
 */
data class GroupPerson(
    val key: String,
    val name: String,
    val memberId: String? = null,
    val email: String? = null,
    /** Their position in the group ([GroupPosition.id]), if any. */
    val position: String? = null
) {
    companion object {
        fun keyFor(memberId: String?, email: String?, name: String): String =
            memberId?.let { "m:$it" } ?: email?.let { "e:$it" } ?: ("n:" + name.trim().lowercase())
    }
}

/**
 * A group the organisation makes for itself: a committee, a sub-committee, a team; nothing about
 * groups is named in the code. Groups form a ladder: each may be set up by another ([parent]),
 * like rules made under higher rules, and can never reach more in the app than the group above it
 * ([reach]). A group's work is its own: people outside see it only as [monitors], or when it is
 * shared with the group above ([shareWithParent]). A temporary group ends; a group is closed, not
 * deleted, so its record stays for the annual report.
 */
data class Group(
    val id: String,
    val name: String,
    val purpose: String = "",
    val parent: String? = null,
    /** Every group above this one, nearest first (kept so the database rules can check rank). */
    val ancestors: List<String> = emptyList(),
    val temporary: Boolean = false,
    /** A temporary group's planned end, "2026-12-31", or "". */
    val endsOn: String = "",
    val closed: Boolean = false,
    /** What everyone in the group with app access can do; often nothing (a committee is people). */
    val permissions: List<String> = emptyList(),
    val positions: List<GroupPosition> = emptyList(),
    val people: List<GroupPerson> = emptyList(),
    /** Emails of people who may see the group's work without being in it (a president monitoring). */
    val monitors: List<String> = emptyList(),
    val shareWithParent: Boolean = false
) {
    /** The emails of people in the group who use the app. */
    val emails: List<String> get() = people.mapNotNull { it.email }.distinct()

    /** Everything this group can give in the app: to everyone in it, and through its positions. */
    val reach: List<String> get() = Permission.withIncluded(permissions + positions.flatMap { it.permissions })

    /** What [email] can do in the app because of this group: nothing once it is closed. */
    fun permissionsOf(email: String): List<String> {
        if (closed) return emptyList()
        val person = people.firstOrNull { it.email == email } ?: return emptyList()
        return permissions + positions.firstOrNull { it.id == person.position }?.permissions.orEmpty()
    }

    companion object {
        fun newId(): String = "grp" + UUID.randomUUID().toString().replace("-", "").take(10)

        /** The groups above the group set up by [parent], nearest first. */
        fun ancestorsOf(parent: String?, all: List<Group>): List<String> {
            val chain = mutableListOf<String>()
            var at = parent
            while (at != null && at !in chain) {
                chain += at
                at = all.firstOrNull { it.id == at }?.parent
            }
            return chain
        }

        /** The groups in ladder order, each after the group that set it up, with its depth; closed ones last. */
        fun inLadderOrder(all: List<Group>): List<Pair<Group, Int>> {
            val ids = all.map { it.id }.toSet()
            val out = mutableListOf<Pair<Group, Int>>()
            fun add(group: Group, depth: Int) {
                if (out.any { it.first.id == group.id }) return
                out += group to depth
                all.filter { it.parent == group.id }.sortedBy { it.name.lowercase() }.forEach { add(it, depth + 1) }
            }
            all.filter { it.parent == null || it.parent !in ids }.sortedBy { it.name.lowercase() }.forEach { add(it, 0) }
            all.filter { g -> out.none { it.first.id == g.id } }.forEach { add(it, 0) }
            return out.filter { !it.first.closed } + out.filter { it.first.closed }
        }

        /** [group] and every group below it: none of them can be the group that sets [group] up. */
        fun withBelow(group: String, all: List<Group>): Set<String> =
            setOf(group) + all.filter { group in ancestorsOf(it.parent, all) }.map { it.id }
    }
}

/**
 * Working out everyone's permissions after positions or groups change. What a person can do is
 * saved on their access entry (the database rules read only that), so each such change rewrites
 * the entries it reaches. Kept apart from the database so it can be tested.
 */
object Roles {
    /**
     * The entries to save: everyone reached by a position or group whose permissions differ
     * between before and after. Their personal extras stay. When a position is removed, what it
     * gave becomes personal, so nobody silently loses access; leaving or closing a group takes
     * away what the group gave (the screen says so first). Owners can do everything and are not
     * changed. Nobody changes their own access ([actorEmail] is left as they are; the rules agree).
     */
    fun updates(
        everyone: List<AccessEntry>,
        positionsBefore: List<Position>,
        positionsAfter: List<Position>,
        groupsBefore: List<Group>,
        groupsAfter: List<Group>,
        actorEmail: String
    ): List<AccessEntry> {
        val positionIds = positionsAfter.map { it.id }.toSet()
        val inGroups = (groupsBefore + groupsAfter).flatMap { it.emails }.toSet()
        return everyone.mapNotNull { entry ->
            if (entry.owner || entry.email == actorEmail) return@mapNotNull null
            // Only people with a position or in a group are reached (this also keeps a save small).
            if (entry.position == null && entry.email !in inGroups) return@mapNotNull null
            var extras = entry.personal(positionsBefore, groupsBefore)
            val positionGone = entry.position != null && entry.position !in positionIds
            if (positionGone) extras = extras + positionsBefore.firstOrNull { it.id == entry.position }?.permissions.orEmpty()
            val now = entry.copy(position = entry.position.takeIf { !positionGone }).withRoles(positionsAfter, groupsAfter, extras.distinct())
            val same = now.permissions.toSet() == entry.permissions.toSet() && now.position == entry.position && entry.extras != null
            if (same) null else now
        }
    }
}

/** The organisation's groups (organizations/{org}/groups/{group}); see the database rules for who may change them. */
class GroupsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    /** The open groups [email] is in, live, by name (for Home: "Your groups"). */
    fun watchMine(orgId: String, email: String): Flow<Result<List<String>>> =
        db.collection("organizations/$orgId/groups").whereArrayContains("emails", email).watch { snapshot ->
            snapshot.documents.map { read(it.id, it.data.orEmpty()) }.filter { !it.closed }.map { it.name }.sorted()
        }

    /** Every group, live, closed ones included. */
    fun watchList(orgId: String): Flow<Result<List<Group>>> = db.collection("organizations/$orgId/groups").watch { snapshot ->
        snapshot.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.name.lowercase() }
    }

    /**
     * Saves [group] (new or changed, closing included) and everyone's permissions it changes, all
     * at once, with a history entry. Changing what people can do in the app needs [canChangeAccess]
     * (Manage access); without it the group is not saved and the reason is said.
     */
    suspend fun save(
        orgId: String,
        group: Group,
        before: List<Group>,
        everyone: List<AccessEntry>,
        positions: List<Position>,
        actor: Actor,
        canChangeAccess: Boolean
    ): ActionResult = try {
        val existing = before.firstOrNull { it.id == group.id }
        val after = before.filter { it.id != group.id } + group
        val updates = Roles.updates(everyone, positions, positions, before, after, actor.email)
        if (updates.isNotEmpty() && !canChangeAccess) {
            ActionResult.Problem(R.string.error_group_needs_access)
        } else {
            // Offline, a write would be queued silently and finish later; ask the server first.
            db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
            val batch = db.batch()
            batch.set(db.document("organizations/$orgId/groups/${group.id}"), write(group.copy(ancestors = Group.ancestorsOf(group.parent, after))) + mapOf(
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            updates.forEach { batch.update(db.document("organizations/$orgId/accounts/${it.email}"), roleFields(it, actor)) }
            val action = when {
                existing == null -> "group.added"
                group.closed && !existing.closed -> "group.closed"
                else -> "group.saved"
            }
            batch.set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", action, group.name, updates.map { it.email }))
            batch.commit().await()
            ActionResult.Done
        }
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    internal companion object {
        fun write(g: Group): Map<String, Any?> = mapOf(
            "name" to g.name, "purpose" to g.purpose, "parent" to g.parent, "ancestors" to g.ancestors,
            "temporary" to g.temporary, "endsOn" to g.endsOn, "closed" to g.closed,
            "permissions" to g.permissions,
            "positions" to g.positions.map { mapOf("id" to it.id, "name" to it.name, "permissions" to it.permissions) },
            "people" to g.people.map { mapOf("key" to it.key, "name" to it.name, "memberId" to it.memberId, "email" to it.email, "position" to it.position) },
            // Kept flat for the database rules: who is in it, who may see its work, and its reach.
            "emails" to g.emails, "monitors" to g.monitors, "shareWithParent" to g.shareWithParent, "reach" to g.reach
        )

        fun read(id: String, d: Map<String, Any?>): Group {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            fun maps(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
            return Group(
                id = id,
                name = d["name"] as? String ?: "",
                purpose = d["purpose"] as? String ?: "",
                parent = d["parent"] as? String,
                ancestors = strings(d["ancestors"]),
                temporary = d["temporary"] == true,
                endsOn = d["endsOn"] as? String ?: "",
                closed = d["closed"] == true,
                permissions = strings(d["permissions"]),
                positions = maps(d["positions"]).mapNotNull { p ->
                    (p["id"] as? String)?.let { GroupPosition(it, p["name"] as? String ?: "", strings(p["permissions"])) }
                },
                people = maps(d["people"]).mapNotNull { p ->
                    (p["key"] as? String)?.let {
                        GroupPerson(it, p["name"] as? String ?: "", p["memberId"] as? String, p["email"] as? String, p["position"] as? String)
                    }
                },
                monitors = strings(d["monitors"]),
                shareWithParent = d["shareWithParent"] == true
            )
        }
    }
}

/** The fields of an access entry that positions and groups change. */
internal fun roleFields(entry: AccessEntry, actor: Actor): Map<String, Any?> = mapOf(
    "permissions" to entry.permissions,
    "extras" to entry.extras.orEmpty(),
    "position" to entry.position,
    "updatedBy" to actor.uid,
    "updatedAt" to FieldValue.serverTimestamp()
)
