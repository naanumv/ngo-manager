package mv.mns.ngo.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * One receiver's side of a task (or everyone's, when done together): where it stands, the date agreed with them when it
 * differs from the task's ([due]: more time given), the date they asked for ([asked]), their last words ([note]) and
 * when they last answered ([at], the server's time).
 */
data class TaskPart(val status: String = WorkTask.ASSIGNED, val due: String = "", val asked: String = "", val note: String = "", val at: Date? = null,
                    /** The checklist's steps ticked in this part (their places in [WorkTask.checklist]). */
                    val checked: List<Int> = emptyList())

/**
 * Where a task came from: a meeting of a committee, and the decision it carries out ([decision]: its id, "" when given
 * from the meeting without one). One record, whether given from Tasks or from a meeting (owner, 2026-12-18).
 */
data class TaskSource(val group: String, val meeting: String, val decision: String = "")

/**
 * A task (owner, 2026-12-18), given as offices, ministries and schools give work: to oneself, to people of a committee,
 * or to anyone by those allowed; each receiver accepts or declines, works, may say they are stuck or ask for more time,
 * and submits it as done; the giver approves or sends it back. [mode]: [EACH] (everyone does it, each with their own
 * part) or [TOGETHER] (one part, done once). Nothing is removed: a task is cancelled with a reason.
 */
data class WorkTask(
    val id: String,
    val title: String,
    val details: String = "",
    val priority: String = NORMAL,
    val due: String = "",
    /** The committee it was given in ("" for one's own task or one given across the organisation). */
    val group: String = "",
    val giver: String = "",
    val giverName: String = "",
    val to: List<String> = emptyList(),
    val toNames: List<String> = emptyList(),
    val mode: String = EACH,
    val parts: Map<String, TaskPart> = emptyMap(),
    val source: TaskSource? = null,
    val cancelled: Boolean = false,
    val createdAt: Date? = null,
    /** Its steps, written by the giver; each part ticks its own. */
    val checklist: List<String> = emptyList(),
    /** It comes again once done: [WEEKLY], [MONTHLY], [YEARLY], or "" (once). */
    val repeat: String = "",
    /** The first task of a repeating series ("" for the first itself, or a task given once). */
    val series: String = ""
) {
    fun partKey(email: String) = if (mode == TOGETHER) ALL else email
    fun partOf(email: String): TaskPart = parts[partKey(email)] ?: TaskPart()
    /** The date [email] must finish by: the one agreed with them, or the task's. */
    fun dueOf(email: String): String = partOf(email).due.ifEmpty { due }
    fun nameOf(email: String): String = toNames.getOrNull(to.indexOf(email))?.ifBlank { null } ?: email
    /** The parts the giver follows: each receiver's, or the one shared part. */
    val keys: List<String> get() = if (mode == TOGETHER) listOf(ALL) else to
    /** One's own task: given by oneself to oneself only. */
    val personal: Boolean get() = to == listOf(giver)

    companion object {
        const val NORMAL = "normal"
        const val HIGH = "high"
        const val URGENT = "urgent"
        const val WEEKLY = "weekly"
        const val MONTHLY = "monthly"
        const val YEARLY = "yearly"
        const val EACH = "each"
        const val TOGETHER = "together"
        const val ALL = "all"

        const val ASSIGNED = "assigned"
        const val ACCEPTED = "accepted"
        const val DECLINED = "declined"
        const val WORKING = "working"
        const val STUCK = "stuck"
        const val MORE_TIME = "more_time"
        const val SUBMITTED = "submitted"
        const val DONE = "done"
        const val RETURNED = "returned"

        /** What a receiver may answer (the database rules take only these from them). */
        val RECEIVER_ANSWERS = listOf(ACCEPTED, DECLINED, WORKING, STUCK, MORE_TIME, SUBMITTED)
        /** Still to be done by the receiver. */
        val OPEN = setOf(ASSIGNED, ACCEPTED, WORKING, STUCK, MORE_TIME, RETURNED)
    }
}

/** One step in a task's timeline: who did what, when, with their words and a date (a new due date, for example). */
data class TaskStep(val id: String, val name: String, val kind: String, val note: String, val date: String, val at: Date?) {
    companion object {
        const val GIVEN = "given"
        const val CHANGED = "changed"
        const val CANCELLED = "cancelled"
        const val COMMENT = "comment"
        /** The giver gave the more time asked (its date in [date]), or did not. */
        const val MORE_TIME_GIVEN = "more_time_given"
        const val MORE_TIME_REFUSED = "more_time_refused"
        /** The giver reminded someone of their part. */
        const val REMINDED = "reminded"
    }
}

/**
 * Working out where tasks stand, for lists, Home and those who supervise. [today] is "yyyy-MM-dd".
 */
object TaskMath {
    /** Late: still open after its date. */
    fun late(t: WorkTask, email: String, today: String): Boolean =
        !t.cancelled && t.partOf(email).status in WorkTask.OPEN && t.dueOf(email).isNotEmpty() && t.dueOf(email) < today

    /** Tasks given to [me] that are still mine to do, the most pressing first (late, then by date, then priority). */
    fun myOpen(tasks: List<WorkTask>, me: String, today: String): List<WorkTask> =
        tasks.filter { !it.cancelled && me in it.to && it.partOf(me).status in WorkTask.OPEN }
            .sortedWith(compareByDescending<WorkTask> { late(it, me, today) }
                .thenBy { it.dueOf(me).ifEmpty { "9999" } }.thenBy { priorityRank(it.priority) }.thenBy { it.title })

    /** Tasks given to [me] I have not answered yet (accept or decline), or sent back to me: they wait for me on Home. */
    fun toAnswer(tasks: List<WorkTask>, me: String): List<WorkTask> =
        tasks.filter { !it.cancelled && me in it.to && !it.personal && it.partOf(me).status in setOf(WorkTask.ASSIGNED, WorkTask.RETURNED) }

    /**
     * Parts of tasks [me] gave that need the giver now: submitted (to approve or send back), more time asked, stuck, or
     * declined. Each as the task and the part's key.
     */
    fun forGiver(tasks: List<WorkTask>, me: String): List<Pair<WorkTask, String>> =
        tasks.filter { !it.cancelled && it.giver == me && !it.personal }.flatMap { t ->
            t.keys.filter { t.parts[it]?.status in setOf(WorkTask.SUBMITTED, WorkTask.MORE_TIME, WorkTask.STUCK, WorkTask.DECLINED) }.map { t to it }
        }

    /** How a task stands for its giver: how many parts are done, of how many, and how many are late. */
    fun progress(t: WorkTask, today: String): Triple<Int, Int, Int> {
        val active = t.keys.filter { t.parts[it]?.status != WorkTask.DECLINED }
        return Triple(active.count { t.parts[it]?.status == WorkTask.DONE }, active.size,
            active.count { key -> if (t.mode == WorkTask.TOGETHER) t.to.any { late(t, it, today) } else late(t, key, today) })
    }

    /**
     * [email]'s record: of their parts approved as done, how many were submitted by their date (the server's time of
     * submitting, so it cannot be claimed). Seen by themselves and those who supervise them. Null: nothing finished yet.
     */
    fun onTime(tasks: List<WorkTask>, email: String): Pair<Int, Int>? {
        val done = tasks.filter { email in it.to && !it.personal && it.partOf(email).status == WorkTask.DONE }
        if (done.isEmpty()) return null
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
        return done.count { t -> val at = t.partOf(email).at; t.dueOf(email).isEmpty() || (at != null && day.format(at) <= t.dueOf(email)) } to done.size
    }

    fun priorityRank(p: String) = when (p) { WorkTask.URGENT -> 0; WorkTask.HIGH -> 1; else -> 2 }

    /** Finished for everyone: every part done (or declined), so a repeating task comes again. */
    fun finished(t: WorkTask): Boolean = !t.cancelled && t.keys.all { t.parts[it]?.status in setOf(WorkTask.DONE, WorkTask.DECLINED) } &&
        t.keys.any { t.parts[it]?.status == WorkTask.DONE }

    /**
     * The date of a repeating task's next time: one period after its date (or after [today] without one). A month later
     * keeps the day where it can ("31 Jan" comes again on the last day of February).
     */
    fun nextDue(due: String, repeat: String, today: String): String {
        val from = java.time.LocalDate.parse(due.ifEmpty { today })
        return when (repeat) {
            WorkTask.WEEKLY -> from.plusWeeks(1)
            WorkTask.YEARLY -> from.plusYears(1)
            else -> from.plusMonths(1)
        }.toString()
    }

    /** How one person stands in the tasks given to them: open, late, and their on-time record. */
    data class PersonLoad(val email: String, val name: String, val open: Int, val late: Int, val onTime: Pair<Int, Int>?)

    /**
     * For those who supervise (a committee's chairs, or "See and manage all tasks"), as task systems at work show it:
     * what is late, due within a week, stuck, waiting for approval and asking for more time, and each person's load.
     */
    data class Overview(
        val late: List<WorkTask>, val thisWeek: List<WorkTask>, val stuck: List<WorkTask>, val toReview: List<WorkTask>,
        val moreTime: List<WorkTask>, val people: List<PersonLoad>
    )

    fun overview(tasks: List<WorkTask>, today: String): Overview {
        val open = tasks.filter { !it.cancelled && !it.personal }
        fun any(t: WorkTask, statuses: Set<String>) = t.keys.any { t.parts[it]?.status in statuses }
        val weekEnd = java.time.LocalDate.parse(today).plusDays(7).toString()
        val people = open.flatMap { t -> t.to.map { it to t.nameOf(it) } }.distinctBy { it.first }.map { (email, name) ->
            val theirs = open.filter { email in it.to }
            PersonLoad(email, name, theirs.count { it.partOf(email).status in WorkTask.OPEN }, theirs.count { late(it, email, today) }, onTime(tasks, email))
        }.sortedWith(compareByDescending<PersonLoad> { it.late }.thenByDescending { it.open }.thenBy { it.name.lowercase() })
        return Overview(
            late = open.filter { t -> t.to.any { late(t, it, today) } }.sortedBy { it.due },
            thisWeek = open.filter { t -> t.to.any { e -> !late(t, e, today) && t.partOf(e).status in WorkTask.OPEN && t.dueOf(e).let { it.isNotEmpty() && it <= weekEnd } } }
                .sortedBy { it.due },
            stuck = open.filter { any(it, setOf(WorkTask.STUCK)) },
            toReview = open.filter { any(it, setOf(WorkTask.SUBMITTED)) },
            moreTime = open.filter { any(it, setOf(WorkTask.MORE_TIME)) },
            people = people)
    }

    /** How many tasks each person has open among [tasks] (shown beside their name when giving one). */
    fun openCounts(tasks: List<WorkTask>): Map<String, Int> =
        tasks.filter { !it.cancelled }.flatMap { t -> t.to.filter { t.partOf(it).status in WorkTask.OPEN } }.groupingBy { it }.eachCount()

    /** Whether [me] may give tasks in [group] (the database rules check the same). */
    fun givesIn(group: Group, me: AccessEntry): Boolean = !group.closed &&
        if (group.taskGivers == NoticeAudience.EVERYONE_IN) group.includes(me) else group.holds(group.taskGiverPlacesNow, me)
}

/** Reads and writes tasks (organizations/{org}/tasks, each with its timeline in log). */
class TasksSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun tasks(orgId: String) = db.collection("organizations/$orgId/tasks")

    /** Tasks given to [email], live. */
    fun watchMine(orgId: String, email: String): Flow<Result<List<WorkTask>>> = tasks(orgId).whereArrayContains("to", email).watch { list(it.documents) }

    /** Tasks [email] gave, live. */
    fun watchGiven(orgId: String, email: String): Flow<Result<List<WorkTask>>> = tasks(orgId).whereEqualTo("giver", email).watch { list(it.documents) }

    /** A committee's tasks, for its chairs, live. */
    fun watchGroup(orgId: String, group: String): Flow<Result<List<WorkTask>>> = tasks(orgId).whereEqualTo("group", group).watch { list(it.documents) }

    /** Every task, for those given "See and manage all tasks", live. */
    fun watchAll(orgId: String): Flow<Result<List<WorkTask>>> = tasks(orgId).orderBy("createdAt", Query.Direction.DESCENDING).watch { list(it.documents) }

    /** A task's timeline, oldest first, live. */
    fun watchSteps(orgId: String, task: String): Flow<Result<List<TaskStep>>> =
        tasks(orgId).document(task).collection("log").orderBy("at").watch { s ->
            s.documents.map { d ->
                TaskStep(d.id, d.getString("name").orEmpty(), d.getString("kind").orEmpty(), d.getString("note").orEmpty(),
                    d.getString("date").orEmpty(), d.getTimestamp("at")?.toDate())
            }
        }

    /** Gives a new task, its timeline starting with who gave it. */
    suspend fun give(orgId: String, t: WorkTask, actor: Actor, name: String): Pair<ActionResult, String?> {
        val ref = tasks(orgId).document()
        val result = attempt(orgId, actor) {
            db.batch()
                .set(ref, stored(t.copy(giver = actor.email, giverName = name), actor) + ("createdAt" to FieldValue.serverTimestamp()))
                .set(ref.collection("log").document(), step(actor, name, TaskStep.GIVEN, "", t.due))
                .commit().await()
            // One's own task tells nobody.
            if (t.to != listOf(actor.email)) Push.tell(orgId, Push.TASK, ref.id, TELL_GIVEN)
        }
        return result to ref.id.takeIf { result == ActionResult.Done }
    }

    /**
     * A receiver's answer for their part ([status] one of [WorkTask.RECEIVER_ANSWERS]), with their words and, when asking
     * for more time, the date they ask for. In a transaction, so two receivers of a shared task never undo each other.
     */
    suspend fun answer(orgId: String, taskId: String, status: String, note: String, asked: String, actor: Actor, name: String): ActionResult =
        attempt(orgId, actor) {
            val ref = tasks(orgId).document(taskId)
            db.runTransaction { tr ->
                val snap = tr.get(ref)
                val t = taskOf(snap)
                val key = t.partKey(actor.email)
                val before = t.parts[key] ?: TaskPart()
                val part = TaskPart(status, before.due, if (status == WorkTask.MORE_TIME) asked else "", note.trim().take(1000), checked = before.checked)
                tr.update(ref, mapOf("parts" to rawParts(snap) + (key to storedPart(part, now = true)),
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                tr.set(ref.collection("log").document(), step(actor, name, status, note, if (status == WorkTask.MORE_TIME) asked else ""))
            }.await()
            Push.tell(orgId, Push.TASK, taskId, TELL_ANSWERED)
        }

    /**
     * A receiver ticks (or unticks) the checklist's steps in their part. Not an answer: its time is not touched, so "on
     * time" stays when they submit.
     */
    suspend fun tick(orgId: String, taskId: String, checked: List<Int>, actor: Actor): ActionResult = attempt(orgId, actor) {
        val ref = tasks(orgId).document(taskId)
        db.runTransaction { tr ->
            val snap = tr.get(ref)
            val t = taskOf(snap)
            val key = t.partKey(actor.email)
            val before = t.parts[key] ?: TaskPart()
            val part = storedPart(before.copy(checked = checked.distinct().sorted().filter { it in t.checklist.indices }), now = false)
            tr.update(ref, mapOf("parts" to rawParts(snap) + (key to part), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
        }.await()
    }

    /**
     * The giver's decision on one part: approve ([WorkTask.DONE]), send back ([WorkTask.RETURNED]), or answer a request
     * for more time ([moreTime] true: the date asked becomes that part's date; false: refused, back to working).
     */
    suspend fun decide(orgId: String, taskId: String, key: String, status: String, note: String, actor: Actor, name: String,
                       moreTime: Boolean? = null): ActionResult = attempt(orgId, actor) {
        val ref = tasks(orgId).document(taskId)
        val done = db.runTransaction { tr ->
            val snap = tr.get(ref)
            val t = taskOf(snap)
            val before = t.parts[key] ?: TaskPart()
            val part = when (moreTime) {
                true -> before.copy(status = WorkTask.WORKING, due = before.asked, asked = "", note = note.trim().take(1000))
                false -> before.copy(status = WorkTask.WORKING, asked = "", note = note.trim().take(1000))
                null -> before.copy(status = status, note = note.trim().take(1000))
            }
            val kept = (snap.get("parts") as? Map<*, *>)?.get(key)
            tr.update(ref, mapOf("parts" to rawParts(snap) + (key to storedPart(part, now = false, keepAt = kept)),
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            val kind = when (moreTime) { true -> TaskStep.MORE_TIME_GIVEN; false -> TaskStep.MORE_TIME_REFUSED; null -> status }
            val who = if (key == WorkTask.ALL) "" else t.nameOf(key)
            tr.set(ref.collection("log").document(), step(actor, name, kind, listOf(who, note.trim()).filter { it.isNotEmpty() }.joinToString(": "),
                if (moreTime == true) before.asked else ""))
            t.copy(parts = t.parts + (key to part))
        }.await()
        Push.tell(orgId, Push.TASK, taskId, TELL_DECIDED, key)
        // A repeating task, now finished for everyone, comes again: the same task one period later.
        if (done.repeat.isNotEmpty() && TaskMath.finished(done)) {
            val next = done.copy(due = TaskMath.nextDue(done.due, done.repeat, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(Date())),
                parts = emptyMap(), source = null, series = done.series.ifEmpty { done.id })
            give(orgId, next, actor, name)
        }
    }

    /** The giver changes what the task is, its date, priority or who it is for (a receiver taken off loses their part). */
    suspend fun change(orgId: String, t: WorkTask, actor: Actor, name: String): ActionResult = attempt(orgId, actor) {
        val ref = tasks(orgId).document(t.id)
        db.runTransaction { tr ->
            val kept = rawParts(tr.get(ref)).filterKeys { it == WorkTask.ALL || it in t.to }
            tr.update(ref, mapOf("title" to t.title.trim().take(200), "details" to t.details.trim().take(4000), "priority" to t.priority,
                "due" to t.due, "to" to t.to, "toNames" to t.toNames.map { it.take(120) }, "parts" to kept,
                "checklist" to t.checklist.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(30), "repeat" to t.repeat,
                "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            tr.set(ref.collection("log").document(), step(actor, name, TaskStep.CHANGED, "", t.due))
        }.await()
        Push.tell(orgId, Push.TASK, t.id, TELL_CHANGED)
    }

    /** Cancels a task (it is kept, with the reason, never removed). */
    suspend fun cancel(orgId: String, taskId: String, reason: String, actor: Actor, name: String): ActionResult = attempt(orgId, actor) {
        val ref = tasks(orgId).document(taskId)
        db.batch()
            .update(ref, mapOf("cancelled" to true, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
            .set(ref.collection("log").document(), step(actor, name, TaskStep.CANCELLED, reason, ""))
            .commit().await()
        Push.tell(orgId, Push.TASK, taskId, TELL_CANCELLED)
    }

    /**
     * The giver reminds one person (or everyone, for a shared part) of their part: in the timeline, and a notification
     * through the helper server, which sends one reminder a day at most.
     */
    suspend fun remind(orgId: String, t: WorkTask, key: String, actor: Actor, name: String): ActionResult = attempt(orgId, actor) {
        tasks(orgId).document(t.id).collection("log").document()
            .set(step(actor, name, TaskStep.REMINDED, if (key == WorkTask.ALL) "" else t.nameOf(key), "")).await()
        Push.tell(orgId, Push.TASK, t.id, TELL_REMINDED, key)
    }

    /** Words added to the timeline by the giver or a receiver: the conversation stays with the task. */
    suspend fun comment(orgId: String, taskId: String, note: String, actor: Actor, name: String): ActionResult = attempt(orgId, actor) {
        tasks(orgId).document(taskId).collection("log").document().set(step(actor, name, TaskStep.COMMENT, note, "")).await()
        Push.tell(orgId, Push.TASK, taskId, TELL_COMMENT)
    }

    private fun step(actor: Actor, name: String, kind: String, note: String, date: String): Map<String, Any> = mapOf(
        "by" to actor.uid, "name" to name.take(120), "kind" to kind, "note" to note.trim().take(2000), "date" to date,
        "at" to FieldValue.serverTimestamp())

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun stored(t: WorkTask, actor: Actor): Map<String, Any> = buildMap {
        put("title", t.title.trim().take(200))
        put("details", t.details.trim().take(4000))
        put("priority", t.priority)
        put("due", t.due)
        put("group", t.group)
        put("giver", t.giver)
        put("giverName", t.giverName.take(120))
        put("to", t.to)
        put("toNames", t.toNames.map { it.take(120) })
        put("mode", t.mode)
        put("parts", emptyMap<String, Any>())
        t.source?.let { put("source", mapOf("group" to it.group, "meeting" to it.meeting, "decision" to it.decision)) }
        if (t.checklist.isNotEmpty()) put("checklist", t.checklist.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(30))
        if (t.repeat.isNotEmpty()) put("repeat", t.repeat)
        if (t.series.isNotEmpty()) put("series", t.series)
        put("cancelled", false)
        put("updatedBy", actor.uid)
        put("updatedAt", FieldValue.serverTimestamp())
    }

    /**
     * A part as kept; [now]: a receiver's answer, timed by the server. A giver's decision keeps the time the receiver
     * answered exactly as stored ([keepAt], the stored part), so "on time" stays theirs.
     */
    private fun storedPart(p: TaskPart, now: Boolean, keepAt: Any? = null): Map<String, Any> = buildMap {
        put("status", p.status)
        if (p.due.isNotEmpty()) put("due", p.due)
        if (p.asked.isNotEmpty()) put("asked", p.asked)
        if (p.note.isNotEmpty()) put("note", p.note)
        if (p.checked.isNotEmpty()) put("checked", p.checked)
        if (now) put("at", FieldValue.serverTimestamp()) else ((keepAt as? Map<*, *>)?.get("at") as? Timestamp)?.let { put("at", it) }
    }

    /** The parts exactly as stored (their times to the microsecond), so a write changes only the part it means to. */
    @Suppress("UNCHECKED_CAST")
    private fun rawParts(snap: DocumentSnapshot): Map<String, Any> = (snap.get("parts") as? Map<String, Any>).orEmpty()

    private fun list(docs: List<DocumentSnapshot>): List<WorkTask> = docs.map { taskOf(it) }

    internal companion object {
        // What happened, said to the helper server, which works out who hears (ngo_notify.py, _task).
        const val TELL_GIVEN = "given"
        const val TELL_CHANGED = "changed"
        const val TELL_CANCELLED = "cancelled"
        const val TELL_ANSWERED = "answered"
        const val TELL_DECIDED = "decided"
        const val TELL_COMMENT = "comment"
        const val TELL_REMINDED = "reminded"

        fun taskOf(d: DocumentSnapshot): WorkTask {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            val parts = (d.get("parts") as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
                val m = v as? Map<*, *> ?: return@mapNotNull null
                (k as? String ?: return@mapNotNull null) to TaskPart(m["status"] as? String ?: WorkTask.ASSIGNED, m["due"] as? String ?: "",
                    m["asked"] as? String ?: "", m["note"] as? String ?: "", (m["at"] as? Timestamp)?.toDate(),
                    (m["checked"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() })
            }.toMap()
            val source = (d.get("source") as? Map<*, *>)?.let { s ->
                TaskSource(s["group"] as? String ?: "", s["meeting"] as? String ?: "", s["decision"] as? String ?: "")
            }
            return WorkTask(d.id, d.getString("title").orEmpty(), d.getString("details").orEmpty(), d.getString("priority") ?: WorkTask.NORMAL,
                d.getString("due").orEmpty(), d.getString("group").orEmpty(), d.getString("giver").orEmpty(), d.getString("giverName").orEmpty(),
                strings(d.get("to")), strings(d.get("toNames")), d.getString("mode") ?: WorkTask.EACH, parts, source,
                d.getBoolean("cancelled") == true, d.getTimestamp("createdAt")?.toDate(), strings(d.get("checklist")),
                d.getString("repeat").orEmpty(), d.getString("series").orEmpty())
        }
    }
}
