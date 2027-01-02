package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Reads a table copied or saved from a spreadsheet: CSV (commas or semicolons) or rows pasted from
 * Google Sheets or Excel (tabs). Quoted cells may hold commas, quotes ("") and line breaks.
 */
object Table {
    fun parse(text: String): List<List<String>> {
        val clean = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        val firstLine = clean.substringBefore('\n')
        val separator = when {
            '\t' in firstLine -> '\t'
            firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
            else -> ','
        }
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < clean.length) {
            val c = clean[i]
            when {
                quoted && c == '"' && clean.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                quoted -> cell.append(c)
                c == separator -> { row.add(cell.toString().trim()); cell.clear() }
                c == '\n' -> { row.add(cell.toString().trim()); cell.clear(); rows.add(row); row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString().trim()); rows.add(row) }
        return rows.filter { r -> r.any { it.isNotEmpty() } }
    }

    /** One line of cells, quoted where needed, as a spreadsheet's row (for example the column names). */
    fun line(cells: List<String>): String =
        cells.joinToString(",") { if (it.any { c -> c == ',' || c == '"' || c == '\n' }) "\"" + it.replace("\"", "\"\"") + "\"" else it }
}

/** One member's answers that an update will change: [before] all their answers, [changes] the new ones. */
data class MemberUpdate(val line: Int, val person: Person, val before: Map<String, Any>, val changes: Map<String, Any>)

data class UpdateCheck(
    val updates: List<MemberUpdate>,
    val problems: List<ImportProblem>,
    val unusedColumns: List<String>,
    /** The column that tells which member each row is (an ID card number, or the full name). */
    val keyColumn: String?,
    /** No column tells which member a row is: nothing can be updated. */
    val noKeyColumn: Boolean
)

/** One member ready to import. [line] is the row number people see in their spreadsheet. */
data class ImportRow(val line: Int, val name: String, val current: Boolean, val answers: Map<String, Any>,
                     val joinedOn: String = "", val leftOn: String = "")

/** Why one row can't be imported. [args] start with the field's name where there is one. */
data class ImportProblem(val line: Int, val message: Int, val args: List<String> = emptyList())

data class ImportCheck(
    val ready: List<ImportRow>,
    val problems: List<ImportProblem>,
    /** Columns that match no field; they are left out. */
    val unusedColumns: List<String>,
    /** The table has no "Full name" column, so nothing can be imported. */
    val noNameColumn: Boolean,
    /**
     * Rows of members already in the register (row, name), left out (owner, 2026-11-16: the same file with a few new
     * members imports only the new ones). Only where names are checked; each can still be imported as someone else.
     */
    val alreadyIn: List<Pair<Int, String>> = emptyList(),
    /**
     * Rows whose name is written like a member's in the register, not the same (row, name in the file, the member's
     * name): maybe already in, with their name spelt another way (owner, 2026-12-06: the same care in every import).
     * Left out like [alreadyIn]; each can still come in as someone else.
     */
    val maybeIn: List<Triple<Int, String, String>> = emptyList()
) {
    val rowsWithProblems: Int get() = problems.map { it.line }.distinct().size
}

/**
 * Checks a table of members against the organisation's form before anything is saved, so the admin
 * sees every problem at once and nothing half-imported is left behind. Column names are the form's
 * field names, in any order and any case. Answers are checked as the member form checks them:
 * choices must be one of the choices (dependent choices: one of the choices for the given answer),
 * required answers must be given, and answers to questions the form would not ask are left out.
 */
object MemberImport {
    private val DATE_FORMS = listOf(
        Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$") to listOf(1, 2, 3),
        Regex("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})$") to listOf(3, 2, 1)
    )
    /** Keys of the built-in dates in an update's changes (they are not answers to questions). */
    const val JOINED = "@joined"
    const val LEFT = "@left"
    /** The built-in date columns' names in English; the screens add the app's own words. */
    val JOINED_COLUMNS = setOf("joined on", "date joined", "joined")
    val LEFT_COLUMNS = setOf("left on", "date left", "left")
    internal val YES = setOf("yes", "y", "true", "1")
    internal val NO = setOf("no", "n", "false", "0")

