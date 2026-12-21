package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Locale

/**
 * Who may sign in at all, asked before signing in (owner, 2026-10-26: an account no organisation
 * added is refused at once, as other apps do, instead of being signed in and then out).
 *
 * signIn/{key} says whether an organisation added an email ([ADDED]) and whether it is a platform
 * admin. The key is a fingerprint of the email; the list is never read as a list (the rules forbid
 * listing), and each entry only by the person signed in with that email, confirmed (auditor,
 * 2026-12-18: belonging to an organisation, a society of blind people's, say, can be private, and
 * while one organisation uses the platform even "may sign in" says it). So the check is made just
 * after signing in, and an account no organisation added is signed out at once (see Auth). Which
 * organisation added an email is kept apart, in signInBy/{key}, read by nobody. Entries from before
 * (listing organisations, [OLD_LIST], or by whom) are not readable once the new rules are installed,
 * and are rewritten when access is next given. Access managers write it when they give access; the
 * platform admin when registering an organisation or adding a platform admin. Entries made before this list existed are added by each organisation's access
 * managers' phones ([sync]); refusing starts only when the platform admin turns it on
 * (platform/signIn), after every organisation's list is ready, so nobody already using the app
 * is ever refused.
 */
class SignInList(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    /**
     * Whether [email], the person signed in now, may stay signed in: false only when refusing is on
     * and no organisation added it and it is not a platform admin. When the answer cannot be had (no
     * internet, an email not yet confirmed, an entry from before 2026-12-18), true: the checks after
     * signing in still apply, and nothing opens without an organisation's access.
     */
    suspend fun allowed(email: String): Boolean = runCatching {
        val refusing = db.document(SWITCH).get(Source.SERVER).await().getBoolean("refuseUnregistered") == true
        if (!refusing) return@runCatching true
        val entry = db.document("signIn/${key(email)}").get(Source.SERVER).await()
        entry.getBoolean(ADDED) == true || (entry.get(OLD_LIST) as? List<*>).orEmpty().isNotEmpty() || entry.getBoolean("platform") == true
    }.getOrDefault(true)

    /** Whether refusing is on, live (for the platform admin's switch). */
    fun watchRefusing(): kotlinx.coroutines.flow.Flow<Result<Boolean>> = db.document(SWITCH).watch { it.getBoolean("refuseUnregistered") == true }

    /**
     * Makes sure every email in [emails] says organisation [orgId] added it (in groups of 400, the
     * database's limit being 500 writes at once), then marks the organisation's list ready.
     */
    suspend fun sync(orgId: String, emails: List<String>) {
        emails.distinct().chunked(400).forEach { group ->
            val batch = db.batch()
            group.forEach { add(batch, orgId, it) }
            batch.commit().await()
        }
        db.document("organizations/$orgId").update("signInListReady", true).await()
    }

    /** Turns refusing on or off; only platform admins may. */
    suspend fun setRefusing(on: Boolean) {
        db.document(SWITCH).set(mapOf("refuseUnregistered" to on)).await()
    }

    companion object {
        private const val SWITCH = "platform/signIn"
        private const val ADDED = "added"
        /** Which organisations added an email, as entries said before 2026-12-18; cleared whenever one is written. */
        private const val OLD_LIST = "orgs"
        /** Which organisation last wrote an entry, as entries said before (now kept apart, in signInBy). */
        private const val OLD_BY = "by"

        /** The email's fingerprint: SHA-256 of the email in lower case, as hex. */
        fun key(email: String): String = MessageDigest.getInstance("SHA-256")
            .digest(email.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        /** Adds to [batch]: organisation [orgId] added [email]. */
        fun add(batch: WriteBatch, orgId: String, email: String, db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
            writes(orgId, email, db).forEach { (doc, data, merge) -> if (merge) batch.set(doc, data, SetOptions.merge()) else batch.set(doc, data) }
        }

        /** What letting [email] sign in writes: each document, its fields, and whether merged into what is there. */
        fun writes(orgId: String, email: String, db: FirebaseFirestore = FirebaseFirestore.getInstance()) = listOf(
            Triple(db.document("signIn/${key(email)}"), mapOf(ADDED to true, OLD_LIST to FieldValue.delete(), OLD_BY to FieldValue.delete()), true),
            Triple(db.document("signInBy/${key(email)}"), mapOf("by" to orgId, "at" to FieldValue.serverTimestamp()), false))

        /** Adds to [batch]: [email] is (or is no longer) a platform admin. */
        fun platform(batch: WriteBatch, email: String, on: Boolean, db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
            batch.set(db.document("signIn/${key(email)}"), mapOf("platform" to on, OLD_LIST to FieldValue.delete(), OLD_BY to FieldValue.delete()), SetOptions.merge())
        }
    }
}
