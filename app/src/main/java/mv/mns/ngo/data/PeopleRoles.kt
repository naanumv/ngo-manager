package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.UUID

/**
 * One kind of person the organisation keeps besides its members (owner, 2026-11-27: one register of people,
 * not separate lists): volunteers, people it serves, donors, partners... Each organisation names its own.
 * Members keep their own register (Members); a role is everyone else, and a member can hold roles too.
 * [id] is permanent (records and permissions are kept under it), so a role can be renamed freely.
 * [on] false: hidden from the lists and from adding, records kept.
 */
data class PeopleRole(val id: String, val name: String, val on: Boolean = true) {
    /** Who may see this role's people; given like any other permission (People with access, positions, groups). */
    val viewPermission: String get() = viewPermissionOf(id)
    /** Who may add and change this role's people (includes seeing them). */
    val editPermission: String get() = editPermissionOf(id)

    companion object {
        /** Letters and digits only: the id goes into permission names ("people.role.r1a2.view") and paths. */
        fun newId(): String = "r" + UUID.randomUUID().toString().replace("-", "").take(10)
        fun viewPermissionOf(id: String) = "people.role.$id.view"
        fun editPermissionOf(id: String) = "people.role.$id.edit"
        private val PERMISSION = Regex("""people\.role\.([A-Za-z0-9]+)\.(view|edit)""")

        /** The role a permission belongs to and whether it is the edit one, or null for any other permission. */
        fun ofPermission(permission: String): Pair<String, Boolean>? =
            PERMISSION.matchEntire(permission)?.let { it.groupValues[1] to (it.groupValues[2] == "edit") }

        /** Checks for a role's name: given, and not the name of another role. */
        fun nameProblem(name: String, others: List<PeopleRole>, id: String?): Int? = when {
            name.isBlank() -> R.string.roles_name_missing
            others.any { it.id != id && it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.roles_name_taken
            else -> null
        }
    }
}

/** What someone with these permissions may do with a role's people. */
fun Membership.seesRole(role: PeopleRole): Boolean = can(role.viewPermission) || can(role.editPermission)
fun Membership.editsRole(role: PeopleRole): Boolean = can(role.editPermission)

/**
 * One person in a role. [id] is the person's id in the whole register: a member given a role keeps their member
 * id ([member] true), so the two records are one person. [values]: answers to the role's own questions.
 * [since] and [until] ("2026-12-01", "" not known): when they started and stopped in this role.
 */
data class RolePerson(
    val id: String,
    val name: String,
    val current: Boolean = true,
    val member: Boolean = false,
    val since: String = "",
    val until: String = "",
    val values: Map<String, Any> = emptyMap()
)

/** The people of a role in the order lists show them: current ones first, each part by name. */
object RolePeople {
    fun sorted(list: List<RolePerson>): List<RolePerson> =
        list.sortedWith(compareBy<RolePerson> { !it.current }.thenBy { it.name.lowercase() })

    fun matching(list: List<RolePerson>, query: String): List<RolePerson> =
        query.trim().let { q -> if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) } }
}

/**
 * Reads and saves the roles (settings/roles), each role's questions (settings/roleForm_{role}) and each role's
 * people (roleMembers/{role}/people/{person}). Each role's people sit under the role, so the database rules can
 * give each role to its own readers: a volunteer coordinator sees volunteers without seeing members.
 */
class RolesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun rolesDoc(orgId: String) = db.document("organizations/$orgId/settings/roles")
    private fun formDoc(orgId: String, roleId: String) = db.document("organizations/$orgId/settings/roleForm_$roleId")
    private fun people(orgId: String, roleId: String) = db.collection("organizations/$orgId/roleMembers/$roleId/people")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    fun watchRoles(orgId: String): Flow<Result<List<PeopleRole>>> = rolesDoc(orgId).watch { readRoles(it) }

    fun watchForm(orgId: String, roleId: String): Flow<Result<MemberForm>> =
        formDoc(orgId, roleId).watch { MemberForm(FormFields.fromStored(it.get("fields"))) }

    fun watchPeople(orgId: String, roleId: String): Flow<Result<List<RolePerson>>> =
        people(orgId, roleId).watch { snapshot -> snapshot.documents.map { personOf(it) } }

    /** Saves the list of roles: a new one, a new name, turned on or off. Roles are never removed, so no record is lost. */
    suspend fun saveRoles(orgId: String, before: List<PeopleRole>, after: List<PeopleRole>, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(rolesDoc(orgId), mapOf(
                "roles" to after.map { mapOf("id" to it.id, "name" to it.name.trim(), "on" to it.on) },
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "roles.changed", null, roleChanges(before, after)))
            .commit().await()
        ActionResult.Done
    }

    /** Saves a role's questions. Answers are kept under each question's permanent id, so nothing recorded is lost. */
    suspend fun saveForm(orgId: String, role: PeopleRole, before: MemberForm, after: MemberForm, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(formDoc(orgId, role.id), mapOf("fields" to FormFields.toStored(after.fields),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "roleForm.changed", role.name, MemberForm.changes(before, after)))
            .commit().await()
        ActionResult.Done
    }

    /**
     * Adds a person to [role] ([before] null) or changes one. [samePerson] is given when someone already in the
     * register is added (a member, or someone in another role, confirmed as the same person), so they stay one person
     * by keeping their id ([isMember]: they are a member); otherwise a new id is made in the register's own
     * collection. Only answers to questions asked (their condition met) are kept.
     */
    suspend fun save(
        orgId: String,
        role: PeopleRole,
        form: MemberForm,
        before: RolePerson?,
        name: String,
        current: Boolean,
        since: String,
        until: String,
        answers: Map<String, Any?>,
        actor: Actor,
        samePerson: String? = null,
        isMember: Boolean = false
    ): ActionResult = attempt(orgId, actor) {
        val id = before?.id ?: samePerson ?: db.collection("organizations/$orgId/people").document().id
        val stored = form.inUse.filter { form.shows(it, answers) }
            .associate { it.id to FieldInput.stored(it, answers[it.id]) }
            .filterValues { it != null }.mapValues { it.value!! }
        val change = when {
            before == null -> "person.added"
            before.current && !current -> "person.ended"
            !before.current && current -> "person.again"
            else -> "person.changed"
        }
        val details = listOf(role.name) +
            if (change == "person.changed") MemberForm.answerChanges(form, before?.name, name.trim(), before?.values.orEmpty(), stored) else emptyList()
        db.batch()
            .set(people(orgId, role.id).document(id), mapOf(
                "name" to name.trim(),
                "status" to if (current) "current" else "former",
                "member" to (before?.member ?: (samePerson != null && isMember)),
                "since" to since,
                "until" to if (current) "" else until,
                "values" to stored,
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", change, name.trim(), details))
            .commit().await()
        ActionResult.Done
    }

    /** Removes a person added to a role by mistake. Someone who stopped is kept as former instead. */
    suspend fun delete(orgId: String, role: PeopleRole, person: RolePerson, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .delete(people(orgId, role.id).document(person.id))
            .set(history(orgId), historyEntry(actor, "member", "person.deleted", person.name, listOf(role.name)))
            .commit().await()
        ActionResult.Done
    }

    /**
     * Keeps a member's roles in step with Members: their name when it changes there, and [member] false when their
     * member record is deleted. Best effort, one role at a time: a role the person is not in has no record
     * to update, and that is not a problem.
     */
    suspend fun followMember(orgId: String, memberId: String, name: String?, stillMember: Boolean, actor: Actor) {
        val roles = runCatching { readRoles(rolesDoc(orgId).get(Source.SERVER).await()) }.getOrNull() ?: return
        for (role in roles) {
            runCatching {
                people(orgId, role.id).document(memberId).update(
                    buildMap<String, Any> {
                        name?.let { put("name", it.trim()) }
                        if (!stillMember) put("member", false)
                        put("updatedBy", actor.uid)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }).await()
            }
        }
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun readRoles(doc: DocumentSnapshot): List<PeopleRole> = rolesOf(doc.get("roles"))

        internal fun rolesOf(stored: Any?): List<PeopleRole> = (stored as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
            .mapNotNull { r -> (r["id"] as? String)?.let { id -> PeopleRole(id, r["name"] as? String ?: "", r["on"] != false) } }

        internal fun personOf(doc: DocumentSnapshot): RolePerson {
            @Suppress("UNCHECKED_CAST")
            val values = (doc.get("values") as? Map<String, Any>).orEmpty()
            return RolePerson(doc.id, doc.getString("name").orEmpty(), doc.getString("status") != "former",
                doc.getBoolean("member") == true, doc.getString("since").orEmpty(), doc.getString("until").orEmpty(), values)
        }

        /** What changed in the list of roles, for the history: "@added:Volunteers", "@renamed:Helpers>Volunteers", "@off:Donors". */
        fun roleChanges(before: List<PeopleRole>, after: List<PeopleRole>): List<String> = after.flatMap { now ->
            val was = before.firstOrNull { it.id == now.id }
            when {
                was == null -> listOf("@role_added:${now.name}")
                else -> listOfNotNull(
                    "@role_renamed:${was.name}>${now.name}".takeIf { was.name != now.name },
                    (if (now.on) "@role_on:${now.name}" else "@role_off:${now.name}").takeIf { was.on != now.on })
            }
        }
    }
}

/**
 * One person as People's Everyone list shows them (owner, 2026-12-01: one person, linked everywhere, seen in one
 * view): their member record when the reader may see members, each role they are in that the reader may see, and the
 * finance contacts that are them (for those who see finance). They are one person because the records share one id;
 * a finance contact linked to no one is its own entry ([Everyone.CONTACT_PREFIX] and its id) until it is linked.
 */
data class EveryoneEntry(
    val id: String,
    val member: Person?,
    val roles: List<Pair<PeopleRole, RolePerson>>,
    val contacts: List<Contact> = emptyList()
) {
    /** A member's name is kept in Members; otherwise the name in their first role, or as a contact. */
    val name: String get() = member?.name ?: roles.firstOrNull()?.second?.name ?: contacts.firstOrNull()?.name.orEmpty()

    /** A finance contact linked to no one in the register (a shop, a supplier, or someone not added to People yet). */
    val contactOnly: Boolean get() = id.startsWith(Everyone.CONTACT_PREFIX)

    /** In [group]: [Everyone.ALL] anywhere, [Everyone.MEMBERS] as a member, [Everyone.CONTACTS] as a finance contact, or a role's id. */
    fun inGroup(group: String): Boolean = when (group) {
        Everyone.ALL -> member != null || roles.isNotEmpty() || contacts.isNotEmpty()
        Everyone.MEMBERS -> member != null
        Everyone.CONTACTS -> contacts.isNotEmpty()
        else -> roles.any { it.first.id == group }
    }

    /**
     * Still in [group]: a member who has not left, someone who has not stopped in a role. A finance contact has no
     * end, so it always counts as now; for [Everyone.ALL], anyone still in any group.
     */
    fun currentIn(group: String): Boolean = when (group) {
        Everyone.ALL -> member?.current == true || roles.any { it.second.current } || contacts.isNotEmpty()
        Everyone.MEMBERS -> member?.current == true
        Everyone.CONTACTS -> contacts.isNotEmpty()
        else -> roles.any { it.first.id == group && it.second.current }
    }
}

object Everyone {
    const val ALL = ""
    const val MEMBERS = "@members"
    const val CONTACTS = "@contacts"
    const val CONTACT_PREFIX = "contact:"

    /** Members, the people of [roles] and the finance [contacts], joined by the person's id, sorted by name. */
    fun merge(members: List<Person>, rolePeople: Map<String, List<RolePerson>>, roles: List<PeopleRole>,
              contacts: List<Contact> = emptyList()): List<EveryoneEntry> {
        val byRole = roles.flatMap { role -> rolePeople[role.id].orEmpty().map { it.id to (role to it) } }.groupBy({ it.first }, { it.second })
        val memberIds = members.associateBy { it.id }
        val linked = contacts.filter { it.linkedTo.isNotEmpty() }.groupBy { it.linkedTo }
        val ids = (members.map { it.id } + byRole.keys + linked.keys).distinct()
        return (ids.map { id -> EveryoneEntry(id, memberIds[id], byRole[id].orEmpty(), linked[id].orEmpty()) } +
            contacts.filter { it.linkedTo.isEmpty() }.map { EveryoneEntry(CONTACT_PREFIX + it.id, null, emptyList(), listOf(it)) })
            .sortedBy { it.name.lowercase() }
    }

    fun matching(list: List<EveryoneEntry>, query: String): List<EveryoneEntry> =
        query.trim().let { q -> if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) } }
}