    /**
     * [nameColumns] and [activeColumns]: the accepted names of the full name and "active member"
     * columns, in every language the app speaks (lower case). [extraYes] and [extraNo]: the app's
     * own words for yes and no in the person's language.
     */
    fun check(
        form: MemberForm,
        table: List<List<String>>,
        existing: List<Person>,
        nameColumns: Set<String>,
        activeColumns: Set<String>,
        extraYes: Set<String> = emptySet(),
        extraNo: Set<String> = emptySet(),
        /** Rows the person said are a different person with the same name (Fix): imported anyway. */
        allowSameName: Set<Int> = emptySet(),
        /** The accepted names of the built-in "Joined on" and "Left on" columns (lower case). */
        joinedColumns: Set<String> = JOINED_COLUMNS,
        leftColumns: Set<String> = LEFT_COLUMNS
    ): ImportCheck {
        val header = table.firstOrNull().orEmpty().map { it.trim() }
        val nameAt = header.indexOfFirst { it.lowercase() in nameColumns }
        val activeAt = header.indexOfFirst { it.lowercase() in activeColumns }
        val joinedAt = header.indexOfFirst { it.lowercase() in joinedColumns }
        val leftAt = header.indexOfFirst { it.lowercase() in leftColumns }
        val fieldAt = form.inUse.associateWith { field -> header.indexOfFirst { field.isNamed(it) } }
            .filterValues { it >= 0 }
        val used = setOf(nameAt, activeAt, joinedAt, leftAt) + fieldAt.values
        val unused = header.filterIndexed { i, h -> i !in used && h.isNotEmpty() }
        if (nameAt < 0) return ImportCheck(emptyList(), emptyList(), unused, noNameColumn = true)

        val yes = YES + extraYes.map { it.lowercase() }
        val no = NO + extraNo.map { it.lowercase() }
        // Names are compared only when the organisation wants to hear about members with the same name.
        val registerNames = existing.map { it.name.trim().lowercase() }.toSet()
        val fileNames = mutableMapOf<String, Int>() // name -> first row with it
        val takenUnique = mutableMapOf<String, Int>() // field + answer -> first row
        val ready = mutableListOf<ImportRow>()
        val problems = mutableListOf<ImportProblem>()
        val alreadyIn = mutableListOf<Pair<Int, String>>()
        val maybeIn = mutableListOf<Triple<Int, String, String>>()

        table.drop(1).forEachIndexed { index, cells ->
            val line = index + 2 // the header is row 1
            val rowProblems = mutableListOf<ImportProblem>()
            fun cell(at: Int) = cells.getOrNull(at)?.trim().orEmpty()
            val name = cell(nameAt)
            when {
                name.isEmpty() -> rowProblems += ImportProblem(line, R.string.import_problem_no_name)
                !form.nameCheck || line in allowSameName -> Unit
                name.lowercase() in registerNames -> { alreadyIn += line to name; return@forEachIndexed }
                existing.firstOrNull { LikelySame.alike(it.name, name) } != null -> {
                    maybeIn += Triple(line, name, existing.first { LikelySame.alike(it.name, name) }.name); return@forEachIndexed
                }
                name.lowercase() in fileNames ->
                    rowProblems += ImportProblem(line, R.string.import_problem_same_name_in_file, listOf(name, fileNames.getValue(name.lowercase()).toString()))
            }
            val activeText = if (activeAt >= 0) cell(activeAt).lowercase() else ""
            val current = when {
                activeText.isEmpty() || activeText in yes -> true
                activeText in no -> false
                else -> { rowProblems += ImportProblem(line, R.string.import_problem_yes_no, listOf(header[activeAt], cell(activeAt))); true }
            }
            fun dateAt(at: Int): String = if (at < 0 || cell(at).isEmpty()) "" else date(cell(at))
                ?: "".also { rowProblems += ImportProblem(line, R.string.import_problem_date, listOf(header[at], cell(at))) }
            val joinedOn = dateAt(joinedAt)
            val leftOn = dateAt(leftAt)
            // Fields are read parents first, so an island is checked against the atoll in the same row.
            val answers = mutableMapOf<String, Any>()
            for (field in byDependency(form)) {
                if (!form.shows(field, answers)) continue
                val raw = fieldAt[field]?.let { cell(it) }.orEmpty()
                if (raw.isEmpty()) {
                    if (field.required && field.type != FieldType.YesNo) rowProblems += ImportProblem(line, R.string.import_problem_required, listOf(field.label))
                    continue
                }
                val value = convert(form, field, raw, answers, yes, no)
                if (value is ImportProblem) rowProblems += value.copy(line = line)
                else if (value != null) answers[field.id] = value
            }
            for (field in form.inUse.filter { it.unique }) {
                val key = field.uniqueValue(answers[field.id]) ?: continue
                takenUnique[field.id + "\u0000" + key]?.let { first ->
                    rowProblems += ImportProblem(line, R.string.import_problem_unique, listOf(field.label, first.toString()))
                }
            }
            if (rowProblems.isEmpty()) {
                ready += ImportRow(line, name, current, answers, joinedOn, leftOn)
                fileNames.putIfAbsent(name.lowercase(), line)
                form.inUse.filter { it.unique }.forEach { f -> f.uniqueValue(answers[f.id])?.let { takenUnique[f.id + "\u0000" + it] = line } }
            } else problems += rowProblems
        }
        return ImportCheck(ready, problems, unused, noNameColumn = false, alreadyIn = alreadyIn, maybeIn = maybeIn)
    }

