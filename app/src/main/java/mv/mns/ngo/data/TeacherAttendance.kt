package mv.mns.ngo.data

import mv.mns.ngo.R

/**
 * The teachers' attendance (owner, 2026-12-07: kept for each class as the students' is, brought in from the sheet the
 * class managers kept, and seen by each teacher for themselves). Each day a teacher is present, absent, on leave
 * ("Salaam"), or not marked; only the days they are marked count for them.
 */
object TeacherAttendance {
    /** How [key] is marked on [s]: [ClassAttendanceImport.PRESENT], ABSENT or EXCUSED (on leave); null: not marked. */
    fun markOf(key: String, s: ClassSession): String? = when (key) {
        in s.teachersPresent -> ClassAttendanceImport.PRESENT
        in s.teachersExcused -> ClassAttendanceImport.EXCUSED
        in s.teachersAbsent -> ClassAttendanceImport.ABSENT
        else -> null
    }

    /** [s] with [key] marked [mark] (null or AWAY: not marked). */
    fun marked(s: ClassSession, key: String, mark: String?): ClassSession = s.copy(
        teachersPresent = if (mark == ClassAttendanceImport.PRESENT) s.teachersPresent + key else s.teachersPresent - key,
        teachersExcused = if (mark == ClassAttendanceImport.EXCUSED) s.teachersExcused + key else s.teachersExcused - key,
        teachersAbsent = if (mark == ClassAttendanceImport.ABSENT) s.teachersAbsent + key else s.teachersAbsent - key)

    /** A new day [s] starting with the teachers whose request to be excused on its date was accepted (still changeable). */
    fun withExcused(s: ClassSession, accepted: List<ExcuseRequest>): ClassSession =
        accepted.filter { it.teacher && it.status == ExcuseRequest.ACCEPTED && it.date == s.date && markOf(it.key, s) == null }
            .fold(s) { d, e -> marked(d, e.key, ClassAttendanceImport.EXCUSED) }

    /**
     * [s] as saved by [email] at [now]: when its teachers' marks differ from [before] (the day as it was; null for a new
     * one), it is signed by them; otherwise it keeps who marked it before.
     */
    fun signed(s: ClassSession, before: ClassSession?, email: String, now: Long): ClassSession {
        fun marks(d: ClassSession?) = Triple(d?.teachersPresent.orEmpty(), d?.teachersExcused.orEmpty(), d?.teachersAbsent.orEmpty())
        return if (marks(s) != marks(before)) s.copy(teachersMarkedBy = email, teachersMarkedAt = now)
            else s.copy(teachersMarkedBy = before?.teachersMarkedBy.orEmpty(), teachersMarkedAt = before?.teachersMarkedAt ?: 0L)
    }

    /** One teacher's days: those marked, and how. */
    data class Total(val key: String, val present: Int, val absent: Int, val onLeave: Int) {
        val days: Int get() = present + absent + onLeave
        /** Present out of the days marked, in percent; null with none marked. */
        val percent: Double? get() = if (days == 0) null else present * 100.0 / days
    }

    /** Each of [teachers]' totals over [sessions], a date marked twice counted once (its last mark). */
    fun totals(teachers: List<ClassPerson>, sessions: List<ClassSession>): List<Total> = teachers.map { t ->
        val marks = sessions.sortedBy { it.date }.mapNotNull { s -> markOf(t.key, s)?.let { s.date to it } }.toMap().values
        Total(t.key, marks.count { it == ClassAttendanceImport.PRESENT }, marks.count { it == ClassAttendanceImport.ABSENT },
            marks.count { it == ClassAttendanceImport.EXCUSED })
    }

    // ---- Bringing it in from a file -------------------------------------------------------------------------------

    /**
     * A form's responses (owner, 2026-12-07: the Google Form the class managers filled in): one row per day sent, with
     * the day's date, which class it was ([labels], when the form was for several classes), and one column per teacher
     * with their mark. Google Forms numbers a name asked again for another class ("Ali amjadh 2"): the same teacher.
     */
    data class Form(
        val table: List<List<String>>,
        val headAt: Int,
        val dateCol: Int,
        /** The column with the day it was sent, to catch a date written wrong; -1: none. */
        val sentCol: Int,
        /** -1: the whole file is one class. */
        val classCol: Int,
        /** Each teacher's column and their name, as written (the number Google Forms adds left off). */
        val teacherCols: List<Pair<Int, String>>,
        /** Each class named in the file and how many days it has, most first. */
        val labels: List<Pair<String, Int>>
    )

