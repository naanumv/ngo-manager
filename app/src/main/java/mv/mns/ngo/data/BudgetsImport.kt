package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Making many budgets at once from a file (owner, 2026-11-10: an organisation bringing in its past years should not
 * type every budget by hand). One row per budget; a row with a Line belongs to the budget named in it (or the one
 * above when its Budget cell is empty) and is one of its lines. Nothing is guessed: rows that cannot be read are
 * listed with why, and a budget already made (same name and year) is left as it is. Making one by hand stays as it was.
 */
object BudgetsImport {
    const val BUDGET = "Budget"
    const val FOR = "For"
    const val FROM = "From"
    const val TO = "To"
    const val AMOUNT = "Amount passed"
    const val PASSED_BY = "Passed by"
    const val DESCRIPTION = "Description"
    const val Q1 = "Jan-Mar"
    const val Q2 = "Apr-Jun"
    const val Q3 = "Jul-Sep"
    const val Q4 = "Oct-Dec"
    const val LINE = "Line"
    const val KIND = "Kind"
    const val LINE_AMOUNT = "Line amount"
    const val COUNT = "How many"
    const val UNIT = "Of what"
    const val EACH = "Each"
    const val TIMES = "How many times"
    const val TIMES_UNIT = "Times of what"
    /** Optional (owner, 2026-11-12: export to import again): the programme the budget belongs to. */
    const val PROGRAMME = "Programme"
    /**
     * Optional (owner, 2026-12-30: an export must carry everything): the budget's names in other languages, as
     * "dv: name; ar: name" (each language's code, then its name).
     */
    const val OTHER_NAMES = "Names in other languages"

    /** The columns it reads, in the order shown and copied. */
    val COLUMN_NAMES = listOf(BUDGET, FOR, FROM, TO, AMOUNT, PASSED_BY, DESCRIPTION, Q1, Q2, Q3, Q4,
        LINE, KIND, LINE_AMOUNT, COUNT, UNIT, EACH, TIMES, TIMES_UNIT, PROGRAMME, OTHER_NAMES)

    /** The columns holding amounts and counts, written as numbers in an export. */
    val AMOUNT_COLUMNS = setOf(AMOUNT, Q1, Q2, Q3, Q4, LINE_AMOUNT, COUNT, EACH, TIMES)

    /** "dv: name; ar: name" as a map of language to name, and back. */
    fun namesOf(cell: String): Map<String, String> = OtherNames.write(cell.split(';').mapNotNull { part ->
        val lang = part.substringBefore(':', "").trim().lowercase(Locale.ROOT)
        val name = part.substringAfter(':', "").trim()
        if (lang.matches(Regex("[a-z]{2,3}(-[a-z0-9]{2,8})?")) && name.isNotEmpty()) lang to name else null
    }.toMap())
    fun namesCell(names: Map<String, String>): String = names.entries.joinToString("; ") { "${it.key}: ${it.value}" }

    data class Check(
        val ready: List<Budget>,
        val problems: List<ImportProblem>,
        /** Columns it needs and did not find (only Budget is needed). */
        val missing: List<String>,
        /** Budgets already made, by name: left as they are. */
        val alreadyMade: List<String>
    )

