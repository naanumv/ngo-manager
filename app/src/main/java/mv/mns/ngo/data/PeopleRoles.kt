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
data class PeopleRole(val id: String, val name: String, val on: Boolean = true,
                      /** What its list is sorted by: "" by name, or one of its questions (owner, 2026-12-03: each group its own). */
                      val sortBy: String = "") {
    /** Who may see this role's people; given like any other permission (People with access, positions, groups). */
    val viewPermission: String get() = viewPermissionOf(id)
    /** Who may add and change this role's people (includes seeing them). */
    val editPermission: String get() = editPermissionOf(id)
    /** Who may see this role's people's sensitive answers (with seeing them): each group its own (owner, 2026-12-01). */
    val sensitivePermission: String get() = "people.role.$id.sensitive"

    companion object {
        /** Letters and digits only: the id goes into permission names ("people.role.r1a2.view") and paths. */
        fun newId(): String = "r" + UUID.randomUUID().toString().replace("-", "").take(10)
        fun viewPermissionOf(id: String) = "people.role.$id.view"
        fun editPermissionOf(id: String) = "people.role.$id.edit"

        /** Checks for a role's name: given, and not the name of another role. */
        fun nameProblem(name: String, others: List<PeopleRole>, id: String?): Int? = when {
            name.isBlank() -> R.string.roles_name_missing
            others.any { it.id != id && it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.roles_name_taken
            else -> null
        }
    }
}

/**
 * The groups each area records people into by itself (owner, 2026-12-01: one network, many ways in): whoever records
 * activities adds a new guest to Guests, whoever records money adds a new person paid or paying to "Paid or paying",
 * each with their own area's permission and without seeing anything else in People. They are the organisation's
 * groups like any other (renamed, turned off, questions asked of them, given to readers); only their ids are fixed,
 * because the database rules know them ("guests", "payees").
 */
object BuiltInGroups {
    const val GUESTS = "guests"
    const val PAYEES = "payees"
    /**
     * The students of classes (owner, 2026-12-03: never a bare name): one added by name becomes a person here, and a member
     * student is here under their member record (owner, 2026-12-30: one person, seen through every group they are in).
     */
    const val STUDENTS = "students"
    /** People from outside the organisation in its committees and groups. */
    const val OUTSIDE = "outside"
    val IDS = setOf(GUESTS, PAYEES, STUDENTS, OUTSIDE)

    /**
     * [stored] with the built-in groups of the areas the organisation has, named [guestsName], [payeesName],
     * [studentsName] and [outsideName] until renamed.
     */
    fun with(stored: List<PeopleRole>, m: Membership, guestsName: String, payeesName: String,
             studentsName: String = "Students", outsideName: String = "In our committees"): List<PeopleRole> = stored + listOfNotNull(
        // Guests of activities, and of meetings (owner, 2026-12-30: a meeting's guests are people too).
        PeopleRole(GUESTS, guestsName).takeIf { (m.has(Feature.Activities) || m.has(Feature.Meetings)) && stored.none { it.id == GUESTS } },
        PeopleRole(PAYEES, payeesName).takeIf { m.has(Feature.Finance) && stored.none { it.id == PAYEES } },
        PeopleRole(STUDENTS, studentsName).takeIf { m.has(Feature.Classes) && stored.none { it.id == STUDENTS } },
        PeopleRole(OUTSIDE, outsideName).takeIf { stored.none { it.id == OUTSIDE } })

    /**
     * Whether this person adds people to [roleId] through their own area's work: recording activities or money,
     * managing classes, managing the organisation's groups.
     */
    fun recordsInto(m: Membership, roleId: String): Boolean =
        (roleId == GUESTS && m.can(Permission.EditActivities.id)) || (roleId == PAYEES && m.can(Permission.RecordFinance.id)) ||
            (roleId == STUDENTS && m.can(Permission.ManageClasses.id)) ||
            (roleId == OUTSIDE && (m.can(Permission.ManageOrganisation.id) || m.can(Permission.ManageGroups.id)))
}

/** What someone with these permissions may do with a role's people. */
fun Membership.seesRole(role: PeopleRole): Boolean = can(role.viewPermission) || can(role.editPermission) || can(role.sensitivePermission)
fun Membership.seesSensitive(role: PeopleRole): Boolean = can(role.sensitivePermission)
fun Membership.editsRole(role: PeopleRole): Boolean = can(role.editPermission)

/**
 * One person in a role. [id] is the person's id in the whole register: a member given a role keeps their member
 * id ([member] true), so the two records are one person. [values]: answers kept here before People's questions (build 183), read with theirs.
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

/**
 * Reads and saves the roles (settings/roles) and each role's people (roleMembers/{role}/people/{person}); the
 * questions asked of them are People's questions ([PeopleQuestionsSource]). Each role's people sit under the role, so the database rules can
 * give each role to its own readers: a volunteer coordinator sees volunteers without seeing members.
 */
class RolesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun rolesDoc(orgId: String) = db.document("organizations/$orgId/settings/roles")
    private fun formDoc(orgId: String, roleId: String) = db.document("organizations/$orgId/settings/roleForm_$roleId")
    private fun people(orgId: String, roleId: String) = db.collection("organizations/$orgId/roleMembers/$roleId/people")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /** An export of a group's people, said in the history like members' exports: who, how many, which columns. */
    suspend fun recordExport(orgId: String, actor: Actor, groupName: String, count: Int, columns: List<String>) {
        runCatching { history(orgId).set(historyEntry(actor, "member", "people.exported", count.toString(), listOf(groupName) + columns)).await() }
    }

    fun watchRoles(orgId: String): Flow<Result<List<PeopleRole>>> = rolesDoc(orgId).watch { readRoles(it) }

    /** The group People opens on, as the organisation chose (settings/peopleView); "" for everyone. */
    fun watchOpensOn(orgId: String): Flow<Result<String>> =
        db.document("organizations/$orgId/settings/peopleView").watch { it.getString("opensOn").orEmpty() }

    suspend fun saveOpensOn(orgId: String, group: String, groupName: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(db.document("organizations/$orgId/settings/peopleView"), mapOf("opensOn" to group,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "people.opensOn", groupName))
            .commit().await()
        ActionResult.Done
    }


    fun watchPeople(orgId: String, roleId: String): Flow<Result<List<RolePerson>>> =
        people(orgId, roleId).watch { snapshot -> snapshot.documents.map { personOf(it) } }

    /** Saves the list of roles: a new one, a new name, turned on or off. Roles are never removed, so no record is lost. */
    suspend fun saveRoles(orgId: String, before: List<PeopleRole>, after: List<PeopleRole>, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(rolesDoc(orgId), mapOf(
                "roles" to after.map { mapOf("id" to it.id, "name" to it.name.trim(), "on" to it.on, "sortBy" to it.sortBy) },
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "roles.changed", null, roleChanges(before, after)))
            .commit().await()
        ActionResult.Done
    }

    /**
     * The questions each role had of its own before People's questions (build 183, settings/roleForm_{role}), as
     * People's questions asked of that role, so the questions screen takes them in once and nothing asked is lost.
     */
    suspend fun earlierRoleQuestions(orgId: String, roles: List<PeopleRole>): List<FormField> = roles.flatMap { role ->
        runCatching { formDoc(orgId, role.id).get(Source.SERVER).await() }.getOrNull()
            ?.let { FormFields.fromStored(it.get("fields")) }.orEmpty()
            .map { it.copy(askedOf = it.askedOf.ifEmpty { listOf(role.id) }) }
    }

    /** A new person's id in the register's own id space (so a role's person and a member never share one by chance). */
    fun newId(orgId: String): String = db.collection("organizations/$orgId/people").document().id

    /**
     * Adds a person with [id] to [role] ([before] null) or changes their place in it: name, still in it or not, since
     * and until when. [id] is someone already in the register when they were confirmed as the same person (a member,
     * [isMember], or someone in another role), so they stay one person. Their answers are kept apart, once per person
     * ([PeopleQuestionsSource]); answers kept here before that (role questions of build 183) are left as they are.
     */
    suspend fun save(
        orgId: String,
        role: PeopleRole,
        before: RolePerson?,
        id: String,
        name: String,
        current: Boolean,
        since: String,
        until: String,
        actor: Actor,
        isMember: Boolean = false
    ): ActionResult = attempt(orgId, actor) {
        val change = when {
            before == null -> "person.added"
            before.current && !current -> "person.ended"
            !before.current && current -> "person.again"
            else -> "person.changed"
        }
        val details = listOf(role.name) + listOfNotNull("@name".takeIf { change == "person.changed" && before?.name != name.trim() })
        db.batch()
            .set(people(orgId, role.id).document(id), mapOf(
                "name" to name.trim(),
                "status" to if (current) "current" else "former",
                "member" to (before?.member ?: isMember),
                "since" to since,
                "until" to if (current) "" else until,
                "values" to before?.values.orEmpty(),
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
            .mapNotNull { r -> (r["id"] as? String)?.let { id -> PeopleRole(id, r["name"] as? String ?: "", r["on"] != false, r["sortBy"] as? String ?: "") } }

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
 * view; People shows people only): their member record when the reader may see members, and each group they are in
 * that the reader may see. The finance contacts that are them ride along (for their money); a contact linked to no
 * one (a shop) is not a person and stays in Finance. They are one person because the records share one id.
 */
data class EveryoneEntry(
    val id: String,
    val member: Person?,
    val roles: List<Pair<PeopleRole, RolePerson>>,
    val contacts: List<Contact> = emptyList(),
    /** Records joined into this one ([PeopleJoin]): money, activities and classes recorded under them are theirs too. */
    val joined: List<String> = emptyList()
) {
    /** Every id this person was recorded under: their own and those joined into it. */
    val ids: List<String> get() = listOf(id) + joined

    /** A member's name is kept in Members; otherwise the name in their first group. */
    val name: String get() = member?.name ?: roles.firstOrNull()?.second?.name.orEmpty()

    /** In [group]: [Everyone.ALL] anywhere, [Everyone.MEMBERS] as a member, or a group's id. */
    fun inGroup(group: String): Boolean = when (group) {
        Everyone.ALL -> member != null || roles.isNotEmpty()
        Everyone.MEMBERS -> member != null
        else -> roles.any { it.first.id == group }
    }

    /** Still in [group]: a member who has not left, someone who has not stopped; for [Everyone.ALL], still in any. */
    fun currentIn(group: String): Boolean = when (group) {
        Everyone.ALL -> member?.current == true || roles.any { it.second.current }
        Everyone.MEMBERS -> member?.current == true
        else -> roles.any { it.first.id == group && it.second.current }
    }
}

object Everyone {
    const val ALL = ""
    const val MEMBERS = "@members"

    /** Members and the people of [roles], joined by the person's id, sorted by name, with the finance [contacts] that are them. */
    fun merge(members: List<Person>, rolePeople: Map<String, List<RolePerson>>, roles: List<PeopleRole>,
              contacts: List<Contact> = emptyList(), joined: Map<String, String> = emptyMap()): List<EveryoneEntry> {
        val memberIds = members.associateBy { it.id }
        // A record joined into another is that person: whatever points to it points to the one kept.
        fun kept(id: String): String { var at = id; repeat(10) { at = joined[at] ?: return at }; return at }
        // A joined record is never shown on its own again (owner, 2026-12-03: pairs already answered came back), even
        // if something of it is left in a group (one the joiner could not see, or written again later): it is folded
        // into the one kept, whose own place in a group comes first.
        val byRole = roles.flatMap { role -> rolePeople[role.id].orEmpty().map { p ->
            (if (p.id in joined && memberIds[p.id] == null) kept(p.id) else p.id) to (role to p) } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (id, list) -> list.sortedBy { if (it.second.id == id) 0 else 1 }.distinctBy { it.first.id } }
        val linked = contacts.filter { it.linkedTo.isNotEmpty() }.groupBy { kept(it.linkedTo) }
        val joinedInto = joined.keys.groupBy { kept(it) }
        val ids = (members.map { it.id } + byRole.keys).distinct()
        return ids.map { id -> EveryoneEntry(id, memberIds[id], byRole[id].orEmpty(), linked[id].orEmpty(), joinedInto[id].orEmpty()) }
            .sortedBy { it.name.lowercase() }
    }

    fun matching(list: List<EveryoneEntry>, query: String): List<EveryoneEntry> =
        query.trim().let { q -> if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) } }
}

/**
 * Records that may be one person (owner, 2026-12-02: "the system is not doing any job here"): names written alike,
 * found by the app and offered to be joined, never joined by themselves. Said apart once, a pair is not offered again.
 */
object LikelySame {
    /** Titles left out when names are compared ("Mr Ahmed Ali" is Ahmed Ali). */
    private val TITLES = setOf("mr", "mrs", "ms", "miss", "dr", "prof", "sir", "madam")

    /** A name as compared: its words (titles left out), with and without spaces between them. */
    private class Written(name: String) {
        val words: List<String> = name.lowercase(java.util.Locale.ROOT).replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
            .split(Regex("\\s+")).filter { it.isNotEmpty() && it !in TITLES }
        val spaced = words.joinToString(" ")
        val solid = words.joinToString("")
    }

    /**
     * Whether two names are written alike. Word order matters (owner, 2026-12-03: "Ahmad Muhammad" and "Muhammad
     * Ahmad" are two different people): the same words in the same order with other spacing ("Abdul Rahman",
     * "Abdulrahman"); a name of two words or more that a longer one starts with, word for word ("Ahmed Ali", "Ahmed Ali
     * Manik"); or one slip of a letter (two in a long name).
     */
    fun alike(a: String, b: String): Boolean = alike(Written(a), Written(b))

    private fun alike(x: Written, y: Written): Boolean {
        if (x.words.isEmpty() || y.words.isEmpty()) return false
        if (x.solid == y.solid) return true
        val (short, long) = if (x.words.size <= y.words.size) x to y else y to x
        if (short.words.size >= 2 && short.words.size < long.words.size && long.words.subList(0, short.words.size) == short.words) return true
        val shorter = minOf(x.spaced.length, y.spaced.length)
        val allowed = when { shorter >= 12 -> 2; shorter >= 6 -> 1; else -> 0 }
        return allowed > 0 && kotlin.math.abs(x.spaced.length - y.spaced.length) <= allowed && within(x.spaced, y.spaced, allowed)
    }

    /** Whether [a] turns into [b] with at most [most] letters added, removed or changed; stops as soon as it cannot. */
    private fun within(a: String, b: String, most: Int): Boolean {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1); next[0] = i
            for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (next.min() > most) return false
            row = next
        }
        return row[b.length] <= most
    }

    /** A pair as kept when said apart: both ids, in order. */
    fun key(a: String, b: String): String = if (a < b) "$a|$b" else "$b|$a"

    /**
     * Pairs in [entries] whose names are alike and that may be joined ([canJoin] both, never two members), without
     * those said [apart]; each pair once, in name order.
     */
    fun pairs(entries: List<EveryoneEntry>, apart: Set<String>, canJoin: (EveryoneEntry) -> Boolean): List<Pair<EveryoneEntry, EveryoneEntry>> {
        // Each name is read once (not once for every other name): with many people this is most of the work.
        val open = entries.filter(canJoin).map { it to Written(it.name) }
        val found = mutableListOf<Pair<EveryoneEntry, EveryoneEntry>>()
        for (i in open.indices) for (j in i + 1 until open.size) {
            val (a, x) = open[i]; val (b, y) = open[j]
            if (!(a.member != null && b.member != null) && alike(x, y) && key(a.id, b.id) !in apart) found += a to b
        }
        return found
    }
}

