package mv.mns.ngo.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import mv.mns.ngo.R
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * An outside source an organisation connects (owner, 2026-12-02: "any web platform ... not limited to one NGO"):
 * first a website form, whose answers arrive as new members waiting for approval ([Application]). Any source that
 * answers JSON fits: where to ask ([url], fixed [query] values), how it wants its key ([keyIn], [keyName]) and where
 * things are in its reply ([paths]). The key itself is never kept here or on any phone: it is sent once to the helper
 * server, which keeps it locked ([ConnectionsSource.sendKey]). [mapping]: each of the source's fields -> the member
 * question it fills ("@name" the name, "@none" not used).
 */
data class Connection(
    val id: String,
    val name: String,
    val url: String,
    val query: Map<String, String> = emptyMap(),
    val keyIn: String = KEY_BEARER,
    val keyName: String = "",
    val paths: Map<String, String> = emptyMap(),
    val on: Boolean = true,
    val purpose: String = PURPOSE_MEMBERS,
    val mapping: Map<String, String> = emptyMap(),
    val keySet: Boolean = false,
    /** Kept by the helper: the fields the source has sent, and how the last check went. */
    val fieldsSeen: List<String> = emptyList(),
    val state: String = "",
    val checkedAt: String = "",
    val added: Int = 0,
    /** Answers sent before this day ("2026-12-01") are left out, such as those an older system already handled; "" for all. */
    val startAt: String = ""
) {
    /** True when [other] asks the source the same way, so saving it needs no new check. */
    fun asksLike(other: Connection): Boolean = url == other.url && query == other.query && keyIn == other.keyIn &&
        keyName == other.keyName && paths == other.paths && startAt == other.startAt

    /** The source's fields not yet matched to a question (nor said to be not used). */
    val unmatched: List<String> get() = fieldsSeen.filter { it !in mapping }

    companion object {
        const val KEY_BEARER = "bearer"
        const val KEY_HEADER = "header"
        const val KEY_QUERY = "query"
        const val PURPOSE_MEMBERS = "members"
        const val NAME = "@name"
        const val NOT_USED = "@none"
        /** Where things usually are in a form-responses reply; each can be changed for a source shaped otherwise. */
        /** How a check went, in words; the helper's own word for it is kept in [state]. */
        fun stateWords(state: String, keySet: Boolean = true): Int = when {
            !keySet -> R.string.connection_state_no_key
            state == "ok" -> R.string.connection_state_ok
            state == "refused" -> R.string.connection_state_refused
            state == "not_found" -> R.string.connection_state_not_found
            state == "unreachable" -> R.string.connection_state_unreachable
            state == "shape" -> R.string.connection_state_shape
            state == "not_kept" -> R.string.connection_state_not_kept
            state == "no_key" -> R.string.connection_state_no_key
            state == "off" -> R.string.connection_off
            state == "wait" -> R.string.connection_state_wait
            state == "" -> R.string.connection_state_waiting
            else -> R.string.connection_state_failed
        }

        /** The helper's answer ({"state": "ok", "added": 2}) as a result: Done when the source answered. */
        fun checked(reply: String): ActionResult {
            val state = runCatching { JSONObject(reply).optString("state", "ok") }.getOrDefault("ok")
            return if (state == "ok") ActionResult.Done else ActionResult.Problem(stateWords(state))
        }

        val USUAL_PATHS = linkedMapOf("entries" to "entries", "id" to "id", "answers" to "answers", "when" to "created_at",
            "email" to "submitter_email", "since" to "since", "cursor" to "last_created_at")
    }
}

/** Matching a source's answers to member questions. */
object ConnectionMatch {
    /** The name sent: the answer matched to the name, else what the helper found, else "". */
    fun name(connection: Connection?, received: Map<String, String>, found: String): String =
        connection?.mapping?.entries?.firstOrNull { it.value == Connection.NAME }?.let { received[it.key] }?.takeIf { it.isNotBlank() } ?: found

    /**
     * The answers as member answers, read as an import reads a cell (choices, dates, yes or no...), questions others
     * depend on first; and the fields whose answer fits no question's kind (shown to the approver, never lost).
     */
    fun values(connection: Connection?, received: Map<String, String>, form: MemberForm): Pair<Map<String, Any>, List<String>> {
        val mapping = connection?.mapping.orEmpty()
        val bySource = received.mapNotNull { (source, text) -> form.field(mapping[source] ?: return@mapNotNull null)
            ?.takeIf { !it.retired && it.id != Connection.NAME }?.let { it to (source to text) } }
        val answers = mutableMapOf<String, Any>()
        val unread = mutableListOf<String>()
        for (field in MemberImport.byDependency(form)) {
            val (source, text) = bySource.firstOrNull { it.first.id == field.id }?.second ?: continue
            when (val value = MemberImport.convert(form, field, text, answers, MemberImport.YES, MemberImport.NO)) {
                is ImportProblem, null -> unread += source
                else -> answers[field.id] = value
            }
        }
        return answers to unread
    }

    /** What was sent and fills no question (kept with the application, shown to the approver). */
    fun notMatched(connection: Connection?, received: Map<String, String>): Map<String, String> {
        val mapping = connection?.mapping.orEmpty()
        return received.filterKeys { mapping[it] == null }
    }

