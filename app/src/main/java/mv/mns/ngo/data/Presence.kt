package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * Whether someone has the app open on their screen now, and when they last had (owner, 2026-12-06: "online status
 * should follow if the app is opened, not in the background, like WhatsApp and Telegram"), so those who look after
 * access see who follows the app. [at]: when it was last said, in milliseconds.
 */
data class Presence(val online: Boolean, val at: Long) {
    /**
     * Open now: it said so, and was heard from lately. The app says so again every [BEAT] while open; a phone switched
     * off or out of internet says nothing more, so after [FRESH] it counts as last seen then.
     */
    fun onlineAt(now: Long): Boolean = online && now - at <= FRESH

    companion object {
        const val BEAT = 2 * 60_000L
        const val FRESH = 5 * 60_000L
    }
}

/**
 * Kept as organizations/{org}/presence/{email}: each person writes only their own; those who see People with access
 * read everyone's. Apart from the access list itself, so saying "open" never touches anyone's access.
 */
class PresenceSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun all(orgId: String) = db.collection("organizations/$orgId/presence")

    /** [email] has the app open ([online]) or has just left it; never fails loudly (it is only a courtesy). */
    suspend fun say(orgId: String, email: String, online: Boolean) {
        runCatching { all(orgId).document(email).set(mapOf("online" to online, "at" to FieldValue.serverTimestamp())).await() }
    }

    /** Everyone's, by email, live. */
    fun watchAll(orgId: String): Flow<Result<Map<String, Presence>>> = all(orgId).watch { s ->
        s.documents.associate { d -> d.id to Presence(d.getBoolean("online") == true, d.getTimestamp("at")?.toDate()?.time ?: 0L) }
    }
}
