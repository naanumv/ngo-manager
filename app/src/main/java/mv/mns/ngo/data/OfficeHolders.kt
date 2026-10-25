package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * Which members hold a position (organizations/{org}/settings/officeHolders): member id ->
 * position name. Positions belong to People with access, which only access managers may read, so
 * this short list is kept for everyone in the organisation: when choosing who took part in an
 * activity, office holders come first. Kept up to date by access managers' phones whenever People
 * with access or the positions change (see [keepUpToDate]); the member is found by the email
 * their record links (selfLinks).
 */
class OfficeHoldersSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/officeHolders")

    fun watch(orgId: String): Flow<Result<Map<String, String>>> = doc(orgId).watch { snapshot ->
        @Suppress("UNCHECKED_CAST")
        (snapshot.get("holders") as? List<Map<String, Any?>>).orEmpty().mapNotNull { holder ->
            val member = holder["member"] as? String ?: return@mapNotNull null
            member to (holder["position"] as? String).orEmpty()
        }.toMap()
    }

    /**
     * Works the list out from [everyone] and [positions] and saves it only when it differs from
     * [now], so opening People with access costs nothing when nothing changed. Best effort: a
     * failure leaves the earlier list, which only affects the order members are offered in.
     */
    suspend fun keepUpToDate(orgId: String, everyone: List<AccessEntry>, positions: List<Position>, now: Map<String, String>?, actor: Actor) {
        runCatching {
            val holders = everyone.filter { it.active && it.position != null }.mapNotNull { entry ->
                val position = positions.firstOrNull { it.id == entry.position }?.name ?: return@mapNotNull null
                val member = db.document("organizations/$orgId/selfLinks/${entry.email}").get(Source.SERVER).await().getString("member")
                    ?: return@mapNotNull null
                member to position
            }.toMap()
            if (holders != now) {
                doc(orgId).set(mapOf(
                    "holders" to holders.map { (member, position) -> mapOf("member" to member, "position" to position) },
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                )).await()
            }
        }
    }
}