    /**
     * Checks a table that updates members already in the register ("Update existing members").
     * Each row is matched to one member by an identifying column: the first column that is a
     * unique field (an ID card number), or else the full name. Only the cells that hold something
     * change anything: an empty cell never erases. With [replace] off, answers a member already has
     * are kept and only missing ones are filled. [everyone] holds every member with all their answers.
     */
    fun checkUpdate(
        form: MemberForm,
        table: List<List<String>>,
        everyone: List<Pair<Person, Map<String, Any>>>,
        nameColumns: Set<String>,
        replace: Boolean,
        extraYes: Set<String> = emptySet(),
        extraNo: Set<String> = emptySet(),
        joinedColumns: Set<String> = JOINED_COLUMNS,
        leftColumns: Set<String> = LEFT_COLUMNS
    ): UpdateCheck {
        val header = table.firstOrNull().orEmpty().map { it.trim() }
        val fieldAt = form.inUse.associateWith { field -> header.indexOfFirst { field.isNamed(it) } }
            .filterValues { it >= 0 }
        val joinedAt = header.indexOfFirst { it.lowercase() in joinedColumns }
        val leftAt = header.indexOfFirst { it.lowercase() in leftColumns }
        val keyField = fieldAt.keys.firstOrNull { it.unique }
        val nameAt = header.indexOfFirst { it.lowercase() in nameColumns }
        val keyAt = keyField?.let { fieldAt.getValue(it) } ?: nameAt
        val used = setOf(nameAt, joinedAt, leftAt) + fieldAt.values
        val unused = header.filterIndexed { i, h -> i !in used && h.isNotEmpty() }
        if (keyAt < 0) return UpdateCheck(emptyList(), emptyList(), unused, null, noKeyColumn = true)
        val keyLabel = keyField?.label ?: header[nameAt]

        val yes = YES + extraYes.map { it.lowercase() }
        val no = NO + extraNo.map { it.lowercase() }
        val updates = mutableListOf<MemberUpdate>()
        val problems = mutableListOf<ImportProblem>()
        val seen = mutableMapOf<String, Int>() // member id -> first row
        // Unique answers as they will be after the update, to catch two members ending up with the same one.
        val taken = mutableMapOf<String, String>() // field + answer -> member id
        everyone.forEach { (person, values) ->
            form.inUse.filter { it.unique }.forEach { f -> f.uniqueValue(values[f.id])?.let { taken[f.id + "\u0000" + it] = person.id } }
        }

        table.drop(1).forEachIndexed { index, cells ->
            val line = index + 2
            fun cell(at: Int) = cells.getOrNull(at)?.trim().orEmpty()
            val key = cell(keyAt)
            val matches = if (key.isEmpty()) emptyList() else everyone.filter { (person, values) ->
                if (keyField != null) keyField.uniqueValue(values[keyField.id]) == keyField.uniqueValue(key)
                else person.name.trim().equals(key, ignoreCase = true)
            }
            when {
                key.isEmpty() -> { problems += ImportProblem(line, R.string.import_problem_no_key, listOf(keyLabel)); return@forEachIndexed }
                matches.isEmpty() -> { problems += ImportProblem(line, R.string.import_problem_no_member, listOf(keyLabel, key)); return@forEachIndexed }
                matches.size > 1 -> { problems += ImportProblem(line, R.string.import_problem_many_members, listOf(keyLabel, key)); return@forEachIndexed }
            }
            val (person, before) = matches.single()
            seen[person.id]?.let { first ->
                problems += ImportProblem(line, R.string.import_problem_member_twice, listOf(person.name, first.toString())); return@forEachIndexed
            }
            val rowProblems = mutableListOf<ImportProblem>()
            val answers = before.toMutableMap()
            val changes = mutableMapOf<String, Any>()
            for (field in byDependency(form)) {
                if (field == keyField) continue
                val raw = fieldAt[field]?.let { cell(it) }.orEmpty()
                if (raw.isEmpty() || !form.shows(field, answers)) continue
                val value = convert(form, field, raw, answers, yes, no)
                if (value is ImportProblem) { rowProblems += value.copy(line = line); continue }
                if (value == null || FormField.answerText(value) == FormField.answerText(before[field.id])) continue
                if (before[field.id] != null && !replace) continue
                answers[field.id] = value
                changes[field.id] = value
            }
            // The built-in dates: filled in where missing, or replaced when asked, like any answer.
            for ((at, key, now) in listOf(Triple(joinedAt, JOINED, person.joinedOn), Triple(leftAt, LEFT, person.leftOn))) {
                if (at < 0 || cell(at).isEmpty()) continue
                val day = date(cell(at))
                if (day == null) { rowProblems += ImportProblem(line, R.string.import_problem_date, listOf(header[at], cell(at))); continue }
                if (day != now && (now.isEmpty() || replace)) changes[key] = day
            }
            for (field in form.inUse.filter { it.unique }) {
                val new = field.uniqueValue(changes[field.id]) ?: continue
                val holder = taken[field.id + "\u0000" + new]
                if (holder != null && holder != person.id) {
                    val other = everyone.firstOrNull { it.first.id == holder }?.first?.name ?: "?"
                    rowProblems += ImportProblem(line, R.string.import_problem_unique_member, listOf(field.label, other))
                }
            }
            if (rowProblems.isNotEmpty()) { problems += rowProblems; return@forEachIndexed }
            seen[person.id] = line
            if (changes.isNotEmpty()) {
                form.inUse.filter { it.unique }.forEach { f -> f.uniqueValue(changes[f.id])?.let { taken[f.id + "\u0000" + it] = person.id } }
                updates += MemberUpdate(line, person, before, changes)
            }
        }
        return UpdateCheck(updates, problems, unused, keyLabel, noKeyColumn = false)
    }

