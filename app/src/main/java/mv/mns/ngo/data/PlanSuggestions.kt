package mv.mns.ngo.data

/*
 * Next year's plan from what the organisation does every year (owner, 2026-11-10: "suggestions rather than a copy"):
 * a budget held in two or more past years (the Roadha quiz, a class, the camp) and not yet planned for the year is
 * offered with what it cost last time, to add and adjust. Budgets are matched by their name without its years
 * ("Roadha quiz 1446" and "Roadha quiz 1445" are one activity), nothing named in the code.
 */
object PlanSuggestions {

    /** One activity held every year: its latest budget, the years it was held, and what it spent last time. */
    data class Suggestion(val key: String, val last: Budget, val years: List<String>, val spent: Long)

    // Gregorian (1990-2100) and Hijri (1400-1500) years, as budgets are named.
    private val YEAR = Regex("\\b(1[4][0-9]{2}|1500|199[0-9]|20[0-9]{2}|2100)\\b")

    /** A budget's name without its years, numbers and punctuation, lower case: what stays the same each year. */
    fun keyOf(name: String): String = name.lowercase().replace(Regex("[0-9]+"), " ").replace(Regex("[^\\p{L}\\p{M}]+"), " ").trim()
        .replace(Regex("\\s+"), " ")

    /**
     * Activities held in two or more years before [year] and not planned for [year] yet, by name. What it spent
     * last time comes from the approved [entries] (less refunds).
     */
    fun of(budgets: List<Budget>, entries: List<FinanceEntry>, year: String): List<Suggestion> {
        val planned = budgets.filter { it.year == year }.map { keyOf(it.name) }.toSet()
        return budgets.filter { it.year.isNotEmpty() && it.year < year && keyOf(it.name).isNotEmpty() }
            .groupBy { keyOf(it.name) }
            .filter { (key, list) -> key !in planned && list.map { it.year }.distinct().size >= 2 }
            .map { (key, list) ->
                val last = list.maxWith(compareBy<Budget> { it.from }.thenBy { it.to })
                Suggestion(key, last, list.map { it.year }.distinct().sorted(), FinanceMath.spent(last, entries))
            }
            .sortedBy { it.last.name.lowercase() }
    }

    /**
     * The new budget a suggestion starts as, for [year]: the name and dates moved on by as many years (each year in
     * the name too: "Roadha quiz 1446" of 2025 becomes "Roadha quiz 1448" for 2027), the same programme and kind, and
     * one total: what it spent last time (what was planned, when nothing was spent), in the quarter it was held.
     */
    fun budgetFor(s: Suggestion, year: String, newId: String): Budget {
        val by = (year.toIntOrNull() ?: 0) - (s.last.year.toIntOrNull() ?: 0)
        fun moved(date: String) = if (date.length >= 4 && date.take(4).toIntOrNull() != null) "${date.take(4).toInt() + by}${date.drop(4)}"
            .let { if (it.endsWith("-02-29")) it.dropLast(2) + "28" else it } else date
        val amount = s.spent.takeIf { it > 0 } ?: s.last.total
        val quarter = (s.last.from.drop(5).take(2).toIntOrNull()?.minus(1) ?: 0).coerceIn(0, 11) / 3
        return Budget(newId, YEAR.replace(s.last.name) { (it.value.toInt() + by).toString() }, kind = s.last.kind,
            from = moved(s.last.from), to = moved(s.last.to), amount = amount, programme = s.last.programme,
            quarters = List(4) { if (it == quarter) amount else 0L }.takeIf { amount > 0 }.orEmpty())
    }
}
