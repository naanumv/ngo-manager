package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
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
    val changedOn: String = "",
    /** People are asked to respond (null: they are not). */
    val responding: Responding? = null
) {
    /** On the board on [today]: not past its last day. */
    fun current(today: String): Boolean = until.isEmpty() || until >= today

    companion object {
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id
    }
}

/**
 * Asking people to respond to a notice (owner, 2026-11-12: a form that fills in what the member record already says).
 * [fromRecord]: the member form's fields filled in from each responder's own record, as it is when they respond;
 * [questions]: asked for this notice only; [closesOn]: the last day to respond ("" none); [most]: how many responses
 * it takes (0: no limit; the database counts them, so it is never passed).
 */
data class Responding(
    val fromRecord: List<String> = emptyList(),
    val questions: List<FormField> = emptyList(),
    val closesOn: String = "",
    val most: Int = 0,
    /** Whether a response, once sent, may be changed (owner, 2026-11-17: whoever posts decides). */
    val canChange: Boolean = true,
    /** How many files a response may have (a CV, a letter, a photo): 0 asks for none, at most [MAX_FILES]. */
    val files: Int = 0,
    /** What to attach, in the poster's words ("Your CV and a cover letter"). */
    val filesAsk: String = "",
    /** At least one file is needed to send. */
    val fileRequired: Boolean = false
) {
    /** Whether new responses are taken on [today] with [count] already in. */
    fun open(today: String, count: Int): Boolean = (closesOn.isEmpty() || closesOn >= today) && (most == 0 || count < most)

    /** Whether a response already sent can still be changed on [today]: if allowed, until the last day. */
    fun changeable(today: String): Boolean = canChange && (closesOn.isEmpty() || closesOn >= today)

    companion object {
        const val MAX_FILES = 3
    }

    val form: MemberForm get() = MemberForm(questions)
}

/**
 * Someone's response: [record] the member record's answers as they were then (label -> as shown), [values] the
 * answers to the notice's own questions by field id.
 */
data class NoticeResponse(val email: String, val name: String, val record: List<Pair<String, String>>, val values: Map<String, Any>,
                          val on: String, val changedOn: String = "")

/**
 * A file sent with a response (a CV, a letter, a photo), kept in the database in pieces as finance papers are: a PDF
 * as it is, or a photo made smaller on the phone. Kept at notices/{notice}/responses/{email}/files/{id}, with pieces/{n}.
 */
data class ResponseFile(val id: String, val name: String, val type: String, val size: Int, val pieces: Int, val on: String) {
    val isPdf: Boolean get() = type == FinanceDocuments.PDF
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
    fun titleProblem(title: String): Int? = if (title.isBlank()) R.string.notice_error_title else null
    fun textProblem(text: String): Int? = if (text.isBlank()) R.string.notice_error_text else null
}