    /** The answer as stored, or the problem with it (its line is filled in by the caller). */
    internal fun convert(form: MemberForm, field: FormField, raw: String, answers: Map<String, Any>, yes: Set<String>, no: Set<String>): Any? =
        when (field.type) {
            FieldType.YesNo -> when (raw.lowercase()) {
                in yes -> true
                in no -> false
                else -> ImportProblem(0, R.string.import_problem_yes_no, listOf(field.label, raw))
            }
            FieldType.Choice -> form.options(field, answers).firstOrNull { field.isChoice(it, raw) }
                ?: ImportProblem(0, R.string.import_problem_choice, listOf(field.label, raw))
            FieldType.Country -> countryCode(raw) ?: ImportProblem(0, R.string.import_problem_country, listOf(field.label, raw))
            FieldType.Date -> date(raw) ?: ImportProblem(0, R.string.import_problem_date, listOf(field.label, raw))
            // Several choices in one cell, separated by commas or semicolons, each one of the choices.
            FieldType.Choices -> raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.let { parts ->
                val found = parts.map { p -> field.choices.firstOrNull { field.isChoice(it, p) } }
                val wrong = parts.zip(found).firstOrNull { it.second == null }?.first
                if (wrong != null) ImportProblem(0, R.string.import_problem_choice, listOf(field.label, wrong)) else FieldInput.stored(field, found.filterNotNull())
            }
            FieldType.Time -> time(raw) ?: ImportProblem(0, R.string.import_problem_time, listOf(field.label, raw))
            else -> FieldInput.problem(field, raw)?.let { ImportProblem(0, R.string.import_problem_answer, listOf(field.label, raw)) }
                ?: FieldInput.stored(field, raw)
        }

    /** Fields ordered so that every field comes after the fields it depends on. */
    internal fun byDependency(form: MemberForm): List<FormField> {
        fun depth(field: FormField, seen: Set<String> = emptySet()): Int =
            if (field.id in seen) 0
            else listOfNotNull(field.showWhenField, field.choicesFrom).mapNotNull { form.field(it) }
                .maxOfOrNull { depth(it, seen + field.id) + 1 } ?: 0
        return form.inUse.sortedBy { depth(it) }
    }

    /**
     * "14:05", "9:30", "2:05 PM" or Excel's fraction of a day (0.5 is noon), stored as "14:05".
     */
    fun time(raw: String): String? {
        val t = raw.trim().lowercase()
        t.toDoubleOrNull()?.takeIf { it >= 0.0 && it < 1.0 && t.contains('.') }?.let { f ->
            val minutes = Math.round(f * 24 * 60).toInt().coerceAtMost(23 * 60 + 59)
            return "%02d:%02d".format(java.util.Locale.ROOT, minutes / 60, minutes % 60)
        }
        val m = Regex("^(\\d{1,2})[:.](\\d{2})(:\\d{2})?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?$").find(t) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        val half = m.groupValues[4]
        if (half.isNotEmpty()) {
            if (h !in 1..12) return null
            h = h % 12 + if (half.startsWith("p")) 12 else 0
        }
        return if (h in 0..23 && min in 0..59) "%02d:%02d".format(java.util.Locale.ROOT, h, min) else null
    }

