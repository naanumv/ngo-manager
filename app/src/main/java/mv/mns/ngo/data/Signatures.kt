package mv.mns.ngo.data

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * A person's signature (owner, 2026-12-20): added by themselves from My profile, drawn or a picture, and approved by
 * one who manages access (who gives positions) or runs the organisation, before any document carries it. A document
 * made with it keeps the signature as it was then ([SignaturesSource.keep], a version that never changes), as issued
 * documents keep their look.
 */
data class PersonSignature(val email: String, val image: ByteArray, val approved: Boolean, val approvedBy: String = "", val name: String = "") {
    override fun equals(other: Any?): Boolean = other is PersonSignature && email == other.email && image.contentEquals(other.image) &&
        approved == other.approved && approvedBy == other.approvedBy && name == other.name
    override fun hashCode(): Int = listOf(email, image.contentHashCode(), approved, approvedBy, name).hashCode()

    companion object {
        /** The biggest signature picture kept (the app makes it a small PNG); the database rules take no more. */
        const val LIMIT = 61_440
    }
}

/**
 * Who signs a document and how: their name, their position (and the committee it is in, when the work comes through
 * one: "Treasurer, Education committee"), and their signature kept as a version ([version], "" none).
 */
data class Signer(val name: String, val position: String, val version: String = "")

class SignaturesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(orgId: String, email: String) = db.document("organizations/$orgId/signatures/$email")
    private fun all(orgId: String) = db.collection("organizations/$orgId/signatures")
    private fun versions(orgId: String) = db.collection("organizations/$orgId/signatureVersions")

    fun watchMine(orgId: String, email: String): Flow<Result<PersonSignature?>> = doc(orgId, email).watch { d -> if (d.exists()) read(email, d.data.orEmpty()) else null }

    /** Every signature (for those who approve them: waiting ones first), or only the approved ones, which every member may read. */
    fun watchAll(orgId: String, approvedOnly: Boolean): Flow<Result<List<PersonSignature>>> =
        (if (approvedOnly) all(orgId).whereEqualTo("approved", true) else all(orgId)).watch { s ->
            s.documents.map { read(it.id, it.data.orEmpty()) }.sortedWith(compareBy({ it.approved }, { it.name.lowercase() }))
        }

    /** One's own signature, new or changed: it waits for approval again. */
    suspend fun save(orgId: String, email: String, name: String, image: ByteArray, actor: Actor): ActionResult = attempt {
        doc(orgId, email).set(mapOf("image" to Blob.fromBytes(image), "approved" to false, "approvedBy" to "", "name" to name.trim().take(200),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        Push.tell(orgId, Push.SIGNATURE, email)
    }

    suspend fun approve(orgId: String, email: String, byName: String, actor: Actor): ActionResult = attempt {
        doc(orgId, email).update(mapOf("approved" to true, "approvedBy" to byName.trim().take(200),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        Push.tell(orgId, Push.SIGNATURE, email)
    }

    /** Taken off by its owner, or by one who approves (a signature not theirs, or no longer right). */
    suspend fun remove(orgId: String, email: String): ActionResult = attempt { doc(orgId, email).delete().await() }

    /**
     * The approved signature of [email] as it is now, kept as a version for a document being made (its id from its
     * picture, so one picture is kept once). "" when there is none or it cannot be kept: the document is then made
     * without it, never stopped.
     */
    suspend fun keep(orgId: String, email: String, actor: Actor): String = runCatching {
        val now = doc(orgId, email).get().await()
        val image = now.getBlob("image")?.toBytes()
        if (now.getBoolean("approved") != true || image == null) return@runCatching ""
        val id = idOf(email, image)
        val ref = versions(orgId).document(id)
        if (!ref.get().await().exists()) ref.set(mapOf("email" to email, "image" to Blob.fromBytes(image),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        id
    }.getOrDefault("")

    /** A kept version's picture; null when it cannot be read (the document then shows the name and position only). */
    suspend fun version(orgId: String, id: String): ByteArray? = if (id.isEmpty()) null else runCatching {
        versions(orgId).document(id).get().await().getBlob("image")?.toBytes()
    }.getOrNull()

    private suspend fun attempt(block: suspend () -> Unit): ActionResult = try {
        block(); ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun read(email: String, d: Map<String, Any?>): PersonSignature = PersonSignature(email, (d["image"] as? Blob)?.toBytes() ?: ByteArray(0),
            d["approved"] == true, d["approvedBy"] as? String ?: "", d["name"] as? String ?: "")

        /** A version's id from whose and what it is: the same signature always has the same id. */
        fun idOf(email: String, image: ByteArray): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            digest.update(email.toByteArray()); digest.update(0); digest.update(image)
            return "s" + digest.digest().joinToString("") { "%02x".format(it) }.take(24)
        }
    }
}
