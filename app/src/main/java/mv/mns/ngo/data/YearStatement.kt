package mv.mns.ngo.data

/*
 * The year's money as an annual report shows it (owner, 2026-11-02, from BVISM's 2025 report that the
 * ministry accepted): money received grouped by kind, each with who gave it and a total; money spent
 * grouped by what it was for (a budget, else the label it was spent under, else "other"), each with its
 * kinds and a total; then the balance at the start, the totals and the balance at the end. Worked out
 * here, so the totals always add up (a hand-made report can miss a total or count a bill not yet paid).
 */

/**
 * A group of rows ("Event sponsorship": Bank of Maldives 80,137.39, Dhiraagu 30,000) and its total. For money
 * received, [events]: the same money by the event or budget it was recorded for ("" none), each with how many gave.
 */
data class MoneyGroup(val title: String, val rows: List<Pair<String, Long>>, val events: List<EventTotal> = emptyList()) {
    val total: Long get() = rows.sumOf { it.second }
}

/**
 * Money received for one event ("Sausage Sizzle"; "" when not recorded for one), from [givers] givers; [rows]: each giver
 * with what they gave (for a report naming each sponsor under its event, as BVISM's 2025 report does).
 */
data class EventTotal(val name: String, val givers: Int, val total: Long, val rows: List<Pair<String, Long>> = emptyList())

/** One currency's statement for a year. Group and row titles are kinds and names as stored ("@donation"; "" = not said). */
data class YearStatement(val currency: String, val opening: Long, val income: List<MoneyGroup>, val spending: List<MoneyGroup>, val closing: Long) {
    val received: Long get() = income.sumOf { it.total }
    val spent: Long get() = spending.sumOf { it.total }
}

object YearStatements {
    /**
     * Approved entries of [year], one statement per currency of the [accounts]. Transfers between own accounts are neither.
     * [spendBy] groups the money spent ("Choose what goes in", owner 2026-11-02): by budget or label
     * ([SectionChoices.BY_BUDGET], the default; a budget's labelled payments in parts of their own), by programme (a budget's programme, else the budget or label), or by
     * kind ([SectionChoices.BY_KIND]: each kind's title is the kind, its rows what it was spent for).
     */
    fun of(year: String, accounts: List<FinanceAccount>, entries: List<FinanceEntry>, budgets: List<Budget>,
           spendBy: String = SectionChoices.BY_BUDGET,
           /** The report's language: budgets named in it where a name in it is given. */
           language: String = ""): List<YearStatement> =
        accounts.groupBy { it.currency }.map { (currency, group) ->
            val ids = group.map { it.id }.toSet()
            val mine = entries.filter { it.account in ids || it.toAccount in ids }
            val r = FinanceMath.yearReport(year, group, mine)
            val inYear = mine.filter { it.status == FinanceEntry.APPROVED && it.account in ids && it.date >= "$year-01-01" && it.date <= "$year-12-31" }
            fun lines(vararg types: String) = inYear.filter { it.type in types }.flatMap { e -> e.lines.map { e to it } }
            val budgetName = budgets.associate { it.id to it.nameIn(language) }
            val budgetProgramme = budgets.associate { it.id to it.programme.trim() }
            fun forWhat(l: EntryLine) = budgetName[l.budget] ?: l.reportedFor
            val income = lines(FinanceEntry.IN).groupBy { it.second.kind }.map { (kind, found) ->
                val events = found.groupBy { (_, l) -> forWhat(l).lowercase() }.map { (_, same) ->
                    EventTotal(forWhat(same.first().second), same.map { (e, _) -> e.contact.ifEmpty { e.contactName.trim().lowercase() } }.distinct().size,
                        same.sumOf { it.second.amount }, rows(same.map { (e, l) -> e.contactName.trim() to l.amount }))
                }.sortedWith(compareBy<EventTotal> { it.name.isBlank() }.thenByDescending { it.total })
                MoneyGroup(kind, rows(found.map { (e, l) -> e.contactName.trim() to l.amount }), events)
            }
            // A refund is money spent coming back: it lowers what was spent for the same thing.
            val spent = lines(FinanceEntry.OUT, FinanceEntry.REFUND)
            fun signed(e: FinanceEntry, l: EntryLine) = if (e.type == FinanceEntry.REFUND) -l.amount else l.amount
            val spending = when (spendBy) {
                SectionChoices.BY_KIND -> spent.groupBy { (_, l) -> l.kind }.map { (kind, found) ->
                    MoneyGroup(kind, rows(found.map { (e, l) -> forWhat(l) to signed(e, l) }))
                }
                SectionChoices.BY_PROGRAMME -> spent.groupBy { (_, l) -> budgetProgramme[l.budget]?.takeIf { it.isNotEmpty() } ?: forWhat(l) }.map { (what, found) ->
                    MoneyGroup(what, rows(found.map { (e, l) -> l.kind to signed(e, l) }))
                }
                // A budget whose payments carry labels is told in parts, as the hand-made 2025 report did (owner, 2026-11-08):
                // "Road race 2025" (the race) and "Road race 2025: T-shirt fundraising"; without labels, as before.
                else -> spent.groupBy { (_, l) -> forWhat(l) to if (l.budget.isNotEmpty() || l.purpose.isNotBlank()) l.label.trim() else "" }
                    .map { (key, found) ->
                        val (what, label) = key
                        MoneyGroup(if (label.isEmpty()) what else if (what.isEmpty()) label else "$what: $label",
                            rows(found.map { (e, l) -> l.kind to signed(e, l) }))
                    }
            }
            YearStatement(currency, r.opening, ordered(income), ordered(spending), r.closing)
        }

    /** Rows of the same title added together, largest first; rows that come to nothing are left out. */
    private fun rows(pairs: List<Pair<String, Long>>): List<Pair<String, Long>> = pairs.groupBy({ it.first.lowercase() }, { it })
        .map { (_, same) -> same.first().first to same.sumOf { it.second } }.filter { it.second != 0L }.sortedByDescending { it.second }

    /** Largest groups first; the group without a title ("other") last. */
    private fun ordered(groups: List<MoneyGroup>) = groups.filter { it.rows.isNotEmpty() }.sortedWith(compareBy<MoneyGroup> { it.title.isBlank() }.thenByDescending { it.total })
}
