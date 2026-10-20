package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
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
    val listValues: Map<String, Any> = emptyMap()
)

/** One step in a member's membership history. [change] is "joined", "left", "rejoined" or "changed". */
data class MembershipEvent(val change: String, val at: Date?, val byEmail: String)

/** Everything recorded about one member that the reader may see. */
data class PersonDetails(val values: Map<String, Any>, val history: List<MembershipEvent>)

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

    suspend fun form(orgId: String): Result<MemberForm> = runCatching {
        val doc = formDoc(orgId).get(Source.SERVER).await()
        if (!doc.exists()) MemberForm.starter else readForm(doc)
    }

    suspend fun list(orgId: String): Result<List<Person>> = runCatching {
        people(orgId).get(Source.SERVER).await().documents.map { doc ->
            Person(
                id = doc.id,
                name = doc.getString("name").orEmpty(),
                current = doc.getString("status") != "archived",
                listValues = valuesOf(doc)
            )
        }
    }

    /** The private part of one member, for readers allowed to see member details. */
    suspend fun details(orgId: String, person: Person): Result<PersonDetails> = runCatching {
        val doc = privatePart(orgId, person.id).get(Source.SERVER).await()
        @Suppress("UNCHECKED_CAST")
        val history = (doc.get("history") as? List<Map<String, Any?>>).orEmpty().map {
            MembershipEvent(it["change"] as? String ?: "changed", (it["at"] as? Timestamp)?.toDate(), it["by"] as? String ?: "")
        }.sortedByDescending { it.at }
        PersonDetails(values = person.listValues + valuesOf(doc), history = history)
    }

    /**
     * Adds a member ([before] null) or changes one. Answers go to the list part or the private
     * part by the form's choice; the membership history and the activity history are updated.
     */
    suspend fun save(
        orgId: String,
        form: MemberForm,
        before: Person?,
        name: String,
        current: Boolean,
        answers: Map<String, Any?>,
        actor: Actor
    ): ActionResult = attempt(orgId, actor) {
        val ref = if (before == null) people(orgId).document() else people(orgId).document(before.id)
        val stored = form.inUse.associate { it.id to FieldInput.stored(it, answers[it.id]) }
            .filterValues { it != null }.mapValues { it.value!! }
        val listIds = form.listFields.map { it.id }.toSet()
        val change = when {
            before == null -> "joined"
            before.current && !current -> "left"
            !before.current && current -> "rejoined"
            else -> "changed"
        }
        db.batch()
            .set(ref, mapOf(
                "name" to name.trim(),
                "status" to if (current) "active" else "archived",
                "values" to stored.filterKeys { it in listIds },
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(privatePart(orgId, ref.id), mapOf(
                "values" to stored.filterKeys { it !in listIds },
                "history" to FieldValue.arrayUnion(mapOf("change" to change, "at" to Timestamp.now(), "by" to actor.email)),
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ), SetOptions.mergeFields("values", "history", "updatedBy", "updatedAt"))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "member.$change", name.trim()))
            .commit().await()
    }

    /**
     * Saves the form. When a field starts or stops showing in the list, its answers are moved
     * between every member's list part and private part, so the database rules protect them.
     */
    suspend fun saveForm(orgId: String, before: MemberForm, after: MemberForm, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            val toList = after.fields.filter { it.inList && before.field(it.id)?.inList == false }.map { it.id }
            val toPrivate = after.fields.filter { !it.inList && before.field(it.id)?.inList == true }.map { it.id }
            if (toList.isNotEmpty() || toPrivate.isNotEmpty()) moveAnswers(orgId, toList, toPrivate, actor)
            db.batch()
                .set(formDoc(orgId), mapOf(
                    "fields" to after.fields.map { field ->
                        mapOf(
                            "id" to field.id, "label" to field.label, "type" to field.type.id,
                            "required" to field.required, "inList" to field.inList,
                            "choices" to field.choices, "retired" to field.retired
                        )
                    },
                    "sortBy" to after.sortBy,
                    "updatedBy" to actor.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                .set(db.collection("organizations/$orgId/auditLog").document(),
                    historyEntry(actor, "member", "form.changed", null))
                .commit().await()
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

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun readForm(doc: DocumentSnapshot): MemberForm {
        @Suppress("UNCHECKED_CAST")
        val fields = (doc.get("fields") as? List<Map<String, Any?>>).orEmpty().map {
            FormField(
                id = it["id"] as? String ?: FormField.newId(),
                label = it["label"] as? String ?: "",
                type = FieldType.byId(it["type"] as? String),
                required = it["required"] == true,
                inList = it["inList"] == true,
                choices = (it["choices"] as? List<*>).orEmpty().filterIsInstance<String>(),
                retired = it["retired"] == true
            )
        }
        return MemberForm(fields, doc.getString("sortBy") ?: MemberForm.SORT_BY_NAME)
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
