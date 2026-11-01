package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * A member's own suggestion to change their details. Nothing changes until someone with
 * people.edit approves it. [changes]: field id -> new answer ("@name" for the full name; an empty
 * text clears an answer). [status]: WAITING, APPROVED or REJECTED.
 */
data class ChangeRequest(
    val id: String,
    val member: String,
    val memberName: String,
    val email: String,
    val changes: Map<String, Any>,
    val status: String,
    val at: Date?,
    val decidedBy: String? = null
) {
    companion object {
        const val WAITING = "waiting"
        const val APPROVED = "approved"
        const val REJECTED = "rejected"
        const val NAME = "@name"
    }
}

/**
 * Members looking after their own details. A member's record is linked to the email they sign in
 * with through organizations/{org}/selfLinks/{email}, which is kept by [PeopleSource.save] from the
 * record's email answers; the database rules let a person read only the record linked to them, and
 * suggest changes only to it.
 */
class SelfServiceSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun requests(orgId: String) = db.collection("organizations/$orgId/changeRequests")

    /** The member record linked to [email] in this organisation (null if none), live. */
    fun watchMyMember(orgId: String, email: String): Flow<Result<String?>> =
        db.document("organizations/$orgId/selfLinks/$email").watch { it.getString("member") }

    /** One's own record, live: name, whether active, and every answer. */
    fun watchMyRecord(orgId: String, memberId: String): Flow<Result<Pair<Person, Map<String, Any>>>> = combine(
        db.document("organizations/$orgId/people/$memberId").watch { it },
        db.document("organizations/$orgId/people/$memberId/private/details").watch { it }
    ) { listPart, privatePart ->
        runCatching {
            val doc = listPart.getOrThrow()
            @Suppress("UNCHECKED_CAST")
            val listValues = (doc.get("values") as? Map<String, Any>).orEmpty()
            @Suppress("UNCHECKED_CAST")
            val privateValues = (privatePart.getOrThrow().get("values") as? Map<String, Any>).orEmpty()
            Person(memberId, doc.getString("name").orEmpty(), doc.getString("status") != "archived", listValues) to (listValues + privateValues)
        }
    }

    /** Sends a suggestion for approval. */
    suspend fun suggest(orgId: String, memberId: String, memberName: String, changes: Map<String, Any>, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val ref = requests(orgId).document()
        ref.set(mapOf(
            "member" to memberId, "memberName" to memberName, "email" to actor.email,
            "changes" to changes, "status" to ChangeRequest.WAITING,
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
        )).await()
        Push.tell(orgId, Push.CHANGE, ref.id)
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** One's own suggestions still waiting, live. */
    fun watchMine(orgId: String, email: String): Flow<Result<List<ChangeRequest>>> =
        requests(orgId).whereEqualTo("email", email).whereEqualTo("status", ChangeRequest.WAITING).watch { snapshot ->
            snapshot.documents.map { requestOf(it) }
        }

    /** One's own suggestions decided (approved or rejected), newest first, live. */
    fun watchDecided(orgId: String, email: String): Flow<Result<List<ChangeRequest>>> =
        requests(orgId).whereEqualTo("email", email).whereIn("status", listOf(ChangeRequest.APPROVED, ChangeRequest.REJECTED)).watch { snapshot ->
            snapshot.documents.map { requestOf(it) }.sortedByDescending { it.at }
        }

    /** Every suggestion waiting for approval (people.edit), oldest first, live. */
    fun watchWaiting(orgId: String): Flow<Result<List<ChangeRequest>>> =
        requests(orgId).whereEqualTo("status", ChangeRequest.WAITING).watch { snapshot ->
            snapshot.documents.map { requestOf(it) }.sortedBy { it.at }
        }

    /**
     * Approves (the change is saved through [PeopleSource.save], so unique answers and histories
     * work as for any change, and the member's history says who asked) or rejects a suggestion.
     */
    suspend fun decide(
        orgId: String,
        request: ChangeRequest,
        approve: Boolean,
        people: PeopleSource,
        form: MemberForm,
        person: Person,
        before: Map<String, Any>,
        everyone: List<Person>,
        actor: Actor
    ): ActionResult {
        if (approve) {
            val name = (request.changes[ChangeRequest.NAME] as? String)?.takeIf { it.isNotBlank() } ?: person.name
            val answers: Map<String, Any?> = before + request.changes.filterKeys { it != ChangeRequest.NAME }
            val saved = people.save(orgId, form, person, before, name, person.current, answers, everyone, actor, person.leftReason,
                requestedBy = request.email)
            if (saved !is ActionResult.Done) return saved
        }
        return try {
            requests(orgId).document(request.id).update(mapOf(
                "status" to if (approve) ChangeRequest.APPROVED else ChangeRequest.REJECTED,
                "decidedBy" to actor.email, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            )).await()
            if (!approve) {
                db.collection("organizations/$orgId/auditLog").document()
                    .set(historyEntry(actor, "member", "member.request_rejected", person.name, listOf("@request:${request.email}"))).await()
            }
            Push.tell(orgId, Push.CHANGE, request.id)
            ActionResult.Done
        } catch (error: Exception) {
            ActionResult.Problem(messageForDatabaseError(error))
        }
    }

    private fun requestOf(doc: com.google.firebase.firestore.DocumentSnapshot): ChangeRequest {
        @Suppress("UNCHECKED_CAST")
        return ChangeRequest(
            id = doc.id,
            member = doc.getString("member").orEmpty(),
            memberName = doc.getString("memberName").orEmpty(),
            email = doc.getString("email").orEmpty(),
            changes = (doc.get("changes") as? Map<String, Any>).orEmpty(),
            status = doc.getString("status").orEmpty(),
            at = (doc.get("updatedAt") as? Timestamp)?.toDate(),
            decidedBy = doc.getString("decidedBy")
        )
    }
}

/** What a member's suggestion changes, compared with their record: field id -> new answer. */
object SelfChanges {
    fun between(form: MemberForm, beforeName: String, name: String, before: Map<String, Any>, after: Map<String, Any?>): Map<String, Any> = buildMap {
        if (name.trim().isNotEmpty() && name.trim() != beforeName) put(ChangeRequest.NAME, name.trim())
        form.inUse.filter { form.shows(it, after) }.forEach { field ->
            val new = FieldInput.stored(field, after[field.id])
            if (FormField.answerText(new) != FormField.answerText(before[field.id])) put(field.id, new ?: "")
        }
    }
}
