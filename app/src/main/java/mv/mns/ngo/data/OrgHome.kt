package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * The organisation's Home for everyone (owner, 2026-12-28): one order of its tools, most important first, and how many
 * Home shows. Each person sees only the tools they may use, in this order, the first [shown] of them; the rest are in
 * Tools. Someone who arranges their own Home keeps their own (Settings, Arrange Home).
 */
data class OrgHome(val order: List<String> = emptyList(), val shown: Int = DEFAULT_SHOWN,
                   /**
                    * When it was last saved (milliseconds; 0 never): each person's Home follows it once after that,
                    * whatever they arranged before (owner, 2026-12-30), and they can arrange their own again.
                    */
                   val savedAt: Long = 0) {
    companion object {
        const val DEFAULT_SHOWN = 6
        /** How many Home may show: a few, more, or every tool one may use ([ALL]). */
        val CHOICES = listOf(4, 6, 8)
        const val ALL = 0
    }
}

class OrgHomeSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/home")

    fun watch(orgId: String): Flow<Result<OrgHome>> = doc(orgId).watch { s ->
        OrgHome((s.get("order") as? List<*>).orEmpty().filterIsInstance<String>(), (s.get("shown") as? Number)?.toInt() ?: OrgHome.DEFAULT_SHOWN,
            s.getTimestamp("updatedAt", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0)
    }

    /** Saved by those who run the organisation, with its history. */
    suspend fun save(orgId: String, home: OrgHome, actor: Actor): ActionResult = try {
        db.batch().apply {
            set(doc(orgId), mapOf("order" to home.order, "shown" to home.shown, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "organisation", "home.default", ""))
        }.commit().await()
        ActionResult.Done
    } catch (e: Exception) {
        ActionResult.Problem(messageForDatabaseError(e))
    }
}