    /** "2026-10-20", "20/10/2026", "20.10.2026" or "20-10-2026", stored as "2026-10-20". */
    fun date(raw: String): String? {
        // Excel files keep dates as a day count from 30 December 1899 (45000 is 15 March 2023).
        Regex("^(\\d{5})(\\.\\d+)?$").find(raw.trim())?.let { serial ->
            val day = java.util.GregorianCalendar(1899, java.util.Calendar.DECEMBER, 30)
            day.add(java.util.Calendar.DAY_OF_MONTH, serial.groupValues[1].toInt())
            return "%04d-%02d-%02d".format(Locale.ROOT, day.get(java.util.Calendar.YEAR),
                day.get(java.util.Calendar.MONTH) + 1, day.get(java.util.Calendar.DAY_OF_MONTH))
        }
        for ((form, order) in DATE_FORMS) {
            val parts = form.find(raw.trim())?.groupValues ?: continue
            val (y, m, d) = order.map { parts[it].toInt() }
            if (m !in 1..12 || d !in 1..31) return null
            val days = java.util.GregorianCalendar(y, m - 1, 1).getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            return if (d > days) null else "%04d-%02d-%02d".format(Locale.ROOT, y, m, d)
        }
        return null
    }

    /** A country by its two-letter code or its name in English or the phone's language. */
    fun countryCode(raw: String): String? {
        val text = raw.trim()
        val codes = Locale.getISOCountries()
        codes.firstOrNull { it.equals(text, ignoreCase = true) }?.let { return it }
        return codes.firstOrNull { code ->
            val place = Locale("", code)
            place.getDisplayCountry(Locale.ENGLISH).equals(text, ignoreCase = true) ||
                place.getDisplayCountry(Locale.getDefault()).equals(text, ignoreCase = true)
        }
    }
}

/**
 * Column names an activities table may use, in every language the app speaks (lower case), and
 * the words for kinds and involvement as the person's language says them (lower case -> stored).
 */
data class ActivityColumns(
    val date: Set<String>, val kind: Set<String>, val involvement: Set<String>, val partners: Set<String>,
    val place: Set<String>, val members: Set<String>, val guests: Set<String>, val series: Set<String>,
    val title: Set<String>, val notes: Set<String>,
    val kindWords: Map<String, String>, val involvementWords: Map<String, String>,
    /** People reached ("220", "about 220" or "200+"), and by the organisation's groups ("Women 120; Men 100"). */
    val reached: Set<String> = setOf("people reached"), val reachedBy: Set<String> = setOf("reached by group")
)

/** One activity ready to import, from row [line]. */
/** Row numbers said briefly, runs joined by [range] ("2 to 62"): "2 to 62, 70". */
fun shownLines(lines: List<Int>, range: (Int, Int) -> String): String {
    val runs = mutableListOf<IntRange>()
    lines.distinct().sorted().forEach { n -> if (runs.isNotEmpty() && runs.last().last == n - 1) runs[runs.lastIndex] = runs.last().first..n else runs += n..n }
    return runs.joinToString(", ") { if (it.first == it.last) "${it.first}" else range(it.first, it.last) }
}

/**
 * A row ready to import; [sameNamed]: its guests whose name more than one person in People has, kept as written
 * (not made a new person), to be chosen on the activity.
 */
data class ActivityRow(val line: Int, val activity: Activity, val sameNamed: List<String> = emptyList())

/** [already]: rows of activities already recorded (see [ActivityImport.check]), left out so nothing is recorded twice. */
data class ActivityImportCheck(
    val ready: List<ActivityRow>,
    val problems: List<ImportProblem>,
    val unusedColumns: List<String>,
    val missingColumns: List<String>,
    val already: List<Int> = emptyList(),
    /** Rows maybe already recorded under another title, left out unless ticked (see [ActivityImport.check]). */
    val maybe: List<MaybeRecorded> = emptyList(),
    /** Guests found in People and linked, by row: "Aminath Sofaa (Guests)". */
    val linkedGuests: List<Pair<Int, String>> = emptyList()
)

/** A row on the same day and of the same kind as a recorded activity with another title ([recorded]). */
data class MaybeRecorded(val line: Int, val title: String, val recorded: String)

/**
 * Checks a table of activities before anything is saved, as member import does: dates, kinds and
 * involvement must be understood; members who took part must be found in the register by name (a
 * name that matches no member, or several, is listed); several partners, members or guests in one
 * cell are separated by ";" (or ","); the organisation's own questions are checked like the form.
 *
 * The same file can be imported again with a few rows added (owner, 2026-11-15: 61 activities recorded, a few more
 * to add): a row of an activity already recorded is left out and said so, and only the new rows are imported.
 */
