package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.UUID

/**
 * A day or days in the organisation's academic calendar (owner, 2026-12-03: "so that students can track the days of the
 * tests of the classes and everything"): [title], from [from] to [to] ("" for one day), its [kind], and the classes it is
 * for ([classes]; none: every class). Kept by those who manage classes; read by everyone in classes.
 */
data class CalendarEntry(
    val id: String,
    val title: String,
    val from: String,
    val to: String = "",
    val kind: String = EVENT,
    val classes: List<String> = emptyList(),
    val note: String = ""
) {
    /** The last day it covers. */
    val until: String get() = to.ifEmpty { from }

    fun covers(day: String): Boolean = day >= from && day <= until

    fun isFor(classId: String): Boolean = classes.isEmpty() || classId in classes

    companion object {
        /** No classes these days (a holiday, a break): the timetable leaves them out. */
        const val NO_CLASSES = "noClasses"
        /** Tests or exams are held these days. */
        const val EXAMS = "exams"
        /** Anything else worth knowing: a prize-giving, a parents' meeting. */
        const val EVENT = "event"
        val KINDS = listOf(NO_CLASSES, EXAMS, EVENT)

        fun newId(): String = "cal" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * The calendar of classes, worked out from what is already kept: each class's weekly times ([SchoolClass.slots]), its
 * start and end, its terms' first and last days, its tests and work, and the academic calendar's entries. Nothing here
 * is kept twice: a test moved is moved in the calendar too.
 */
object ClassCalendar {
    /** A meeting on a day: [cls] at its weekly time [slot]. */
    data class Meeting(val cls: SchoolClass, val slot: ClassSlot)

    /** One day: the classes meeting, and the academic calendar's entries that day (some may mean no classes). */
    data class Day(val date: String, val meetings: List<Meeting>, val entries: List<CalendarEntry>)

    /** Work with a date, as each sees it: a test held on [date] or work due on [dueOn]. */
    data class Dated(val classId: String, val name: String, val date: String, val dueOn: String)

    /** Something coming up, on [date] (to [until]): what it is ([kind]), its [title], and its class (null: for all). */
    data class Happening(val date: String, val until: String, val kind: String, val title: String, val cls: SchoolClass?)

    const val TEST = "test"
    const val DUE = "due"
    const val CLASS_STARTS = "classStarts"
    const val CLASS_ENDS = "classEnds"
    const val TERM_STARTS = "termStarts"
    const val TERM_ENDS = "termEnds"

    /** The day of the week of [day] ("2026-12-06"): 1 Monday to 7 Sunday. */
    fun weekday(day: String): Int {
        val (y, m, d) = day.split("-").map { it.toInt() }
        val w = GregorianCalendar(y, m - 1, d).get(Calendar.DAY_OF_WEEK)
        return if (w == Calendar.SUNDAY) 7 else w - 1
    }

    /** [day] moved by [n] days ("2026-12-31" and 1 give "2027-01-01"). */
    fun plusDays(day: String, n: Int): String {
        val (y, m, d) = day.split("-").map { it.toInt() }
        val cal = GregorianCalendar(y, m - 1, d)
        cal.add(Calendar.DAY_OF_MONTH, n)
        return "%04d-%02d-%02d".format(Locale.ROOT, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    /** The week's times of the classes still running, by day of the week, earliest first. */
    fun week(classes: List<SchoolClass>): Map<Int, List<Meeting>> =
        classes.filter { !it.finished }.flatMap { c -> c.slots.map { Meeting(c, it) } }
            .groupBy { it.slot.day }.mapValues { (_, m) -> m.sortedWith(compareBy({ it.slot.from }, { it.cls.name.lowercase() })) }
            .toSortedMap()

    /**
     * The [count] days from [from]: on each, the classes that meet (by their weekly times, while the class runs, and not
     * on a day the academic calendar has no classes for it) and the calendar's entries that day.
     */
    fun days(from: String, count: Int, classes: List<SchoolClass>, entries: List<CalendarEntry>): List<Day> {
        val week = week(classes)
        return (0 until count).map { i ->
            val date = plusDays(from, i)
            val today = entries.filter { it.covers(date) && (it.classes.isEmpty() || classes.any { c -> c.id in it.classes }) }
            val off = today.filter { it.kind == CalendarEntry.NO_CLASSES }
            val meetings = week[weekday(date)].orEmpty().filter { m ->
                (m.cls.startsOn.isEmpty() || date >= m.cls.startsOn) && (m.cls.endsOn.isEmpty() || date <= m.cls.endsOn) &&
                    off.none { it.isFor(m.cls.id) }
            }
            Day(date, meetings, today)
        }
    }

    /**
     * What is coming up from [today], soonest first: the academic calendar's entries for these [classes] (or for all),
     * their tests and work due, their first and last days, and their terms' first and last days.
     */
    fun upcoming(today: String, classes: List<SchoolClass>, entries: List<CalendarEntry>, work: List<Dated>): List<Happening> {
        val byId = classes.associateBy { it.id }
        val list = mutableListOf<Happening>()
        entries.filter { it.until >= today && (it.classes.isEmpty() || it.classes.any { c -> c in byId }) }.forEach { e ->
            // An entry for one of these classes names it; for some, they are named in the title's place by the screen.
            list += Happening(e.from, e.until, e.kind, e.title, e.classes.singleOrNull()?.let { byId[it] })
        }
        work.forEach { w ->
            val c = byId[w.classId] ?: return@forEach
            if (w.date.isNotEmpty() && w.date >= today) list += Happening(w.date, w.date, TEST, w.name, c)
            if (w.dueOn.isNotEmpty() && w.dueOn >= today && w.dueOn != w.date) list += Happening(w.dueOn, w.dueOn, DUE, w.name, c)
        }
        classes.forEach { c ->
            if (c.startsOn >= today) list += Happening(c.startsOn, c.startsOn, CLASS_STARTS, c.name, c)
            if (c.endsOn.isNotEmpty() && c.endsOn >= today) list += Happening(c.endsOn, c.endsOn, CLASS_ENDS, c.name, c)
            c.terms.forEach { t ->
                if (t.from.isNotEmpty() && t.from >= today) list += Happening(t.from, t.from, TERM_STARTS, t.name, c)
                if (t.to.isNotEmpty() && t.to >= today) list += Happening(t.to, t.to, TERM_ENDS, t.name, c)
            }
        }
        // An entry already begun (a break going on) is said first, as it is today.
        return list.sortedWith(compareBy({ maxOf(it.date, today) }, { it.kind != CalendarEntry.NO_CLASSES }, { it.title.lowercase() }))
    }
}

/** The academic calendar, at organizations/{org}/calendar: read by everyone in classes, kept by those who manage them. */
class CalendarSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun entries(orgId: String) = db.collection("organizations/$orgId/calendar")

    fun watch(orgId: String): Flow<Result<List<CalendarEntry>>> = entries(orgId).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.from }
    }

    suspend fun save(orgId: String, e: CalendarEntry, actor: Actor): ActionResult = attempt(orgId, actor) {
        entries(orgId).document(e.id).set(write(e) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    suspend fun remove(orgId: String, e: CalendarEntry, actor: Actor): ActionResult = attempt(orgId, actor) { entries(orgId).document(e.id).delete().await() }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently (as classes do).
        db.document("organizations/$orgId/accounts/${actor.email}").get(com.google.firebase.firestore.Source.SERVER).await()
        write(); ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(e: CalendarEntry): Map<String, Any> = mapOf("title" to e.title.trim(), "from" to e.from, "to" to e.to.takeIf { it > e.from }.orEmpty(),
            "kind" to e.kind, "classes" to e.classes, "note" to e.note.trim())

        fun read(id: String, d: Map<String, Any?>) = CalendarEntry(id, d["title"] as? String ?: "", d["from"] as? String ?: "", d["to"] as? String ?: "",
            (d["kind"] as? String)?.takeIf { it in CalendarEntry.KINDS } ?: CalendarEntry.EVENT,
            (d["classes"] as? List<*>).orEmpty().filterIsInstance<String>(), d["note"] as? String ?: "")
    }
}
