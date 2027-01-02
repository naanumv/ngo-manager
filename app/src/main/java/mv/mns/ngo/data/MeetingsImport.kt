package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Bringing in a group's past meetings from a file (owner, 2026-11-08): old minutes kept in a spreadsheet, one row per
 * meeting, where the agenda and the decisions are each written in one cell ("1: ... 2: ..."). The check splits them
 * into items, takes who proposed and seconded a decision out of its words, matches those present to the group's
 * people (anyone else is kept by name: they may have left the group since), and builds each meeting as the app keeps
 * it, so past meetings read, count and link to budgets like those recorded in the app. Nothing is guessed: rows that
 * cannot be read are listed with why, and meetings already in the app on that day and time are skipped.
 */
object MeetingsImport {
    const val DATE = "Date"
    const val START = "Start time"
    const val END = "End time"
    const val NUMBER = "Number"
    const val CHAIR = "Chaired by"
    const val PRESENT = "Present"
    const val AGENDA = "Agenda"
    const val DECISIONS = "Decisions"
    const val NOTES = "Notes"
    /** Who sent apologies, and the closing line (owner, 2026-12-29: old minutes carry both, and read as written). */
    const val APOLOGIES = "Apologies"
    const val CLOSING = "Closing note"

    /** The columns it reads, in the order shown and copied. */
    val COLUMN_NAMES = listOf(DATE, START, END, NUMBER, CHAIR, PRESENT, APOLOGIES, AGENDA, DECISIONS, NOTES, CLOSING)

    /** Other names the same columns have in old sheets (lower case). */
    private val ALIASES = mapOf(
        DATE to listOf("date", "meeting date", "held on", "date held"),
        START to listOf("start time", "start", "started", "from", "time"),
        END to listOf("end time", "end", "ended", "to", "finished"),
        NUMBER to listOf("number", "no", "no.", "meeting number"),
        CHAIR to listOf("chaired by", "chair", "chairperson", "chaired"),
        PRESENT to listOf("present", "attendance", "attended", "who came", "members present"),
        AGENDA to listOf("agenda"),
        DECISIONS to listOf("decisions", "decided", "resolutions", "decisions passed", "passed"),
        NOTES to listOf("notes", "minutes", "other notes"),
        APOLOGIES to listOf("apologies", "sent apologies", "salaamugai", "absent with apologies"),
        CLOSING to listOf("closing note", "closing", "closing line", "cost")
    )

    /** Columns form exports add that are not part of a meeting: left out without asking. */
    private val NOT_NEEDED = listOf("timestamp", "email address", "email")

    /** A meeting ready to bring in, from row [line]; [notInGroup]: those present kept by name. */
    data class Row(val line: Int, val meeting: Meeting, val notInGroup: List<String>)

    data class Check(
        val ready: List<Row>,
        /**
         * Each name in the file that is not written exactly as a person of the group, with who it is taken to be: a close
         * spelling guessed (hand-written names vary, owner 2026-12-29), the person chosen, or null (kept as written).
         */
        val who: List<Pair<String, String?>> = emptyList(),
        val problems: List<ImportProblem>,
        /** Columns it needs and did not find (only the date is needed). */
        val missing: List<String>,
        /** Columns it does not know, as written: the person says what each holds, or leaves it out. */
        val unknownColumns: List<String>,
        /** Rows already in the app (a meeting of the group on that day and time): skipped. */
        val duplicates: List<Int>
    )

