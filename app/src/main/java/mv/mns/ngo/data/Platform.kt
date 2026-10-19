package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput
import java.util.Locale

/** An organisation as the platform admin sees it: name and status, never its members or records. */
data class RegisteredOrganisation(val id: String, val name: String, val active: Boolean, val firstOwner: String?)

/** The outcome of a platform action: done, or a text resource explaining the problem. */
sealed interface PlatformResult {
    data object Done : PlatformResult
    data class Problem(val message: Int) : PlatformResult
}

/** Who is acting, so every change records it. */
data class Actor(val uid: String, val email: String)

/** Checks for the "register an organisation" form. Returns a text resource, or null when fine. */
object RegisterInput {
    fun nameProblem(name: String, existing: List<RegisteredOrganisation>): Int? = when {
        name.isBlank() -> R.string.error_org_name_missing
        existing.any { it.name.trim().equals(name.trim(), ignoreCase = true) } -> R.string.error_org_name_taken
        else -> null
    }

    fun ownerProblem(email: String): Int? = SignInInput.emailProblem(email)

    /** Account entries are keyed by lower-case email (the database rules insist on it). */
    fun cleanOwner(email: String): String = SignInInput.cleanEmail(email).lowercase(Locale.ROOT)
}

/**
 * The platform admin's work: register organisations, invite their first owner, pause or resume
 * them. The database rules allow exactly this and nothing more (no access to any organisation's
 * members or records). Every action is also written to that organisation's own history, so the
 * organisation can see what the platform did.
 */
class PlatformSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    suspend fun organisations(): Result<List<RegisteredOrganisation>> = runCatching {
        db.collection("organizations").get(Source.SERVER).await().documents
            .map {
                RegisteredOrganisation(
                    id = it.id,
                    name = it.getString("name").orEmpty(),
                    active = it.getString("status") == "active",
                    firstOwner = it.getString("firstOwner")
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /** Registers the organisation, its public name and its first owner together: all or nothing. */
    suspend fun register(name: String, ownerEmail: String, actor: Actor): PlatformResult = attempt(actor) {
        val owner = RegisterInput.cleanOwner(ownerEmail)
        val org = db.collection("organizations").document()
        db.batch()
            .set(org, mapOf(
                "name" to name.trim(),
                "status" to "active",
                "modules" to emptyList<String>(),
                "firstOwner" to owner,
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(db.document("directory/${org.id}"), mapOf("name" to name.trim()))
            .set(org.collection("accounts").document(owner), mapOf(
                "email" to owner,
                "active" to true,
                "owner" to true,
                "permissions" to emptyList<String>(),
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(org.collection("auditLog").document(), history(actor, "organisation.registered", owner))
            .commit().await()
    }

    suspend fun setPaused(orgId: String, paused: Boolean, actor: Actor): PlatformResult = attempt(actor) {
        val org = db.document("organizations/$orgId")
        db.batch()
            .update(org, mapOf(
                "status" to if (paused) "paused" else "active",
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(org.collection("auditLog").document(),
                history(actor, if (paused) "organisation.paused" else "organisation.resumed", null))
            .commit().await()
    }

    private fun history(actor: Actor, action: String, about: String?) = buildMap<String, Any> {
        put("by", actor.uid)
        put("byEmail", actor.email)
        put("as", "platform")
        put("action", action)
        if (about != null) put("about", about)
        put("at", FieldValue.serverTimestamp())
    }

    private suspend fun attempt(actor: Actor, write: suspend () -> Unit): PlatformResult {
        return try {
            // Offline, Firestore would quietly queue a write and finish it later. A platform change
            // must happen now or clearly not at all, so first ask the server for the admin's own
            // entry. This also stops at once if the person was removed from the platform admins.
            if (!db.document("platformAdmins/${actor.email}").get(Source.SERVER).await().exists()) {
                return PlatformResult.Problem(R.string.error_not_allowed)
            }
            write()
            PlatformResult.Done
        } catch (error: Exception) {
            PlatformResult.Problem(messageFor(error))
        }
    }

    companion object {
        fun messageFor(error: Throwable): Int = when ((error as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.error_no_internet
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.error_not_allowed
            else -> R.string.error_something_went_wrong
        }
    }
}