    private val CLASS_HINTS = listOf("class", "batch", "group", "ކުލާސް", "ކްލާސް", "ބެޗް")
    private val SENT_HINTS = listOf("timestamp", "time stamp", "submitted", "sent")

    /** A teacher's column name without the number Google Forms adds to a question asked again ("Ali amjadh 2"). */
    fun baseName(header: String): String = header.trim().replace(Regex("\\s+\\d+$"), "").trim()

    /**
     * Reads [table] as a form's responses: a header row of words (no dates across it), a column of dates below, and
     * columns of short marks. Null when it is not one (a register or a list, read as the students' are).
     */
    fun form(table: List<List<String>>): Form? {
        val headAt = table.indexOfFirst { row -> row.count { it.isNotBlank() } >= 3 }
        if (headAt < 0) return null
        val head = table[headAt]
        if (head.count { MemberImport.date(it) != null } >= 2) return null
        val rows = table.drop(headAt + 1).filter { r -> r.any { it.isNotBlank() } }
        if (rows.isEmpty()) return null
        fun values(c: Int) = rows.map { it.getOrNull(c).orEmpty().trim() }.filter { it.isNotEmpty() }
        fun mostlyDates(c: Int) = values(c).let { v -> v.isNotEmpty() && v.count { MemberImport.date(it) != null } * 10 >= v.size * 8 }
        val heads = head.map { ClassAttendanceImport.simple(it) }
        val sent = heads.indices.firstOrNull { c -> SENT_HINTS.any { heads[c].contains(it) } && mostlyDates(c) } ?: -1
        val dates = heads.indices.filter { it != sent && mostlyDates(it) }
        val dateCol = dates.firstOrNull { heads[it].contains("date") } ?: dates.firstOrNull() ?: sent
        if (dateCol < 0) return null
        val emails = heads.indices.filter { c -> heads[c].contains("email") || values(c).let { v -> v.isNotEmpty() && v.all { '@' in it } } }
        val classCol = heads.indices.firstOrNull { c -> c != dateCol && c != sent && c !in emails && CLASS_HINTS.any { heads[c].contains(it) } } ?: -1
        val teacherCols = heads.indices.filter { c -> c != dateCol && c != sent && c != classCol && c !in emails && head[c].isNotBlank() && values(c).isNotEmpty() }
            .map { it to baseName(head[it]) }
        if (teacherCols.isEmpty()) return null
        // Marks are short words ("Haaziru"), not sentences: a list's "Present" column of names is not a form.
        if (teacherCols.any { (c, _) -> values(c).any { it.length > 30 || ',' in it } }) return null
        val labels = if (classCol < 0) emptyList() else values(classCol).groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.map { it.key to it.value }
        return Form(table, headAt, dateCol, sent, classCol, teacherCols, labels)
    }

    /** The class's name in the file, if one is written alike: chosen to begin with. */
    fun likelyLabel(form: Form, className: String): String? =
        form.labels.map { it.first }.maxByOrNull { ClassAttendanceImport.closeness(it, className) }
            ?.takeIf { ClassAttendanceImport.closeness(it, className) >= 0.75 }