object ActivityImport {
    /** Chosen for a name in the members column ([check]'s chosenMembers): not a member then, kept as a guest. */
    const val AS_GUEST = "@guest"
    /** The kinds and ways of taking part as written in English sheets (lower case), besides the app's own words. */
    val ENGLISH_KINDS = mapOf(
        "meeting" to "@meeting", "workshop" to "@workshop", "training" to "@training", "awareness programme" to "@awareness",
        "awareness" to "@awareness", "event" to "@event", "visit" to "@visit", "other" to "@other"
    )
    val ENGLISH_INVOLVEMENT = mapOf(
        "we held it" to Activity.HELD, "held" to Activity.HELD, "we attended" to Activity.ATTENDED, "attended" to Activity.ATTENDED,
        "we took part" to Activity.TOOK_PART, "took part" to Activity.TOOK_PART
    )
    /** The columns in English, as [asFile] writes them (the import reads them, and the app's own words too). */
    val ENGLISH_COLUMNS = listOf("Date", "Kind of activity", "How we were involved", "Partners", "Place", "Members who took part",
        "Guests from outside", "Part of a series", "Short title", "Notes", "People reached", "Reached by group")

    /** People reached in a cell: "220", or "about 220" / "200+" when estimated; "" when not counted. */
    internal fun reachedCell(r: Reached?): String = when {
        r == null || r.total <= 0 -> ""
        r.estimate -> "about ${r.total}"
        else -> r.total.toString()
    }

    /** The groups in a cell, "Women 120; Men 100". */
    internal fun reachedByCell(r: Reached?): String = r?.parts.orEmpty().joinToString("; ") { (g, n) -> "$g $n" }

    /**
     * Reads the two cells back, or null with nothing in them; a problem (as [ImportProblem] without its line) when a
     * number can't be read.
     */
    internal fun reachedOf(total: String, byGroup: String): Any? {
        val t = total.trim().lowercase(Locale.ROOT)
        val estimate = t.startsWith("about") || t.startsWith("~") || t.endsWith("+") || t.startsWith("around")
        val digits = t.removePrefix("about").removePrefix("around").removePrefix("~").removeSuffix("+").trim().replace(",", "")
        val n = if (digits.isEmpty()) 0 else digits.toIntOrNull() ?: return ImportProblem(0, R.string.import_problem_reached, listOf(total))
        val parts = byGroup.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { part ->
            val number = part.substringAfterLast(' ').replace(",", "").toIntOrNull()
            val group = part.substringBeforeLast(' ').trim()
            if (number == null || group.isEmpty() || !part.contains(' ')) return ImportProblem(0, R.string.import_problem_reached, listOf(part))
            group to number
        }.filter { it.second > 0 }
        return Reached(n, estimate && n > 0, parts).takeIf { it.people > 0 }
    }

    /**
     * [activities] as a file this import reads back (owner, 2026-11-12: a backup, or moving to another organisation),
     * oldest first, with the organisation's own questions ([form]) after the usual columns. Several partners, members
     * or guests in one cell are separated by "; ". What the import does not read stays out: the report area.
     */
    fun asFile(activities: List<Activity>, form: MemberForm): List<List<String>> {
        val kindWord = ENGLISH_KINDS.entries.distinctBy { it.value }.associate { it.value to it.key.replaceFirstChar { c -> c.uppercase() } }
        val involvementWord = mapOf(Activity.HELD to "We held it", Activity.ATTENDED to "We attended", Activity.TOOK_PART to "We took part")
        val questions = form.inUse
        val rows = activities.sortedWith(compareBy<Activity> { it.date }.thenBy { it.title.lowercase(Locale.ROOT) }).map { a ->
            listOf(a.date, kindWord[a.kind] ?: a.kind, involvementWord[a.involvement] ?: a.involvement, a.partners.joinToString("; "), a.place,
                a.members.joinToString("; ") { it.name }, a.guestNames.joinToString("; "), a.series, a.title, a.notes,
                reachedCell(a.reached), reachedByCell(a.reached)) +
                questions.map { FinanceImport.answerText(a.values[it.id]) }
        }
        return listOf(ENGLISH_COLUMNS + questions.map { it.label }) + rows
    }

    /**
     * The export with choices (owner, 2026-11-16: one export, and when it holds everything it imports again): the
     * activities [chosen], in [asFile]'s columns, only those named in [columns] (empty: all), in that file's order.
     */
    fun exportRows(chosen: List<Activity>, form: MemberForm, columns: List<String>): List<List<String>> {
        val full = asFile(chosen, form)
        if (columns.isEmpty()) return full
        val keep = full.first().indices.filter { full.first()[it] in columns }
        return full.map { row -> keep.map { row.getOrElse(it) { "" } } }
    }

