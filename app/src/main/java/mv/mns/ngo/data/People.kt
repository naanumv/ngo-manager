package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.security.MessageDigest
import java.util.Date

/**
 * One member in the members register, as the list shows them: name, whether they are active, and
 * the answers to the fields the organisation shows in the list ([listValues], by field id).
 * The register is separate from app access. Members are never deleted: a former member is kept
 * with [current] false.
 */
data class Person(
    val id: String,
    val name: String,
    val current: Boolean = true,
    val listValues: Map<String, Any> = emptyMap(),
    /** Why a former member left: a ready-made reason ("@resigned"...) or one the organisation added. */
    val leftReason: String? = null,
    /**
     * When they joined and when they left ("2019-03-01", "" not known), built in for every organisation (owner,
     * 2026-11-03): a new member's is today unless changed; a member from before gets their real date. The annual
     * report counts joining and leaving by these, never by when a record was typed in or imported.
     */
    val joinedOn: String = "",
    val leftOn: String = ""
)

/**
 * One step in a member's membership history. [change] is "joined", "left", "rejoined", "changed",
 * "imported" or "entered" (added by hand with a joining date in an earlier year); [reason] says why someone left.
 */
data class MembershipEvent(val change: String, val at: Date?, val byEmail: String, val reason: String? = null, val requestedBy: String? = null)

/** Everything recorded about one member that the reader may see. */
data class PersonDetails(val values: Map<String, Any>, val history: List<MembershipEvent>)

/**
 * The unique index key for one answer: the field and a fingerprint of the answer, so the answer
 * itself (for example an ID card number) never appears in the key.
 */
internal fun uniqueKey(fieldId: String, value: String): String =
    fieldId + "_" + MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

/**
 * How an import went: [imported] members added; [skipped] rows another member's unique answer
 * blocked; [problem]: nothing could be saved (for example no internet), as a text resource.
 * If the connection drops part way, the members saved so far stay saved.
 */
data class ImportResult(val imported: Int, val skipped: List<ImportProblem>, val problem: Int?)

/** Checks for the member form's fixed field, and the list's order. */
object PersonInput {
    fun nameProblem(name: String): Int? = if (name.isBlank()) R.string.error_member_name_missing else null

    /** Sorted by the organisation's choice (name, or a field shown in the list), then by name. */
    fun sorted(list: List<Person>, sortBy: String = MemberForm.SORT_BY_NAME): List<Person> {
        val byName = compareBy<Person> { it.name.lowercase() }
        return if (sortBy == MemberForm.SORT_BY_NAME) list.sortedWith(byName)
        else list.sortedWith(Comparator<Person> { a, b -> FieldInput.compare(a.listValues[sortBy], b.listValues[sortBy]) }.then(byName))
    }

    /** Members whose name contains [query], ignoring case and spaces around it. */
    fun matching(list: List<Person>, query: String): List<Person> =
        query.trim().let { q -> if (q.isEmpty()) list else list.filter { it.name.contains(q, ignoreCase = true) } }
}

/**
 * Reads and saves the members register and its form. Each member has a list part
 * (people/{id}: name, status, list fields) and a private part (people/{id}/private/details: every
 * other field and the membership history). The database rules guard each part with its own
 * permission; this split is what keeps private fields private.
 */
class PeopleSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun people(orgId: String) = db.collection("organizations/$orgId/people")
    private fun privatePart(orgId: String, id: String) = db.document("organizations/$orgId/people/$id/private/details")
    private fun formDoc(orgId: String) = db.document("organizations/$orgId/settings/memberForm")

    /** The member form, live: a change made in Set up members reaches every open screen. */
    fun watchForm(orgId: String): Flow<Result<MemberForm>> = formDoc(orgId).watch { doc -> if (!doc.exists()) MemberForm.starter else readForm(doc) }

    /**
     * Which member record each email belongs to (organizations/{org}/selfLinks, kept from the
     * records' Email address answers), live: email -> member id. It joins the register with
     * People with access. Readable with people.view.
     */
    fun watchLinks(orgId: String): Flow<Result<Map<String, String>>> =
        db.collection("organizations/$orgId/selfLinks").watch { snapshot ->
            snapshot.documents.mapNotNull { doc -> doc.getString("member")?.let { doc.id to it } }.toMap()
        }

    /** The register's list part, live. */
    fun watchList(orgId: String): Flow<Result<List<Person>>> = people(orgId).watch { snapshot -> snapshot.documents.map { personOf(it) } }

    private fun personOf(doc: DocumentSnapshot) = Person(
        id = doc.id,
        name = doc.getString("name").orEmpty(),
        current = doc.getString("status") != "archived",
        leftReason = doc.getString("leftReason"),
        listValues = valuesOf(doc),
        joinedOn = doc.getString("joinedOn").orEmpty(),
        leftOn = doc.getString("leftOn").orEmpty()
    )

    /**
     * The private part of one member, live, for readers allowed to see member details. Its values
     * are the private answers only: the screen adds the list part ([Person.listValues]), which is
     * watched with the register, so both stay up to date.
     */
    fun watchDetails(orgId: String, memberId: String): Flow<Result<PersonDetails>> =
        privatePart(orgId, memberId).watch { detailsOf(Person(memberId, "", true), it) }

    /**
     * Records an export in the history: who took member data out of the app, how many members and
     * which columns. Best effort: the export itself has already happened.
     */
    suspend fun recordExport(orgId: String, actor: Actor, count: Int, columns: List<String>) {
        runCatching {
            db.collection("organizations/$orgId/auditLog").document()
                .set(historyEntry(actor, "member", "members.exported", count.toString(), columns)).await()
        }
    }

    /** The private part once, where a single reading is what is needed (approving a suggestion). */
    suspend fun details(orgId: String, person: Person): Result<PersonDetails> = runCatching {
        detailsOf(person, privatePart(orgId, person.id).get(Source.SERVER).await())
    }

    private fun detailsOf(person: Person, doc: DocumentSnapshot): PersonDetails {
        @Suppress("UNCHECKED_CAST")
        val history = (doc.get("history") as? List<Map<String, Any?>>).orEmpty().map {
            MembershipEvent(it["change"] as? String ?: "changed", (it["at"] as? Timestamp)?.toDate(), it["by"] as? String ?: "",
                it["reason"] as? String, it["requestedBy"] as? String)
        }.sortedByDescending { it.at }
        return PersonDetails(values = person.listValues + valuesOf(doc), history = history)
    }

    /**
     * Adds a member ([before] null) or changes one. Answers go to the list part or the private
     * part by the form's choice; answers to fields not shown (their condition is not met) are not
     * kept. Unique answers are claimed in the organisation's unique index, which the database
     * rules let nobody claim twice; [everyone] names the member who already has an answer.
     */
    suspend fun save(
        orgId: String,
        form: MemberForm,
        before: Person?,
        beforeAnswers: Map<String, Any>,
        name: String,
        current: Boolean,
        answers: Map<String, Any?>,
        everyone: List<Person>,
        actor: Actor,
        leftReason: String? = null,
        /** The member's own email when they asked for this change themselves (approved by [actor]). */
        requestedBy: String? = null,
        /** When they joined ("" not known) and, for a former member, when they left. */
        joinedOn: String = before?.joinedOn.orEmpty(),
        leftOn: String = before?.leftOn.orEmpty(),
        /** A new member's id when it is chosen beforehand (an approved application keeps its own). */
        newId: String? = null
    ): ActionResult = attempt(orgId, actor) {
        val reason = leftReason.takeIf { !current }
        val ref = if (before == null) (newId?.let { people(orgId).document(it) } ?: people(orgId).document()) else people(orgId).document(before.id)
        val stored = storedAnswers(form, answers)
        val listIds = form.listFields.map { it.id }.toSet()
        val change = when {
            // A member typed in with a joining date in an earlier year is a member from before, never new this year.
            before == null -> if (joinedOn.isNotEmpty() && joinedOn.take(4) < Conditions.today().take(4)) "entered" else "joined"
            before.current && !current -> "left"
            !before.current && current -> "rejoined"
            else -> "changed"
        }
        val batch = db.batch()
        for (field in form.inUse.filter { it.unique }) {
            val old = field.uniqueValue(beforeAnswers[field.id])
            val new = field.uniqueValue(stored[field.id])
            if (old == new) continue
            if (new != null) {
                val claim = uniqueDoc(orgId, field.id, new).get(Source.SERVER).await()
                val holder = claim.getString("member")
                if (claim.exists() && holder != ref.id) {
                    val other = everyone.firstOrNull { it.id == holder }?.name ?: "?"
                    return@attempt ActionResult.Problem(R.string.error_field_duplicate, listOf(other), field = field.id)
                }
                // Already this member's (for example claimed when the field became unique): keep it.
                if (!claim.exists()) batch.set(uniqueDoc(orgId, field.id, new), claimOf(field.id, ref.id, actor))
            }
            if (old != null) batch.delete(uniqueDoc(orgId, field.id, old))
        }
        // The member's own emails link the record to them, so they can see it and suggest changes.
        val oldEmails = emailsOf(form, beforeAnswers)
        val newEmails = emailsOf(form, stored)
        for (email in oldEmails - newEmails) {
            if (selfLink(orgId, email).get(Source.SERVER).await().getString("member") == ref.id) batch.delete(selfLink(orgId, email))
        }
        for (email in newEmails - oldEmails) {
            batch.set(selfLink(orgId, email), mapOf("member" to ref.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }
        batch
            .set(ref, mapOf(
                "name" to name.trim(),
                "status" to if (current) "active" else "archived",
                "leftReason" to reason,
                "joinedOn" to joinedOn,
                "leftOn" to if (current) "" else leftOn,
                "values" to stored.filterKeys { it in listIds },
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(privatePart(orgId, ref.id), mapOf(
                "values" to stored.filterKeys { it !in listIds },
                "history" to FieldValue.arrayUnion(
                    mapOf("change" to change, "at" to Timestamp.now(), "by" to actor.email) +
                        (if (change == "left" && reason != null) mapOf("reason" to reason) else emptyMap()) +
                        (if (requestedBy != null) mapOf("requestedBy" to requestedBy) else emptyMap())
                ),
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ), SetOptions.mergeFields("values", "history", "updatedBy", "updatedAt"))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "member.$change", name.trim(),
                    when {
                        change == "changed" -> MemberForm.answerChanges(form, before?.name, name.trim(), beforeAnswers, stored) +
                            listOfNotNull(reason?.takeIf { it != before?.leftReason }?.let { "@reason:$it" }) +
                            listOfNotNull(requestedBy?.let { "@request:$it" })
                        change == "left" -> listOfNotNull(reason?.let { "@reason:$it" })
                        else -> emptyList()
                    }))
            .commit().await()
        // A member in roles (a volunteer too) is said by the same name there.
        if (before != null && before.name != name.trim()) RolesSource(db).followMember(orgId, before.id, name, stillMember = true, actor = actor)
        ActionResult.Done
    }

    /** The answers as kept: those of questions shown (their condition met), each stored as its kind keeps it. */
    fun storedAnswers(form: MemberForm, answers: Map<String, Any?>): Map<String, Any> =
        form.inUse.filter { form.shows(it, answers) }
            .associate { it.id to FieldInput.stored(it, answers[it.id]) }
            .filterValues { it != null }.mapValues { it.value!! }

    /**
     * Adds checked rows ([MemberImport]) as new members, in batches. A unique answer another member
     * already has (found only now, in the database) skips that row; the rest are added. One entry
     * in the activity history says how many were imported.
     */
    suspend fun importMembers(orgId: String, form: MemberForm, rows: List<ImportRow>, everyone: List<Person>, actor: Actor): ImportResult =
        try {
            db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
            val listIds = form.listFields.map { it.id }.toSet()
            val names = everyone.associate { it.id to it.name }
            val skipped = mutableListOf<ImportProblem>()
            var imported = 0
            var batch = db.batch()
            var writes = 0
            var waiting = 0
            for (row in rows) {
                val ref = people(orgId).document()
                val claims = form.inUse.filter { it.unique }.mapNotNull { f -> f.uniqueValue(row.answers[f.id])?.let { f to it } }
                val holder = claims.firstNotNullOfOrNull { (field, value) ->
                    uniqueDoc(orgId, field.id, value).get(Source.SERVER).await().getString("member")?.let { field to it }
                }
                if (holder != null) {
                    skipped += ImportProblem(row.line, R.string.import_problem_unique_member, listOf(holder.first.label, names[holder.second] ?: "?"))
                    continue
                }
                claims.forEach { (field, value) -> batch.set(uniqueDoc(orgId, field.id, value), claimOf(field.id, ref.id, actor)) }
                val links = emailsOf(form, row.answers)
                links.forEach { email -> batch.set(selfLink(orgId, email), mapOf("member" to ref.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())) }
                batch.set(ref, mapOf(
                    "name" to row.name,
                    "status" to if (row.current) "active" else "archived",
                    "joinedOn" to row.joinedOn,
                    "leftOn" to if (row.current) "" else row.leftOn,
                    "values" to row.answers.filterKeys { it in listIds },
                    "updatedBy" to actor.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                batch.set(privatePart(orgId, ref.id), mapOf(
                    "values" to row.answers.filterKeys { it !in listIds },
                    "history" to listOf(mapOf("change" to "imported", "at" to Timestamp.now(), "by" to actor.email)),
                    "updatedBy" to actor.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                writes += 2 + claims.size + links.size
                waiting++
                // A batch takes at most 500 writes.
                if (writes > 450) { batch.commit().await(); imported += waiting; batch = db.batch(); writes = 0; waiting = 0 }
            }
            if (waiting > 0) { batch.commit().await(); imported += waiting }
            if (imported > 0) {
                db.collection("organizations/$orgId/auditLog").document()
                    .set(historyEntry(actor, "member", "members.imported", imported.toString())).await()
            }
            ImportResult(imported, skipped, null)
        } catch (error: Exception) {
            ImportResult(0, emptyList(), messageForDatabaseError(error))
        }

    /**
     * Deletes a member record added by mistake (only with people.delete): both parts, the unique
     * answers it held (so others can have them), and one entry in the activity history.
     * Former members are not deleted; they are kept with a reason.
     */
    suspend fun delete(orgId: String, person: Person, actor: Actor): ActionResult = attempt(orgId, actor) {
        val claims = db.collection("organizations/$orgId/unique").whereEqualTo("member", person.id).get(Source.SERVER).await().documents
        val links = db.collection("organizations/$orgId/selfLinks").whereEqualTo("member", person.id).get(Source.SERVER).await().documents
        db.batch().apply {
            claims.forEach { delete(it.reference) }
            links.forEach { delete(it.reference) }
            delete(privatePart(orgId, person.id))
            delete(db.document("organizations/$orgId/people/${person.id}/private/service"))
            delete(people(orgId).document(person.id))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "member.deleted", person.name))
        }.commit().await()
        // Kept in their roles (a volunteer stays a volunteer), no longer said to be a member.
        RolesSource(db).followMember(orgId, person.id, null, stillMember = false, actor = actor)
        ActionResult.Done
    }

    /**
     * The private answers of the members [ids], live, by id (owner, 2026-12-03: every screen shows others' changes at
     * once): one listener per member, kept while watched, and one answer once every member's part has come (then on
     * each change). Screens add each member's list answers to these as they are now.
     */
    fun watchAnswers(orgId: String, ids: List<String>): Flow<Result<Map<String, Map<String, Any>>>> = kotlinx.coroutines.flow.callbackFlow<Result<Map<String, Map<String, Any>>>> {
        // Listeners answer on the main thread one at a time, so this map needs no lock.
        val got = HashMap<String, Map<String, Any>>()
        val wanted = ids.distinct()
        val registrations = wanted.map { id ->
            privatePart(orgId, id).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snapshot, error ->
                when {
                    // One part that cannot be read (access just taken away) counts as no answers, not as no list.
                    error != null -> { got.putIfAbsent(id, emptyMap()); if (got.size == wanted.size) trySend(Result.success(got.toMap())) }
                    // As everywhere (Live.kt): only what the server confirms.
                    snapshot == null || snapshot.metadata.isFromCache || snapshot.metadata.hasPendingWrites() -> Unit
                    else -> {
                        got[id] = valuesOf(snapshot)
                        if (got.size == wanted.size) trySend(Result.success(got.toMap()))
                    }
                }
            }
        }
        if (wanted.isEmpty()) trySend(Result.success(emptyMap<String, Map<String, Any>>()))
        awaitClose { registrations.forEach { it.remove() } }
    }.conflate()

    /** Every member with all the answers the reader may see (list and private parts), read once, for an action that needs them now. */
    suspend fun everyoneWithAnswers(orgId: String, list: List<Person>): Result<List<Pair<Person, Map<String, Any>>>> = runCatching {
        coroutineScope {
            list.map { person -> async { person to (person.listValues + valuesOf(privatePart(orgId, person.id).get(Source.SERVER).await())) } }.awaitAll()
        }
    }

    /**
     * Saves checked updates, one member at a time through [save], so unique answers, the member's
     * history and the activity history work exactly as when a member is changed by hand.
     * Returns how many were updated, and the rows refused (for example a unique answer taken meanwhile).
     */
    suspend fun applyUpdates(orgId: String, form: MemberForm, updates: List<MemberUpdate>, everyone: List<Person>, actor: Actor): ImportResult {
        var done = 0
        val refused = mutableListOf<ImportProblem>()
        for (update in updates) {
            val person = update.person
            // The built-in dates come in the changes under their own keys, not as answers.
            val answers = update.changes.filterKeys { it != MemberImport.JOINED && it != MemberImport.LEFT }
            when (val result = save(orgId, form, person, update.before, person.name, person.current, update.before + answers,
                everyone, actor, person.leftReason,
                joinedOn = update.changes[MemberImport.JOINED] as? String ?: person.joinedOn,
                leftOn = update.changes[MemberImport.LEFT] as? String ?: person.leftOn)) {
                ActionResult.Done -> done++
                is ActionResult.Problem ->
                    if (result.field == null) return ImportResult(done, refused, result.message)
                    else refused += ImportProblem(update.line, result.message, result.args)
            }
        }
        return ImportResult(done, refused, null)
    }

    /**
     * Checks the rows an import found ready against the answers already in the register: a unique
     * answer another member has (for example an ID card number) moves that row to the problems, so
     * the check shows it before anything is imported.
     */
    suspend fun checkAgainstRegister(orgId: String, form: MemberForm, check: ImportCheck, everyone: List<Person>): Result<ImportCheck> =
        runCatching {
            val unique = form.inUse.filter { it.unique }
            if (unique.isEmpty() || check.ready.isEmpty()) return@runCatching check
            val names = everyone.associate { it.id to it.name }
            val found = coroutineScope {
                check.ready.map { row ->
                    async {
                        unique.mapNotNull { field ->
                            val value = field.uniqueValue(row.answers[field.id]) ?: return@mapNotNull null
                            val holder = uniqueDoc(orgId, field.id, value).get(Source.SERVER).await().getString("member")
                            holder?.let { ImportProblem(row.line, R.string.import_problem_unique_member, listOf(field.label, names[it] ?: "?")) }
                        }
                    }
                }.awaitAll()
            }
            check.copy(
                ready = check.ready.filterIndexed { index, _ -> found[index].isEmpty() },
                problems = (check.problems + found.flatten()).sortedBy { it.line }
            )
        }

    /**
     * Saves the form. When a field starts or stops showing in the list, its answers are moved
     * between every member's list part and private part, so the database rules protect them.
     */
    suspend fun saveForm(orgId: String, before: MemberForm, after: MemberForm, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            val isUnique = { f: FormField? -> f != null && f.unique && !f.retired }
            val nowUnique = after.fields.filter { isUnique(it) && !isUnique(before.field(it.id)) }
            val noLongerUnique = before.fields.filter { isUnique(it) && !isUnique(after.field(it.id)) }
            if (nowUnique.isNotEmpty()) claimExistingAnswers(orgId, nowUnique, actor)?.let { return@attempt it }
            noLongerUnique.forEach { releaseClaims(orgId, it.id) }
            val toList = after.fields.filter { it.inList && before.field(it.id)?.inList == false }.map { it.id }
            val toPrivate = after.fields.filter { !it.inList && before.field(it.id)?.inList == true }.map { it.id }
            val renames = after.fields.flatMap { ChoiceRename.between(before.field(it.id), it) }
            if (renames.isNotEmpty()) renameAnswers(orgId, renames, actor)
            if (toList.isNotEmpty() || toPrivate.isNotEmpty()) moveAnswers(orgId, toList, toPrivate, actor)
            db.batch()
                .set(formDoc(orgId), mapOf(
                    "fields" to FormFields.toStored(after.fields),
                    "sortBy" to after.sortBy,
                    "importOn" to after.importOn,
                    "approval" to after.approval,
                    "nameCheck" to after.nameCheck,
                    "leaveReasons" to after.leaveReasons,
                    "categoryField" to after.categoryField,
                    "numberField" to after.numberField,
                    "listOrder" to after.listOrder,
                    "updatedBy" to actor.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                .set(db.collection("organizations/$orgId/auditLog").document(),
                    historyEntry(actor, "member", "form.changed", null, MemberForm.changes(before, after)))
                .commit().await()
            ActionResult.Done
        }

    /**
     * Links every member's email to their record once, for members saved before members could see
     * their own details (later saves keep the links). Done by someone who may change members and the
     * organisation's settings; settings/selfLinks remembers it is done.
     */
    suspend fun linkExistingOnce(orgId: String, form: MemberForm, list: List<Person>, actor: Actor) {
        runCatching {
            val marker = db.document("organizations/$orgId/settings/selfLinks")
            if (marker.get(Source.SERVER).await().getBoolean("ready") == true) return
            val everyone = everyoneWithAnswers(orgId, list).getOrThrow()
            everyone.flatMap { (person, values) -> emailsOf(form, values).map { it to person.id } }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (email, id) -> batch.set(selfLink(orgId, email), mapOf("member" to id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())) }
                batch.commit().await()
            }
            marker.set(mapOf("ready" to true, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    private fun selfLink(orgId: String, email: String) = db.document("organizations/$orgId/selfLinks/$email")

    /** A member's email answers, lower case: what links the record to the person who signs in with one. */
    private fun emailsOf(form: MemberForm, values: Map<String, Any?>): Set<String> =
        form.inUse.filter { it.type == FieldType.Email }.mapNotNull { (values[it.id] as? String)?.trim()?.lowercase()?.takeIf { e -> e.isNotEmpty() } }.toSet()

    private fun uniqueDoc(orgId: String, fieldId: String, value: String) =
        db.document("organizations/$orgId/unique/${uniqueKey(fieldId, value)}")

    private fun claimOf(fieldId: String, memberId: String, actor: Actor) = mapOf(
        "field" to fieldId, "member" to memberId, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
    )

    /**
     * When a field becomes unique: claims every member's answer, or refuses with the names of two
     * members who share an answer, so the admin can fix that first.
     */
    private suspend fun claimExistingAnswers(orgId: String, fields: List<FormField>, actor: Actor): ActionResult? {
        val everyone = people(orgId).get(Source.SERVER).await().documents
        val answers = everyone.associate { member ->
            member.id to (valuesOf(member) + valuesOf(privatePart(orgId, member.id).get(Source.SERVER).await()))
        }
        val names = everyone.associate { it.id to it.getString("name").orEmpty() }
        val claims = mutableListOf<Triple<String, String, String>>() // field, value, member
        for (field in fields) {
            val seen = mutableMapOf<String, String>()
            for ((memberId, values) in answers) {
                val value = field.uniqueValue(values[field.id]) ?: continue
                seen[value]?.let { first ->
                    return ActionResult.Problem(R.string.error_field_unique_existing,
                        listOf(field.label, names[first].orEmpty(), names[memberId].orEmpty()))
                }
                seen[value] = memberId
                claims += Triple(field.id, value, memberId)
            }
        }
        claims.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (fieldId, value, memberId) -> batch.set(uniqueDoc(orgId, fieldId, value), claimOf(fieldId, memberId, actor)) }
            batch.commit().await()
        }
        return null
    }

    /** When a field stops being unique, its claims are removed, so turning it on again starts clean. */
    private suspend fun releaseClaims(orgId: String, fieldId: String) {
        db.collection("organizations/$orgId/unique").whereEqualTo("field", fieldId).get(Source.SERVER).await()
            .documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
    }

    private suspend fun moveAnswers(orgId: String, toList: List<String>, toPrivate: List<String>, actor: Actor) {
        val everyone = people(orgId).get(Source.SERVER).await().documents
        // A batch takes at most 500 writes; each member needs two.
        everyone.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { member ->
                val privateDoc = privatePart(orgId, member.id).get(Source.SERVER).await()
                val listValues = valuesOf(member).toMutableMap()
                val privateValues = valuesOf(privateDoc).toMutableMap()
                toList.forEach { id -> privateValues.remove(id)?.let { listValues[id] = it } }
                toPrivate.forEach { id -> listValues.remove(id)?.let { privateValues[id] = it } }
                batch.update(member.reference, mapOf(
                    "values" to listValues, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                ))
                batch.set(privatePart(orgId, member.id), mapOf(
                    "values" to privateValues, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                ), SetOptions.mergeFields("values", "updatedBy", "updatedAt"))
            }
            batch.commit().await()
        }
    }

    /** Corrects members' answers when a choice's spelling was corrected (see [ChoiceRename]). */
    private suspend fun renameAnswers(orgId: String, renames: List<ChoiceRename>, actor: Actor) {
        val everyone = people(orgId).get(Source.SERVER).await().documents
        everyone.chunked(200).forEach { chunk ->
            val batch = db.batch()
            var writes = 0
            chunk.forEach { member ->
                val privateDoc = privatePart(orgId, member.id).get(Source.SERVER).await()
                val listValues = valuesOf(member).toMutableMap()
                val privateValues = valuesOf(privateDoc).toMutableMap()
                val all = listValues + privateValues
                var listChanged = false
                var privateChanged = false
                for (rename in renames) {
                    if (rename.whenField != null && FormField.answerText(all[rename.whenField]) != rename.whenValue) continue
                    if (listValues[rename.fieldId] == rename.from) { listValues[rename.fieldId] = rename.to; listChanged = true }
                    if (privateValues[rename.fieldId] == rename.from) { privateValues[rename.fieldId] = rename.to; privateChanged = true }
                }
                if (listChanged) {
                    batch.update(member.reference, mapOf("values" to listValues, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                    writes++
                }
                if (privateChanged) {
                    batch.set(privatePart(orgId, member.id), mapOf(
                        "values" to privateValues, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                    ), SetOptions.mergeFields("values", "updatedBy", "updatedAt"))
                    writes++
                }
            }
            if (writes > 0) batch.commit().await()
        }
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun readForm(doc: DocumentSnapshot): MemberForm {
        val fields = FormFields.fromStored(doc.get("fields"))
        return MemberForm(fields, doc.getString("sortBy") ?: MemberForm.SORT_BY_NAME, importOn = doc.getBoolean("importOn") == true, approval = doc.getBoolean("approval") == true,
            nameCheck = doc.getBoolean("nameCheck") != false,
            leaveReasons = (doc.get("leaveReasons") as? List<*>).orEmpty().filterIsInstance<String>(),
            categoryField = doc.getString("categoryField"),
            numberField = doc.getString("numberField"),
            listOrder = (doc.get("listOrder") as? List<*>).orEmpty().filterIsInstance<String>())
    }

    /**
     * The answers in one part. The first version stored phone, email and note directly on the
     * member; those are read as the starter form's fields until the member is saved again.
     */
    private fun valuesOf(doc: DocumentSnapshot): Map<String, Any> {
        @Suppress("UNCHECKED_CAST")
        val values = (doc.get("values") as? Map<String, Any>).orEmpty()
        val earlier = listOf("phone", "email", "note")
            .mapNotNull { key -> doc.getString(key)?.takeIf { it.isNotBlank() }?.let { key to it } }
        return earlier.toMap() + values
    }
}