    /**
     * The days of the classes [chosen] in the form (all, without a class column), as a sheet: each teacher's mark word,
     * an empty cell left out (that teacher was not in it). A day sent twice keeps the later (a correction); a date after
     * the day it was sent is said, as it was likely written wrong (owner's sheet: 18 April sent on 12 April).
     */
    fun sheet(form: Form, chosen: Set<String>): ClassAttendanceImport.Sheet {
        val problems = mutableListOf<ImportProblem>()
        val names = LinkedHashMap<String, String>()
        val days = mutableListOf<ClassAttendanceImport.Day>()
        form.table.drop(form.headAt + 1).forEachIndexed { i, r ->
            if (r.all { it.isBlank() }) return@forEachIndexed
            if (form.classCol >= 0 && r.getOrNull(form.classCol).orEmpty().trim() !in chosen) return@forEachIndexed
            val line = form.headAt + i + 2
            val raw = r.getOrNull(form.dateCol).orEmpty()
            val day = MemberImport.date(raw)
            if (day == null) { problems += ImportProblem(line, R.string.class_import_bad_date, listOf(raw)); return@forEachIndexed }
            val sentOn = if (form.sentCol >= 0) MemberImport.date(r.getOrNull(form.sentCol).orEmpty()) else null
            if (sentOn != null && day > sentOn) problems += ImportProblem(line, R.string.teacher_import_after_sent, listOf(day, sentOn))
            val marks = LinkedHashMap<String, String>(); val written = LinkedHashMap<String, String>()
            form.teacherCols.forEach { (c, name) ->
                val mark = r.getOrNull(c).orEmpty().trim()
                if (mark.isEmpty()) return@forEach
                val n = ClassAttendanceImport.simple(name)
                names.putIfAbsent(n, name)
                marks[n] = ClassAttendanceImport.simple(mark); written[n] = mark
            }
            if (marks.isNotEmpty()) days += ClassAttendanceImport.Day(line, day, "", marks, written)
        }
        return ClassAttendanceImport.sheetOf(days, names, listed = false, problems = problems)
    }

    /** The meaning of a usual mark word for a teacher; an empty cell is not marked (not in the class that day). */
    fun known(word: String): String? = if (word == ClassAttendanceImport.EMPTY) ClassAttendanceImport.AWAY else ClassAttendanceImport.known(word)

    data class Check(
        /** Days with no day kept on them: added holding only the teachers' attendance. */
        val fresh: List<ClassSession>,
        /** Days kept already, with the teachers' marks the file adds (or changes, when chosen). */
        val kept: List<ClassSession>,
        /** Where the file says otherwise than a day kept (changed only when chosen). */
        val differences: List<ClassAttendanceImport.Difference>,
        /** Days after the class ended (joined into another): left out, as the students' import does. */
        val afterEnd: Int = 0
    )

    /**
     * The days ready to bring in: [who] gives each name's teacher (by its simple form; "" leaves it out), [meaning] each
     * mark word's meaning. On a day the class has already (a students' day first), a teacher not marked gets the file's
     * mark; one marked otherwise is listed in [Check.differences] and changed only with [change].
     */
    fun build(sheet: ClassAttendanceImport.Sheet, teachers: List<ClassPerson>, who: Map<String, String>, meaning: Map<String, String>,
              existing: List<ClassSession>, change: Boolean, lastDay: String = "", newId: () -> String): Check {
        val keys = teachers.map { it.key }.toSet()
        val onDay = existing.groupBy { it.date }.mapValues { (_, same) -> same.firstOrNull { !it.teachersOnly } ?: same.first() }
        val fresh = mutableListOf<ClassSession>(); val kept = mutableListOf<ClassSession>()
        val differences = mutableListOf<ClassAttendanceImport.Difference>()
        var afterEnd = 0
        for (d in sheet.days) {
            if (lastDay.isNotEmpty() && d.date > lastDay) { afterEnd++; continue }
            val marks = d.marks.mapNotNull { (name, word) ->
                val key = who[name]?.takeIf { it in keys } ?: return@mapNotNull null
                val mark = (meaning[word] ?: known(word))?.takeIf { it != ClassAttendanceImport.AWAY } ?: return@mapNotNull null
                key to mark
            }
            if (marks.isEmpty()) continue
            val old = onDay[d.date]
            if (old == null) {
                fresh.add(marks.fold(ClassSession(newId(), d.date, teachersOnly = true)) { s, (k, m) -> marked(s, k, m) })
                continue
            }
            var s: ClassSession = old
            for ((k, m) in marks) {
                val here = markOf(k, old)
                when {
                    here == null -> s = marked(s, k, m)
                    here != m -> {
                        differences += ClassAttendanceImport.Difference(d.date, k, here, m)
                        if (change) s = marked(s, k, m)
                    }
                }
            }
            if (s != old) kept.add(s)
        }
        return Check(fresh, kept, differences, afterEnd)
    }
}
