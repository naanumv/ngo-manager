package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.Locale

/*
 * The notice board (owner, 2026-11-12): notices to everyone in the organisation, posted by those with "Post
 * notices". Each is read paragraph by paragraph, with its phone numbers, emails and links to tap; who has read it is
 * kept, so whoever posts it sees who has. Kept at organizations/{org}/notices/{notice}, with
 * notices/{notice}/reads/{email} for each reader.
 *
 * A group's notices (owner, 2026-11-17: a committee's own notices, different from the whole organisation's board) are
 * kept under the group that posts them, at groups/{group}/board/{notice} (groups/{group}/notices is its meeting
 * notices waiting for approval), with its reads and responses. Who sees one
 * is chosen when it is posted ([NoticeAudience]): the group only, with the groups above or under it, or chosen groups.
 * Each other group it reaches gets a copy at groups/{that group}/board/{same id}, written in the same step, so each
 * person reads only the notices of groups they are in (which the database rules can check).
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
    /**
     * When it was posted, to the minute (milliseconds; owner, 2026-12-16: two notices of one day came in the wrong order,
     * and the time was not said). 0 for one posted before this was kept: its day alone is known.
     */
    val postedAt: Long = 0,
    val pinned: Boolean = false,
    val until: String = "",
    val changedOn: String = "",
    /** Who changed it last and when (milliseconds); "" and 0 for one not changed since this was kept (owner, 2026-12-13). */
    val changedByName: String = "",
    val changedAt: Long = 0,
    /** People are asked to respond (null: they are not). */
    val responding: Responding? = null,
    /** The group whose notice it is (null: the organisation's board); its reads and responses are kept there. */
    val group: String? = null,
    /** Who sees a group's notice ([NoticeAudience]), and the groups that does reach, its own included. */
    val audience: String = NoticeAudience.GROUP,
    val targets: List<String> = emptyList(),
    /** The name of the group that posted it, to say where it is from (also on a notice it posted to everyone). */
    val groupName: String = ""
) {
    /** On the board on [today]: not past its last day. */
    fun current(today: String): Boolean = until.isEmpty() || until >= today

    companion object {
        fun newId(): String = FirebaseFirestore.getInstance().collection("x").document().id
    }
}

/**
 * Who sees a group's notice (owner, 2026-11-17): the group only; it and the groups above it (the committee that set
 * it up, and so on); it and the groups under it; or groups chosen one by one. A notice for everyone goes on the
 * organisation's own board instead, for those who may post there.
 */
object NoticeAudience {
    const val GROUP = "group"
    const val UP = "up"
    const val DOWN = "down"
    const val CHOSEN = "chosen"
    val ALL = listOf(GROUP, UP, DOWN, CHOSEN)
    /** Not a group audience: the organisation's board, chosen on the form. */
    const val EVERYONE = "everyone"

    /** The groups a notice of [group] for [audience] reaches, its own first; [chosen] for [CHOSEN]; closed groups never. */
    fun targets(audience: String, group: Group, all: List<Group>, chosen: List<String> = emptyList()): List<String> {
        val open = all.filter { !it.closed }.map { it.id }.toSet()
        val others = when (audience) {
            UP -> Group.ancestorsOf(group.parent, all)
            DOWN -> Group.withBelow(group.id, all).toList()
            CHOSEN -> chosen
            else -> emptyList()
        }
        return listOf(group.id) + others.filter { it != group.id && it in open }.distinct()
    }

    /**
     * Who may post a group's notices (owner, 2026-11-17: the group decides): its chairs ([CHAIRS], the default),
     * everyone in it ([EVERYONE_IN]), or the places chosen ([PLACES]).
     */
    const val CHAIRS = "chairs"
    const val EVERYONE_IN = "everyone"
    const val PLACES = "places"

    /** The places whose holders post, for the database rules: the chosen ones, or the chairs. */
    fun posterPlaces(g: Group): List<String> = if (g.noticePosters == PLACES) g.noticePosterPlaces else g.chairs
}