    /**
     * Reads [table] (its first row with a date column names the columns). [people]: the group's people (key, name);
     * [existing]: its meetings; [columns]: unknown columns the person matched (name as written, lower case -> one
     * of [COLUMN_NAMES], or "" to leave it out); [audience]: who outside the group reads them (the group's choice);
     * [chosen]: who a name is, as the person chose (by its simple form; [AS_WRITTEN] keeps it as written).
     */
    fun check(
        table: List<List<String>>,
        people: List<Pair<String, String>>,
        existing: List<Meeting>,
        importId: String,
        today: String,
        audience: String,
        newId: () -> String,
        columns: Map<String, String> = emptyMap(),
        chosen: Map<String, String> = emptyMap(),
        /**
         * Who was in the committee on a meeting's day, given those marked at it (present or apologies): the attendance is
         * counted out of them. Owner, 2026-12-29: an imported meeting said "7 of 7" for a committee of 11, as only those
         * present were counted. By default its people now and anyone marked who is one of them.
         */
        membersOn: (date: String, marked: List<String>) -> Int = { _, _ -> people.size }
    ): Check {
        fun heading(cell: String): String? {
            val name = cell.trim().lowercase(Locale.ROOT)
            columns[name]?.let { return it.ifEmpty { null } }
            return ALIASES.entries.firstOrNull { name in it.value }?.key
        }
        val start = table.take(20).indexOfFirst { row -> row.any { heading(it) == DATE } }
        if (start < 0) return Check(emptyList(), emptyList(), emptyList(), listOf(DATE), emptyList(), emptyList())
        val header = table[start]
        val at = header.mapIndexedNotNull { i, cell -> heading(cell)?.let { it to i } }.toMap()
        val unknown = header.filter { cell -> cell.isNotBlank() && heading(cell) == null && cell.trim().lowercase(Locale.ROOT) !in columns &&
            cell.trim().lowercase(Locale.ROOT) !in NOT_NEEDED }
        val ready = mutableListOf<Row>()
        val problems = mutableListOf<ImportProblem>()
        val duplicates = mutableListOf<Int>()
        val byName = people.associate { (key, name) -> simple(name) to key }
        // Every name in the file not written exactly as one of the group: a close spelling is guessed, the person checks.
        val rows = table.drop(start + 1)
        fun column(row: List<String>, c: String) = at[c]?.let { row.getOrNull(it) }.orEmpty()
        // The chair and those who proposed or seconded are people too (owner, 2026-12-30: the meeting page showed the
        // chair as the sheet spelt it while the minutes had the right name): asked about and written as the person.
        val unclear = rows.flatMap { row -> names(column(row, PRESENT)) + names(column(row, APOLOGIES)) +
            listOf(column(row, CHAIR).trim()).filter { it.isNotEmpty() } +
            numbered(column(row, DECISIONS)).flatMap { proposers(it).toList() }.filter { it.isNotBlank() } }
            .distinctBy { simple(it) }.filter { byName[simple(it)] == null }
        val guessed = ClassAttendanceImport.guess(unclear, people.map { (key, name) -> ClassPerson(key, name) })
        val who = unclear.associate { n -> simple(n) to (chosen[simple(n)] ?: guessed[n]) }
        /** The person's key, or the name as written when it is no one of the group. */
        fun keyOf(name: String) = byName[simple(name)] ?: who[simple(name)]?.takeIf { it != AS_WRITTEN } ?: name
        /** The person's name as the app has it, or the name as written when it is no one of the group. */
        val nameByKey = people.toMap()
        fun nameOf(written: String) = written.trim().takeIf { it.isNotEmpty() }?.let { w -> nameByKey[keyOf(w)] ?: w }.orEmpty()
        // Those kept by the name written (not among the committee's people) were there too: counted with the committee,
        // so the record never says more present than it had (reviewer, build 306: "Present: 6 of 4").
        fun total(date: String, marked: List<String>) = membersOn(date, marked) + marked.count { it !in nameByKey }
        rows.forEachIndexed { index, row ->
            val line = start + index + 2
            if (row.all { it.isBlank() }) return@forEachIndexed
            fun cell(column: String) = at[column]?.let { row.getOrNull(it) }.orEmpty().trim()
            val date = MemberImport.date(cell(DATE))
            if (date == null) {
                problems += ImportProblem(line, R.string.meetings_import_problem_date, listOf(cell(DATE).ifBlank { "-" }))
                return@forEachIndexed
            }
            // A record of a meeting held: a day still to come is a mistake in the sheet (a year typed wrong), not a meeting.
            if (date > today) {
                problems += ImportProblem(line, R.string.meetings_import_problem_later, listOf(cell(DATE)))
                return@forEachIndexed
            }
            val time = time(cell(START)).orEmpty()
            if (existing.any { it.date == date && (time.isEmpty() || it.time.isEmpty() || it.time == time) } ||
                ready.any { it.meeting.date == date && it.meeting.time == time }) {
                duplicates += line
                return@forEachIndexed
            }
            val agenda = numbered(cell(AGENDA))
            val present = names(cell(PRESENT))
            val keys = present.map(::keyOf)
            val apologies = names(cell(APOLOGIES)).map(::keyOf).filter { it !in keys }
            val decisions = numbered(cell(DECISIONS)).mapIndexed { i, text ->
                val (proposer, seconder) = proposers(text)
                Decision(Decision.newId(), text, agendaItem = if (i < agenda.size) i else -1, proposedBy = nameOf(proposer), secondedBy = nameOf(seconder))
            }
            val asWritten = header.indices.mapNotNull { i ->
                val value = row.getOrNull(i).orEmpty().trim()
                val name = header[i].trim()
                if (value.isEmpty() || name.lowercase(Locale.ROOT) in NOT_NEEDED) null else "$name: $value"
            }
            ready += Row(line, Meeting(
                id = newId(), date = date, time = time, endTime = time(cell(END)).orEmpty(), number = cell(NUMBER),
                chair = nameOf(cell(CHAIR)), held = true, official = true, audience = audience,
                agenda = agenda, present = keys.distinct(), total = total(date, (keys + apologies).distinct()), decisions = decisions, minutes = cell(NOTES),
                apologies = apologies.distinct(), closingNote = cell(CLOSING),
                status = Meeting.APPROVED, imported = true, importId = importId, importedOn = today, recordedAs = asWritten
            ), (present + names(cell(APOLOGIES))).filter { keyOf(it) == it && byName[simple(it)] == null }.distinct())
        }
        return Check(ready, unclear.map { it to who[simple(it)]?.takeIf { k -> k != AS_WRITTEN } }, problems, emptyList(), unknown, duplicates)
    }

