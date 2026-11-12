package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R

/*
 * Policies (owner, 2026-11-12): the organisation's rules, regulations and policies, read part by part (see
 * [PolicyText]). Everyone reads the version in force and the earlier ones; those with "Manage policies" work on a
 * draft nobody else sees, then publish it as the next version. A policy can ask each member to confirm they have read
 * and understood the version in force. Kept at organizations/{org}/policies/{policy}, with draft/current,
 * versions/{number} and acks/{email}.
 */

/**
 * One policy. [version]: the number in force (0: not published yet), with its [text], the day it starts
 * ([effectiveOn]), who passed it ([approvedBy], in words), when to look at it again ([reviewOn]) and when and by
 * whom it was published. [ackRequired]: members confirm they have read and understood it.
 */
data class Policy(
    val id: String,
    val title: String,
    val about: String = "",
    val ackRequired: Boolean = false,
    val version: Int = 0,
    val text: String = "",
    val effectiveOn: String = "",
    val approvedBy: String = "",
    val reviewOn: String = "",
    val publishedOn: String = "",
    val publishedByName: String = ""
) {
    /** Whether the review day has come by [today]. */
    fun reviewDue(today: String): Boolean = version > 0 && reviewOn.isNotEmpty() && reviewOn <= today

    companion object {
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id
    }
}

/** A version published before, kept to be read. */
data class PolicyVersion(val version: Int, val text: String, val effectiveOn: String, val approvedBy: String, val publishedOn: String)

/** The draft: what those who manage the policy are working on. */
data class PolicyDraft(val text: String, val changedOn: String, val changedByName: String)

/** Someone's confirmation that they have read and understood [version]. */
data class PolicyAck(val email: String, val name: String, val version: Int, val on: String)

/** Checks for the policy forms; a text resource, or null when fine. */
object PolicyInput {
    fun titleProblem(title: String): Int? = if (title.isBlank()) R.string.policy_error_title else null
    fun textProblem(text: String): Int? = if (PolicyText.read(text).let { it.parts.isEmpty() && it.intro.isEmpty() }) R.string.policy_error_text else null
}

class PoliciesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun policies(orgId: String) = db.collection("organizations/$orgId/policies")
    private fun draft(orgId: String, id: String) = policies(orgId).document(id).collection("draft").document("current")
    private fun versions(orgId: String, id: String) = policies(orgId).document(id).collection("versions")
    private fun acks(orgId: String, id: String) = policies(orgId).document(id).collection("acks")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /** The policies: all of them for those who manage ([all]), the published ones for everyone else (as the rules allow). */
    fun watch(orgId: String, all: Boolean): Flow<Result<List<Policy>>> =
        (if (all) policies(orgId) else policies(orgId).whereGreaterThan("version", 0)).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.title.lowercase() }
    }

    fun watchDraft(orgId: String, id: String): Flow<Result<PolicyDraft?>> = draft(orgId, id).watch { d ->
        if (!d.exists()) null else PolicyDraft(d.getString("text").orEmpty(), d.getString("changedOn").orEmpty(), d.getString("changedByName").orEmpty())
    }

    fun watchVersions(orgId: String, id: String): Flow<Result<List<PolicyVersion>>> = versions(orgId, id).watch { s ->
        s.documents.map { d ->
            PolicyVersion((d.getLong("version") ?: 0L).toInt(), d.getString("text").orEmpty(), d.getString("effectiveOn").orEmpty(),
                d.getString("approvedBy").orEmpty(), d.getString("publishedOn").orEmpty())
        }.sortedByDescending { it.version }
    }

    /** Everyone's confirmations, for those who manage. */
    fun watchAcks(orgId: String, id: String): Flow<Result<List<PolicyAck>>> = acks(orgId, id).watch { s ->
        s.documents.map { d -> PolicyAck(d.id, d.getString("name").orEmpty(), (d.getLong("version") ?: 0L).toInt(), d.getString("on").orEmpty()) }
            .sortedBy { it.name.lowercase() }
    }

    /** [email]'s own confirmation, or null (each reads only their own). */
    fun watchMyAck(orgId: String, id: String, email: String): Flow<Result<PolicyAck?>> = acks(orgId, id).document(email).watch { d ->
        if (!d.exists()) null else PolicyAck(d.id, d.getString("name").orEmpty(), (d.getLong("version") ?: 0L).toInt(), d.getString("on").orEmpty())
    }

    /** A new policy, or its details changed ([isNew] false): title, what it is about, whether members confirm reading it. */
    suspend fun saveDetails(orgId: String, p: Policy, isNew: Boolean, actor: Actor): ActionResult = attempt(orgId, actor) {
        val doc = policies(orgId).document(p.id)
        val details = mapOf("title" to p.title.trim(), "about" to p.about.trim(), "ackRequired" to p.ackRequired,
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        db.batch().apply {
            if (isNew) set(doc, write(p) + details) else update(doc, details)
            set(history(orgId), historyEntry(actor, "member", if (isNew) "policy.added" else "policy.changed", p.title.trim()))
        }.commit().await()
        ActionResult.Done
    }

    /**
     * The draft's text saved as [text] (each change of a part saves the whole text, with only that part's lines changed).
     * [base] is the draft the change was made on: if someone else saved the draft since, nothing is saved, so that
     * their change is never lost under this one.
     */
    suspend fun saveDraft(orgId: String, p: Policy, base: String, text: String, actor: Actor, name: String, today: String): ActionResult =
        attempt(orgId, actor) {
            val doc = draft(orgId, p.id)
            db.runTransaction<ActionResult> { t ->
                val now = t.get(doc)
                if (current(now, p) != base) return@runTransaction ActionResult.Problem(R.string.policy_draft_moved)
                t.set(doc, mapOf("text" to text, "changedOn" to today, "changedByName" to name, "email" to actor.email,
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                ActionResult.Done
            }.await()
        }

    /**
     * The draft [text] published as version [p].version + 1, in force from [effectiveOn]; the version before is kept.
     * Refused if the draft or the version in force changed since [text] was read, so what is published is what was seen.
     */
    suspend fun publish(orgId: String, p: Policy, text: String, effectiveOn: String, approvedBy: String, reviewOn: String,
                        actor: Actor, name: String, today: String): ActionResult = attempt(orgId, actor) {
        val doc = policies(orgId).document(p.id)
        val draftDoc = draft(orgId, p.id)
        val next = p.version + 1
        db.runTransaction<ActionResult> { t ->
            val now = t.get(doc)
            val inForce = read(now.id, now.data.orEmpty())
            if (inForce.version != p.version || current(t.get(draftDoc), inForce) != text) return@runTransaction ActionResult.Problem(R.string.policy_draft_moved)
            t.update(doc, mapOf("version" to next, "text" to text, "effectiveOn" to effectiveOn, "approvedBy" to approvedBy.trim(),
                "reviewOn" to reviewOn, "publishedOn" to today, "publishedByName" to name, "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()))
            t.set(versions(orgId, p.id).document("$next"), mapOf("version" to next, "text" to text, "effectiveOn" to effectiveOn,
                "approvedBy" to approvedBy.trim(), "publishedOn" to today, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            t.set(history(orgId), historyEntry(actor, "member", "policy.published", p.title, listOf("$next")))
            ActionResult.Done
        }.await()
    }

    /** The draft as it is: its saved text, or the version in force while nothing has been changed. */
    private fun current(draft: com.google.firebase.firestore.DocumentSnapshot, p: Policy): String =
        if (draft.exists()) draft.getString("text").orEmpty() else p.text

    /** [actor] confirms they have read and understood the version in force. */
    suspend fun acknowledge(orgId: String, p: Policy, actor: Actor, name: String, today: String): ActionResult = attempt(orgId, actor) {
        acks(orgId, p.id).document(actor.email).set(mapOf("email" to actor.email, "name" to name, "version" to p.version, "on" to today,
            "at" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    }

    /** The policy removed for good, with its draft, versions and confirmations. */
    suspend fun remove(orgId: String, p: Policy, actor: Actor): ActionResult = attempt(orgId, actor) {
        val inside = versions(orgId, p.id).get().await().documents + acks(orgId, p.id).get().await().documents
        db.batch().apply {
            inside.forEach { delete(it.reference) }
            delete(draft(orgId, p.id))
            delete(policies(orgId).document(p.id))
            set(history(orgId), historyEntry(actor, "member", "policy.removed", p.title))
        }.commit().await()
        ActionResult.Done
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(p: Policy): Map<String, Any> = mapOf(
            "title" to p.title.trim(), "about" to p.about.trim(), "ackRequired" to p.ackRequired, "version" to p.version, "text" to p.text,
            "effectiveOn" to p.effectiveOn, "approvedBy" to p.approvedBy, "reviewOn" to p.reviewOn, "publishedOn" to p.publishedOn,
            "publishedByName" to p.publishedByName
        )

        fun read(id: String, d: Map<String, Any?>) = Policy(
            id = id,
            title = d["title"] as? String ?: "",
            about = d["about"] as? String ?: "",
            ackRequired = d["ackRequired"] == true,
            version = (d["version"] as? Number)?.toInt() ?: 0,
            text = d["text"] as? String ?: "",
            effectiveOn = d["effectiveOn"] as? String ?: "",
            approvedBy = d["approvedBy"] as? String ?: "",
            reviewOn = d["reviewOn"] as? String ?: "",
            publishedOn = d["publishedOn"] as? String ?: "",
            publishedByName = d["publishedByName"] as? String ?: ""
        )
    }
}