/**
 * The kinds of notice (owner, 2026-12-18: a short list), each committee posting only those it is set to (the education
 * committee only class openings, say): an announcement (asks nothing), a form (asks for responses: applying, a survey,
 * a poll) or a class opening (a form whose responses ask to join classes). The kind is what the notice asks, so it is
 * never chosen apart from it. The organisation's own board posts every kind.
 */
object NoticeKinds {
    const val ANNOUNCEMENT = "announcement"
    const val FORM = "form"
    const val CLASSES = "classes"
    val ALL = listOf(ANNOUNCEMENT, FORM, CLASSES)

    fun of(r: Responding?): String = when {
        r == null -> ANNOUNCEMENT
        r.joinsClasses.isNotEmpty() -> CLASSES
        else -> FORM
    }

    /** The kinds [m] posts on the organisation's board: every kind with "Post notices", else those given one by one. */
    fun onBoard(m: Membership): List<String> =
        if (m.can(Permission.PostNotices.id)) ALL else ALL.filter { m.can("notices.$it") }

    /** The kinds [g] posts (every kind when it has not chosen, and on the board). */
    fun allowed(g: Group?): List<String> = g?.noticeKinds?.filter { it in ALL }?.ifEmpty { null } ?: ALL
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
    val fileRequired: Boolean = false,
    /**
     * Classes those who respond ask to join (owner, 2026-12-03: "we open for the classes and they apply"; 2026-12-07:
     * several, each person picking one or more), id to name; those who look after a class add each one from the responses.
     */
    val joinsClasses: List<Pair<String, String>> = emptyList(),
    /**
     * Committees whose people see the responses too (owner, 2026-12-07: a class committee adds the students it accepts,
     * though it does not post notices), group ids, at most [MAX_SHARED].
     */
    val sharedWith: List<String> = emptyList()
) {
    /** Whether new responses are taken on [today] with [count] already in. */
    fun open(today: String, count: Int): Boolean = (closesOn.isEmpty() || closesOn >= today) && (most == 0 || count < most)

    /** Whether a response already sent can still be changed on [today]: if allowed, until the last day. */
    fun changeable(today: String): Boolean = canChange && (closesOn.isEmpty() || closesOn >= today)

    companion object {
        const val MAX_FILES = 3
        /** As many committees as the database rules look through. */
        const val MAX_SHARED = 3
    }

    val form: MemberForm get() = MemberForm(questions)
}

/**
 * Someone's response: [record] the member record's answers as they were then (label -> as shown), [values] the
 * answers to the notice's own questions by field id.
 */
data class NoticeResponse(val email: String, val name: String, val record: List<Pair<String, String>>, val values: Map<String, Any>,
                          val on: String, val changedOn: String = "",
                          /** The classes they ask to join, of those the notice opened (ids). */
                          val classes: List<String> = emptyList())

/**
 * A file sent with a response (a CV, a letter, a photo), kept in the database in pieces as finance papers are: a PDF
 * as it is, or a photo made smaller on the phone. Kept at notices/{notice}/responses/{email}/files/{id}, with pieces/{n}.
 */
data class ResponseFile(val id: String, val name: String, val type: String, val size: Int, val pieces: Int, val on: String) {
    val isPdf: Boolean get() = type == FinanceDocuments.PDF
}

/**
 * Where a response stands (owner, 2026-12-18: applications and requests are followed up, like at an office): [status]
 * [RECEIVED], [HANDLING] or [DONE]; who handles it ([handlerName]; set when someone takes it), and who said so last
 * ([byName], [at] in milliseconds). Kept apart from the response (responses/{email}/handling/status), so the person who
 * sent it never changes it, and sees it.
 */
data class ResponseHandling(val status: String = RECEIVED, val handler: String = "", val handlerName: String = "",
                            val byName: String = "", val at: Long = 0) {
    companion object {
        const val RECEIVED = "received"
        const val HANDLING = "handling"
        const val DONE = "done"
        val ALL = listOf(RECEIVED, HANDLING, DONE)
    }
}

/** Who has read a notice, and when ("2026-11-12"). */
/** [at]: the moment, in milliseconds (0 for reads kept before it was), shown to the minute. */
data class NoticeRead(val email: String, val name: String, val on: String, val at: Long = 0)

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

