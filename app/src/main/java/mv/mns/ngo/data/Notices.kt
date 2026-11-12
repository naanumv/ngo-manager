package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.Locale

/*
 * The notice board (owner, 2026-11-12): notices to everyone in the organisation, posted by those with "Post
 * notices". Each is read paragraph by paragraph, with its phone numbers, emails and links to tap; who has read it is
 * kept, so whoever posts it sees who has. Kept at organizations/{org}/notices/{notice}, with
 * notices/{notice}/reads/{email} for each reader.
 */

/**
 * One notice: [postedOn] "2026-11-12"; [until]: the last day it is on the board ("" until taken down); [pinned]:
 * kept at the top.
 */
data class BoardNotice(
    val id: String,
    val title: String,
    val text: String,
    val postedBy: String = "",
    val postedByName: String = "",
    val postedOn: String = "",
    val pinned: Boolean = false,
    val until: String = "",
    val changedOn: String = ""
) {
    /** On the board on [today]: not past its last day. */
    fun current(today: String): Boolean = until.isEmpty() || until >= today

    companion object {
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id
    }
}

/** Who has read a notice, and when ("2026-11-12"). */
data class NoticeRead(val email: String, val name: String, val on: String)

/** What a notice's text is made of, for reading it one part at a time and tapping what can be tapped. */
object NoticeText {
    /** Something in a paragraph to tap: a phone number to call, an email to write to, a link to open. */
    data class Tap(val kind: Kind, val text: String, val target: String)

    enum class Kind { PHONE, EMAIL, LINK }

    /** The paragraphs: each line on its own, without empty ones, so each is read and focused by itself. */
    fun paragraphs(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val LINK = Regex("(https?://|www\\.)[^\\s]+", RegexOption.IGNORE_CASE)
    // A number of 7 to 15 digits, maybe with a + and spaces or dashes inside ("+960 755 3755", "7553755").
    private val PHONE = Regex("(?<![\\w@.])\\+?\\d[\\d -]{5,17}\\d(?![\\w@])")
    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** What can be tapped in [paragraph], in its order: links and emails first found, then phone numbers outside them. */
    fun taps(paragraph: String): List<Tap> {
        val found = mutableListOf<Pair<IntRange, Tap>>()
        LINK.findAll(paragraph).forEach { m ->
            val shown = m.value.trimEnd('.', ',', ';', ')')
            found += m.range to Tap(Kind.LINK, shown, if (shown.startsWith("www.", ignoreCase = true)) "https://$shown" else shown)
        }
        EMAIL.findAll(paragraph).filter { m -> found.none { (r, _) -> m.range.first in r } }.forEach { m ->
            found += m.range to Tap(Kind.EMAIL, m.value, "mailto:${m.value}")
        }
        PHONE.findAll(paragraph).filter { m -> found.none { (r, _) -> m.range.first in r } }.forEach { m ->
            val digits = m.value.filter { it.isDigit() }
            // A date written 2026-11-12 is not a number to call.
            if (digits.length in 7..15 && !DATE.matches(m.value.trim())) {
                found += m.range to Tap(Kind.PHONE, m.value.trim(), "tel:" + (if (m.value.trim().startsWith("+")) "+" else "") + digits)
            }
        }
        return found.sortedBy { it.first.first }.map { it.second }
    }
}

/** Checks for the notice form. Returns a text resource, or null when fine. */
object NoticeInput {
    fun titleProblem(title: String): Int? = if (title.isBlank()) mv.mns.ngo.R.string.notice_error_title else null
    fun textProblem(text: String): Int? = if (text.isBlank()) mv.mns.ngo.R.string.notice_error_text else null
}

/** Reads and posts notices; each post, change and removal is said in the organisation's history. */
class NoticesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun notices(orgId: String) = db.collection("organizations/$orgId/notices")
    private fun reads(orgId: String, id: String) = notices(orgId).document(id).collection("reads")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /** Every notice, live: pinned first, then the newest. */
    fun watch(orgId: String): Flow<Result<List<BoardNotice>>> = notices(orgId).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedWith(ORDER)
    }

    /** Whether [email] has read notice [id], live (for Home's new notices). */
    fun watchRead(orgId: String, id: String, email: String): Flow<Result<Boolean>> = reads(orgId, id).document(email).watch { it.exists() }

    /** Who has read notice [id] (for whoever may post), first readers first. */
    fun watchReads(orgId: String, id: String): Flow<Result<List<NoticeRead>>> = reads(orgId, id).watch { s ->
        s.documents.map { NoticeRead(it.id, it.getString("name").orEmpty(), it.getString("on").orEmpty()) }.sortedBy { it.on }
    }

    /** Marks notice [id] read by [actor] ([name] as said to whoever posted it), once. */
    suspend fun markRead(orgId: String, id: String, actor: Actor, name: String, today: String) {
        runCatching {
            val doc = reads(orgId, id).document(actor.email)
            if (!doc.get().await().exists()) doc.set(mapOf("name" to name, "on" to today, "at" to FieldValue.serverTimestamp())).await()
        }
    }

    /** Posts [notice], or saves its change ([isNew] false). */
    suspend fun save(orgId: String, notice: BoardNotice, isNew: Boolean, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch()
            .set(notices(orgId).document(notice.id), write(notice) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(history(orgId), historyEntry(actor, "member", if (isNew) "notice.posted" else "notice.changed", notice.title.trim()))
            .commit().await()
        ActionResult.Done
    }

    /** Takes [notice] off the board for good, with who read it. */
    suspend fun remove(orgId: String, notice: BoardNotice, actor: Actor): ActionResult = attempt(orgId, actor) {
        val read = reads(orgId, notice.id).get().await().documents
        db.batch().apply {
            read.forEach { delete(it.reference) }
            delete(notices(orgId).document(notice.id))
            set(history(orgId), historyEntry(actor, "member", "notice.removed", notice.title))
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
        /** Pinned first, then the newest posted. */
        val ORDER: Comparator<BoardNotice> = compareByDescending<BoardNotice> { it.pinned }.thenByDescending { it.postedOn }.thenByDescending { it.id }

        fun write(n: BoardNotice): Map<String, Any> = mapOf(
            "title" to n.title.trim(), "text" to n.text.trim(), "postedBy" to n.postedBy.lowercase(Locale.ROOT),
            "postedByName" to n.postedByName, "postedOn" to n.postedOn, "pinned" to n.pinned, "until" to n.until, "changedOn" to n.changedOn
        )

        fun read(id: String, d: Map<String, Any?>) = BoardNotice(
            id = id,
            title = d["title"] as? String ?: "",
            text = d["text"] as? String ?: "",
            postedBy = d["postedBy"] as? String ?: "",
            postedByName = d["postedByName"] as? String ?: "",
            postedOn = d["postedOn"] as? String ?: "",
            pinned = d["pinned"] == true,
            until = d["until"] as? String ?: "",
            changedOn = d["changedOn"] as? String ?: ""
        )
    }
}
