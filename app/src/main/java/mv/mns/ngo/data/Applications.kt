package mv.mns.ngo.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Someone to add as a member, waiting for approval (owner, 2026-12-02: "adding members also needs an approver"):
 * asked in the app by someone who changes members while "New members need approval" is on ([MemberForm.approval]),
 * and later from the website's membership form ([source]). Approving adds them as any new member is added (the
 * same checks: unique answers, the history), keeping this id; rejecting keeps it with the reason.
 */
data class Application(
    val id: String,
    val name: String,
    /** Every answer, as the member form keeps them (field id -> answer). */
    val values: Map<String, Any>,
    val joinedOn: String,
    val source: String,
    val requestedBy: String,
    val status: String,
    val reason: String = "",
    val at: Date? = null,
    /** From a connection (a website form): its answers as sent (field -> text), matched when shown and approved. */
    val received: Map<String, String> = emptyMap(),
    val email: String = "",
    val connection: String = "",
    val connectionName: String = "",
    val receivedOn: String = ""
) {
    companion object {
        const val WAITING = "waiting"
        const val APPROVED = "approved"
        const val REJECTED = "rejected"
        const val FROM_APP = "app"
        const val FROM_WEBSITE = "website"
    }
}

/**
 * One application as the approver sees it: the name and answers as matched now (a website form's through its
 * connection's matching, so matching set up later counts for those already waiting), what was sent and fills no
 * question, and what did not fit its question.
 */
data class ApplicationView(
    val name: String,
    val values: Map<String, Any>,
    val notMatched: Map<String, String>,
    val unread: List<String>
) {
    companion object {
        fun of(a: Application, connection: Connection?, form: MemberForm): ApplicationView {
            if (a.source != Application.FROM_WEBSITE) return ApplicationView(a.name, a.values, emptyMap(), emptyList())
            val (values, unread) = ConnectionMatch.values(connection, a.received, form)
            return ApplicationView(ConnectionMatch.name(connection, a.received, a.name), values,
                ConnectionMatch.notMatched(connection, a.received), unread)
        }

        /**
         * Members who may be the one applying (owner, 2026-12-02: those the old system already handled): the same
         * name, or the same answer to a question no two members share (an ID card number) where the list shows it.
         */
        fun maybeMembers(view: ApplicationView, form: MemberForm, members: List<Person>): List<Person> {
            fun simple(n: String) = n.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
            val name = simple(view.name)
            val unique = form.inUse.filter { it.unique }.mapNotNull { f -> f.uniqueValue(view.values[f.id])?.let { f to it } }
            return members.filter { m ->
                (name.isNotEmpty() && simple(m.name) == name) || unique.any { (f, v) -> f.uniqueValue(m.listValues[f.id]) == v }
            }
        }
    }
}

class ApplicationsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun applications(orgId: String) = db.collection("organizations/$orgId/applications")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /** Those waiting, oldest first, live: for those who approve new members. */
    fun watchWaiting(orgId: String): Flow<Result<List<Application>>> =
        applications(orgId).whereEqualTo("status", Application.WAITING).watch { s -> s.documents.map(::read).sortedBy { it.at } }

    /** One's own still waiting, live, so whoever asked sees them. */
    fun watchMine(orgId: String, email: String): Flow<Result<List<Application>>> =
        applications(orgId).whereEqualTo("requestedBy", email).whereEqualTo("status", Application.WAITING)
            .watch { s -> s.documents.map(::read).sortedBy { it.at } }

    /** Sends someone to add for approval; the history says who asked. */
    suspend fun send(orgId: String, name: String, values: Map<String, Any>, joinedOn: String, actor: Actor): ActionResult = try {
        db.batch()
            .set(applications(orgId).document(), mapOf(
                "name" to name.trim(), "values" to values, "joinedOn" to joinedOn, "source" to Application.FROM_APP,
                "requestedBy" to actor.email, "status" to Application.WAITING, "reason" to "",
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", "member.applied", name.trim()))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Approves: the member is added through [PeopleSource.save] (unique answers checked, the history kept, the
     * member's own history saying who asked), with this application's id, then the application is marked approved.
     */
    suspend fun approve(orgId: String, application: Application, people: PeopleSource, form: MemberForm, everyone: List<Person>,
                        actor: Actor, name: String = application.name, values: Map<String, Any?> = application.values,
                        joinedOn: String = application.joinedOn): ActionResult {
        val added = people.save(orgId, form, null, emptyMap(), name, true, values, everyone, actor,
            requestedBy = application.requestedBy.ifEmpty { null }, joinedOn = joinedOn, newId = application.id)
        if (added !is ActionResult.Done) return added
        return decide(orgId, application, Application.APPROVED, "", actor)
    }

    /** Rejects, with the reason ("" none given); the history says it. */
    suspend fun reject(orgId: String, application: Application, reason: String, actor: Actor): ActionResult =
        decide(orgId, application, Application.REJECTED, reason.trim(), actor)

    private suspend fun decide(orgId: String, application: Application, status: String, reason: String, actor: Actor): ActionResult = try {
        db.batch()
            .update(applications(orgId).document(application.id), mapOf("status" to status, "reason" to reason,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .apply {
                if (status == Application.REJECTED) set(history(orgId), historyEntry(actor, "member", "member.application_rejected",
                    application.name, listOfNotNull(reason.ifEmpty { null })))
            }
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun read(d: DocumentSnapshot): Application {
        @Suppress("UNCHECKED_CAST")
        val values = (d.get("values") as? Map<String, Any>).orEmpty()
        val received = (d.get("received") as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { it to v.toString() } }.toMap()
        return Application(d.id, d.getString("name").orEmpty(), values, d.getString("joinedOn").orEmpty(),
            d.getString("source") ?: Application.FROM_APP, d.getString("requestedBy").orEmpty(),
            d.getString("status") ?: Application.WAITING, d.getString("reason").orEmpty(), d.getTimestamp("updatedAt")?.toDate(),
            received, d.getString("email").orEmpty(), d.getString("connection").orEmpty(), d.getString("connectionName").orEmpty(),
            d.getString("receivedOn").orEmpty())
    }
}
