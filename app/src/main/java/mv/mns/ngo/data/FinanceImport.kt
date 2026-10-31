package mv.mns.ngo.data

import java.util.Locale

/**
 * Bringing in entries kept before the app (owner, 2026-10-27: BVISM's 2025 cash books), from an
 * Excel or CSV file: a row per entry with its date, words, who, kind, and money in or out. The
 * column names of common cash-book apps are understood ("Cash in", "Cash out", "Remark",
 * "Contact", "Category"...); a first "Opening balance" row is offered as the account's starting
 * balance instead of an entry. Nothing is guessed: rows that cannot be read are listed.
 */
object FinanceImport {

    data class Row(val line: Int, val entry: FinanceEntry)

    data class Check(
        val ready: List<Row>,
        /** Line numbers that could not be read (no date or no amount). */
        val problems: List<Int>,
        /** The file's opening balance row, if any: its amount and date. */
        val opening: Pair<Long, String>?,
        /** Columns found, by what they hold, and those missing that are needed. */
        val missing: List<String>
    )

    private val DATE = listOf("date", "day")
    private val IN = listOf("cash in", "in", "credit", "money in", "received", "income")
    private val OUT = listOf("cash out", "out", "debit", "money out", "paid", "spent", "expense")
    private val WORDS = listOf("remark", "remarks", "description", "details", "note", "notes", "narration", "particulars")
    private val WHO = listOf("contact", "who", "name", "party", "payee", "paid to", "received from")
    private val KIND = listOf("category", "kind", "type", "head")
    private val REFERENCE = listOf("reference", "ref", "ref no", "reference number")

    /** The old app's categories as the app's own kinds; any other stays the organisation's own kind. */
    private val KINDS = mapOf(
        "travel" to "@travel", "transport" to "@travel", "food" to "@meals", "meals" to "@meals", "refreshments" to "@meals",
        "rent" to "@venue", "venue" to "@venue", "accommodation" to "@accommodation", "equipment" to "@equipment",
        "program resources" to "@supplies", "programme resources" to "@supplies", "supplies" to "@supplies", "materials" to "@supplies",
        "inaamu" to "@prizes", "prizes" to "@prizes", "prize" to "@prizes", "salary" to "@fees", "fees" to "@fees",
        "bank charges" to "@bank", "administrative" to "@admin", "administration" to "@admin", "admin" to "@admin",
        "fundrise" to "@fundraising", "fundraise" to "@fundraising", "fundraising" to "@fundraising",
        "project based" to "@projects", "projects" to "@projects", "project" to "@projects",
        "donation" to "@donation", "donations" to "@donation", "sponsorship" to "@sponsorship", "sponsor" to "@sponsorship",
        "membership" to "@membership", "membership fee" to "@membership", "sales" to "@sales", "fund rise item" to "@sales",
        "grant" to "@grant"
    )

    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** "13 Feb 25", "13 February 2025", or what the members import reads ("2025-02-13", "13/02/2025", an Excel day). */
    fun date(raw: String): String? {
        MemberImport.date(raw)?.let { return it }
        val m = Regex("^(\\d{1,2})[ -]([A-Za-z]{3,9})[ -,]*(\\d{2,4})").find(raw.trim().lowercase(Locale.ROOT)) ?: return null
        val month = MONTHS.indexOf(m.groupValues[2].take(3)) + 1
        if (month == 0) return null
        val day = m.groupValues[1].toInt()
        val year = m.groupValues[3].let { if (it.length == 2) "20$it" else it }.toInt()
        return MemberImport.date("%04d-%02d-%02d".format(Locale.ROOT, year, month, day))
    }

    /** Reads [table] (its first row the column names) into entries for [account], recorded by [actor]. */
    fun check(table: List<List<String>>, account: String, actor: Actor, actorName: String): Check {
        val header = table.firstOrNull().orEmpty().map { it.trim().lowercase(Locale.ROOT) }
        fun column(names: List<String>) = header.indexOfFirst { it in names }
        val date = column(DATE)
        val money = column(IN)
        val spent = column(OUT)
        val words = column(WORDS)
        val who = column(WHO)
        val kind = column(KIND)
        val reference = column(REFERENCE)
        val missing = listOfNotNull("Date".takeIf { date < 0 }, "Cash in / Cash out".takeIf { money < 0 && spent < 0 })
        if (missing.isNotEmpty()) return Check(emptyList(), emptyList(), null, missing)
        val ready = mutableListOf<Row>()
        val problems = mutableListOf<Int>()
        var opening: Pair<Long, String>? = null
        table.drop(1).forEachIndexed { index, cells ->
            val line = index + 2
            fun cell(i: Int) = if (i >= 0) cells.getOrNull(i)?.trim().orEmpty() else ""
            fun amount(i: Int) = cell(i).replace(",", "").replace(" ", "").ifBlank { null }?.let { Money.parse(it) }
            val day = date(cell(date))
            val inAmount = amount(money) ?: 0
            val outAmount = amount(spent) ?: 0
            val text = cell(words)
            // "Opening balance": the account's starting balance, not an entry.
            if (text.lowercase(Locale.ROOT).startsWith("opening balance")) {
                if (day != null && inAmount > 0 && opening == null) opening = inAmount to day
                return@forEachIndexed
            }
            if (day == null || (inAmount <= 0 && outAmount <= 0)) { problems += line; return@forEachIndexed }
            val category = cell(kind).lowercase(Locale.ROOT)
            val refund = category == "refund" || category == "refunded"
            val type = when {
                refund -> FinanceEntry.REFUND
                inAmount > 0 -> FinanceEntry.IN
                else -> FinanceEntry.OUT
            }
            val ownKind = KINDS[category] ?: cell(kind).takeIf { it.isNotBlank() && !refund }.orEmpty()
            ready += Row(line, FinanceEntry(
                id = "", type = type, date = day, account = account,
                lines = listOf(EntryLine(if (type == FinanceEntry.OUT) outAmount else inAmount, ownKind)),
                contactName = cell(who), reference = cell(reference), note = text,
                status = FinanceEntry.APPROVED, recordedBy = actor.email, recordedByName = actorName, imported = true))
        }
        return Check(ready, problems, opening, emptyList())
    }
}
