package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput
import java.util.Locale

/** An organisation as the platform admin sees it: name and status, never its members or records. */
data class RegisteredOrganisation(
    val id: String,
    val name: String,
    val active: Boolean,
    val firstOwner: String?,
    /** The features it has (see [Feature]); null: every feature. */
    val features: List<String>? = null,
    /** Features it asked for and does not have yet. */
    val askedFor: List<String> = emptyList()
)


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

    /** Every registered organisation, live. */
    fun watchOrganisations(): Flow<Result<List<RegisteredOrganisation>>> = db.collection("organizations").watch { snapshot ->
        snapshot.documents
            .map {
                RegisteredOrganisation(
                    id = it.id,
                    name = it.getString("name").orEmpty(),
                    active = it.getString("status") == "active",
                    firstOwner = it.getString("firstOwner"),
                    features = (it.get("features") as? List<*>)?.filterIsInstance<String>(),
                    askedFor = (it.get("askedFor") as? List<*>).orEmpty().filterIsInstance<String>()
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /** Registers the organisation, its public name and its first owner together: all or nothing. */
    suspend fun register(name: String, ownerEmail: String, actor: Actor): ActionResult = attempt(actor) {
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
            .set(org.collection("auditLog").document(), historyEntry(actor, "platform", "organisation.registered", owner))
            .commit().await()
    }

    suspend fun setPaused(orgId: String, paused: Boolean, actor: Actor): ActionResult = attempt(actor) {
        val org = db.document("organizations/$orgId")
        db.batch()
            .update(org, mapOf(
                "status" to if (paused) "paused" else "active",
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(org.collection("auditLog").document(),
                historyEntry(actor, "platform", if (paused) "organisation.paused" else "organisation.resumed", null))
            .commit().await()
    }

    /**
     * Gives the organisation exactly [features] (taking away the others), clears what it asked for
     * that it now has, and says so in the organisation's own history.
     */
    suspend fun setFeatures(org: RegisteredOrganisation, features: List<String>, actor: Actor): ActionResult = attempt(actor) {
        val doc = db.document("organizations/${org.id}")
        db.batch()
            .update(doc, mapOf(
                "features" to features,
                "askedFor" to org.askedFor.filter { it !in features },
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(doc.collection("auditLog").document(), historyEntry(actor, "platform", "organisation.features", null, features))
            .commit().await()
    }

    private suspend fun attempt(actor: Actor, write: suspend () -> Unit): ActionResult {
        return try {
            // Offline, Firestore would quietly queue a write and finish it later. A platform change
            // must happen now or clearly not at all, so first ask the server for the admin's own
            // entry. This also stops at once if the person was removed from the platform admins.
            if (!db.document("platformAdmins/${actor.email}").get(Source.SERVER).await().exists()) {
                return ActionResult.Problem(R.string.error_not_allowed)
            }
            write()
            ActionResult.Done
        } catch (error: Exception) {
            ActionResult.Problem(messageForDatabaseError(error))
        }
    }
}
