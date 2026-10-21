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

    /** One line of column names, quoted where needed, ready to paste as a spreadsheet's first row. */
    fun line(cells: List<String>): String =
        cells.joinToString(",") { if (it.any { c -> c == ',' || c == '"' }) "\"" + it.replace("\"", "\"\"") + "\"" else it }
}

/** One member ready to import. [line] is the row number people see in their spreadsheet. */
data class ImportRow(val line: Int, val name: String, val current: Boolean, val answers: Map<String, Any>)

/** Why one row can't be imported. [args] start with the field's name where there is one. */
data class ImportProblem(val line: Int, val message: Int, val args: List<String> = emptyList())

data class ImportCheck(
    val ready: List<ImportRow>,
    val problems: List<ImportProblem>,
    /** Columns that match no field; they are left out. */
    val unusedColumns: List<String>,
    /** The table has no "Full name" column, so nothing can be imported. */
    val noNameColumn: Boolean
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
    private val YES = setOf("yes", "y", "true", "1")
    private val NO = setOf("no", "n", "false", "0")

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
        extraNo: Set<String> = emptySet()
    ): ImportCheck {
        val header = table.firstOrNull().orEmpty().map { it.trim() }
        val nameAt = header.indexOfFirst { it.lowercase() in nameColumns }
        val activeAt = header.indexOfFirst { it.lowercase() in activeColumns }
        val fieldAt = form.inUse.associateWith { field -> header.indexOfFirst { it.equals(field.label.trim(), ignoreCase = true) } }
            .filterValues { it >= 0 }
        val used = setOf(nameAt, activeAt) + fieldAt.values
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

        table.drop(1).forEachIndexed { index, cells ->
            val line = index + 2 // the header is row 1
            val rowProblems = mutableListOf<ImportProblem>()
            fun cell(at: Int) = cells.getOrNull(at)?.trim().orEmpty()
            val name = cell(nameAt)
            when {
                name.isEmpty() -> rowProblems += ImportProblem(line, R.string.import_problem_no_name)
                !form.nameCheck -> Unit
                name.lowercase() in registerNames -> rowProblems += ImportProblem(line, R.string.import_problem_same_name, listOf(name))
                name.lowercase() in fileNames ->
                    rowProblems += ImportProblem(line, R.string.import_problem_same_name_in_file, listOf(name, fileNames.getValue(name.lowercase()).toString()))
            }
            val activeText = if (activeAt >= 0) cell(activeAt).lowercase() else ""
            val current = when {
                activeText.isEmpty() || activeText in yes -> true
                activeText in no -> false
                else -> { rowProblems += ImportProblem(line, R.string.import_problem_yes_no, listOf(header[activeAt], cell(activeAt))); true }
            }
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
                ready += ImportRow(line, name, current, answers)
                fileNames.putIfAbsent(name.lowercase(), line)
                form.inUse.filter { it.unique }.forEach { f -> f.uniqueValue(answers[f.id])?.let { takenUnique[f.id + "\u0000" + it] = line } }
            } else problems += rowProblems
        }
        return ImportCheck(ready, problems, unused, noNameColumn = false)
    }

    /** The answer as stored, or the problem with it (its line is filled in by the caller). */
    private fun convert(form: MemberForm, field: FormField, raw: String, answers: Map<String, Any>, yes: Set<String>, no: Set<String>): Any? =
        when (field.type) {
            FieldType.YesNo -> when (raw.lowercase()) {
                in yes -> true
                in no -> false
                else -> ImportProblem(0, R.string.import_problem_yes_no, listOf(field.label, raw))
            }
            FieldType.Choice -> form.options(field, answers).firstOrNull { it.equals(raw, ignoreCase = true) }
                ?: ImportProblem(0, R.string.import_problem_choice, listOf(field.label, raw))
            FieldType.Country -> countryCode(raw) ?: ImportProblem(0, R.string.import_problem_country, listOf(field.label, raw))
            FieldType.Date -> date(raw) ?: ImportProblem(0, R.string.import_problem_date, listOf(field.label, raw))
            else -> FieldInput.problem(field, raw)?.let { ImportProblem(0, R.string.import_problem_answer, listOf(field.label, raw)) }
                ?: FieldInput.stored(field, raw)
        }

    /** Fields ordered so that every field comes after the fields it depends on. */
    private fun byDependency(form: MemberForm): List<FormField> {
        fun depth(field: FormField, seen: Set<String> = emptySet()): Int =
            if (field.id in seen) 0
            else listOfNotNull(field.showWhenField, field.choicesFrom).mapNotNull { form.field(it) }
                .maxOfOrNull { depth(it, seen + field.id) + 1 } ?: 0
        return form.inUse.sortedBy { depth(it) }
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
