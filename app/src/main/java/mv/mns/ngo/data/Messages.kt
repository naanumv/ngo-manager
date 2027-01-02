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
    val via: String = "",
    /** When each one's phone last received its messages (owner, 2026-12-28: sent, delivered, seen). */
    val delivered: Map<String, Date> = emptyMap()
) {
    fun other(me: String): String = people.firstOrNull { it != me } ?: me
    fun nameOf(email: String): String = names[email]?.ifBlank { null } ?: email

    /** Something new from the other since [me] last read it. */
    fun unread(me: String): Boolean = lastBy.isNotEmpty() && lastBy != me && lastAt != null && reads[me]?.let { it.before(lastAt) } != false
}

/**
 * One message. [at] is null while it is still on its way (not yet saved). A reply keeps who and what it answers
 * ([replyName], [replyText], from message [replyTo]), so it reads even after that one scrolls away.
 */
data class ChatMessage(val id: String, val by: String, val byName: String, val text: String, val at: Date?,
                       val replyTo: String = "", val replyName: String = "", val replyText: String = "")

/**
 * How one's own message in a private chat stands (owner, 2026-12-28): on its way, sent, delivered to the other's
 * phone, or seen by them.
 */
enum class MessageState { SENDING, SENT, DELIVERED, SEEN }

object MessageStatus {
    fun of(m: ChatMessage, c: Conversation?, other: String): MessageState {
        val at = m.at ?: return MessageState.SENDING
        return when {
            c?.reads?.get(other)?.let { !it.before(at) } == true -> MessageState.SEEN
            c?.delivered?.get(other)?.let { !it.before(at) } == true -> MessageState.DELIVERED
            else -> MessageState.SENT
        }
    }

    /** In a committee chat: who has seen [m] (read the chat since), not counting who wrote it. */
    fun seenBy(m: ChatMessage, reads: Map<String, ChatRead>): List<ChatRead> {
        val at = m.at ?: return emptyList()
        return reads.filter { (email, r) -> email != m.by && !r.at.before(at) }.values.sortedBy { it.name.lowercase() }
    }
}

/** When [name] last read a committee chat. */
data class ChatRead(val email: String, val name: String, val at: Date)

/** Phone numbers and links in a message (owner, 2026-12-28: tap to call or open, or copy). */
object MessageParts {
    private val PHONE = Regex("(?<![\\w])\\+?\\d[\\d -]{5,14}\\d(?![\\w])")
    private val LINK = Regex("(https?://|www\\.)[^\\s]+", RegexOption.IGNORE_CASE)

    fun links(text: String): List<String> = LINK.findAll(text).map { it.value.trimEnd('.', ',', ')', '!', '?') }.distinct().toList()

    /** Numbers of 7 digits or more (a Maldives number has 7), not those inside a link. */
    fun phones(text: String): List<String> {
        val inLinks = links(text).joinToString(" ")
        return PHONE.findAll(text).map { it.value.trim() }.filter { p -> p.count(Char::isDigit) >= 7 && p !in inLinks }.distinct().toList()
    }
}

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

    /**
     * Everyone [me] may write to, by email with their name, each once, by name: the committees' people, and everyone with
     * access ([directory], [ChatNames]), so teachers and students in no committee are found too when the organisation
     * lets anyone write (owner, 2026-12-28).
     */
    fun writableTo(me: String, settings: MessageSettings, canSend: Boolean, groups: List<Group>, myPosition: String?,
                   privacy: Map<String, String> = emptyMap(), directory: Map<String, String> = emptyMap()): List<Pair<String, String>> =
        (groups.flatMap { g -> g.people.mapNotNull { p -> p.email?.lowercase()?.let { it to p.name } } } + directory.map { (e, n) -> e.lowercase() to n })
            .distinctBy { it.first }
            .filter { (email, _) -> mayWrite(me, email, settings, canSend, groups, myPosition, privacy) != null }
            .sortedBy { it.second.lowercase() }

    const val MOST_TEXT = 4000
}

/**
 * The names of everyone with access (organizations/{org}/chatNames/{email}: name), so New chat can list them for those
 * the organisation lets write to anyone (owner, 2026-12-28): members may not read the access list itself, which holds
 * everyone's permissions. Kept by the owner's app from the access list and People's names; nothing else is in it.
 */
object ChatNames {
    /** Someone a committee or a class knows by email: their name there, and their records in People when it says. */
    data class Known(val email: String, val name: String, val member: String? = null, val person: String? = null)

