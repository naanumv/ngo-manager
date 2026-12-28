package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Messages (owner, 2026-12-28): private chats between two people, and a chat in each committee or team that turns its
 * chat on. Who may start a private chat with whom: anyone with anyone where the organisation allows it; anyone given
 * "Send messages" (a person, a position or a committee); and inside a committee, as it allows: everyone in it, or only
 * the places it chose (its chair, its secretary...). Anyone written to may always answer.
 */
data class Conversation(
    val id: String,
    val people: List<String>,
    val names: Map<String, String> = emptyMap(),
    val last: String = "",
    val lastAt: Date? = null,
    val lastBy: String = "",
    val reads: Map<String, Date> = emptyMap(),
    /** The committee that allowed it to start, if it was through one. */
    val via: String = ""
) {
    fun other(me: String): String = people.firstOrNull { it != me } ?: me
    fun nameOf(email: String): String = names[email]?.ifBlank { null } ?: email

    /** Something new from the other since [me] last read it. */
    fun unread(me: String): Boolean = lastBy.isNotEmpty() && lastBy != me && lastAt != null && reads[me]?.let { it.before(lastAt) } != false
}

data class ChatMessage(val id: String, val by: String, val byName: String, val text: String, val at: Date?)

/** The organisation's own setting (settings/messages): whether anyone may write to anyone. */
data class MessageSettings(val anyone: Boolean = false)

/**
 * Each person's own choice of who may start a chat with them (owner, 2026-12-28), within what the organisation
 * allows: anyone allowed ([ANYONE]), only those holding a position ([POSITIONS]), only people in their committees
 * ([COMMITTEES]), or either ([BOTH]). Kept in privacy/{email}; anyone already in a chat with them may still answer.
 */
object MessagePrivacy {
    const val ANYONE = "any"
    const val POSITIONS = "positions"
    const val COMMITTEES = "committees"
    const val BOTH = "both"
    val ALL = listOf(ANYONE, POSITIONS, COMMITTEES, BOTH)

    /** Whether the one writing ([writerPosition]: their organisation position, "" for none) passes [to]'s choice. */
    fun accepts(choice: String?, writerPosition: String?, sharesCommittee: Boolean): Boolean = when (choice) {
        POSITIONS -> !writerPosition.isNullOrBlank()
        COMMITTEES -> sharesCommittee
        BOTH -> !writerPosition.isNullOrBlank() || sharesCommittee
        else -> true
    }
}

object MessageRules {
    /** One conversation's id for two people, the same whoever starts it. */
    fun conversationId(a: String, b: String): String = listOf(a.lowercase(), b.lowercase()).sorted().joinToString("__")

    /**
     * Whether [me] may start a chat with [to], and through which committee: "" when allowed everywhere (the
     * organisation's setting or the right to send messages), a group's id when only through it, null when not at all.
     * Mirrors the database rules, which decide.
     */
    fun mayWrite(me: String, to: String, settings: MessageSettings, canSend: Boolean, groups: List<Group>, myPosition: String?,
                 privacy: Map<String, String> = emptyMap()): String? {
        if (to.isBlank() || to == me) return null
        val shared = groups.filter { g -> to in g.emails && me in g.emails }
        val allowing = shared.firstOrNull { g ->
            when (g.messaging) {
                Group.MESSAGES_EVERYONE -> true
                Group.MESSAGES_PLACES -> me in g.placeEmails(g.messagers) || (myPosition != null && myPosition in g.positionsIn(g.messagers))
                else -> false
            }
        }
        // Through a committee both are in, when there is one: it is also what their own choice may ask for.
        val via = (allowing ?: shared.firstOrNull())?.id ?: ""
        val allowed = settings.anyone || canSend || allowing != null
        return via.takeIf { allowed && MessagePrivacy.accepts(privacy[to], myPosition, shared.isNotEmpty()) }
    }

    /** Everyone [me] may write to, by email with their name (from the committees' people), each once, by name. */
    fun writableTo(me: String, settings: MessageSettings, canSend: Boolean, groups: List<Group>, myPosition: String?,
                   privacy: Map<String, String> = emptyMap()): List<Pair<String, String>> =
        groups.flatMap { g -> g.people.mapNotNull { p -> p.email?.lowercase()?.let { it to p.name } } }.distinctBy { it.first }
            .filter { (email, _) -> mayWrite(me, email, settings, canSend, groups, myPosition, privacy) != null }
            .sortedBy { it.second.lowercase() }

    const val MOST_TEXT = 4000
}

class MessagesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun conversations(orgId: String) = db.collection("organizations/$orgId/conversations")
    private fun privacy(orgId: String) = db.collection("organizations/$orgId/privacy")

    /** Everyone's choice of who may write to them (only choices other than the usual are kept). */
    fun watchPrivacy(orgId: String): Flow<Result<Map<String, String>>> = privacy(orgId).watch { s ->
        s.documents.mapNotNull { d -> d.getString("from")?.let { d.id to it } }.toMap()
    }

    suspend fun savePrivacy(orgId: String, choice: String, actor: Actor): ActionResult = attempt {
        privacy(orgId).document(actor.email.lowercase()).set(mapOf("from" to choice, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
    }
    private fun chat(orgId: String, group: String) = db.collection("organizations/$orgId/groups/$group/chat")
    private fun settingsDoc(orgId: String) = db.document("organizations/$orgId/settings/messages")

    fun watchSettings(orgId: String): Flow<Result<MessageSettings>> = settingsDoc(orgId).watch { MessageSettings(it.getBoolean("anyone") == true) }

    suspend fun saveSettings(orgId: String, settings: MessageSettings, actor: Actor): ActionResult = attempt {
        val log = db.collection("organizations/$orgId/auditLog").document()
        db.batch().apply {
            set(settingsDoc(orgId), mapOf("anyone" to settings.anyone, "auditId" to log.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            set(log, historyEntry(actor, "settings", "messages.settings", "settings/messages") + mapOf("records" to listOf("settings/messages")))
        }.commit().await()
    }

    /** This person's chats, newest first. */
    fun watchMine(orgId: String, me: String): Flow<Result<List<Conversation>>> = conversations(orgId).whereArrayContains("people", me).watch { s ->
        s.documents.map { d -> conversationOf(d.id, d.data.orEmpty()) }.sortedByDescending { it.lastAt?.time ?: Long.MAX_VALUE }
    }

    fun watchMessages(orgId: String, conversation: String): Flow<Result<List<ChatMessage>>> =
        conversations(orgId).document(conversation).collection("messages").orderBy("updatedAt", Query.Direction.ASCENDING).limitToLast(300)
            .watch { s -> s.documents.map { messageOf(it.id, it.data.orEmpty()) } }

    fun watchChat(orgId: String, group: String): Flow<Result<List<ChatMessage>>> =
        chat(orgId, group).orderBy("updatedAt", Query.Direction.ASCENDING).limitToLast(300).watch { s -> s.documents.map { messageOf(it.id, it.data.orEmpty()) } }

    /** A committee chat's newest message, for the list of chats (null while it has none). */
    fun watchChatLast(orgId: String, group: String): Flow<Result<ChatMessage?>> =
        chat(orgId, group).orderBy("updatedAt", Query.Direction.DESCENDING).limit(1).watch { s -> s.documents.firstOrNull()?.let { messageOf(it.id, it.data.orEmpty()) } }

    /**
     * Sends [text] from [me] to [to]: the chat is started if it is new ([via]: the committee that allows it), its last
     * message kept on it for the list, and the message itself, together. The notification goes through the helper.
     */
    suspend fun send(orgId: String, me: String, myName: String, to: String, toName: String, via: String, text: String, actor: Actor): ActionResult = attempt {
        val id = MessageRules.conversationId(me, to)
        val ref = conversations(orgId).document(id)
        val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
        val summary = hashMapOf<String, Any>("last" to text.trim().take(200), "lastAt" to FieldValue.serverTimestamp(), "lastBy" to me,
            "names" to mapOf(me to myName.trim(), to to toName.trim()), "reads" to mapOf(me to FieldValue.serverTimestamp()),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        if (!exists) summary += mapOf("people" to listOf(me, to).sorted(), "via" to via)
        db.batch().apply {
            set(ref, summary, SetOptions.merge())
            set(ref.collection("messages").document(), mapOf("by" to me, "byName" to myName.trim(), "text" to text.trim().take(MessageRules.MOST_TEXT),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }.commit().await()
        Push.tell(orgId, Push.MESSAGE, "conversation", id)
    }

    suspend fun sendChat(orgId: String, group: String, me: String, myName: String, text: String, actor: Actor): ActionResult = attempt {
        chat(orgId, group).add(mapOf("by" to me, "byName" to myName.trim(), "text" to text.trim().take(MessageRules.MOST_TEXT),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
        Push.tell(orgId, Push.MESSAGE, "chat", group)
    }

    /** [me] has read the chat up to now. */
    suspend fun markRead(orgId: String, conversation: String, me: String, actor: Actor) {
        runCatching {
            conversations(orgId).document(conversation).set(mapOf("reads" to mapOf(me to FieldValue.serverTimestamp()),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        }
    }

    private fun conversationOf(id: String, d: Map<String, Any?>) = Conversation(
        id = id, people = (d["people"] as? List<*>).orEmpty().filterIsInstance<String>(),
        names = (d["names"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }.toMap(),
        last = d["last"] as? String ?: "", lastAt = (d["lastAt"] as? com.google.firebase.Timestamp)?.toDate(), lastBy = d["lastBy"] as? String ?: "",
        reads = (d["reads"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? com.google.firebase.Timestamp)?.toDate()?.let { key to it } } }.toMap(),
        via = d["via"] as? String ?: "")

    private fun messageOf(id: String, d: Map<String, Any?>) = ChatMessage(id, d["by"] as? String ?: "", d["byName"] as? String ?: "",
        d["text"] as? String ?: "", (d["updatedAt"] as? com.google.firebase.Timestamp)?.toDate())

    private suspend fun attempt(block: suspend () -> Unit): ActionResult = try { block(); ActionResult.Done } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) }
}