/**
 * What one person may do with notices where they are: on the board ([group] null), or on one group's page. [mine]: the
 * groups they are in (their notices are on their board too, and answered through them); [canPostEveryone]: "Post
 * notices" on the organisation's board. Mirrors the database rules.
 */
class NoticeRights(val me: AccessEntry, val canPostEveryone: Boolean, val mine: List<Group> = emptyList(),
                   val all: List<Group> = mine, val group: Group? = null,
                   /** The kinds posted on the board ([NoticeKinds.onBoard]): every kind with "Post notices". */
                   val boardKinds: List<String> = if (canPostEveryone) NoticeKinds.ALL else emptyList()) {
    private fun groupOf(id: String?): Group? = all.firstOrNull { it.id == id } ?: mine.firstOrNull { it.id == id }

    /**
     * Whether [n] may be changed: whoever manages it, or anyone in its group when the group lets everyone change its
     * notices ([Group.noticesChangedByAll]); taking it down stays with [manages].
     */
    fun changes(n: BoardNotice): Boolean = manages(n) ||
        (groupOf(n.group)?.let { g -> g.noticesChangedByAll && !g.closed && g.includes(me) } ?: false)

    /** Whether a new notice may be posted here. */
    val canPostHere: Boolean get() = group?.postsNotices(me) ?: boardKinds.isNotEmpty()

    /**
     * A group's quiet post follows the same settings as its notices (owner, 2026-12-13: quietly or not is only about the
     * notification): taken down by its writer (still posting) or a chair; changed by them, or by anyone in the group when
     * the group lets everyone change its notices.
     */
    fun managesNote(n: Note, g: Group): Boolean = (n.author.equals(me.email, ignoreCase = true) && g.postsNotices(me)) || g.holds(g.chairs, me)
    fun changesNote(n: Note, g: Group): Boolean = managesNote(n, g) || (g.noticesChangedByAll && !g.closed && g.includes(me))

    /** Whether [n] may be changed or taken down, and its readers and responses seen: its poster (still allowed) or a chair. */
    fun manages(n: BoardNotice): Boolean {
        // On the board: "Post notices" manages every notice; one given a kind manages their own of that kind.
        val g = groupOf(n.group) ?: return (n.group == null && (canPostEveryone ||
            (n.postedBy.equals(me.email, ignoreCase = true) && NoticeKinds.of(n.responding) in boardKinds))) ||
            (n.postedBy.equals(me.email, ignoreCase = true) && canPostEveryone)
        return (n.postedBy.equals(me.email, ignoreCase = true) && (g.postsNotices(me) || canPostEveryone)) || g.holds(g.chairs, me)
    }

    /**
     * Whether everyone's responses to [n] are seen (owner, 2026-12-07): whoever manages it, those given See notice
     * responses (the organisation's own notices), the people of the committees it shares them with, and, when it opens
     * classes, those who manage classes. Mirrors the database rules.
     */
    fun seesResponses(n: BoardNotice): Boolean {
        val r = n.responding ?: return false
        return manages(n) || (n.group == null && (me.owner || Permission.SeeNoticeResponses.id in me.permissions)) ||
            r.sharedWith.any { id -> (all + mine).any { it.id == id && it.includes(me) } } ||
            (r.joinsClasses.isNotEmpty() && (me.owner || Permission.ManageClasses.id in me.permissions))
    }

    /** The group of theirs through which [n] is read and answered (null: the board's own notice, or none). */
    fun via(n: BoardNotice): String? = n.group?.let { home ->
        n.targets.ifEmpty { listOf(home) }.firstOrNull { t -> mine.any { it.id == t && it.includes(me) } }
    }
}

/** Checks for the notice form. Returns a text resource, or null when fine. */
object NoticeInput {
    /** The title as posted: the one typed, or the text's first words (owner, 2026-12-27: a title is optional, as in notes). */
    fun titleOf(title: String, text: String): String = title.trim().ifBlank {
        firstWords(text.lines().firstOrNull { it.isNotBlank() }.orEmpty())
    }
    fun textProblem(text: String): Int? = if (text.isBlank()) R.string.notice_error_text else null
}

