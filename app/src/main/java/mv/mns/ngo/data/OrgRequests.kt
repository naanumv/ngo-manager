package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.Locale

/**
 * A request to register a new organisation (owner, 2026-11-10), sent by its future owner from the sign-in
 * screen, signed in with Google so the email is proven. [status]: [WAITING], [APPROVED] (then [orgId]) or
 * [DECLINED] (then [reason]); [sentOn]: "2026-11-10".
 */
data class OrgRequest(
    val uid: String,
    val email: String,
    val name: String,
    val registration: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val notes: String = "",
    val status: String = WAITING,
    val reason: String = "",
    val orgId: String = "",
    val sentOn: String = "",
    /** Answers to the platform's own questions on the request form ([PlatformSource.watchRequestForm]), by question. */
    val answers: Map<String, Any> = emptyMap()
) {
    companion object {
        const val WAITING = "waiting"
        const val APPROVED = "approved"
        const val DECLINED = "declined"
    }
}

/** Checks for the request form. Returns a text resource, or null when fine. */
object OrgRequestInput {
    fun nameProblem(name: String): Int? = if (name.isBlank()) R.string.error_org_name_missing else null
    fun ownerNameProblem(name: String): Int? = if (name.isBlank()) R.string.org_request_error_owner_name else null
    fun phoneProblem(phone: String): Int? = if (phone.isBlank()) R.string.org_request_error_phone else null
    fun reasonProblem(reason: String): Int? = if (reason.isBlank()) R.string.org_request_error_reason else null
}

/** The request as the requester sends it (orgRequests/{uid}); the database rules check every part. */
class OrgRequestsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(uid: String) = db.document("orgRequests/$uid")

    /** This person's own request, live (null: none), so the answer shows as soon as it is given. */
    fun watchMine(uid: String): Flow<Result<OrgRequest?>> = doc(uid).watch { d -> if (d.exists()) read(d) else null }

    /** Whether this person has sent a request (read from the server, so a new phone knows too). */
    suspend fun hasMine(uid: String): Boolean = doc(uid).get(com.google.firebase.firestore.Source.SERVER).await().exists()

    /** Sends it (or sends it again after a decline). */
    suspend fun send(uid: String, email: String, request: OrgRequest): ActionResult = try {
        doc(uid).set(mapOf(
            "email" to email.trim().lowercase(Locale.ROOT),
            "name" to request.name.trim(),
            "registration" to request.registration.trim(),
            "ownerName" to request.ownerName.trim(),
            "phone" to request.phone.trim(),
            "notes" to request.notes.trim(),
            "answers" to request.answers,
            "status" to OrgRequest.WAITING,
            "sentAt" to FieldValue.serverTimestamp()
        )).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Requests waiting for an answer, oldest first (platform admins only). */
    fun watchWaiting(): Flow<Result<List<OrgRequest>>> =
        db.collection("orgRequests").whereEqualTo("status", OrgRequest.WAITING).watch { s ->
            s.documents.map { read(it) }.sortedBy { it.sentOn }
        }

    companion object {
        fun read(d: DocumentSnapshot) = OrgRequest(
            uid = d.id,
            email = d.getString("email").orEmpty(),
            name = d.getString("name").orEmpty(),
            registration = d.getString("registration").orEmpty(),
            ownerName = d.getString("ownerName").orEmpty(),
            phone = d.getString("phone").orEmpty(),
            notes = d.getString("notes").orEmpty(),
            status = d.getString("status") ?: OrgRequest.WAITING,
            reason = d.getString("reason").orEmpty(),
            orgId = d.getString("orgId").orEmpty(),
            sentOn = (d.get("sentAt") as? Timestamp)?.toDate()?.let { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(it) }.orEmpty(),
            answers = (d.get("answers") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> v?.let { key to it } } }.toMap()
        )
    }
}
