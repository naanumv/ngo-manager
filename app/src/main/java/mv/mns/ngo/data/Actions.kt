package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import mv.mns.ngo.R

/** The outcome of a change: done, or a text resource explaining the problem in plain words. */
sealed interface ActionResult {
    data object Done : ActionResult
    /**
     * [args] fill in names or values the message mentions, such as the member who already has an ID.
     * [field]: the form field the problem is about, so the screen can show it there.
     */
    data class Problem(val message: Int, val args: List<String> = emptyList(), val field: String? = null) : ActionResult
}

/** Who is acting, so every change records it. [email] is in lower case. */
data class Actor(val uid: String, val email: String)

/** Plain words for the database's errors. */
fun messageForDatabaseError(error: Throwable): Int = when ((error as? FirebaseFirestoreException)?.code) {
    FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.error_no_internet
    // Refused: also who can change that, so nobody is left at a dead end (reviewer, 2026-12-21: "denied states").
    FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_not_allowed_ask
    else -> R.string.error_something_went_wrong
}

/**
 * An entry for an organisation's history (auditLog). [role] says in which capacity it was done
 * ("platform" or "member"), so the organisation can tell the platform's actions from its own.
 */
fun historyEntry(actor: Actor, role: String, action: String, about: String?, details: List<String> = emptyList()): Map<String, Any> = buildMap {
    put("by", actor.uid)
    put("byEmail", actor.email)
    put("as", role)
    put("action", action)
    if (about != null) put("about", about)
    // What exactly changed (for example the answers changed in a member's record), see HistoryEntry.
    if (details.isNotEmpty()) put("details", details)
    put("at", FieldValue.serverTimestamp())
}
