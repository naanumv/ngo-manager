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
    val note: String = "",
    /**
     * Until further notice (owner, 2026-12-06: the year-end break lasts until next year's classes, whose first day is
     * not known yet): from [from] on, until a last day is added or, for a class, its next term begins.
     */
    val open: Boolean = false,
    /** An exam period in which the usual classes do not meet (owner, 2026-12-06), each class's exam on its own day. */
    val noClasses: Boolean = false
) {
    /** The last day it covers (far ahead while open). */
    val until: String get() = if (open) OPEN_END else to.ifEmpty { from }

    fun covers(day: String): Boolean = day >= from && day <= until

    fun isFor(classId: String): Boolean = classes.isEmpty() || classId in classes

    companion object {
        /** No classes these days (a holiday, a break): the timetable leaves them out. */
        const val NO_CLASSES = "noClasses"
        /** Tests or exams are held these days. */
        const val EXAMS = "exams"
        /** Anything else worth knowing: a prize-giving, a parents' meeting. */
        const val EVENT = "event"
        /**
         * A term of the organisation's academic year, the same for every class (owner, 2026-12-06: as schools and
         * universities do): a class following the calendar meets only inside its terms.
         */
        const val TERM = "term"
        val KINDS = listOf(TERM, NO_CLASSES, EXAMS, EVENT)
        /** The "last day" of an entry until further notice. */
        const val OPEN_END = "9999-12-31"

        fun newId(): String = "cal" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * The calendar of classes, worked out from what is already kept: each class's weekly times ([SchoolClass.slots]), its
 * start and end, its terms' first and last days, its tests and work, and the academic calendar's entries. Nothing here
 * is kept twice: a test moved is moved in the calendar too.
 */
object ClassCalendar {
    /** A meeting on a day: [cls] at its weekly time [slot], or as [change]d (moved there, or an extra class). */
    data class Meeting(val cls: SchoolClass, val slot: ClassSlot, val change: ClassChange? = null) {
        /** The link to join it by, when it is online and has one that opens. */
        val joinLink: String? get() = if (!slot.online) null
            else change?.link?.trim()?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) } ?: cls.joinLink
    }

    /** A class's next meeting: on [date], as [meeting]. */
    data class Next(val date: String, val meeting: Meeting)

    /** A term's days changed: [cancelled] (not made up), [moved] and [extra]; by who changed them (a name). */
    data class Changed(val cancelled: Int, val moved: Int, val extra: Int, val byWho: Map<String, Triple<Int, Int, Int>>)

    /** One day: the classes meeting, and the academic calendar's entries that day (some may mean no classes). */
    data class Day(val date: String, val meetings: List<Meeting>, val entries: List<CalendarEntry>)

    /** Work with a date, as each sees it: a test held on [date] or work due on [dueOn]. */
    data class Dated(val classId: String, val name: String, val date: String, val dueOn: String)

    /** Something coming up, on [date] (to [until]): what it is ([kind]), its [title], its class (null: for all), and the [change] it is. */
    data class Happening(val date: String, val until: String, val kind: String, val title: String, val cls: SchoolClass?,
                         val change: ClassChange? = null)

    const val TEST = "test"
    /** A day changed: its [ClassChange.kind] ("cancelled", "moved", "extra"). */
    const val CHANGED = "changed"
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
     * The [count] days from [from]: on each, the classes that meet (by their weekly times, while the class runs, not on
     * a day the academic calendar has no classes for it, nor one its teacher cancelled or moved; and those moved to it
     * or added on it, [changes] by class id) and the calendar's entries that day.
     */
    fun days(from: String, count: Int, classes: List<SchoolClass>, entries: List<CalendarEntry>,
             changes: Map<String, List<ClassChange>> = emptyMap()): List<Day> =
        (0 until count).map { i -> plusDays(from, i) }.map { date ->
            // A term spans months: said where it begins and ends (Coming up), not on each of its days.
            Day(date, meetingsOn(date, classes, entries, changes), entriesOn(date, classes, entries).filter { it.kind != CalendarEntry.TERM })
        }

    private fun entriesOn(date: String, classes: List<SchoolClass>, entries: List<CalendarEntry>) =
        entries.filter { it.covers(date) && (it.classes.isEmpty() || classes.any { c -> c.id in it.classes }) }

    /**
     * Whether [date] is after a class's last term ended, with no next term started yet (owner, 2026-12-06: after the
     * year's last exams the timetable kept showing next week's classes): no classes then, until the next term begins.
     */
    fun afterLastTerm(c: SchoolClass, date: String): Boolean = c.terms.lastOrNull()?.to?.let { it.isNotEmpty() && date > it } == true

    /**
     * The classes whose next term [email] should start: not finished, their last term ended before [date], and run by
     * them ([manages] all, else as teacher or keeper), never one they learn in (owner, 2026-12-06).
     */
    fun termsToStart(classes: List<SchoolClass>, email: String, manages: Boolean, date: String): List<SchoolClass> =
        classes.filter { c ->
            !c.finished && afterLastTerm(c, date) && c.students.none { it.email == email && it.leftOn.isEmpty() }
                && (manages || email in c.teacherEmails || email in c.keepers)
        }.sortedBy { it.name.lowercase() }

    /**
     * Whether a break begun on [since] until further notice is over for [c] by [date]: its next term (its own, or the
     * academic calendar's it follows) began after the break did.
     */
    private fun termBegunSince(c: SchoolClass, since: String, date: String, entries: List<CalendarEntry>): Boolean =
        c.terms.any { it.from.isNotEmpty() && it.from > since && it.from <= date } ||
            (!c.ownDates && entries.any { it.kind == CalendarEntry.TERM && it.isFor(c.id) && it.from > since && it.from <= date })

    /**
     * Whether [date] is outside every term of the academic calendar for [c] (when the calendar has terms for it and it
     * follows them; a short course keeps its own dates).
     */
    fun outsideCalendarTerms(c: SchoolClass, date: String, entries: List<CalendarEntry>): Boolean {
        if (c.ownDates) return false
        val terms = entries.filter { it.kind == CalendarEntry.TERM && it.isFor(c.id) }
        return terms.isNotEmpty() && terms.none { it.covers(date) }
    }

    /** No usual classes for [c] by [e] that day: a holiday or break, or an exam period that stops them. */
    private fun stops(e: CalendarEntry, c: SchoolClass, date: String, entries: List<CalendarEntry>): Boolean =
        e.isFor(c.id) && (e.kind == CalendarEntry.NO_CLASSES || (e.kind == CalendarEntry.EXAMS && e.noClasses)) &&
            !(e.open && termBegunSince(c, e.from, date, entries))

    /** The classes meeting on [date], earliest first. */
    fun meetingsOn(date: String, classes: List<SchoolClass>, entries: List<CalendarEntry>, changes: Map<String, List<ClassChange>>): List<Meeting> {
        val off = entriesOn(date, classes, entries)
        val usual = week(classes)[weekday(date)].orEmpty().filter { m ->
            (m.cls.startsOn.isEmpty() || date >= m.cls.startsOn) && (m.cls.endsOn.isEmpty() || date <= m.cls.endsOn) &&
                !afterLastTerm(m.cls, date) && !outsideCalendarTerms(m.cls, date, entries) &&
                off.none { stops(it, m.cls, date, entries) } &&
                changes[m.cls.id].orEmpty().none { it.date == date && it.kind != ClassChange.EXTRA }
        }
        val changed = classes.filter { !it.finished }.flatMap { c ->
            changes[c.id].orEmpty().filter { it.heldOn == date }.map { ch ->
                Meeting(c, ClassSlot(weekday(date), ch.from, ch.to, ch.place, online = ch.online), ch)
            }
        }
        return (usual + changed).sortedWith(compareBy({ it.slot.from }, { it.cls.name.lowercase() }))
    }

    /** The length of a meeting in minutes ("17:45" to "18:45" is 60); null without both times. */
    fun minutes(slot: ClassSlot): Int? {
        val a = minuteOf(slot.from) ?: return null
        val b = minuteOf(slot.to) ?: return null
        return (b - a).takeIf { it > 0 }
    }

    /** "17:45" as minutes from midnight; null for anything else. */
    private fun minuteOf(t: String): Int? {
        val (h, m) = t.split(":").takeIf { it.size == 2 }?.map { it.toIntOrNull() ?: return null } ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    /**
     * Each class's next meeting from [today] at [now] ("17:50"; one going on still counts), looking [ahead] days; a class
     * with none in that time has none.
     */
    fun next(today: String, now: String, classes: List<SchoolClass>, entries: List<CalendarEntry>,
             changes: Map<String, List<ClassChange>>, ahead: Int = 60): Map<String, Next> {
        val found = mutableMapOf<String, Next>()
        for (i in 0..ahead) {
            val date = plusDays(today, i)
            meetingsOn(date, classes, entries, changes).forEach { m ->
                val over = i == 0 && (m.slot.to.ifEmpty { m.slot.from }).let { it.isNotEmpty() && it <= now }
                if (!over && m.cls.id !in found) found[m.cls.id] = Next(date, m)
            }
            if (found.size == classes.size) break
        }
        return found
    }

    /** The classes on now, [today] at [now]: begun and not yet ended (one without an end time lasts an hour). */
    fun onNow(today: String, now: String, classes: List<SchoolClass>, entries: List<CalendarEntry>, changes: Map<String, List<ClassChange>>): List<Meeting> =
        meetingsOn(today, classes, entries, changes).filter { m ->
            val start = minuteOf(m.slot.from) ?: return@filter false
            val at = minuteOf(now) ?: return@filter false
            at >= start && at < (minuteOf(m.slot.to)?.takeIf { it > start } ?: (start + 60))
        }

    /**
     * How many times [c] meets from [from] to [to] (both included) and for how many minutes (meetings without both times
     * not counted in minutes): its weekly times, less the academic calendar's breaks and its days cancelled or moved
     * away, plus those moved to or added in the time (owner, 2026-12-05: class managers see what a timetable comes to).
     */
    fun planned(c: SchoolClass, from: String, to: String, entries: List<CalendarEntry>, changes: List<ClassChange>): Planned {
        if (from.isEmpty() || to.isEmpty() || to < from) return Planned(0, 0)
        var count = 0; var minutes = 0
        var day = from
        val withChanges = mapOf(c.id to changes)
        while (day <= to) {
            meetingsOn(day, listOf(c.copy(finished = false)), entries, withChanges).forEach { m -> count++; minutes += minutes(m.slot) ?: 0 }
            day = plusDays(day, 1)
        }
        return Planned(count, minutes)
    }

    /** A number of meetings and their minutes. */
    data class Planned(val count: Int, val minutes: Int)

    /**
     * Why attendance cannot be marked for [c] on [day], or null when it can (owner, 2026-12-07: "they should only be able
     * to mark the correct days", class managers too): never a day still to come, and only a day the class meets (its
     * timetable, less the calendar's breaks and days moved away, plus days moved to or added). A class held another day
     * is first moved or added, so everyone sees it. A class with no timetable yet has no days to hold to.
     */
    fun markingProblem(c: SchoolClass, day: String, today: String, entries: List<CalendarEntry>, changes: List<ClassChange>): Int? = when {
        day > today -> mv.mns.ngo.R.string.class_day_not_yet
        c.slots.isEmpty() && changes.none { it.heldOn == day } -> null
        meetingsOn(day, listOf(c.copy(finished = false)), entries, mapOf(c.id to changes)).isEmpty() -> mv.mns.ngo.R.string.class_day_not_a_class
        else -> null
    }

    /**
     * The days [c] met on the timetable, from [today] back [back] days (not before it began), that have no session kept:
     * today's first, then the latest (owner, 2026-12-05: marking starts from the timetable, and a day forgotten shows).
     */
    fun unmarked(c: SchoolClass, today: String, sessions: List<ClassSession>, entries: List<CalendarEntry>, changes: List<ClassChange>,
                 back: Int = 28): List<String> {
        val kept = sessions.map { it.date }.toSet()
        return metOn(c, today, entries, changes, back).filter { it !in kept }
    }

    /**
     * The days [c] met on the timetable, as [unmarked], where its teachers' attendance is kept and not every teacher is
     * marked on [days] (any day held that date, a teachers-only one too): the days a reminder about the teachers'
     * attendance is about (owner, 2026-12-12: shown on the class, so it is clear which days are meant).
     */
    fun teachersUnmarked(c: SchoolClass, today: String, days: List<ClassSession>, entries: List<CalendarEntry>, changes: List<ClassChange>,
                         back: Int = 28): List<String> {
        val keys = c.teachers.map { it.key }.toSet()
        if (!c.teacherAttendance || keys.isEmpty()) return emptyList()
        val marked = days.groupBy { it.date }.mapValues { (_, same) -> same.flatMap { it.teachersPresent + it.teachersExcused + it.teachersAbsent }.toSet() }
        return metOn(c, today, entries, changes, back).filter { day -> !marked[day].orEmpty().containsAll(keys) }
    }

    /** The days [c] met on the timetable from [today] back [back] days, not before it began: today's first. */
    private fun metOn(c: SchoolClass, today: String, entries: List<CalendarEntry>, changes: List<ClassChange>, back: Int): List<String> =
        (0..back).map { plusDays(today, -it) }
            .filter { day -> (c.startsOn.isEmpty() || day >= c.startsOn) &&
                meetingsOn(day, listOf(c.copy(finished = false)), entries, mapOf(c.id to changes)).isNotEmpty() }

    /** A class's days changed from [from] to [to] ("" for no end), counted, and by whom. */
    fun changed(changes: List<ClassChange>, from: String = "", to: String = ""): Changed {
        val inTime = changes.filter { (from.isEmpty() || it.date >= from) && (to.isEmpty() || it.date <= to) }
        fun count(list: List<ClassChange>) = Triple(list.count { it.kind == ClassChange.CANCELLED }, list.count { it.kind == ClassChange.MOVED },
            list.count { it.kind == ClassChange.EXTRA })
        val (c, m, e) = count(inTime)
        return Changed(c, m, e, inTime.groupBy { it.by.ifBlank { it.byEmail } }.mapValues { (_, l) -> count(l) })
    }

    /**
     * The hours held by [sessions]: each session's length from the day as changed, else the class's weekly time that day;
     * with how many sessions had a known length.
     */
    fun hoursHeld(c: SchoolClass, sessions: List<ClassSession>, changes: List<ClassChange>): Pair<Double, Int> {
        var minutes = 0; var known = 0
        sessions.forEach { s ->
            val slot = changes.firstOrNull { it.heldOn == s.date }?.let { ClassSlot(weekday(s.date), it.from, it.to) }
                ?: c.slots.firstOrNull { it.day == weekday(s.date) }
            slot?.let { minutes(it) }?.let { minutes += it; known++ }
        }
        return minutes / 60.0 to known
    }

    /**
     * What is coming up from [today], soonest first: the academic calendar's entries for these [classes] (or for all),
     * their tests and work due, their first and last days, and their terms' first and last days.
     */
    fun upcoming(today: String, classes: List<SchoolClass>, entries: List<CalendarEntry>, work: List<Dated>,
                 changes: Map<String, List<ClassChange>> = emptyMap()): List<Happening> {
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
        // Days changed, from the usual day (cancelled or moved) or the extra day; the screen says what each is.
        classes.forEach { c ->
            changes[c.id].orEmpty().forEach { ch ->
                // Said on the usual day while it is to come, else on the day it is moved to.
                val on = listOfNotNull(ch.date, ch.heldOn).filter { it >= today }.minOrNull() ?: return@forEach
                list += Happening(on, on, CHANGED, c.name, c, ch)
            }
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

/**
 * The academic calendar being planned (owner, 2026-12-06: "the academic calendar can be planned just like the
 * policies: after finishing it, we publish it to the students"). Those who manage classes change a draft: each change
 * waits, by the entry's id, as the entry it will be, or null to take it off. Everyone else reads the calendar as last
 * published until it is published again.
 */
object CalendarDraft {
    enum class State { NEW, CHANGED, REMOVED }

    /** The calendar as it will be once published. */
    fun merged(published: List<CalendarEntry>, draft: Map<String, CalendarEntry?>): List<CalendarEntry> =
        (published.filter { it.id !in draft } + draft.values.filterNotNull()).sortedBy { it.from }

    /** What publishing will do to entry [id]; null when it waits for nothing. */
    fun stateOf(id: String, published: List<CalendarEntry>, draft: Map<String, CalendarEntry?>): State? = when {
        id !in draft -> null
        draft[id] == null -> State.REMOVED
        published.none { it.id == id } -> State.NEW
        published.first { it.id == id } == draft[id] -> null
        else -> State.CHANGED
    }

    /** The entries taken off when published (as they are now). */
    fun removed(published: List<CalendarEntry>, draft: Map<String, CalendarEntry?>): List<CalendarEntry> =
        published.filter { it.id in draft && draft[it.id] == null }

    /** How many changes wait. */
    fun count(published: List<CalendarEntry>, draft: Map<String, CalendarEntry?>): Int = draft.keys.count { stateOf(it, published, draft) != null }
}

/**
 * The academic calendar, at organizations/{org}/calendar as published: read by everyone in classes, kept by those who
 * manage them; their changes wait in organizations/{org}/calendarDraft until published.
 */
class CalendarSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun entries(orgId: String) = db.collection("organizations/$orgId/calendar")
    private fun draft(orgId: String) = db.collection("organizations/$orgId/calendarDraft")

    /** The changes waiting, by entry id: the entry as it will be, or null to take it off. */
    fun watchDraft(orgId: String): Flow<Result<Map<String, CalendarEntry?>>> = draft(orgId).watch { s ->
        s.documents.associate { d -> d.id to (if (d.getBoolean("removed") == true) null else read(d.id, d.data.orEmpty())) }
    }

    /** [e] as it will be once published. */
    suspend fun saveDraft(orgId: String, e: CalendarEntry, actor: Actor): ActionResult = attempt(orgId, actor) {
        draft(orgId).document(e.id).set(write(e) + stamp(actor)).await()
    }

    /** [e] to be taken off when published; one never published is simply let go. */
    suspend fun removeDraft(orgId: String, e: CalendarEntry, published: List<CalendarEntry>, actor: Actor): ActionResult = attempt(orgId, actor) {
        if (published.any { it.id == e.id }) draft(orgId).document(e.id).set(mapOf("removed" to true) + stamp(actor)).await()
        else draft(orgId).document(e.id).delete().await()
    }

    /** The change waiting for entry [id] let go: the entry stays as published. */
    suspend fun keep(orgId: String, id: String, actor: Actor): ActionResult = attempt(orgId, actor) { draft(orgId).document(id).delete().await() }

    /** Every change put into the calendar in one step, so everyone reads it at once; the draft is then empty. */
    suspend fun publish(orgId: String, changes: Map<String, CalendarEntry?>, actor: Actor): ActionResult = attempt(orgId, actor) {
        changes.entries.chunked(200).forEach { part ->
            db.batch().apply {
                part.forEach { (id, e) ->
                    if (e == null) delete(entries(orgId).document(id)) else set(entries(orgId).document(id), write(e) + stamp(actor))
                    delete(draft(orgId).document(id))
                }
            }.commit().await()
        }
    }

    /** Every change waiting thrown away. */
    suspend fun discard(orgId: String, changes: Map<String, CalendarEntry?>, actor: Actor): ActionResult = attempt(orgId, actor) {
        changes.keys.chunked(400).forEach { part -> db.batch().apply { part.forEach { delete(draft(orgId).document(it)) } }.commit().await() }
    }

    private fun stamp(actor: Actor) = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    fun watch(orgId: String): Flow<Result<List<CalendarEntry>>> = entries(orgId).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.from }
    }

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> Unit): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently (as classes do).
        db.document("organizations/$orgId/accounts/${actor.email}").get(com.google.firebase.firestore.Source.SERVER).await()
        write(); ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        fun write(e: CalendarEntry): Map<String, Any> = mapOf("title" to e.title.trim(), "from" to e.from,
            "to" to (if (e.open) "" else e.to.takeIf { it > e.from }.orEmpty()), "kind" to e.kind, "classes" to e.classes, "note" to e.note.trim(),
            "open" to e.open, "noClasses" to (e.kind == CalendarEntry.EXAMS && e.noClasses))

        fun read(id: String, d: Map<String, Any?>) = CalendarEntry(id, d["title"] as? String ?: "", d["from"] as? String ?: "", d["to"] as? String ?: "",
            (d["kind"] as? String)?.takeIf { it in CalendarEntry.KINDS } ?: CalendarEntry.EVENT,
            (d["classes"] as? List<*>).orEmpty().filterIsInstance<String>(), d["note"] as? String ?: "",
            // An exam period saved before "No usual classes" was asked (build 227) stops them, as a new one does by
            // default (owner, 2026-12-06: the Hifz class still showed on 13 December, inside the final exams).
            open = d["open"] == true, noClasses = d["kind"] == CalendarEntry.EXAMS && (d["noClasses"] as? Boolean ?: true))
    }
}