    /**
     * Reads [table] (its first row naming a Budget column names the columns). [existing]: the budgets already made;
     * [kindNames]: the organisation's kind names (lower case -> kind) for the lines' Kind.
     */
    fun check(table: List<List<String>>, existing: List<Budget>, kindNames: Map<String, String>, newId: () -> String = { Budget.newId() }): Check {
        val start = table.take(20).indexOfFirst { row -> row.any { it.trim().equals(BUDGET, ignoreCase = true) } }
        if (start < 0) return Check(emptyList(), emptyList(), listOf(BUDGET), emptyList())
        val at = table[start].mapIndexedNotNull { i, cell -> COLUMN_NAMES.firstOrNull { it.equals(cell.trim(), ignoreCase = true) }?.let { it to i } }.toMap()
        val problems = mutableListOf<ImportProblem>()
        val made = linkedMapOf<String, Budget>()
        val alreadyMade = linkedSetOf<String>()
        var last: String? = null
        table.drop(start + 1).forEachIndexed { index, row ->
            val line = start + index + 2
            if (row.all { it.isBlank() }) return@forEachIndexed
            fun cell(column: String) = at[column]?.let { row.getOrNull(it) }.orEmpty().trim()
            fun money(column: String): Long? = cell(column).let { if (it.isEmpty()) 0L else Money.parse(it) }
            val lineName = cell(LINE)
            val name = cell(BUDGET).ifEmpty { if (lineName.isNotEmpty()) last.orEmpty() else "" }
            if (name.isEmpty()) { problems += ImportProblem(line, R.string.budgets_import_problem_name, emptyList()); return@forEachIndexed }
            if (lineName.isNotEmpty()) {
                val key = made.keys.firstOrNull { it.equals(name, ignoreCase = true) }
                if (key == null) {
                    // The line of a budget already made is left with it; of a budget not in the file, it is asked about.
                    if (name.lowercase(Locale.ROOT) !in alreadyMade.map { it.lowercase(Locale.ROOT) })
                        problems += ImportProblem(line, R.string.budgets_import_problem_line_budget, listOf(name))
                    return@forEachIndexed
                }
                val kind = cell(KIND).let { if (it.isEmpty()) "" else FinanceImport.kindOf(it, kindNames) }
                if (kind == null) { problems += ImportProblem(line, R.string.budgets_import_problem_kind, listOf(cell(KIND))); return@forEachIndexed }
                val each = money(EACH)
                val amount = money(LINE_AMOUNT)
                val count = cell(COUNT).ifEmpty { "1" }.toIntOrNull()
                val times = cell(TIMES).ifEmpty { "0" }.toIntOrNull()
                if (each == null || amount == null || count == null || times == null || (each == 0L && amount == 0L)) {
                    problems += ImportProblem(line, R.string.budgets_import_problem_line_amount, listOf(lineName)); return@forEachIndexed
                }
                val b = made.getValue(key)
                made[key] = b.copy(lines = b.lines + if (each > 0) BudgetLine(BudgetLine.newId(), lineName, kind, count = count, times = times,
                    each = each, unit = unit(cell(UNIT), BudgetLine.UNITS), timesUnit = if (times > 0) unit(cell(TIMES_UNIT), BudgetLine.TIMES) else "")
                    else BudgetLine(BudgetLine.newId(), lineName, kind, amount = amount))
                return@forEachIndexed
            }
            last = name
            val from = cell(FROM).let { if (it.isEmpty()) "" else MemberImport.date(it) }
            val to = cell(TO).let { if (it.isEmpty()) "" else MemberImport.date(it) }
            if (from == null || to == null) {
                problems += ImportProblem(line, R.string.budgets_import_problem_date, listOf(listOf(cell(FROM), cell(TO)).filter { it.isNotEmpty() }.joinToString(", ")))
                return@forEachIndexed
            }
            val amount = money(AMOUNT)
            val quarters = listOf(Q1, Q2, Q3, Q4).map { money(it) }
            if (amount == null || quarters.any { it == null }) {
                problems += ImportProblem(line, R.string.budgets_import_problem_amount, listOf(name)); return@forEachIndexed
            }
            val year = from.take(4)
            if (existing.any { it.name.equals(name, ignoreCase = true) && (year.isEmpty() || it.year.isEmpty() || it.year == year) }) {
                alreadyMade += name; return@forEachIndexed
            }
            if (made.keys.any { it.equals(name, ignoreCase = true) }) {
                problems += ImportProblem(line, R.string.budgets_import_problem_twice, listOf(name)); return@forEachIndexed
            }
            val forWhat = cell(FOR).lowercase(Locale.ROOT)
            made[name] = Budget(id = newId(), name = name, kind = if ("year" in forWhat || "annual" in forWhat) Budget.ANNUAL else Budget.EVENT,
                from = from, to = to, amount = amount, decision = cell(PASSED_BY), note = cell(DESCRIPTION),
                quarters = quarters.filterNotNull().takeIf { q -> q.any { it > 0 } }.orEmpty(), programme = cell(PROGRAMME),
                names = namesOf(cell(OTHER_NAMES)))
        }
        return Check(made.values.toList(), problems, emptyList(), alreadyMade.toList())
    }

    /**
     * [budgets] as a file this import reads back (owner, 2026-11-12: a backup, or moving to another organisation): a row
     * per budget, then a row per line under it. [kindName]: a kind's name as the organisation calls it. What a file
     * cannot hold stays out: moves between lines and later changes (the amounts passed are as now), and whether closed.
     */
    fun asFile(budgets: List<Budget>, kindName: (String) -> String): List<List<String>> {
        fun row(vararg cells: Pair<String, String>): List<String> = COLUMN_NAMES.map { c -> cells.firstOrNull { it.first == c }?.second.orEmpty() }
        fun word(unit: String) = unit.removePrefix("@")
        val rows = budgets.sortedWith(compareBy<Budget> { it.from }.thenBy { it.name.lowercase(Locale.ROOT) }).flatMap { b ->
            val quarters = b.quarters.takeIf { it.size == 4 }.orEmpty()
            listOf(row(BUDGET to b.name, FOR to if (b.kind == Budget.ANNUAL) "Year" else "Event", FROM to b.from, TO to b.to,
                AMOUNT to Money.typed(b.amount), PASSED_BY to b.decision, DESCRIPTION to b.note, PROGRAMME to b.programme,
                OTHER_NAMES to namesCell(b.names),
                Q1 to Money.typed(quarters.getOrElse(0) { 0 }), Q2 to Money.typed(quarters.getOrElse(1) { 0 }),
                Q3 to Money.typed(quarters.getOrElse(2) { 0 }), Q4 to Money.typed(quarters.getOrElse(3) { 0 }))) +
                b.lines.map { l ->
                    val kind = if (l.kind.isEmpty()) "" else kindName(l.kind)
                    if (l.workedOut) row(LINE to l.name, KIND to kind, COUNT to "${l.count}", UNIT to word(l.unit), EACH to Money.typed(l.each),
                        TIMES to if (l.times > 0) "${l.times}" else "", TIMES_UNIT to if (l.times > 0) word(l.timesUnit) else "")
                    else row(LINE to l.name, KIND to kind, LINE_AMOUNT to Money.typed(l.amount))
                }
        }
        return listOf(COLUMN_NAMES) + rows
    }

    /** "people", "rooms", "days"...: the ready-made word; any other is kept as written (the organisation's own). */
    private fun unit(word: String, ready: List<String>): String {
        val w = word.trim().lowercase(Locale.ROOT)
        if (w.isEmpty()) return ready.first()
        return ready.firstOrNull { it.removePrefix("@") == w || it.removePrefix("@") == w + "s" || it.removePrefix("@").removeSuffix("s") == w } ?: word.trim()
    }
}