    /** A question for a field by its name ("full_name" -> the name; "island" -> Island), to start the matching. */
    fun guess(field: String, form: MemberForm): String? {
        val plain = field.lowercase().replace('_', ' ').replace('-', ' ').trim()
        if (plain in setOf("full name", "fullname", "name", "your name", "applicant name")) return Connection.NAME
        return form.inUse.firstOrNull { it.label.lowercase().trim() == plain || it.label.lowercase().replace(" ", "") == plain.replace(" ", "") }?.id
    }
}

class ConnectionsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun connections(orgId: String) = db.collection("organizations/$orgId/connections")

    fun watchAll(orgId: String): Flow<Result<List<Connection>>> =
        connections(orgId).watch { s -> s.documents.map(::read).sortedBy { it.name.lowercase() } }

    fun newId(orgId: String): String = connections(orgId).document().id

    /** Saves where and how to ask (those who manage the organisation); the history says it. */
    suspend fun save(orgId: String, c: Connection, isNew: Boolean, actor: Actor): ActionResult = try {
        db.batch()
            .set(connections(orgId).document(c.id), mapOf("name" to c.name.trim(), "url" to c.url.trim(), "query" to c.query,
                "keyIn" to c.keyIn, "keyName" to c.keyName.trim(), "paths" to c.paths, "on" to c.on, "purpose" to c.purpose,
                "mapping" to c.mapping, "keySet" to c.keySet, "startAt" to c.startAt, "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()),
                com.google.firebase.firestore.SetOptions.mergeFields("name", "url", "query", "keyIn", "keyName", "paths", "on", "purpose",
                    "mapping", "keySet", "startAt", "updatedBy", "updatedAt"))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (isNew) "connection.added" else "connection.changed", c.name.trim()))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Which member question each of the source's fields fills (those who set up members). */
    suspend fun saveMapping(orgId: String, id: String, mapping: Map<String, String>, actor: Actor): ActionResult = try {
        connections(orgId).document(id).update(mapOf("mapping" to mapping, "updatedBy" to actor.uid,
            "updatedAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Removes a connection and its locked key; what it already brought stays. */
    suspend fun remove(orgId: String, c: Connection, actor: Actor): ActionResult = try {
        db.batch()
            .delete(db.document("organizations/$orgId/connectionKeys/${c.id}"))
            .delete(connections(orgId).document(c.id))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", "connection.removed", c.name))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Sends the source's key once to the helper server over https, signed in; the helper locks it and checks the
     * source. The key is not kept anywhere on the phone. Done when the source answered; else how the check went.
     */
    suspend fun sendKey(orgId: String, c: Connection, key: String, actor: Actor): ActionResult {
        val (kept, checked) = askHelper("/ngo/connections/key", JSONObject().put("org", orgId).put("id", c.id).put("key", key))
        if (!kept) return checked
        // The key is kept even when the source then said no (a wrong form name, say): only the check needs fixing.
        val saved = save(orgId, c.copy(keySet = true), isNew = false, actor)
        return if (saved is ActionResult.Done) checked else saved
    }

    /**
     * Asks the helper to check one connection now: Done when the source answered (its new answers wait for approval),
     * else how it went in words, including "checked less than a minute ago" (owner, 2026-12-02: a check the helper
     * skipped seemed to do nothing, and the old status stayed).
     */
    suspend fun checkNow(orgId: String, id: String): ActionResult =
        askHelper("/ngo/connections/check", JSONObject().put("org", orgId).put("id", id)).second

    /** Whether the helper did what was asked, and how the source answered (Done, or the problem in words). */
    private suspend fun askHelper(path: String, body: JSONObject): Pair<Boolean, ActionResult> = withContext(Dispatchers.IO) {
        val helperProblem = false to ActionResult.Problem(R.string.connection_problem_helper)
        val user = FirebaseAuth.getInstance().currentUser ?: return@withContext helperProblem
        val token = runCatching { user.getIdToken(false).await().token }.getOrNull() ?: return@withContext helperProblem
        runCatching {
            val http = (URL(Push.HELPER + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 90_000 // the helper may need a minute to wake up
                readTimeout = 90_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                http.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                when (http.responseCode) {
                    in 200..299 -> true to Connection.checked(http.inputStream.bufferedReader().use { it.readText() })
                    403 -> false to ActionResult.Problem(R.string.connection_problem_refused)
                    else -> helperProblem
                }
            } finally {
                http.disconnect()
            }
        }.getOrElse { helperProblem }
    }

    private fun read(d: DocumentSnapshot): Connection {
        fun strings(key: String) = (d.get(key) as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { it to v.toString() } }.toMap()
        val status = d.get("status") as? Map<*, *>
        return Connection(d.id, d.getString("name").orEmpty(), d.getString("url").orEmpty(), strings("query"),
            d.getString("keyIn") ?: Connection.KEY_BEARER, d.getString("keyName").orEmpty(), strings("paths"), d.getBoolean("on") != false,
            d.getString("purpose") ?: Connection.PURPOSE_MEMBERS, strings("mapping"), d.getBoolean("keySet") == true,
            (d.get("fieldsSeen") as? List<*>).orEmpty().filterIsInstance<String>(),
            status?.get("state") as? String ?: "", status?.get("at") as? String ?: "", (status?.get("added") as? Number)?.toInt() ?: 0,
            d.getString("startAt").orEmpty())
    }
}
