package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R

/**
 * The groups a person can be in, as People's questions and answers use them (owner, 2026-12-01: groups are the
 * organisation's own, never fixed in the app): members ([Everyone.MEMBERS]) and each role by its id. Each group gives
 * its own readers, changers and sensitive readers, so seeing one group never shows another's people or answers.
 */
object PeopleGroups {
    fun readers(group: String): List<String> =
        if (group == Everyone.MEMBERS) listOf(Permission.ViewPeople.id, Permission.EditPeople.id, Permission.SensitivePeople.id)
        else listOf(PeopleRole.viewPermissionOf(group), PeopleRole.editPermissionOf(group), sensitive(group))

    fun editor(group: String): String = if (group == Everyone.MEMBERS) Permission.EditPeople.id else PeopleRole.editPermissionOf(group)

    fun sensitive(group: String): String = if (group == Everyone.MEMBERS) Permission.SensitivePeople.id else "people.role.$group.sensitive"

    /** Whether this person may change people of [group]. */
    fun edits(m: Membership, group: String): Boolean = m.can(editor(group))

    /** Whether this person may see the sensitive answers of people of [group]. */
    fun seesSensitive(m: Membership, group: String): Boolean = m.can(sensitive(group))
}

/** One person's everyday answers to People's questions (sensitive ones are read apart, by those who may). */
data class PersonAnswers(val values: Map<String, Any> = emptyMap())

/**
 * People's questions (settings/peopleForm): every question about people except members' own (settings/memberForm), each
 * saying whom it is asked of ([FormField.askedOf]); and each person's answers to them, kept once per person
 * (personDetails/{person}, sensitive ones in personDetails/{person}/sensitive/answers), seen through any of their groups.
 */
class PeopleQuestionsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun formDoc(orgId: String) = db.document("organizations/$orgId/settings/peopleForm")
    private fun details(orgId: String) = db.collection("organizations/$orgId/personDetails")
    private fun sensitiveDoc(orgId: String, id: String) = db.document("organizations/$orgId/personDetails/$id/sensitive/answers")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    fun watchForm(orgId: String): Flow<Result<MemberForm>> =
        formDoc(orgId).watch { MemberForm(FormFields.fromStored(it.get("fields"))) }

    suspend fun saveForm(orgId: String, before: MemberForm, after: MemberForm, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(formDoc(orgId), mapOf("fields" to FormFields.toStored(after.fields),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "peopleForm.changed", null, MemberForm.changes(before, after)))
            .commit().await()
        ActionResult.Done
    }

    /** One person's everyday answers, live; empty when none are kept or this person may not see them. */
    fun watch(orgId: String, id: String): Flow<Result<PersonAnswers>> = details(orgId).document(id).watch { doc ->
        @Suppress("UNCHECKED_CAST")
        PersonAnswers((doc.get("values") as? Map<String, Any>).orEmpty())
    }

    /** One person's sensitive answers and when they agreed, live (for those with their group's sensitive permission). */
    fun watchSensitive(orgId: String, id: String): Flow<Result<Pair<Map<String, Any>, String>>> = sensitiveDoc(orgId, id).watch { doc ->
        @Suppress("UNCHECKED_CAST")
        (doc.get("values") as? Map<String, Any>).orEmpty() to doc.getString("agreedOn").orEmpty()
    }

    /**
     * The sensitive answers of [ids], live, by id, for groups by answers (owner, 2026-12-03): only those this person may
     * see come back; the others count as none.
     */
    fun watchSensitiveOf(orgId: String, ids: Collection<String>): Flow<Result<Map<String, Map<String, Any>>>> =
        watchEach(ids.distinct().associateWith { sensitiveDoc(orgId, it) }) { doc ->
            @Suppress("UNCHECKED_CAST")
            (doc.get("values") as? Map<String, Any>).orEmpty()
        }

    /** Everyday answers of everyone in [group] this person may see, live, by person id (for lists, filters and "Missing answers"). */
    fun watchGroup(orgId: String, group: String, readerPermission: String): Flow<Result<Map<String, Map<String, Any>>>> =
        details(orgId).whereArrayContains("readers", readerPermission).watch { s ->
            @Suppress("UNCHECKED_CAST")
            s.documents.associate { it.id to (it.get("values") as? Map<String, Any>).orEmpty() }
        }

    /**
     * Saves one person's answers to [form]'s questions asked of their [groups]: everyday ones once per person, sensitive
     * ones apart (only when this person may change them, [sensitiveToo]), with [agreedOn]. Answers to questions
     * not asked of them, or whose condition is not met, are not kept. The groups' permissions are added to what the
     * record already has (never taken away: another group may still see them).
     */
    suspend fun save(
        orgId: String,
        id: String,
        name: String,
        form: MemberForm,
        groups: List<String>,
        answers: Map<String, Any?>,
        sensitiveToo: Boolean,
        agreedOn: String,
        actor: Actor
    ): ActionResult = attempt(orgId, actor) {
        val asked = PeopleAnswers.askedOf(form, groups).filter { form.shows(it, answers) }
        fun stored(fields: List<FormField>) = fields.associate { it.id to FieldInput.stored(it, answers[it.id]) }
            .filterValues { it != null }.mapValues { it.value!! }
        val everyday = stored(asked.filter { !it.sensitive })
        // Answers to questions not asked here (another group's) stay as they are.
        // Read fresh from the server, never from a screen that may not have loaded: nothing anyone else saved is lost.
        val before = runCatching { details(orgId).document(id).get(Source.SERVER).await() }.getOrNull()
        @Suppress("UNCHECKED_CAST")
        val beforeValues = (before?.get("values") as? Map<String, Any>).orEmpty()
        val keptElsewhere = beforeValues.filterKeys { key -> asked.none { it.id == key } }
        val batch = db.batch()
        batch.set(details(orgId).document(id), mapOf(
            "values" to keptElsewhere + everyday,
            "readers" to (strings(before?.get("readers")) + groups.flatMap { PeopleGroups.readers(it) }).distinct(),
            "editors" to (strings(before?.get("editors")) + groups.map { PeopleGroups.editor(it) }).distinct(),
            "sensitiveReaders" to (strings(before?.get("sensitiveReaders")) + groups.map { PeopleGroups.sensitive(it) }).distinct(),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        if (sensitiveToo) {
            val sensitive = stored(asked.filter { it.sensitive })
            @Suppress("UNCHECKED_CAST")
            val beforeSensitive = runCatching { sensitiveDoc(orgId, id).get(Source.SERVER).await().get("values") as? Map<String, Any> }.getOrNull().orEmpty()
            val keptSensitive = beforeSensitive.filterKeys { key -> asked.none { it.id == key } }
            batch.set(sensitiveDoc(orgId, id), mapOf("values" to keptSensitive + sensitive, "agreedOn" to agreedOn,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }
        batch.set(history(orgId), historyEntry(actor, "member", "person.details", name,
            MemberForm.answerChanges(form, null, name, beforeValues, keptElsewhere + everyday)))
        batch.commit().await()
        ActionResult.Done
    }

    /**
     * Someone already kept in other groups joins [group] (added to a role, or a member given a role): that group's
     * permissions are added to their answers, so whoever sees the group sees them. Nothing happens when nothing is kept
     * yet (the first save makes the record), or when it already has them.
     */
    suspend fun join(orgId: String, id: String, group: String, actor: Actor) {
        runCatching {
            val ref = details(orgId).document(id)
            ref.set(mapOf(
                "readers" to FieldValue.arrayUnion(*PeopleGroups.readers(group).toTypedArray()),
                "editors" to FieldValue.arrayUnion(PeopleGroups.editor(group)),
                "sensitiveReaders" to FieldValue.arrayUnion(PeopleGroups.sensitive(group)),
                "joining" to group,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        }
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun strings(stored: Any?) = (stored as? List<*>).orEmpty().filterIsInstance<String>()
}

/**
 * One of members' own questions asked of other groups too (owner, 2026-12-01): its answers are copied once into each
 * member's answers kept once per person, then the question becomes one of People's (asked of members to start with,
 * the other groups ticked after) and is retired from members' own, its old answers still kept in member records.
 * Nothing changes in the questions until every answer is copied; copying again is safe.
 */
class MemberQuestionMove(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    suspend fun move(orgId: String, field: FormField, members: List<Person>, peopleForm: MemberForm,
                     savePeopleForm: suspend (MemberForm) -> ActionResult, saveMemberForm: suspend () -> ActionResult, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        var failed = 0
        for (m in members) {
            val value = if (field.inList) m.listValues[field.id]
                else runCatching { db.document("organizations/$orgId/people/${m.id}/private/details").get(Source.SERVER).await().get("values") as? Map<*, *> }
                    .getOrNull()?.get(field.id)
            if (value == null || value == "" || (value is Collection<*> && value.isEmpty())) continue
            runCatching {
                db.document("organizations/$orgId/personDetails/${m.id}").set(mapOf(
                    "values" to mapOf(field.id to value),
                    "readers" to FieldValue.arrayUnion(*PeopleGroups.readers(Everyone.MEMBERS).toTypedArray()),
                    "editors" to FieldValue.arrayUnion(PeopleGroups.editor(Everyone.MEMBERS)),
                    "sensitiveReaders" to FieldValue.arrayUnion(PeopleGroups.sensitive(Everyone.MEMBERS)),
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
            }.onFailure { failed++ }
        }
        when {
            failed > 0 -> ActionResult.Problem(R.string.people_move_failed, args = listOf(failed.toString()))
            else -> {
                val moved = field.copy(askedOf = listOf(Everyone.MEMBERS), inList = false, unique = false, retired = false)
                val saved = savePeopleForm(MemberForm(peopleForm.fields.filter { it.id != field.id } + moved))
                if (saved != ActionResult.Done) saved else saveMemberForm()
            }
        }
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}

/** Which of People's questions a person is asked, and which they have not answered yet. */
object PeopleAnswers {
    /** The questions in use asked of any of [groups], in the form's order, as set up (for setting them up). */
    fun askedOf(form: MemberForm, groups: Collection<String>): List<FormField> =
        form.inUse.filter { f -> f.askedOf.any { it in groups } }

    /**
     * The questions asked of someone in [groups], each required as it is for those groups (one question can be
     * required of members and not of guests), for filling in and checking answers.
     */
    fun askedFor(form: MemberForm, groups: Collection<String>): List<FormField> =
        askedOf(form, groups).map { it.copy(required = it.requiredIn(groups)) }

    /**
     * Who else already gave the same answer to a question whose answers identify a person (an ID card number), among
     * [known] (person id -> answers, those this person may see); [except] is the person being filled in. Field id ->
     * (answer as compared -> person id). Sensitive answers are not compared.
     */
    fun taken(form: MemberForm, known: Map<String, Map<String, Any>>, except: String?): Map<String, Map<String, String>> =
        form.inUse.filter { it.unique && !it.sensitive }.associate { f ->
            f.id to known.filterKeys { it != except }.mapNotNull { (id, values) -> f.uniqueValue(values[f.id])?.let { it to id } }.toMap()
        }.filterValues { it.isNotEmpty() }

    /**
     * The required questions [values] leave unanswered, among those asked of [groups] and shown by their answers
     * (a question whose condition is not met is not missing). [seesSensitive]: sensitive ones count only for those who see them.
     */
    fun missing(form: MemberForm, groups: Collection<String>, values: Map<String, Any?>, seesSensitive: Boolean): List<FormField> =
        askedFor(form, groups).filter { it.required && (seesSensitive || !it.sensitive) && form.shows(it, values) }
            .filter { isEmpty(values[it.id]) }

    private fun isEmpty(value: Any?): Boolean = when (value) {
        null -> true
        is String -> value.isBlank()
        is Collection<*> -> value.isEmpty()
        is Map<*, *> -> value.isEmpty()
        else -> false
    }
}

/**
 * Joins two records found to be one person (owner, 2026-12-01): [from] is joined into [into], which is kept (a member
 * is always the one kept; two members are not joined here). Each role of [from] moves to [into] (or is dropped where
 * [into] already has it, keeping theirs), [from]'s answers fill what [into] has not answered, and joinedPeople/{from}
 * points to [into], so money, activities and classes recorded under [from] show on [into]'s page without being
 * rewritten. Each step can be done again safely, so a join stopped half way is finished by joining again.
 */
class PeopleJoin(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun org(orgId: String) = "organizations/$orgId"

    /** Pairs said not to be one person ([LikelySame.key]), so they are not offered again. */
    fun watchApart(orgId: String): Flow<Result<Set<String>>> =
        db.document("${org(orgId)}/settings/peopleApart").watch { d -> (d.get("pairs") as? List<*>).orEmpty().filterIsInstance<String>().toSet() }

    suspend fun sayApart(orgId: String, a: EveryoneEntry, b: EveryoneEntry, actor: Actor): ActionResult = try {
        db.document("${org(orgId)}/settings/peopleApart").set(mapOf("pairs" to FieldValue.arrayUnion(LikelySame.key(a.id, b.id)),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    fun watchJoined(orgId: String): Flow<Result<Map<String, String>>> =
        db.collection("${org(orgId)}/joinedPeople").watch { s -> s.documents.associate { it.id to it.getString("into").orEmpty() } }

    /**
     * Joins [from] into [into]: one person from then on. [name]: the name kept (owner, 2026-12-03: either spelling may be
     * the right one); in their groups it is written here, a member's name is changed in Members by the caller.
     */
    suspend fun join(orgId: String, from: EveryoneEntry, into: EveryoneEntry, actor: Actor, name: String = into.name): ActionResult = try {
        db.document("${org(orgId)}/accounts/${actor.email}").get(Source.SERVER).await()
        val details = db.collection("${org(orgId)}/personDetails")
        // Their answers first, while both records are still seen: what [into] has not answered comes from [from].
        @Suppress("UNCHECKED_CAST")
        fun valuesOf(doc: com.google.firebase.firestore.DocumentSnapshot?) = (doc?.get("values") as? Map<String, Any>).orEmpty()
        fun listOf(doc: com.google.firebase.firestore.DocumentSnapshot?, field: String) = (doc?.get(field) as? List<*>).orEmpty().filterIsInstance<String>()
        val fromDoc = runCatching { details.document(from.id).get(Source.SERVER).await() }.getOrNull()
        val intoDoc = runCatching { details.document(into.id).get(Source.SERVER).await() }.getOrNull()
        val groups = listOfNotNull(Everyone.MEMBERS.takeIf { into.member != null || from.member != null }) +
            (into.roles + from.roles).map { it.first.id }
        db.batch().set(details.document(into.id), mapOf(
            "values" to valuesOf(fromDoc) + valuesOf(intoDoc),
            "readers" to (listOf(intoDoc, "readers") + listOf(fromDoc, "readers") + groups.flatMap { PeopleGroups.readers(it) }).distinct(),
            "editors" to (listOf(intoDoc, "editors") + listOf(fromDoc, "editors") + groups.map { PeopleGroups.editor(it) }).distinct(),
            "sensitiveReaders" to (listOf(intoDoc, "sensitiveReaders") + listOf(fromDoc, "sensitiveReaders") + groups.map { PeopleGroups.sensitive(it) }).distinct(),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).commit().await()
        // Sensitive answers too, for those who may (others leave them where they are, still kept and still locked).
        runCatching {
            val fromSensitive = details.document(from.id).collection("sensitive").document("answers").get(Source.SERVER).await()
            val intoSensitive = details.document(into.id).collection("sensitive").document("answers").get(Source.SERVER).await()
            if (fromSensitive.exists()) details.document(into.id).collection("sensitive").document("answers").set(mapOf(
                "values" to valuesOf(fromSensitive) + valuesOf(intoSensitive),
                "agreedOn" to (intoSensitive.getString("agreedOn")?.ifEmpty { null } ?: fromSensitive.getString("agreedOn").orEmpty()),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        }
        // Each role moves across; where [into] is already in it, theirs is kept.
        val batch = db.batch()
        for ((role, person) in from.roles) {
            val path = "${org(orgId)}/roleMembers/${role.id}/people"
            if (into.roles.none { it.first.id == role.id }) batch.set(db.document("$path/${into.id}"), mapOf(
                "name" to name.trim(), "status" to if (person.current) "current" else "former", "member" to (into.member != null),
                "since" to person.since, "until" to person.until, "values" to person.values,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            batch.delete(db.document("$path/${from.id}"))
        }
        // The name chosen, in the groups [into] was already in.
        if (name.trim() != into.name) for ((role, _) in into.roles)
            batch.update(db.document("${org(orgId)}/roleMembers/${role.id}/people/${into.id}"), mapOf("name" to name.trim(),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        // Written once: joining again after a stop finds it there and leaves it.
        val pointer = db.document("${org(orgId)}/joinedPeople/${from.id}")
        if (runCatching { pointer.get(Source.SERVER).await().exists() }.getOrDefault(false).not())
            batch.set(pointer, mapOf("into" to into.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        batch.set(db.collection("${org(orgId)}/auditLog").document(), historyEntry(actor, "member", "person.joined", name.trim(), kotlin.collections.listOf(from.name)))
        batch.commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
