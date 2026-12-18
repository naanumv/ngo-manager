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
    val askedFor: List<String> = emptyList(),
    /** Whether its access managers' phones have added everyone with access to the sign-in list. */
    val signInReady: Boolean = false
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
 * them, give them features, and add or remove other platform admins. The database rules allow
 * exactly this and nothing more (no access to any organisation's members or records). Every action
 * is written to the platform history (platformLog), and an action on an organisation also to that
 * organisation's own history, so it can see what the platform did.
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
                    signInReady = it.getBoolean("signInListReady") == true,
                    askedFor = (it.get("askedFor") as? List<*>).orEmpty().filterIsInstance<String>()
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /**
     * Registers the organisation, its public name and its first owner together: all or nothing. From a [request]
     * (owner, 2026-11-10), the request is approved in the same step, so it never says approved without the
     * organisation, nor the other way round.
     */
    suspend fun register(name: String, ownerEmail: String, actor: Actor, request: OrgRequest? = null): ActionResult = attempt(actor) {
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
            .also { SignInList.add(it, org.id, owner, db) }
            .set(log(), historyEntry(actor, "platform", "organisation.registered", name.trim(), listOf(owner)))
            .also { batch ->
                if (request != null) batch.update(db.document("orgRequests/${request.uid}"), mapOf(
                    "status" to OrgRequest.APPROVED, "orgId" to org.id,
                    "decidedBy" to actor.uid, "decidedAt" to FieldValue.serverTimestamp()))
            }
            .commit().await()
    }

    /** Declines a request to register, saying why (the requester reads it and may send it again). */
    suspend fun decline(request: OrgRequest, reason: String, actor: Actor): ActionResult = attempt(actor) {
        db.batch()
            .update(db.document("orgRequests/${request.uid}"), mapOf(
                "status" to OrgRequest.DECLINED, "reason" to reason.trim(),
                "decidedBy" to actor.uid, "decidedAt" to FieldValue.serverTimestamp()))
            .set(log(), historyEntry(actor, "platform", "organisation.request.declined", request.name, listOf(request.email, reason.trim())))
            .commit().await()
    }

    suspend fun setPaused(organisation: RegisteredOrganisation, paused: Boolean, actor: Actor): ActionResult = attempt(actor) {
        val org = db.document("organizations/${organisation.id}")
        val action = if (paused) "organisation.paused" else "organisation.resumed"
        db.batch()
            .update(org, mapOf(
                "status" to if (paused) "paused" else "active",
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(org.collection("auditLog").document(), historyEntry(actor, "platform", action, null))
            .set(log(), historyEntry(actor, "platform", action, organisation.name))
            .commit().await()
    }

    /**
     * Gives the organisation exactly [features] (taking away the others), clears what it asked for
     * that it now has, and says so in the organisation's own history.
     */
    /**
     * Turns one feature on or off for [org], at once (owner, 2026-12-18: platform screens live too): only that feature
     * changes, so two platform admins choosing together never undo each other. One that never had its features chosen
     * gets the whole list once (Feature.given).
     */
    suspend fun setFeature(org: RegisteredOrganisation, feature: String, on: Boolean, actor: Actor): ActionResult = attempt(actor) {
        val doc = db.document("organizations/${org.id}")
        val now = Feature.given(org.features).let { if (on) it + feature else it - feature }.distinct()
        db.batch()
            .update(doc, mapOf(
                "features" to if (org.features == null) now else if (on) FieldValue.arrayUnion(feature) else FieldValue.arrayRemove(feature),
                "askedFor" to FieldValue.arrayRemove(feature),
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(doc.collection("auditLog").document(), historyEntry(actor, "platform", "organisation.features", null, now))
            .set(log(), historyEntry(actor, "platform", "organisation.features", org.name, now))
            .commit().await()
    }

    /** The platform's own questions on the request to register an organisation (platform/requestForm), live. */
    fun watchRequestForm(): Flow<Result<MemberForm>> =
        db.document("platform/requestForm").watch { MemberForm(FormFields.fromStored(it.get("fields"))) }

    /** Saves the request form's questions, with the platform's history. */
    suspend fun saveRequestForm(before: MemberForm, after: MemberForm, actor: Actor): ActionResult = attempt(actor) {
        db.batch()
            .set(db.document("platform/requestForm"), mapOf("fields" to FormFields.toStored(after.fields),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(log(), historyEntry(actor, "platform", "requestForm.changed", null, MemberForm.changes(before, after)))
            .commit().await()
    }

    /** The platform admins' emails, live, in order. */
    fun watchAdmins(): Flow<Result<List<String>>> = db.collection("platformAdmins").watch { snapshot ->
        snapshot.documents.map { it.id }.sorted()
    }

    /**
     * Makes [email] a platform admin. Their powers start when they sign in with that email,
     * confirmed (the rules check this); they never see any organisation's records.
     */
    suspend fun addAdmin(email: String, actor: Actor): ActionResult = attempt(actor) {
        val key = RegisterInput.cleanOwner(email)
        db.batch()
            .set(db.document("platformAdmins/$key"), mapOf(
                "email" to key,
                "addedByEmail" to actor.email,
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            .set(log(), historyEntry(actor, "platform", "admin.added", key))
            .also { SignInList.platform(it, key, true, db) }
            .commit().await()
    }

    /** Removes another platform admin. Nobody removes themselves, so there is always at least one. */
    suspend fun removeAdmin(email: String, actor: Actor): ActionResult = attempt(actor) {
        db.batch()
            .delete(db.document("platformAdmins/$email"))
            .set(log(), historyEntry(actor, "platform", "admin.removed", email))
            .also { SignInList.platform(it, email, false, db) }
            .commit().await()
    }

    /** Puts every platform admin in the sign-in list (those added in the console before it existed). */
    suspend fun listAdminsForSignIn(admins: List<String>) {
        val batch = db.batch()
        admins.forEach { SignInList.platform(batch, it, true, db) }
        batch.commit().await()
    }

    /** A new entry of the platform history. */
    private fun log() = db.collection("platformLog").document()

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