/** Reads and posts notices; each post, change and removal is said in the organisation's history. */
class NoticesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance(), val group: String? = null) {
    private fun notices(orgId: String) =
        if (group == null) db.collection("organizations/$orgId/notices") else db.collection("organizations/$orgId/groups/$group/board")
    private fun copies(orgId: String, target: String) = db.collection("organizations/$orgId/groups/$target/board")

    /** Where [n] itself is kept, with its reads, responses and files: the board or the group that posted it. */
    fun of(n: BoardNotice): NoticesSource = if (n.group == group) this else NoticesSource(db, n.group)
    private fun reads(orgId: String, id: String) = notices(orgId).document(id).collection("reads")
    private fun responses(orgId: String, id: String) = notices(orgId).document(id).collection("responses")
    // How many have responded, kept by the database rules so a notice taking a few is never passed.
    private fun count(orgId: String, id: String) = notices(orgId).document(id).collection("count").document("total")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()
    private fun files(orgId: String, id: String, email: String) = responses(orgId, id).document(email).collection("files")
    // The ids of the files one person keeps with a response: the database rules count them against what is asked.
    private fun tally(orgId: String, id: String, email: String) = responses(orgId, id).document(email).collection("tally").document("files")

    /** The files of [email]'s response to notice [id], live, first added first. */
    fun watchFiles(orgId: String, id: String, email: String): Flow<Result<List<ResponseFile>>> = files(orgId, id, email).watch { s ->
        s.documents.map { d ->
            ResponseFile(d.id, d.getString("name").orEmpty(), d.getString("type").orEmpty(), (d.getLong("size") ?: 0L).toInt(),
                (d.getLong("pieces") ?: 0L).toInt(), d.getString("on").orEmpty())
        }.sortedWith(compareBy<ResponseFile> { it.on }.thenBy { it.id })
    }