    /** The columns an import cannot do without: an export without them is a table to read, not to import again. */
    val NEEDED_COLUMNS = listOf("Date", "Kind of activity")

    private fun split(cell: String): List<String> = cell.split(';', ',').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Partners in a cell, separated by ";" only: an organisation's name may hold commas ("Ministry of Health, Family and
     * Welfare", owner, 2026-11-16: cut at its commas it became three partners, "Ministry of Health", "Family", "and
     * Welfare."). People's names hold none, so members and guests may still be separated by commas too.
     */
    internal fun partners(cell: String): List<String> = cell.split(';').map { it.trim().trimEnd('.').trim() }.filter { it.isNotEmpty() }

    fun check(
        settings: ActivitySettings,
        table: List<List<String>>,
        members: List<Person>,
        columns: ActivityColumns,
        yes: Set<String> = MemberImport.YES,
        no: Set<String> = MemberImport.NO,
        /**
         * Who a name is, as chosen when fixing a row: row -> name (lower case) -> member id, or ""
         * to leave that name out. Used for names that match no member or several.
         */
        chosenMembers: Map<Int, Map<String, String>> = emptyMap(),
        /** The activities already recorded: a row of one of them is left out (see [sameActivity]). */
        existing: List<Activity> = emptyList(),
        /**
         * Everyone in People's groups who is not a member, with their groups' names (owner, 2026-12-06: a guest's name
         * is looked up as members' are): one person with a guest's name is linked; none or several stay a name.
         */
        people: List<Pair<ActivityMember, String>> = emptyList(),
        /** Rows maybe already recorded that the person ticked to import anyway. */
        includeMaybe: Set<Int> = emptySet()
    ): ActivityImportCheck {
        val header = table.firstOrNull().orEmpty().map { it.trim() }
        fun at(names: Set<String>) = header.indexOfFirst { it.lowercase() in names }
        val dateAt = at(columns.date); val kindAt = at(columns.kind); val involvementAt = at(columns.involvement)
        val partnersAt = at(columns.partners); val placeAt = at(columns.place); val membersAt = at(columns.members)
        val guestsAt = at(columns.guests); val seriesAt = at(columns.series); val titleAt = at(columns.title); val notesAt = at(columns.notes)
        val reachedAt = at(columns.reached); val reachedByAt = at(columns.reachedBy)
        val form = settings.form
        val fieldAt = form.inUse.associateWith { f -> header.indexOfFirst { f.isNamed(it) } }.filterValues { it >= 0 }
        val used = setOf(dateAt, kindAt, involvementAt, partnersAt, placeAt, membersAt, guestsAt, seriesAt, titleAt, notesAt, reachedAt, reachedByAt) + fieldAt.values
        val unused = header.filterIndexed { i, h -> i !in used && h.isNotEmpty() }
        val missing = listOfNotNull(columns.date.firstOrNull().takeIf { dateAt < 0 }, columns.kind.firstOrNull().takeIf { kindAt < 0 })
        if (missing.isNotEmpty()) return ActivityImportCheck(emptyList(), emptyList(), unused, missing)

        val ready = mutableListOf<ActivityRow>()
        val problems = mutableListOf<ImportProblem>()
        val already = mutableListOf<Int>()
        val maybe = mutableListOf<MaybeRecorded>()
        val linkedGuests = mutableListOf<Pair<Int, String>>()
        // Each recorded activity stands for one row only, so two alike rows in the file and one recorded: one is new.
        val unmatched = existing.toMutableList()
        table.drop(1).forEachIndexed { index, cells ->
            val line = index + 2
            if (cells.all { it.isBlank() }) return@forEachIndexed
            fun cell(i: Int) = if (i < 0) "" else cells.getOrNull(i)?.trim().orEmpty()
            val rowProblems = mutableListOf<ImportProblem>()
            val date = MemberImport.date(cell(dateAt))
            if (date == null) rowProblems += ImportProblem(line, R.string.import_problem_date, listOf(header[dateAt], cell(dateAt)))
            val kindText = cell(kindAt)
            val kind = columns.kindWords[kindText.lowercase()] ?: settings.allKinds.firstOrNull { it.equals(kindText, ignoreCase = true) }
            // Known before anything else is checked, so a recorded activity's row raises no problems of its own.
            if (date != null && kind != null) {
                unmatched.firstOrNull { sameActivity(it, date, kind, cell(titleAt), cell(placeAt)) }?.let { recorded ->
                    unmatched.remove(recorded)
                    already += line
                    return@forEachIndexed
                }
                // The same day and kind under another title (corrected in the app since, owner 2026-12-06: "VLR
                // launching" was recorded as "Launch of Male' City's Voluntary Local Review"): asked, not imported twice.
                if (line !in includeMaybe) unmatched.firstOrNull { it.date == date && it.kind == kind }?.let { recorded ->
                    unmatched.remove(recorded)
                    maybe += MaybeRecorded(line, cell(titleAt), recorded.title)
                    return@forEachIndexed
                }
            }
            if (kind == null) rowProblems += ImportProblem(line, R.string.import_problem_choice, listOf(header[kindAt], kindText))
            val involvementText = cell(involvementAt)
            val involvement = if (involvementText.isEmpty()) Activity.HELD else columns.involvementWords[involvementText.lowercase()]
            if (involvement == null) rowProblems += ImportProblem(line, R.string.import_problem_choice, listOf(header[involvementAt], involvementText))
            // A name in the members column that was not a member then goes among the guests, as chosen (owner, 2026-12-31:
            // someone who came as a guest in 2025 may be a member now; the record says what they were then).
            val movedToGuests = mutableListOf<String>()
            val takingPart = split(cell(membersAt)).mapNotNull { name ->
                chosenMembers[line]?.get(name.lowercase())?.let { id ->
                    if (id == AS_GUEST) { movedToGuests += name; return@mapNotNull null }
                    return@mapNotNull members.firstOrNull { it.id == id }?.let { ActivityMember(it.id, it.name) }
                }
                val found = members.filter { it.name.trim().equals(name, ignoreCase = true) }
                when (found.size) {
                    1 -> ActivityMember(found[0].id, found[0].name)
                    0 -> { rowProblems += ImportProblem(line, R.string.import_problem_unknown_member, listOf(name)); null }
                    else -> { rowProblems += ImportProblem(line, R.string.import_problem_many_named, listOf(name)); null }
                }
            }
            val answers = mutableMapOf<String, Any>()
            for (field in MemberImport.byDependency(form)) {
                if (!form.shows(field, answers)) continue
                val raw = fieldAt[field]?.let { cell(it) }.orEmpty()
                if (raw.isEmpty()) {
                    if (field.required && field.type != FieldType.YesNo) rowProblems += ImportProblem(line, R.string.import_problem_required, listOf(field.label))
                    continue
                }
                val value = MemberImport.convert(form, field, raw, answers, yes, no)
                if (value is ImportProblem) rowProblems += value.copy(line = line) else if (value != null) answers[field.id] = value
            }
            val reached = reachedOf(cell(reachedAt), cell(reachedByAt))
            if (reached is ImportProblem) rowProblems += reached.copy(line = line)
            if (rowProblems.isNotEmpty()) { problems += rowProblems; return@forEachIndexed }
            // Guests found in People by their name, as members are in the register: one person, linked.
            val guestNames = (split(cell(guestsAt)) + movedToGuests).distinctBy { it.lowercase() }
            val linked = guestNames.mapNotNull { name ->
                people.filter { (m, _) -> m.name.trim().equals(name, ignoreCase = true) }.singleOrNull()?.let { name to it }
            }
            val sameNamed = guestNames.filter { name -> people.count { (m, _) -> m.name.trim().equals(name, ignoreCase = true) } > 1 }
            linked.forEach { (_, p) -> linkedGuests += line to "${p.first.name} (${p.second})" }
            ready += ActivityRow(line, Activity(
                id = "", date = date!!, kind = kind!!, involvement = involvement!!, title = cell(titleAt),
                partners = partners(cell(partnersAt)), place = cell(placeAt), members = takingPart.distinctBy { it.id },
                guests = guestNames.filter { n -> linked.none { it.first == n } }, series = cell(seriesAt), notes = cell(notesAt), values = answers,
                reached = reached as? Reached, people = linked.map { it.second.first }.distinctBy { it.id }
            ), sameNamed)
        }
        return ActivityImportCheck(ready, problems, unused, emptyList(), already, maybe, linkedGuests)
    }

    /**
     * Whether [recorded] is the activity of a row: the same day, kind and short title (case and spaces aside); without
     * a title, the same place too. Partners, members and notes may have been corrected in the app since, so they are
     * not compared.
     */
    internal fun sameActivity(recorded: Activity, date: String, kind: String, title: String, place: String): Boolean {
        fun simple(t: String) = t.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        return recorded.date == date && recorded.kind == kind && simple(recorded.title) == simple(title) &&
            (title.isNotBlank() || simple(recorded.place) == simple(place))
    }
}