/** Reads and posts notices; each post, change and removal is said in the organisation's history. */
class NoticesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun notices(orgId: String) = db.collection("organizations/$orgId/notices")
    private fun reads(orgId: String, id: String) = notices(orgId).document(id).collection("reads")
    private fun responses(orgId: String, id: String) = notices(orgId).document(id).collection("responses")
    // How many have responded, kept by the database rules so a notice taking a few is never passed.
    private fun count(orgId: String, id: String) = notices(orgId).document(id).collection("count").document("total")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()
    private fun files(orgId: String, id: String, email: String) = responses(orgId, id).document(email).collection("files")

    /** The files of [email]'s response to notice [id], live, first added first. */
    fun watchFiles(orgId: String, id: String, email: String): Flow<Result<List<ResponseFile>>> = files(orgId, id, email).watch { s ->
        s.documents.map { d ->
            ResponseFile(d.id, d.getString("name").orEmpty(), d.getString("type").orEmpty(), (d.getLong("size") ?: 0L).toInt(),
                (d.getLong("pieces") ?: 0L).toInt(), d.getString("on").orEmpty())
        }.sortedWith(compareBy<ResponseFile> { it.on }.thenBy { it.id })
    }

    /** Adds a file to [actor]'s own response, in pieces, all in one step so a file is never half there. */
    suspend fun addFile(orgId: String, n: BoardNotice, name: String, type: String, bytes: ByteArray, actor: Actor, today: String): ActionResult =
        attempt(orgId, actor) {
            val doc = files(orgId, n.id, actor.email).document()
            val parts = FinanceDocuments.pieces(bytes)
            db.batch().apply {
                set(doc, mapOf("name" to name.take(200), "type" to type, "size" to bytes.size, "pieces" to parts.size, "on" to today,
                    "at" to FieldValue.serverTimestamp()))
                parts.forEachIndexed { i, p -> set(doc.collection("pieces").document("$i"), mapOf("data" to com.google.firebase.firestore.Blob.fromBytes(p))) }
            }.commit().await()
            ActionResult.Done
        }

    /** Takes a file off [actor]'s own response (while it may still be changed). */
    suspend fun removeFile(orgId: String, n: BoardNotice, f: ResponseFile, actor: Actor): ActionResult = attempt(orgId, actor) {
        val doc = files(orgId, n.id, actor.email).document(f.id)
        db.batch().apply {
            (0 until f.pieces).forEach { delete(doc.collection("pieces").document("$it")) }
            delete(doc)
        }.commit().await()
        ActionResult.Done
    }

    /** The bytes of [f], sent with [email]'s response to notice [id], its pieces joined. */
    suspend fun file(orgId: String, id: String, email: String, f: ResponseFile): Result<ByteArray> = runCatching {
        val pieces = files(orgId, id, email).document(f.id).collection("pieces").get().await().documents
            .sortedBy { it.id.toIntOrNull() ?: 0 }.mapNotNull { it.getBlob("data")?.toBytes() }
        check(pieces.size == f.pieces) { "missing pieces" }
        FinanceDocuments.joined(pieces)
    }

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

    /** How many have responded to notice [id], live (everyone may read the number). */
    fun watchCount(orgId: String, id: String): Flow<Result<Int>> = count(orgId, id).watch { (it.getLong("n") ?: 0L).toInt() }

    /** [email]'s own response to notice [id], or null. */
    fun watchMyResponse(orgId: String, id: String, email: String): Flow<Result<NoticeResponse?>> =
        responses(orgId, id).document(email).watch { if (it.exists()) readResponse(it.id, it.data.orEmpty()) else null }

    /** Everyone's responses to notice [id] (for whoever may post), first first. */
    fun watchResponses(orgId: String, id: String): Flow<Result<List<NoticeResponse>>> = responses(orgId, id).watch { s ->
        s.documents.map { readResponse(it.id, it.data.orEmpty()) }.sortedBy { it.on }
    }

    /**
     * [actor]'s response sent, or changed when they had sent one. A new one is counted in the same step, so that when
     * the notice takes only a few, the last place goes to one person only.
     */
    suspend fun respond(orgId: String, n: BoardNotice, response: NoticeResponse, actor: Actor, today: String): ActionResult = attempt(orgId, actor) {
        val doc = responses(orgId, n.id).document(actor.email)
        val counter = count(orgId, n.id)
        db.runTransaction<ActionResult> { t ->
            val before = t.get(doc)
            val counted = t.get(counter)
            val fields = mapOf("name" to response.name, "record" to response.record.map { (label, value) -> mapOf("label" to label, "value" to value) },
                "values" to response.values, "at" to FieldValue.serverTimestamp())
            if (before.exists()) {
                if (n.responding?.changeable(today) != true) return@runTransaction ActionResult.Problem(R.string.notice_respond_closed)
                t.update(doc, fields + mapOf("changedOn" to today))
            } else {
                val now = (counted.getLong("n") ?: 0L).toInt()
                if (n.responding?.open(today, now) != true) return@runTransaction ActionResult.Problem(R.string.notice_respond_closed)
                t.set(doc, fields + mapOf("on" to today, "changedOn" to ""))
                t.set(counter, mapOf("n" to now + 1))
            }
            ActionResult.Done
        }.await()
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

    /** Takes [notice] off the board for good, with who read it and the responses. */
    suspend fun remove(orgId: String, notice: BoardNotice, actor: Actor): ActionResult = attempt(orgId, actor) {
        val answered = responses(orgId, notice.id).get().await().documents
        // Files sent with responses, and their pieces, go too: nothing of a removed notice is left behind.
        val sent = answered.flatMap { r -> files(orgId, notice.id, r.id).get().await().documents }
        val pieces = sent.flatMap { f -> f.reference.collection("pieces").get().await().documents }
        val read = pieces + sent + reads(orgId, notice.id).get().await().documents + answered
        read.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { delete(it.reference) } }.commit().await() }
        db.batch().apply {
            delete(count(orgId, notice.id))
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

        fun write(n: BoardNotice): Map<String, Any?> = mapOf(
            "title" to n.title.trim(), "text" to n.text.trim(), "postedBy" to n.postedBy.lowercase(Locale.ROOT),
            "postedByName" to n.postedByName, "postedOn" to n.postedOn, "pinned" to n.pinned, "until" to n.until, "changedOn" to n.changedOn,
            "responding" to n.responding?.let { r ->
                mapOf("fromRecord" to r.fromRecord, "questions" to FormFields.toStored(r.questions), "closesOn" to r.closesOn, "most" to r.most,
                    "canChange" to r.canChange, "files" to r.files.coerceIn(0, Responding.MAX_FILES), "filesAsk" to r.filesAsk.trim(),
                    "fileRequired" to (r.fileRequired && r.files > 0))
            }
        )

        fun readResponse(email: String, d: Map<String, Any?>) = NoticeResponse(
            email = email,
            name = d["name"] as? String ?: "",
            record = (d["record"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { (it["label"] as? String).orEmpty() to (it["value"] as? String).orEmpty() },
            values = (d["values"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v != null) k to v else null }.toMap(),
            on = d["on"] as? String ?: "",
            changedOn = d["changedOn"] as? String ?: ""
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
            changedOn = d["changedOn"] as? String ?: "",
            responding = (d["responding"] as? Map<*, *>)?.let { r ->
                Responding((r["fromRecord"] as? List<*>).orEmpty().filterIsInstance<String>(), FormFields.fromStored(r["questions"]),
                    r["closesOn"] as? String ?: "", (r["most"] as? Number)?.toInt() ?: 0,
                    // A notice from before this setting lets responses change, as it did then.
                    canChange = r["canChange"] != false, files = ((r["files"] as? Number)?.toInt() ?: 0).coerceIn(0, Responding.MAX_FILES),
                    filesAsk = r["filesAsk"] as? String ?: "", fileRequired = r["fileRequired"] == true)
            }
        )
    }
}