    /** Adds a file to [actor]'s own response, in pieces, all in one step so a file is never half there. */
    suspend fun addFile(orgId: String, n: BoardNotice, name: String, type: String, bytes: ByteArray, actor: Actor, today: String,
                        via: String? = null): ActionResult =
        attempt(orgId, actor) {
            val doc = files(orgId, n.id, actor.email).document()
            val parts = FinanceDocuments.pieces(bytes)
            db.batch().apply {
                set(doc, mapOf("name" to name.take(200), "type" to type, "size" to bytes.size, "pieces" to parts.size, "on" to today,
                    "at" to FieldValue.serverTimestamp()) + viaField(via))
                // The files kept, by id, so the database rules hold each person to the number asked for.
                set(tally(orgId, n.id, actor.email), mapOf("ids" to FieldValue.arrayUnion(doc.id)), com.google.firebase.firestore.SetOptions.merge())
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
            set(tally(orgId, n.id, actor.email), mapOf("ids" to FieldValue.arrayRemove(f.id)), com.google.firebase.firestore.SetOptions.merge())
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

    /**
     * What one person sees on the board, live: the organisation's notices and those of each of [groups] (the groups
     * they are in), each once (a group's copies share its id). A group that cannot be read is left out, not the board.
     */
    fun watchBoard(orgId: String, groups: List<String>,
                   /** Someone who posts on the board, and every group: the notices they sent to chosen groups only. */
                   sentBy: String? = null, sentIn: List<String> = emptyList()): Flow<Result<List<BoardNotice>>> {
        val board = NoticesSource(db).watch(orgId)
        val sent = if (sentBy == null) emptyList() else sentIn.filter { it !in groups }.distinct().map { g -> NoticesSource(db, g).watchSentBy(orgId, sentBy) }
        if (groups.isEmpty() && sent.isEmpty()) return board
        val ofGroups = groups.distinct().map { g -> NoticesSource(db, g).watch(orgId) } + sent
        return combine(listOf(board) + ofGroups) { answers ->
            answers[0].map { onBoard -> (onBoard + answers.drop(1).flatMap { it.getOrNull().orEmpty() }).distinctBy { it.id }.sortedWith(ORDER) }
        }
    }

    /**
     * The newest 200 notices, live: pinned first, then the newest (independent review, 2026-11-17: every notice ever
     * posted was read again on each change).
     */
    fun watch(orgId: String): Flow<Result<List<BoardNotice>>> =
        notices(orgId).orderBy("postedOn", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(200).watch { s ->
        s.documents.map { read(it.id, it.getData(com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()) }.sortedWith(ORDER)
    }

    /** The notices [email] posted here (a group's board they sent to from the organisation's board), live. */
    fun watchSentBy(orgId: String, email: String): Flow<Result<List<BoardNotice>>> =
        notices(orgId).whereEqualTo("postedBy", email).watch { s ->
            s.documents.map { read(it.id, it.getData(com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()) }
                .filter { it.group == group }
        }

    /** Whether [email] has read notice [id], live (for Home's new notices). */
    fun watchRead(orgId: String, id: String, email: String): Flow<Result<Boolean>> = reads(orgId, id).document(email).watch { it.exists() }

    /** Who has read notice [id] (for whoever may post), first readers first. */
    fun watchReads(orgId: String, id: String): Flow<Result<List<NoticeRead>>> = reads(orgId, id).watch { s ->
        s.documents.map { NoticeRead(it.id, it.getString("name").orEmpty(), it.getString("on").orEmpty(), it.getTimestamp("at")?.toDate()?.time ?: 0) }
            .sortedWith(compareBy({ it.on }, { it.at }))
    }

    /** How many have responded to notice [id], live (everyone may read the number). */
    fun watchCount(orgId: String, id: String): Flow<Result<Int>> = count(orgId, id).watch { (it.getLong("n") ?: 0L).toInt() }

    private fun handling(orgId: String, id: String, email: String) = responses(orgId, id).document(email).collection("handling").document("status")

    /** Where [email]'s response to notice [id] stands, live (received, when nobody has said yet). */
    fun watchHandling(orgId: String, id: String, email: String): Flow<Result<ResponseHandling>> = handling(orgId, id, email).watch { d ->
        if (!d.exists()) ResponseHandling() else ResponseHandling(d.getString("status") ?: ResponseHandling.RECEIVED,
            d.getString("handler").orEmpty(), d.getString("handlerName").orEmpty(), d.getString("byName").orEmpty(),
            d.getTimestamp("at")?.toDate()?.time ?: 0)
    }

    /**
     * Says where [email]'s response stands: [status], handled by [handler] ("" nobody yet), said by [actor]. Those who
     * see the responses do it (the database rules agree).
     */
    suspend fun setHandling(orgId: String, id: String, email: String, status: String, handler: String, handlerName: String,
                            actor: Actor, myName: String): ActionResult = attempt(orgId, actor) {
        handling(orgId, id, email).set(mapOf("status" to status, "handler" to handler, "handlerName" to handlerName,
            "by" to actor.email, "byName" to myName, "at" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    }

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
    suspend fun respond(orgId: String, n: BoardNotice, response: NoticeResponse, actor: Actor, today: String, via: String? = null): ActionResult = attempt(orgId, actor) {
        val doc = responses(orgId, n.id).document(actor.email)
        val counter = count(orgId, n.id)
        db.runTransaction<ActionResult> { t ->
            val before = t.get(doc)
            val counted = t.get(counter)
            val fields = mapOf("name" to response.name, "record" to response.record.map { (label, value) -> mapOf("label" to label, "value" to value) },
                "values" to response.values, "classes" to response.classes, "at" to FieldValue.serverTimestamp()) + viaField(via)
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
    suspend fun markRead(orgId: String, id: String, actor: Actor, name: String, today: String, via: String? = null) {
        runCatching {
            val doc = reads(orgId, id).document(actor.email)
            if (!doc.get().await().exists()) doc.set(mapOf("name" to name, "on" to today, "at" to FieldValue.serverTimestamp()) + viaField(via)).await()
        }
    }

    // A group's notice is read and answered through a group the person is in, which the rules check.
    private fun viaField(via: String?): Map<String, Any> = if (group != null && via != null) mapOf("via" to via) else emptyMap()

    /**
     * Posts [notice], or saves its change ([before]: the notice as it was). A group's notice is copied, in the same step,
     * to each other group it reaches, and taken off those it no longer reaches.
     */
    suspend fun save(orgId: String, notice: BoardNotice, before: BoardNotice?, actor: Actor): ActionResult = attempt(orgId, actor) {
        val stamp = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())
        // Posted now: the time comes from the database's own clock, the same on every phone.
        val fields = write(notice.copy(group = group)) + stamp + (if (before == null) mapOf("postedAt" to FieldValue.serverTimestamp()) else emptyMap())
        db.batch().apply {
            set(notices(orgId).document(notice.id), fields)
            if (group != null) {
                notice.targets.filter { it != group }.forEach { t -> set(copies(orgId, t).document(notice.id), fields) }
                before?.targets.orEmpty().filter { it != group && it !in notice.targets }.forEach { t -> delete(copies(orgId, t).document(notice.id)) }
            }
            set(history(orgId), historyEntry(actor, "member", if (before == null) "notice.posted" else "notice.changed", notice.title.trim()))
            // Each change kept with who and when, as a quiet post's (owner, 2026-12-24: with a notification or quietly is
            // only how a post reaches people). Its title is its first line, so a new title shows as changed too.
            if (before != null && (before.title != notice.title || before.text != notice.text))
                set(notices(orgId).document(notice.id).collection("changes").document(), mapOf("byEmail" to actor.email,
                    "byName" to notice.changedByName, "on" to notice.changedOn, "before" to changeText(before), "after" to changeText(notice),
                    "at" to FieldValue.serverTimestamp()))
        }.commit().await()
        ActionResult.Done
    }

    private fun changeText(n: BoardNotice) = n.title.trim() + "\n" + n.text.trim()

    /** A notice's changes, newest first: who, when, and its words before and after. */
    fun watchChanges(orgId: String, id: String): Flow<Result<List<NoteChange>>> =
        notices(orgId).document(id).collection("changes").watch { s ->
            s.documents.map { d -> NoteChange(d.getString("byName").orEmpty().ifBlank { d.getString("byEmail").orEmpty() }, d.getString("on").orEmpty(),
                d.getString("before").orEmpty(), d.getString("after").orEmpty(), d.getTimestamp("at")?.seconds ?: 0L) }
                .sortedByDescending { it.at }
        }

    /** Takes [notice] off the board for good, with who read it and the responses. */
    suspend fun remove(orgId: String, notice: BoardNotice, actor: Actor): ActionResult = attempt(orgId, actor) {
        val answered = responses(orgId, notice.id).get().await().documents
        // Files sent with responses, and their pieces, go too: nothing of a removed notice is left behind.
        val sent = answered.flatMap { r -> files(orgId, notice.id, r.id).get().await().documents }
        // Each file with its pieces in one batch: the database rules take pieces off only with their file (round 4).
        val withPieces = sent.map { f -> f.reference.collection("pieces").get().await().documents.map { it.reference } + f.reference }
        withPieces.chunked(40).forEach { some -> db.batch().apply { some.flatten().forEach { delete(it) } }.commit().await() }
        val read = (reads(orgId, notice.id).get().await().documents + answered +
            notices(orgId).document(notice.id).collection("changes").get().await().documents).map { it.reference } +
            answered.map { tally(orgId, notice.id, it.id) }
        read.chunked(400).forEach { chunk -> db.batch().apply { chunk.forEach { delete(it) } }.commit().await() }
        db.batch().apply {
            delete(count(orgId, notice.id))
            if (group != null) notice.targets.filter { it != group }.forEach { t -> delete(copies(orgId, t).document(notice.id)) }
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
        /** Pinned first, then the newest posted: by day, then by the time it was posted (one just posted is newest). */
        val ORDER: Comparator<BoardNotice> = compareByDescending<BoardNotice> { it.pinned }.thenByDescending { it.postedOn }
            .thenByDescending { it.postedAt }.thenByDescending { it.id }

        fun write(n: BoardNotice): Map<String, Any?> = mapOf(
            "title" to n.title.trim(), "text" to n.text.trim(), "postedBy" to n.postedBy.lowercase(Locale.ROOT),
            "postedByName" to n.postedByName, "postedOn" to n.postedOn, "pinned" to n.pinned, "until" to n.until, "changedOn" to n.changedOn,
            "changedByName" to n.changedByName, "changedAt" to n.changedAt,
            "groupName" to n.groupName,
            // Kept as it was when a notice is changed (a new one is given the time by [save]).
            "postedAt" to n.postedAt.takeIf { it > 0 }?.let { com.google.firebase.Timestamp(java.util.Date(it)) },
            "responding" to n.responding?.let { r ->
                mapOf("fromRecord" to r.fromRecord, "questions" to FormFields.toStored(r.questions), "closesOn" to r.closesOn, "most" to r.most,
                    "canChange" to r.canChange, "files" to r.files.coerceIn(0, Responding.MAX_FILES), "filesAsk" to r.filesAsk.trim(),
                    "fileRequired" to (r.fileRequired && r.files > 0), "joinsClasses" to r.joinsClasses.map { (id, name) -> mapOf("id" to id, "name" to name.trim()) },
                    "sharedWith" to r.sharedWith.distinct().take(Responding.MAX_SHARED))
            }
        ) + (n.group?.let { g -> mapOf("from" to g, "audience" to n.audience, "targets" to (listOf(g) + n.targets).distinct()) } ?: emptyMap())

        fun readResponse(email: String, d: Map<String, Any?>) = NoticeResponse(
            email = email,
            name = d["name"] as? String ?: "",
            record = (d["record"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { (it["label"] as? String).orEmpty() to (it["value"] as? String).orEmpty() },
            values = (d["values"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v != null) k to v else null }.toMap(),
            on = d["on"] as? String ?: "",
            changedOn = d["changedOn"] as? String ?: "",
            classes = (d["classes"] as? List<*>).orEmpty().filterIsInstance<String>()
        )

        fun read(id: String, d: Map<String, Any?>) = BoardNotice(
            id = id,
            title = d["title"] as? String ?: "",
            text = d["text"] as? String ?: "",
            postedBy = d["postedBy"] as? String ?: "",
            postedByName = d["postedByName"] as? String ?: "",
            postedOn = d["postedOn"] as? String ?: "",
            // Read with the time estimated while the database has not confirmed it yet, so one just posted is first at once.
            postedAt = (d["postedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L,
            pinned = d["pinned"] == true,
            until = d["until"] as? String ?: "",
            changedOn = d["changedOn"] as? String ?: "",
            changedByName = d["changedByName"] as? String ?: "",
            changedAt = (d["changedAt"] as? Number)?.toLong() ?: 0L,
            responding = (d["responding"] as? Map<*, *>)?.let { r ->
                Responding((r["fromRecord"] as? List<*>).orEmpty().filterIsInstance<String>(), FormFields.fromStored(r["questions"]),
                    r["closesOn"] as? String ?: "", (r["most"] as? Number)?.toInt() ?: 0,
                    // A notice from before this setting lets responses change, as it did then.
                    canChange = r["canChange"] != false, files = ((r["files"] as? Number)?.toInt() ?: 0).coerceIn(0, Responding.MAX_FILES),
                    filesAsk = r["filesAsk"] as? String ?: "", fileRequired = r["fileRequired"] == true,
                    // One class, as notices kept it before several could be opened.
                    joinsClasses = (r["joinsClasses"] as? List<*>)?.filterIsInstance<Map<*, *>>()?.mapNotNull { c ->
                        (c["id"] as? String)?.takeIf { it.isNotEmpty() }?.let { it to (c["name"] as? String).orEmpty() } }
                        ?: listOfNotNull((r["joinsClass"] as? String)?.takeIf { it.isNotEmpty() }?.let { it to (r["joinsClassName"] as? String).orEmpty() }),
                    sharedWith = (r["sharedWith"] as? List<*>).orEmpty().filterIsInstance<String>())
            },
            group = d["from"] as? String,
            audience = d["audience"] as? String ?: NoticeAudience.GROUP,
            targets = (d["targets"] as? List<*>).orEmpty().filterIsInstance<String>(),
            groupName = d["groupName"] as? String ?: ""
        )
    }
}
