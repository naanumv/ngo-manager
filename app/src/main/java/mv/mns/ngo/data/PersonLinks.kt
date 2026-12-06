package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * Which person in People each email belongs to (organizations/{org}/personLinks/{email}: person, name), as selfLinks
 * does for members (owner, 2026-12-07: a student's own details and name filled into a notice response). Kept by the
 * owner's app from People's email answers ([PersonEmails.peopleLinks]); each person reads only their own.
 */
class PersonLinksSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun links(orgId: String) = db.collection("organizations/$orgId/personLinks")

    /** The person in People linked to [email] (id to name), or null, live. */
    fun watchMine(orgId: String, email: String): Flow<Result<Pair<String, String>?>> = links(orgId).document(email).watch { d ->
        d.getString("person")?.let { it to d.getString("name").orEmpty() }
    }

    /** Every link (the owner's), live. */
    fun watchAll(orgId: String): Flow<Result<Map<String, Pair<String, String>>>> = links(orgId).watch { s ->
        s.documents.mapNotNull { d -> d.getString("person")?.let { d.id to (it to d.getString("name").orEmpty()) } }.toMap()
    }

    /** Makes the links [wanted], from [now]: new or changed ones written, those no longer wanted taken away. */
    suspend fun keep(orgId: String, wanted: Map<String, Pair<String, String>>, now: Map<String, Pair<String, String>>, actor: Actor) {
        val changed = wanted.filter { (email, link) -> now[email] != link }
        val gone = now.keys - wanted.keys
        if (changed.isEmpty() && gone.isEmpty()) return
        runCatching {
            (changed.map { it.key to it.value } + gone.map { it to null }).chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (email, link) ->
                    if (link == null) batch.delete(links(orgId).document(email))
                    else batch.set(links(orgId).document(email), mapOf("person" to link.first, "name" to link.second,
                        "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                }
                batch.commit().await()
            }
        }
    }
}