    /** Chosen for a name that is no one of the group (a guest): kept as written. */
    const val AS_WRITTEN = "-"

    /** A name as compared: lower case, single spaces. */
    fun simple(name: String) = name.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    /** Those present, one each: separated by commas (also the Arabic comma), semicolons or new lines. */
    fun names(cell: String): List<String> = cell.split(',', '،', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Numbered text ("Agenda. 1: Annual meeting... 2: Budget...") as its items. Only the next number in order starts
     * an item, so a number inside an item ("the 6. term") stays in it. A short heading before the first number
     * ("Agenda.") is left out; text without numbers is one item per line.
     */
    fun numbered(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val marks = Regex("(?<![\\w/:.-])(\\d{1,2})\\s*[:.)]\\s+").findAll(text).toList()
        val starts = mutableListOf<MatchResult>()
        for (m in marks) if (m.groupValues[1].toInt() == starts.size + 1) starts += m
        if (starts.isEmpty()) return text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val before = text.substring(0, starts.first().range.first).trim()
        val items = starts.mapIndexed { i, m ->
            text.substring(m.range.last + 1, if (i + 1 < starts.size) starts[i + 1].range.first else text.length).trim()
        }.filter { it.isNotEmpty() }
        return if (before.length > HEADING_LONGEST) listOf(before) + items else items
    }

    /** Text before the first number up to this long is a heading ("Faas kurevunu kankan."), longer is an item. */
    private const val HEADING_LONGEST = 40

    /**
     * Who proposed and who seconded a decision, when its words say so: "proposed by X, seconded by Y", or as old
     * Dhivehi minutes write it, "hushaelhumaki (X) husha alhaa (Y)" (or "hushahelhumakee (X) hushahalhaa (Y)"). Otherwise "" (never guessed).
     */
    fun proposers(text: String): Pair<String, String> {
        Regex("husha+h?\\s*elhumak[ie]+\\s*\\(([^)]+)\\)[^(]*\\(([^)]+)\\)", RegexOption.IGNORE_CASE).find(text)?.let {
            return it.groupValues[1].trim() to it.groupValues[2].trim()
        }
        val by = Regex("proposed by\\s+([^,.;()]+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim().orEmpty()
        val second = Regex("seconded by\\s+([^,.;()]+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim().orEmpty()
        return by to second
    }

    /** "4:41:00 PM", "16:41", "4.41 pm" or an Excel time (a part of a day) as "16:41"; null when not a time. */
    fun time(raw: String): String? {
        val t = raw.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return null
        Regex("^0?\\.(\\d+)$").find(t)?.let {
            val minutes = Math.round(("0." + it.groupValues[1]).toDouble() * 24 * 60).toInt()
            return "%02d:%02d".format(Locale.ROOT, minutes / 60 % 24, minutes % 60)
        }
        val m = Regex("(\\d{1,2})[:.](\\d{2})(?::\\d{2})?\\s*([ap])?\\.?m?\\.?").find(t) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        when (m.groupValues[3]) {
            "p" -> if (hour < 12) hour += 12
            "a" -> if (hour == 12) hour = 0
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return "%02d:%02d".format(Locale.ROOT, hour, minute)
    }

    /**
     * The group's held meetings as a file this import reads back (owner, 2026-11-12: a backup, or moving to another
     * organisation), oldest first. [nameOf]: a person's name by their key (someone kept by name is their own key).
     * Agenda and decisions are numbered "1: ... 2: ..."; who proposed and seconded is added to a decision when its
     * words do not already say it. What a file cannot hold stays out: lateness, votes, follow-ups.
     */
    fun asFile(meetings: List<Meeting>, nameOf: (String) -> String): List<List<String>> {
        fun numberedCell(items: List<String>) = items.mapIndexed { i, t -> "${i + 1}: $t" }.joinToString("\n")
        val rows = meetings.filter { it.held }.sortedWith(compareBy({ it.date }, { it.time })).map { m ->
            val decisions = m.decisions.map { d ->
                val by = listOfNotNull(d.proposedBy.ifBlank { null }?.let { "proposed by $it" }, d.secondedBy.ifBlank { null }?.let { "seconded by $it" })
                if (by.isEmpty() || proposers(d.text) != ("" to "")) d.text
                else d.text + " (" + by.joinToString(", ") + ")"
            }
            listOf(m.date, m.time, m.endTime, m.number, m.chair, m.present.joinToString(", ") { nameOf(it) },
                m.apologies.joinToString(", ") { nameOf(it) }, numberedCell(m.agenda), numberedCell(decisions), m.minutes, m.closingNote)
        }
        return listOf(COLUMN_NAMES) + rows
    }

    /** Imports done in [meetings], newest first: id, the day it was done, and its meetings. */
    fun batches(meetings: List<Meeting>): List<Triple<String, String, List<Meeting>>> =
        meetings.filter { it.imported && it.importId.isNotEmpty() }.groupBy { it.importId }
            .map { (id, list) -> Triple(id, list.first().importedOn, list.sortedBy { it.date }) }
            .sortedByDescending { it.second }
}