/**
 * Class managers' figures across the classes running (owner, 2026-12-26): each teacher and student counted once even
 * when in several classes, and how many of them are members. A student who has left a class is not counted in it.
 */
object ClassStats {
    data class Count(val all: Int, val members: Int) { val others: Int get() = all - members }
    data class Figures(val classes: Int, val teachers: Count, val students: Count)

    /** One person whatever the class: their member record, their People record, their email, or their name. */
    private fun identity(p: ClassPerson): String = p.memberId?.let { "m:$it" } ?: p.personId?.let { "p:$it" }
        ?: p.email?.lowercase()?.let { "e:$it" } ?: "n:" + p.name.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun count(people: List<ClassPerson>): Count {
        val once = people.groupBy { identity(it) }.values.map { same -> same.firstOrNull { it.memberId != null } ?: same.first() }
        return Count(once.size, once.count { it.memberId != null })
    }

    /** [rosters]: each class's students by class id (the class's own list where its roster is not read). */
    fun of(classes: List<SchoolClass>, rosters: Map<String, List<ClassPerson>>): Figures {
        val running = classes.filter { !it.finished && it.joinedInto == null }
        return Figures(running.size, count(running.flatMap { it.teachers }),
            count(running.flatMap { c -> (rosters[c.id] ?: c.students).filter { it.leftOn.isEmpty() } }))
    }
}