/**
 * A first guess at whether a contact's name is a shop, company or other body rather than a person, so "Which of your
 * contacts are people?" starts with sensible ticks (the person always decides). Whole words only, in any case.
 */
object ContactKinds {
    private val BODY_WORDS = setOf(
        "pvt", "ltd", "limited", "llc", "llp", "inc", "co", "company", "corporation", "corp", "enterprise", "enterprises",
        "investment", "investments", "trading", "group", "holdings", "bank", "cafe", "café", "restaurant", "bar", "hotel", "inn",
        "lodge", "resort", "travel", "travels", "tours", "airline", "airlines", "airways", "school", "college", "university",
        "council", "ministry", "secretariat", "department", "authority", "office", "association", "society", "club",
        "foundation", "organisation", "organization", "ngo", "trust", "committee", "shop", "store", "mart", "market",
        "grocer", "grocery", "plaza", "mall", "pharmacy", "clinic", "hospital", "print", "printing", "media", "catering",
        "services", "solutions", "garden", "centre", "center", "anonymous", "donor", "unknown", "sports", "recreation", "ports",
        "plc", "pl", "gmbh", "sdn", "bhd", "jamiyya", "jamiyyaa", "jamiyyathu",
        // Dhivehi: company, office, council, association, shop, school, hospital.
        "ކުންފުނި", "އޮފީސް", "ކައުންސިލް", "ޖަމިއްޔާ", "ފިހާރަ", "ސްކޫލް", "ހޮސްޕިޓަލް"
    )

    /**
     * Whether a contact's name looks like a shop, company or office rather than a person: a word such bodies use
     * ("Pvt Ltd", "Cafe", "Council"...), or one short word of capitals standing for words ("MTCC"). Only a first guess, shown to be
     * checked: a brand name ("Dhiraagu") cannot be told from a person's name.
     */
    fun looksLikeBody(name: String): Boolean {
        // Marks are kept inside words, so a Dhivehi word is not cut at its vowel signs.
        val words = name.trim().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
        // Letters standing for words, with hardly a vowel ("MTCC", "BML"), unlike a short name in capitals ("ALI").
        val acronym = words.size == 1 && words[0].length in 2..6 && words[0].all { it.isUpperCase() || it.isDigit() } &&
            words[0].any { it.isLetter() } && words[0].count { it in "AEIOU" } <= 1
        // Letters with dots between them read as one word too ("P.L." is "pl").
        val joined = name.replace(".", "").split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
        return acronym || (words + joined).any { it.lowercase() in BODY_WORDS }
    }
}