    /**
     * Each active account's email with its name in People and its records there (owner, 2026-12-28: members, teachers
     * and students showed by their email, and no page offered a message). Emails are matched whatever their capitals or
     * spaces (a record's email is kept as it was typed). Records: the member record linked to the email, else as a
     * committee or class knows them ([known]); their record in another group the same way. Name: the member record's,
     * else the other record's, else as a committee or class has it. One found by no name is left out: a sign-in address
     * is not shown to everyone in its place (reviewer, 2026-12-28); the owner sees them in People with access.
     */
    fun wanted(accounts: List<AccessEntry>, personLinks: Map<String, Pair<String, String>>, selfLinks: Map<String, String>,
               names: Map<String, String>, known: List<Known> = emptyList()): Map<String, ChatName> {
        fun key(e: String) = e.trim().lowercase()
        val self = selfLinks.mapKeys { key(it.key) }
        val links = personLinks.mapKeys { key(it.key) }
        val byEmail = known.groupBy { key(it.email) }
        return accounts.filter { it.active }.mapNotNull { a ->
            val email = key(a.email)
            val seen = byEmail[email].orEmpty()
            val member = self[email] ?: seen.firstNotNullOfOrNull { it.member?.takeIf { m -> m.isNotBlank() } }.orEmpty()
            val person = links[email]?.first ?: seen.firstNotNullOfOrNull { it.person?.takeIf { p -> p.isNotBlank() } }.orEmpty()
            val name = listOfNotNull(names[member].takeIf { member.isNotEmpty() }, links[email]?.second, names[person].takeIf { person.isNotEmpty() })
                .plus(seen.map { it.name }).map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return@mapNotNull null
            email to ChatName(name, person, member)
        }.toMap()
    }

    /**
     * Those [me] may start a chat with, by each of their records in People (id to email and name), for "Send a message"
     * on their page, whether it is opened as a member or in another group: the same decision as New chat.
     */
    fun reachable(directory: Map<String, ChatName>, writable: List<Pair<String, String>>): Map<String, Pair<String, String>> {
        val allowed = writable.toMap()
        return directory.filter { (email, _) -> email in allowed }.entries
            .flatMap { (email, n) -> n.ids.map { it to (email to allowed.getValue(email)) } }.toMap()
    }

    /** Every record in People of someone with access, whether or not this person may write to them. */
    fun withAccess(directory: Map<String, ChatName>): Set<String> = directory.values.flatMap { it.ids }.toSet()
}

/**
 * One person with access, as New chat lists them: their name, and their records in People: [person] in a group of People
 * (teachers, guests...), [member] their member record ("" for none).
 */
data class ChatName(val name: String, val person: String = "", val member: String = "") {
    val ids: List<String> get() = listOf(person, member).filter { it.isNotEmpty() }
}

class ChatNamesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun names(orgId: String) = db.collection("organizations/$orgId/chatNames")

    fun watch(orgId: String): Flow<Result<Map<String, ChatName>>> = names(orgId).watch { s ->
        s.documents.mapNotNull { d -> d.getString("name")?.let { d.id to ChatName(it, d.getString("person").orEmpty(), d.getString("member").orEmpty()) } }.toMap()
    }

    /** Makes the list [wanted], from [now]: new or changed names written, those with no access any more taken away. */
    suspend fun keep(orgId: String, wanted: Map<String, ChatName>, now: Map<String, ChatName>, actor: Actor) {
        val changed = wanted.filter { (email, name) -> now[email] != name }
        val gone = now.keys - wanted.keys
        if (changed.isEmpty() && gone.isEmpty()) return
        runCatching {
            (changed.map { it.key to it.value } + gone.map { it to null }).chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (email, name) ->
                    if (name == null) batch.delete(names(orgId).document(email))
                    else batch.set(names(orgId).document(email), mapOf("name" to name.name.take(200), "person" to name.person.take(100), "member" to name.member.take(100), "updatedBy" to actor.uid,
                        "updatedAt" to FieldValue.serverTimestamp()))
                }
                batch.commit().await()
            }
        }
    }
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
    suspend fun send(orgId: String, me: String, myName: String, to: String, toName: String, via: String, text: String, actor: Actor,
                     reply: ChatMessage? = null): ActionResult = attempt {
        val id = MessageRules.conversationId(me, to)
        val ref = conversations(orgId).document(id)
        val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
        val summary = hashMapOf<String, Any>("last" to text.trim().take(200), "lastAt" to FieldValue.serverTimestamp(), "lastBy" to me,
            "names" to mapOf(me to myName.trim(), to to toName.trim()), "reads" to mapOf(me to FieldValue.serverTimestamp()),
            "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        if (!exists) summary += mapOf("people" to listOf(me, to).sorted(), "via" to via)
        db.batch().apply {
            set(ref, summary, SetOptions.merge())
            set(ref.collection("messages").document(), messageFields(me, myName, text, reply, actor))
        }.commit().await()
        Push.tell(orgId, Push.MESSAGE, "conversation", id)
    }

    suspend fun sendChat(orgId: String, group: String, me: String, myName: String, text: String, actor: Actor, reply: ChatMessage? = null): ActionResult = attempt {
        db.batch().apply {
            set(chat(orgId, group).document(), messageFields(me, myName, text, reply, actor))
            // One's own message is read by oneself: it never counts as new to its writer.
            set(chatReads(orgId, group).document(me), mapOf("name" to myName.trim().take(200), "at" to FieldValue.serverTimestamp()))
        }.commit().await()
        Push.tell(orgId, Push.MESSAGE, "chat", group)
    }

    private fun messageFields(me: String, myName: String, text: String, reply: ChatMessage?, actor: Actor) = hashMapOf<String, Any>(
        "by" to me, "byName" to myName.trim(), "text" to text.trim().take(MessageRules.MOST_TEXT),
        "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
    ).apply {
        reply?.let { put("replyTo", it.id); put("replyName", it.byName.take(200)); put("replyText", it.text.take(200)) }
    }

    private fun chatReads(orgId: String, group: String) = db.collection("organizations/$orgId/groups/$group/chatReads")

    /** Who has read a committee chat, and up to when, live. */
    fun watchChatReads(orgId: String, group: String): Flow<Result<Map<String, ChatRead>>> = chatReads(orgId, group).watch { s ->
        s.documents.mapNotNull { d -> d.getTimestamp("at")?.toDate()?.let { d.id to ChatRead(d.id, d.getString("name").orEmpty(), it) } }.toMap()
    }

    /** [me] has read the committee chat up to now. */
    suspend fun markChatRead(orgId: String, group: String, me: String, myName: String) {
        runCatching { chatReads(orgId, group).document(me).set(mapOf("name" to myName.trim().take(200), "at" to FieldValue.serverTimestamp())).await() }
    }

    /** One's own read time of a committee chat, live (for its count of new messages). */
    fun watchMyChatRead(orgId: String, group: String, me: String): Flow<Result<Date?>> = chatReads(orgId, group).document(me).watch { it.getTimestamp("at")?.toDate() }

    /** How many messages came after [since] (all of them when never read), counted by the database, not downloaded. */
    suspend fun countNew(orgId: String, conversation: String?, group: String?, since: Date?): Int = runCatching {
        val base = if (group != null) chat(orgId, group) else conversations(orgId).document(conversation!!).collection("messages")
        val q = since?.let { base.whereGreaterThan("updatedAt", com.google.firebase.Timestamp(it)) } ?: base
        q.count().get(com.google.firebase.firestore.AggregateSource.SERVER).await().count.toInt()
    }.getOrDefault(0)

    /** [me]'s phone has the chat's messages up to now: the other sees "delivered". */
    suspend fun markDelivered(orgId: String, conversation: String, me: String, actor: Actor) {
        runCatching {
            conversations(orgId).document(conversation).set(mapOf("delivered" to mapOf(me to FieldValue.serverTimestamp()),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        }
    }

    /**
     * Chats whose newest message, from someone else, this phone has not said it has yet: marking them delivered tells
     * their writers the message arrived (owner, 2026-12-28: sent, delivered, seen).
     */
    fun notDelivered(chats: List<Conversation>, me: String): List<Conversation> =
        chats.filter { c -> c.lastBy != me && c.lastAt != null && c.delivered[me]?.before(c.lastAt) != false }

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
        via = d["via"] as? String ?: "",
        delivered = (d["delivered"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? com.google.firebase.Timestamp)?.toDate()?.let { key to it } } }.toMap())

    private fun messageOf(id: String, d: Map<String, Any?>) = ChatMessage(id, d["by"] as? String ?: "", d["byName"] as? String ?: "",
        d["text"] as? String ?: "", (d["updatedAt"] as? com.google.firebase.Timestamp)?.toDate(),
        d["replyTo"] as? String ?: "", d["replyName"] as? String ?: "", d["replyText"] as? String ?: "")

    private suspend fun attempt(block: suspend () -> Unit): ActionResult = try { block(); ActionResult.Done } catch (e: Exception) { ActionResult.Problem(messageForDatabaseError(e)) }
}
