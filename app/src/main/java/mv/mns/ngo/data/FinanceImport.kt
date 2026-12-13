package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Bringing in entries kept before the app (owner, 2026-10-27: BVISM's 2025 cash books), from an
 * Excel or CSV file: a row per entry with its date, words, who, kind, and money in or out. The
 * column names of common cash-book apps are understood ("Cash in", "Cash out", "Remark",
 * "Contact", "Category"...); a first "Opening balance" row is offered as the account's starting
 * balance instead of an entry. Nothing is guessed: rows that cannot be read are listed.
 *
 * Smarter since build 115 (owner's test of 114): the header row is found by itself (exports often
 * start with title lines), repeated headers and total lines are skipped; "Mode" cash sends a row
 * to the cash account; a "Budget" column links the entry to that budget, and a "Budget line" column to its line
 * (owner, 2026-11-11: written, not guessed; else the line of the row's category, else asked); a name used by one
 * contact is linked to it, a name several contacts share is never guessed (kept as written and
 * listed); rows already in the books (same account, date, amount and remark) are left out.
 */
object FinanceImport {

    /** A row ready to import; [member]: the member of the register it names (a contact linked to them is made). */
    /** [group]: the file's Entry cell; rows with the same one are one payment (see [joinParts]). */
    data class Row(val line: Int, val entry: FinanceEntry, val member: String = "", val newContact: Boolean = false, val group: String = "",
                   /**
                    * Whether the contact is a person rather than a shop or organisation: as the file's "Person" column says
                    * (null: not said), then as chosen on the import page ([decided]). A new contact who is a person is kept
                    * in People too.
                    */
                   val person: Boolean? = null)

    /** A contact this import makes, with what the file said about them ([fromFile] null: not said). */
    data class NewContact(val name: String, val fromFile: Boolean?) {
        /** Ticked as a person to begin with: as the file says, or else unless the name looks like a shop or company. */
        val startsAsPerson: Boolean get() = fromFile ?: !ContactKinds.looksLikeBody(name)
    }

    /**
     * The contacts [rows] would make (names no member and no contact has, or answered "someone new"), each once, in
     * the order of the file, so the import page asks which are people before anything is saved (owner, 2026-12-01).
     */
    fun newContacts(rows: List<Row>, contacts: List<Contact>): List<NewContact> {
        val known = contacts.map { it.name.trim().lowercase() }.toSet()
        return rows.filter { r ->
            val name = r.entry.contactName.trim()
            r.member.isEmpty() && name.isNotEmpty() && (r.newContact || (r.entry.contact.isEmpty() && name.lowercase() !in known))
        }.groupBy { it.entry.contactName.trim().lowercase() }
            .map { (_, same) -> NewContact(same.first().entry.contactName.trim(), same.firstNotNullOfOrNull { it.person }) }
    }

    /** [rows] with each new contact's answer: a person when their name (lower case) is in [people]. */
    fun decided(rows: List<Row>, people: Set<String>): List<Row> =
        rows.map { it.copy(person = it.entry.contactName.trim().lowercase() in people) }

    /** How a shared name was answered on the page: one contact, one member, or someone new. */
    const val NEW_PERSON = "new"
    const val AS_CONTACT = "c:"
    const val AS_MEMBER = "m:"

    data class Check(
        val ready: List<Row>,
        /** Rows that could not be read, each with what is wrong (fixed in the app with "Fix row N"). */
        val problems: List<ImportProblem>,
        /** The file's opening balance row, if any: its amount and date. */
        val opening: Pair<Long, String>?,
        /** Columns found, by what they hold, and those missing that are needed. */
        val missing: List<String>,
        /** Line numbers of rows already in the books, left out so nothing is counted twice. */
        val duplicates: List<Int> = emptyList(),
        /** Names that several people share and are not answered yet: kept as written, linked to nobody. */
        val unclearNames: List<String> = emptyList(),
        /**
         * Every row naming someone several people share (answered or not), by line number, with the
         * people it could be (members carry their member id). Asked row by row, so each answer is
         * given knowing which entry it is (owner, 2026-11-02): two rows may be two different people.
         */
        val namesakes: Map<Int, List<Contact>> = emptyMap(),
        /** Title lines, repeated column names and total lines skipped. */
        val skipped: Int = 0,
        /** Old categories that match no kind: each becomes the organisation's own kind unless matched on the page. */
        val newCategories: List<String> = emptyList(),
        /** Column names the import does not know (as written): each can be matched to what it holds, or left out. */
        val unknownColumns: List<String> = emptyList(),
        /** Line numbers dated before their account's start: they would not count, so they are not imported. */
        val beforeStart: List<Int> = emptyList(),
        /** Where the column names are in the table (0 = the first row), so a fixed row is put back in its place. */
        val headerAt: Int = 0,
        /**
         * Payments linked to a budget with lines whose line is not clear from the kind (several or none of it), by line
         * number -> budget id: asked row by row on the page ("Which line?"), answered or not, so an answer can be changed.
         */
        val whichLine: Map<Int, String> = emptyMap(),
        /**
         * Names in the Budget column that are no budget yet (owner, 2026-11-08), with the dates of their rows, in the
         * order first met: offered on the page as "Make it a budget" or kept as event names. Never made silently.
         */
        val notBudgets: Map<String, List<String>> = emptyMap(),
        /**
         * Payments that must belong to a budget and name one not made yet (owner, 2026-11-10): not a problem to fix row
         * by row, but waiting until their name is made a budget, or said to be one, on the page; not imported till then.
         */
        val waitingForBudget: List<Int> = emptyList(),
        /**
         * One payment written as several rows (owner, 2026-11-10: one transfer for a Hifz and an Arabic class prize, or
         * one bill for a camp and a dinner): rows of the same day, account, person and reference, each with its own
         * amount, kind and budget, saved as one entry in parts, as the bank shows it. Each list: its row numbers.
         */
        val joined: List<List<Int>> = emptyList(),
        /**
         * Each row of a joined payment as it was on its own, so a question about one part ("Which line?") can say
         * which part it is (owner, 2026-11-10: the second part's question showed no date or amount).
         */
        val parts: Map<Int, FinanceEntry> = emptyMap(),
        /**
         * Rows maybe already in the books (owner, 2026-12-06: "the same care in the other imports"): an entry of the
         * same account, day and amount is there with another remark (corrected in the app since). Line -> its remark
         * there. Left out unless ticked ([check]'s includeMaybe), so nothing is counted twice unnoticed.
         */
        val maybe: Map<Int, String> = emptyMap()
    ) {
        /**
         * Row [line]'s own part, for a question about a part ("Which line?"; owner, 2026-11-11: it showed the whole
         * payment, 2,500, not the part, 1,500); a row that is not a part: its entry.
         */
        fun part(line: Int): FinanceEntry? = parts[line] ?: payment(line)

        /**
         * The whole payment row [line] begins, for a question about the payment ("Who is it?"; owner, 2026-11-11: it
         * showed a part, 500, of a 1,000 transfer).
         */
        fun payment(line: Int): FinanceEntry? = ready.firstOrNull { it.line == line }?.entry
    }

    /** Column names problems point to when the file has no such column (the fix page adds it to the row). */
    const val CONTACT_COLUMN = "Contact"
    const val BUDGET_COLUMN = "Budget"

    /** What a column can be matched to on the page (the names it is read by). */
    val COLUMN_NAMES = listOf("Date", "Remark", "Contact", "Category", "Cash in", "Cash out", "Mode", "Budget", "Budget line", "Label", "Reference", "Other account",
        "Made by", "Approved by", "Signed by", "Entry", "Person")

    private val DATE = listOf("date", "day")
    private val IN = listOf("cash in", "in", "credit", "money in", "received", "income")
    private val OUT = listOf("cash out", "out", "debit", "money out", "paid", "spent", "expense")
    private val WORDS = listOf("remark", "remarks", "description", "details", "note", "notes", "narration", "particulars")
    private val WHO = listOf("contact", "who", "name", "party", "payee", "paid to", "received from")
    private val KIND = listOf("category", "kind", "type", "head")
    private val REFERENCE = listOf("reference", "ref", "ref no", "reference number")
    private val MODE = listOf("mode", "payment mode", "method", "paid by", "how paid")
    private val BUDGET = listOf("budget", "event", "project", "event or project")
    /** Which line of its budget a payment is ("Arabic class"), by the line's name. */
    private val BUDGET_LINE = listOf("budget line", "line", "budget item")
    /** Which payment a row is part of: rows with the same Entry are one payment in parts (an export to import again). */
    private val ENTRY = listOf("entry", "entry id", "payment")
    /**
     * Who acted in the bank (owner, 2026-11-08), optional: in internet banking who made the transfer and who approved
     * it, for a cheque who signed it. Several names are separated by commas.
     */
    private val MADE_BY = listOf("made by", "transferred by", "maker")
    private val APPROVED_BY = listOf("approved by", "approver", "approvers")
    private val SIGNED_BY = listOf("signed by", "signatories", "cheque signed by")
    /** What a row belongs to across budgets and years ("T-shirt fundraising"), next to its budget. */
    private val LABEL = listOf("label", "tag", "campaign")
    /** Whether the contact is a person rather than a shop or organisation (owner, 2026-12-01): yes or no. */
    private val PERSON = listOf("person", "is a person", "a person")
    private val YES = listOf("yes", "y", "true", "1", "person", "އާނ", "އާދެ")
    private val NO = listOf("no", "n", "false", "0", "ނޫން")
    /** The organisation's other account in a transfer between its own accounts (its name or number). */
    private val OTHER_ACCOUNT = listOf("other account", "to account", "from account", "to or from account", "to/from account", "account to", "transfer account")
    /**
     * Categories that mean money moved between the organisation's own accounts, which is neither
     * income nor spending (owner, 2026-11-02; the old cash book counted one as an expense). Taking
     * cash out of the bank goes to the cash account without naming it.
     */
    private val TRANSFER = setOf("transfer", "transfers", "own transfer", "internal transfer", "transfer between accounts", "transfer between own accounts")
    private val TO_CASH = setOf("atm", "atm withdrawal", "cash withdrawal", "withdrawal to cash")

    /** Columns cash-book exports have that the app works out or keeps itself: left out without asking. */
    private val NOT_NEEDED = listOf("balance", "running balance", "entry by", "entered by", "recorded by", "no", "no.", "#", "serial", "sl")

    /** Rows looked at for the column names, so title lines above them are skipped. */
    private const val HEADER_SEARCH = 20

    /**
     * Money into and out of [account] in the rows read, for the line before Import (owner, 2026-11-10: a transfer to
     * the donation account was counted as money in). A transfer counts by its direction: out of this account is
     * money out, into it is money in (what arrived, between currencies).
     */
    fun totals(rows: List<Row>, account: String): Pair<Long, Long> {
        var moneyIn = 0L
        var moneyOut = 0L
        for (e in rows.map { it.entry }) when {
            e.type == FinanceEntry.OUT -> moneyOut += e.amount
            e.type == FinanceEntry.TRANSFER && e.account == account -> moneyOut += e.amount
            e.type == FinanceEntry.TRANSFER -> moneyIn += e.arrived
            else -> moneyIn += e.amount
        }
        return moneyIn to moneyOut
    }

    /**
     * Rows that are parts of one payment, joined (see [Check.joined]): money in or out (not transfers or refunds) with
     * the same day, account, person and reference, the reference never empty, or the same Entry (an export to import
     * again), so rows are joined only when the file says they belong together. The first row's place and details are
     * kept; the remarks are put together.
     */
    internal fun joinParts(rows: List<Row>): Pair<List<Row>, List<List<Int>>> {
        fun key(r: Row): Any? = r.entry.let { e ->
            when {
                e.type !in listOf(FinanceEntry.IN, FinanceEntry.OUT) -> null
                // Written as one payment (an export's Entry column): its rows, whatever their reference.
                r.group.isNotBlank() -> listOf("entry", e.type, e.account, r.group.trim().lowercase(Locale.ROOT))
                e.reference.isBlank() -> null
                else -> listOf(e.type, e.account, e.date, e.contactName.trim().lowercase(Locale.ROOT), e.reference.trim().lowercase(Locale.ROOT))
            }
        }
        val groups = rows.groupBy { key(it) ?: it.line }.values.filter { it.size > 1 }
        if (groups.isEmpty()) return rows to emptyList()
        val first = groups.associateBy { it.first().line }
        val later = groups.flatMap { it.drop(1) }.map { it.line }.toSet()
        val result = rows.filter { it.line !in later }.map { r ->
            val parts = first[r.line] ?: return@map r
            r.copy(entry = r.entry.copy(lines = parts.flatMap { it.entry.lines },
                note = parts.map { it.entry.note.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("; ")))
        }
        return result to groups.map { g -> g.map { it.line } }
    }

    /**
     * One account's entries as a file this import reads back the same (owner, 2026-11-12: a backup, a move to a new
     * system, or a copy to check): the columns of [COLUMN_NAMES], then the organisation's [questions]. Approved
     * entries only, as an import saves entries approved. A payment in parts is one row a part with the same Entry, so
     * it comes back as one payment; a transfer is written from this account's side, once. With [opening], the
     * account's opening balance is the first row. [kindName] says a kind as people see it ("Travel and transport").
     */
    fun asFile(account: FinanceAccount, accounts: List<FinanceAccount>, entries: List<FinanceEntry>, budgets: List<Budget>,
               questions: List<FormField>, kindName: (String) -> String, opening: Boolean): List<List<String>> {
        // Not Mode or Person: whether a contact is a person is kept in People, not with the entry.
        val header = COLUMN_NAMES.filter { it != "Mode" && it != "Person" } + questions.map { it.label }
        val first = if (opening && account.openingDate.isNotEmpty() && account.opening > 0)
            listOf(listOf(account.openingDate, "Opening balance", "", "", Money.typed(account.opening)) + List(header.size - 5) { "" })
            else emptyList()
        fun nameOf(id: String) = accounts.firstOrNull { it.id == id }?.name.orEmpty()
        val mine = entries.filter { it.status == FinanceEntry.APPROVED && (it.account == account.id || it.toAccount == account.id) }
            .sortedWith(compareBy<FinanceEntry> { it.date }.thenBy { it.id })
        val rows = mine.flatMap { e ->
            val answers = questions.map { answerText(e.values[it.id]) }
            val bank = listOf(e.bankMadeBy, e.bankApprovedBy.joinToString(", "), e.bankSignedBy.joinToString(", "))
            if (e.type == FinanceEntry.TRANSFER) {
                val out = e.account == account.id
                return@flatMap listOf(listOf(e.date, e.note, "", "Transfer", if (out) "" else Money.typed(e.amount), if (out) Money.typed(e.amount) else "",
                    "", "", "", e.reference, nameOf(if (out) e.toAccount else e.account)) + bank + e.id + answers)
            }
            e.lines.map { l ->
                val b = budgets.firstOrNull { it.id == l.budget }
                val amount = Money.typed(l.amount)
                listOf(e.date, e.note, e.contactName, if (e.type == FinanceEntry.REFUND) "Refund" else if (l.kind.isEmpty()) "" else kindName(l.kind),
                    if (e.type == FinanceEntry.OUT) "" else amount, if (e.type == FinanceEntry.OUT) amount else "",
                    b?.name ?: l.purpose, b?.lines?.firstOrNull { it.id == l.budgetLine }?.name.orEmpty(), l.label, e.reference, "") + bank + e.id + answers
            }
        }
        return listOf(header) + first + rows
    }

    /** [file] (as [asFile] makes it) with only the [columns] named (empty: all), in the file's order. */
    fun only(file: List<List<String>>, columns: List<String>): List<List<String>> {
        if (columns.isEmpty() || file.isEmpty()) return file
        val keep = file.first().indices.filter { file.first()[it] in columns }
        return file.map { row -> keep.map { row.getOrElse(it) { "" } } }
    }

    /** Whether a file with [columns] imports again: it has a date and an amount column (owner, 2026-11-16). */
    fun importable(columns: List<String>): Boolean = "Date" in columns && ("Cash in" in columns || "Cash out" in columns)

    /** An answer as a cell the import reads back: Yes or No, a plain number, choices with commas, a date as 2026-11-12. */
    internal fun answerText(value: Any?): String = when (value) {
        null -> ""
        is Boolean -> if (value) "Yes" else "No"
        is Double -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        is Number -> value.toString()
        is List<*> -> value.filterIsInstance<String>().joinToString(", ")
        else -> value.toString()
    }

    /** A kind written as a word ("Prizes and awards", "Food"): the organisation's names first, then the usual words. */
    fun kindOf(word: String, kindNames: Map<String, String>): String? =
        word.trim().lowercase(Locale.ROOT).let { kindNames[it] ?: KINDS[it] }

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

    /**
     * Reads [table] into entries for [account], recorded by [actor]. [cashAccount]: where rows paid in
     * cash go; [existing]: entries already in the books; [budgets] and [contacts]: to link rows to.
     */
    fun check(
        table: List<List<String>>, account: String, actor: Actor, actorName: String,
        cashAccount: String? = null, existing: List<FinanceEntry> = emptyList(),
        budgets: List<Budget> = emptyList(), contacts: List<Contact> = emptyList(),
        /** The organisation's own questions on money in and out: a column named as a question fills its answer. */
        questions: MemberForm = MemberForm(emptyList()),
        /**
         * The kinds the organisation has, by the name people see (lower case) -> kind, so an old
         * category with the same name is that kind; and [matched]: old categories (lower case) the
         * person matched to a kind on the page.
         */
        kindNames: Map<String, String> = emptyMap(),
        matched: Map<String, String> = emptyMap(),
        /**
         * Whether the rows count as approved at once: only for those who set up finance. Anyone else's import waits for
         * one approval, as the database insists (security review 2026-12-06, item 2).
         */
        approvedAtOnce: Boolean = true,
        /** Members of the register, as contacts carrying their member id: a name one member has is linked to them. */
        members: List<Contact> = emptyList(),
        /** Each account's start, so rows dated before it are told apart (they would not count). */
        accounts: List<FinanceAccount> = emptyList(),
        /** Columns the person matched on the page: the name as written (lower case) -> what it holds, or "" to leave it out. */
        columns: Map<String, String> = emptyMap(),
        /** Rows answered on the page (line number) -> [AS_CONTACT] + id, [AS_MEMBER] + member id, or [NEW_PERSON]. */
        whoIs: Map<Int, String> = emptyMap(),
        /** Rows answered on the page (line number) -> the budget line chosen ("Which line?"). */
        lineIs: Map<Int, String> = emptyMap(),
        /**
         * Every payment belongs to a budget (the finance set-up): a payment dated in a year that has budgets and
         * naming none of them is a problem row ("Which budget?"), as on the entry form (owner, 2026-11-02).
         * Years without budgets keep their labels.
         */
        budgetRequired: Boolean = false,
        /** The year the budget rule starts ("" every year with budgets). */
        budgetFrom: String = "",
        /**
         * Names in the Budget column the person said are an existing budget (a typing slip, owner 2026-11-08):
         * the name as written (lower case) -> that budget's id.
         */
        budgetIs: Map<String, String> = emptyMap(),
        /** Names the person chose to keep as event names (lower case): with a budget required, such a payment needs one. */
        keptAsNames: Set<String> = emptySet(),
        /** Rows maybe already in the books that the person ticked to import all the same. */
        includeMaybe: Set<Int> = emptySet()
    ): Check {
        // A matched column is read under the name it was matched to.
        fun lower(row: List<String>) = row.map { cell -> cell.trim().lowercase(Locale.ROOT).let { columns[it]?.lowercase(Locale.ROOT) ?: it } }
        // The column names: the first row with a date column and a money column.
        val start = table.take(HEADER_SEARCH).indexOfFirst { row ->
            val names = lower(row)
            names.any { it in DATE } && names.any { it in IN || it in OUT }
        }.coerceAtLeast(0)
        val header = lower(table.getOrNull(start).orEmpty())
        fun column(names: List<String>) = header.indexOfFirst { it in names }
        val date = column(DATE)
        val money = column(IN)
        val spent = column(OUT)
        val words = column(WORDS)
        val who = column(WHO)
        val kind = column(KIND)
        val reference = column(REFERENCE)
        val mode = column(MODE)
        val budget = column(BUDGET)
        val lineAt = column(BUDGET_LINE)
        val entryAt = column(ENTRY)
        val labelAt = column(LABEL)
        val personAt = column(PERSON)
        val madeByAt = column(MADE_BY)
        val approvedByAt = column(APPROVED_BY)
        val signedByAt = column(SIGNED_BY)
        val other = column(OTHER_ACCOUNT)
        val asked = MemberImport.byDependency(questions).map { q -> q to header.indexOfFirst { q.isNamed(it) } }.filter { it.second >= 0 }
        // Columns read by nothing: listed, so the person matches them (never guessed) or leaves them out.
        val known = (DATE + IN + OUT + WORDS + WHO + KIND + REFERENCE + MODE + BUDGET + BUDGET_LINE + ENTRY + LABEL + PERSON + MADE_BY + APPROVED_BY + SIGNED_BY +
            NOT_NEEDED + OTHER_ACCOUNT).toSet() + questions.inUse.flatMap { (listOf(it.label) + it.words.values).map { w -> w.trim().lowercase(Locale.ROOT) } }
        val unknownColumns = table.getOrNull(start).orEmpty().map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in known && columns[it.lowercase(Locale.ROOT)] == null }
        val missing = listOfNotNull("Date".takeIf { date < 0 }, "Cash in / Cash out".takeIf { money < 0 && spent < 0 })
        if (missing.isNotEmpty()) return Check(emptyList(), emptyList(), null, missing, unknownColumns = unknownColumns)
        val ready = mutableListOf<Row>()
        val problems = mutableListOf<ImportProblem>()
        val duplicates = mutableListOf<Int>()
        val unclear = linkedSetOf<String>()
        val namesakes = linkedMapOf<Int, List<Contact>>()
        val whichLine = linkedMapOf<Int, String>()
        val notBudgets = linkedMapOf<String, MutableList<String>>()
        val waiting = mutableListOf<Int>()
        val newCategories = linkedSetOf<String>()
        var skipped = start
        var opening: Pair<Long, String>? = null
        val byName = contacts.groupBy { it.name.trim().lowercase(Locale.ROOT) }
        val membersByName = members.groupBy { it.name.trim().lowercase(Locale.ROOT) }
        val beforeStart = mutableListOf<Int>()
        // A transfer is the same one whichever account's statement it comes from (both may be imported).
        fun same(e: FinanceEntry) = if (e.type == FinanceEntry.TRANSFER) "t|${listOf(e.account, e.toAccount).sorted()}|${e.date}|${e.amount}"
            else "${e.account}|${e.date}|${e.amount}|${e.note.trim().lowercase(Locale.ROOT)}"
        // The account a transfer row names: by its name, or a number the account has.
        fun accountNamed(words: String): FinanceAccount? = words.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { w ->
            accounts.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == w } ?: accounts.firstOrNull { it.number.isNotBlank() && w.contains(it.number.trim()) }
        }
        val inBooks = existing.map { same(it) }.toSet()
        // Rows found in the books as they are: those entries are not offered again as "maybe" for another row.
        val matchedInBooks = mutableListOf<FinanceEntry>()
        // Rows that are parts of one payment (same day, person and reference, see [joinParts]): known by their cells.
        fun partKey(line: Int): String? = table.getOrNull(line - 1)?.let { cells ->
            fun c(i: Int) = if (i >= 0) cells.getOrNull(i)?.trim()?.lowercase(Locale.ROOT).orEmpty() else ""
            when {
                c(entryAt).isNotEmpty() -> "entry|" + c(entryAt)
                c(reference).isEmpty() -> null
                else -> listOf(c(date), c(who), c(reference)).joinToString("|")
            }
        }
        // Who it is is asked once per payment, on its first row; its other parts take that answer (owner, 2026-11-11:
        // a part never asked was still listed as not answered).
        val firstOfPayment = mutableMapOf<String, Int>()
        val answers: Map<Int, String> = whoIs + (start + 2..table.size).mapNotNull { line ->
            val key = partKey(line) ?: return@mapNotNull null
            val first = firstOfPayment.getOrPut(key) { line }
            if (first == line) null else whoIs[first]?.let { line to it }
        }
        table.drop(start + 1).forEachIndexed { index, cells ->
            val line = start + index + 2
            fun cell(i: Int) = if (i >= 0) cells.getOrNull(i)?.trim().orEmpty() else ""
            fun amount(i: Int) = cell(i).replace(",", "").replace(" ", "").ifBlank { null }?.let { Money.parse(it) }
            val text = cell(words)
            // Blank rows, the column names again (a new page of the export) and total lines.
            if (cells.all { it.isBlank() } || lower(cells) == header ||
                text.lowercase(Locale.ROOT).startsWith("total") || cell(date).lowercase(Locale.ROOT).startsWith("total")) {
                skipped++
                return@forEachIndexed
            }
            val day = date(cell(date))
            val inAmount = amount(money) ?: 0
            val outAmount = amount(spent) ?: 0
            // "Opening balance": the account's starting balance, not an entry.
            if (text.lowercase(Locale.ROOT).startsWith("opening balance")) {
                if (day != null && inAmount > 0 && opening == null) opening = inAmount to day
                return@forEachIndexed
            }
            // What is wrong, named by its column so the fix page puts focus there.
            val columnName = { i: Int -> table[start].getOrNull(i)?.trim().orEmpty() }
            if (day == null) {
                problems += ImportProblem(line, R.string.import_problem_date, listOf(columnName(date), cell(date).ifBlank { "-" }))
                return@forEachIndexed
            }
            if (inAmount <= 0 && outAmount <= 0) {
                problems += ImportProblem(line, R.string.finance_import_problem_amount,
                    listOf(columnName(if (spent >= 0) spent else money), listOf(cell(money), cell(spent)).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "-" }))
                return@forEachIndexed
            }
            val category = cell(kind).lowercase(Locale.ROOT)
            // Money moved between the organisation's own accounts: a transfer, never income or spending.
            if (category in TRANSFER || category in TO_CASH) {
                val otherAccount = if (category in TO_CASH && cell(other).isBlank()) accounts.firstOrNull { it.cash && it.id != account }
                    else accountNamed(cell(other))
                if (otherAccount == null || otherAccount.id == account) {
                    problems += ImportProblem(line, R.string.finance_import_problem_transfer,
                        listOf(columnName(other).ifBlank { "Other account" }, cell(other).ifBlank { "-" }))
                    return@forEachIndexed
                }
                // Out of this account: to the other one; into this account: from the other one.
                val (from, to) = if (outAmount > 0) account to otherAccount.id else otherAccount.id to account
                val moved = FinanceEntry(id = "", type = FinanceEntry.TRANSFER, date = day, account = from, lines = listOf(EntryLine(if (outAmount > 0) outAmount else inAmount)),
                    toAccount = to, reference = cell(reference), note = text,
                    status = if (approvedAtOnce) FinanceEntry.APPROVED else FinanceEntry.WAITING, recordedBy = actor.email, recordedByName = actorName, imported = true)
                val startOf = accounts.firstOrNull { it.id == account }?.openingDate.orEmpty()
                when {
                    startOf.isNotEmpty() && day < startOf -> beforeStart += line
                    same(moved) in inBooks -> duplicates += line
                    else -> ready += Row(line, moved, group = cell(entryAt))
                }
                return@forEachIndexed
            }
            val refund = category == "refund" || category == "refunded"
            val type = when {
                refund -> FinanceEntry.REFUND
                inAmount > 0 -> FinanceEntry.IN
                else -> FinanceEntry.OUT
            }
            val known = matched[category] ?: kindNames[category] ?: KINDS[category]
            val ownKind = known ?: cell(kind).takeIf { it.isNotBlank() && !refund }.orEmpty()
            if (known == null && ownKind.isNotEmpty()) newCategories += cell(kind)
            val paidIn = if (cashAccount != null && cell(mode).lowercase(Locale.ROOT) == "cash") cashAccount else account
            val budgetName = cell(budget)
            val linked = budgetIs[budgetName.lowercase(Locale.ROOT)]?.let { id -> budgets.firstOrNull { it.id == id } }
                ?: budgets.firstOrNull { it.name.equals(budgetName, ignoreCase = true) && it.year == day.take(4) }
                ?: budgets.firstOrNull { it.name.equals(budgetName, ignoreCase = true) }
            if (linked == null && budgetName.isNotEmpty())
                (notBudgets.entries.firstOrNull { it.key.equals(budgetName, ignoreCase = true) }?.value
                    ?: mutableListOf<String>().also { notBudgets[budgetName] = it }) += day
            val name = cell(who)
            // Who paid or was paid is asked, never left blank (an anonymous gift is written as such, never invented).
            if (name.isEmpty()) {
                problems += ImportProblem(line, R.string.finance_import_problem_contact, listOf(columnName(who).ifBlank { CONTACT_COLUMN }))
                return@forEachIndexed
            }
            // A year without any budget yet keeps its names as labels (as before); once it has one, every payment needs one.
            val needsBudget = budgetRequired && type == FinanceEntry.OUT && linked == null && day.take(4) >= budgetFrom &&
                budgets.any { it.year == day.take(4) }
            // A name not made a budget yet waits for it (made on the page), instead of every row asking to be fixed.
            if (needsBudget && budgetName.isNotEmpty() && budgetName.lowercase(Locale.ROOT) !in keptAsNames) {
                waiting += line
                return@forEachIndexed
            }
            if (needsBudget) {
                problems += ImportProblem(line, R.string.finance_import_problem_budget, listOf(columnName(budget).ifBlank { BUDGET_COLUMN }, day.take(4), budgetName.ifBlank { "-" }))
                return@forEachIndexed
            }
            // The line written for a payment, by name; a name the budget does not have is shown to be put right, never
            // guessed. Money in is raised for the budget as a whole, not a line, so a line written for it is not read.
            val writtenLine = cell(lineAt).trim().takeIf { type == FinanceEntry.OUT }.orEmpty()
            val lineWritten = if (linked == null || writtenLine.isEmpty()) null
                else linked.lines.firstOrNull { it.name.trim().equals(writtenLine, ignoreCase = true) }
            if (linked != null && writtenLine.isNotEmpty() && lineWritten == null) {
                problems += ImportProblem(line, R.string.finance_import_problem_line,
                    listOf(columnName(lineAt), writtenLine, linked.name, linked.lines.joinToString(", ") { it.name }.ifBlank { "-" }))
                return@forEachIndexed
            }
            // Who it is: a contact, or a member of the register (a contact already linked to a member is that member).
            // Exactly one person with the name is linked; several are never guessed.
            val namedContacts = byName[name.lowercase(Locale.ROOT)].orEmpty()
            val namedMembers = membersByName[name.lowercase(Locale.ROOT)].orEmpty().filter { m -> namedContacts.none { it.member == m.member } }
            val people = namedContacts.size + namedMembers.size
            // Several people with the name: never guessed; the page asks who it is (or it stays unlinked).
            val answer: String? = if (people > 1) answers[line] else null
            if (people > 1) {
                namesakes[line] = namedContacts + namedMembers
                if (answer == null) unclear += name
            }
            val contact = when {
                answer != null && answer.startsWith(AS_CONTACT) -> answer.removePrefix(AS_CONTACT)
                people == 1 -> namedContacts.singleOrNull()?.id.orEmpty()
                else -> ""
            }
            val member = when {
                answer != null && answer.startsWith(AS_MEMBER) -> answer.removePrefix(AS_MEMBER)
                people == 1 -> namedMembers.singleOrNull()?.member.orEmpty()
                else -> ""
            }
            val newContact = answer == NEW_PERSON
            // A refund takes the kind (and budget) of the payment it gives back, so the report's rows stay clean:
            // the latest payment to the same contact up to that day, of the same amount when there is one.
            val reversed = if (!refund) null else (existing + ready.map { it.entry }).filter {
                it.type == FinanceEntry.OUT && it.contactName.trim().equals(name, ignoreCase = true) && it.date <= day
            }.let { paid -> paid.filter { it.amount == inAmount }.maxByOrNull { it.date } ?: paid.maxByOrNull { it.date } }?.lines?.firstOrNull()
            val line0 = if (reversed != null && linked == null && budgetName.isEmpty())
                EntryLine(inAmount, reversed.kind, purpose = reversed.purpose, budget = reversed.budget, budgetLine = reversed.budgetLine,
                    label = cell(labelAt).ifEmpty { reversed.label })
                else (ownKind.ifEmpty { reversed?.kind.orEmpty() }).let { k ->
                    // The line written for it; else the line of the kind; when that is not clear, the one chosen on the page (never guessed).
                    val clear = lineWritten?.id ?: linked?.let { FinanceMath.lineOf(it, k, type) }.orEmpty()
                    if (linked != null && type != FinanceEntry.IN && linked.lines.isNotEmpty() && clear.isEmpty()) whichLine[line] = linked.id
                    val chosen = clear.ifEmpty { lineIs[line]?.takeIf { id -> linked?.lines?.any { it.id == id } == true }.orEmpty() }
                    EntryLine(if (type == FinanceEntry.OUT) outAmount else inAmount, k,
                        purpose = if (linked == null) budgetName else "", budget = linked?.id.orEmpty(), budgetLine = chosen, label = cell(labelAt))
                }
            val entry = FinanceEntry(
                id = "", type = type, date = day, account = paidIn,
                lines = listOf(line0),
                contact = contact, contactName = name, reference = cell(reference), note = text,
                status = if (approvedAtOnce) FinanceEntry.APPROVED else FinanceEntry.WAITING, recordedBy = actor.email, recordedByName = actorName, imported = true)
                .let { e ->
                    // Who acted in the bank, when given: a maker or approvers mean internet banking, signers a cheque.
                    fun names(at: Int) = cell(at).split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
                    val madeBy = cell(madeByAt)
                    val approvedBy = names(approvedByAt)
                    val signedBy = names(signedByAt)
                    when {
                        signedBy.isNotEmpty() -> e.copy(bankPaid = FinanceEntry.BANK_CHEQUE, bankSignedBy = signedBy)
                        madeBy.isNotEmpty() || approvedBy.isNotEmpty() -> e.copy(bankPaid = FinanceEntry.BANK_ONLINE, bankMadeBy = madeBy, bankApprovedBy = approvedBy)
                        else -> e
                    }
                }
            // Answers to the organisation's own questions, read like the member import reads its fields.
            val answers = mutableMapOf<String, Any>()
            var unreadable = false
            asked.forEach { (field, at) ->
                val raw = cell(at)
                if (raw.isEmpty()) return@forEach
                when (val value = MemberImport.convert(questions, field, raw, answers, MemberImport.YES, MemberImport.NO)) {
                    is ImportProblem -> { problems += value.copy(line = line); unreadable = true }
                    null -> { problems += ImportProblem(line, R.string.import_problem_answer, listOf(field.label, raw)); unreadable = true }
                    else -> answers[field.id] = value
                }
            }
            if (unreadable) return@forEachIndexed
            val withAnswers = if (answers.isEmpty()) entry else entry.copy(values = answers)
            val startOf = accounts.firstOrNull { it.id == paidIn }?.openingDate.orEmpty()
            when {
                startOf.isNotEmpty() && day < startOf -> beforeStart += line
                same(entry) in inBooks -> { duplicates += line; matchedInBooks += entry }
                else -> ready += Row(line, withAnswers, member, newContact, cell(entryAt), person = cell(personAt).trim().lowercase().let { if (it in YES) true else if (it in NO) false else null })
            }
        }
        // A part of a payment whose other part still needs fixing (or waits for its budget) waits with it, so a
        // payment is never saved in pieces.
        val unfinished = (problems.map { it.line } + waiting).mapNotNull { l -> partKey(l)?.let { it to l } }.toMap()
        ready.filter { partKey(it.line) in unfinished }.forEach { r ->
            problems += ImportProblem(r.line, R.string.finance_import_problem_part, listOf(unfinished.getValue(partKey(r.line)!!).toString()))
            ready.remove(r)
        }
        val (payments, joined) = joinParts(ready)
        val parts = ready.filter { r -> joined.any { r.line in it } }.associate { it.line to it.entry }
        // The person of a joined payment is asked once, on its first row: the others are the same person.
        val laterParts = joined.flatMap { it.drop(1) }.toSet()
        // A payment imported before in parts is in the books as one entry: left out like any other.
        val (again, notAgain) = payments.partition { r -> r.line in joined.flatten() && same(r.entry) in inBooks }
        again.forEach { r -> duplicates += joined.first { r.line in it } }
        // A single row (not one of several parts) with the same account, day and amount as an entry in the books but
        // another remark: maybe the same entry with its remark corrected since. Asked, never imported by itself.
        // Each entry in the books is offered for one row at most (two taxis of 100 on one day are two entries).
        fun loose(e: FinanceEntry) = "${e.account}|${e.date}|${e.amount}"
        val left = existing.filter { it.type != FinanceEntry.TRANSFER }.groupBy { loose(it) }.mapValues { it.value.toMutableList() }
        matchedInBooks.forEach { e -> left[loose(e)]?.let { l -> l.firstOrNull { same(it) == same(e) }?.let { l.remove(it) } } }
        val maybe = notAgain.filter { r -> r.entry.type != FinanceEntry.TRANSFER && r.line !in joined.flatten() }.sortedBy { it.line }
            .mapNotNull { r -> left[loose(r.entry)]?.takeIf { it.isNotEmpty() }?.removeAt(0)?.let { r.line to it.note } }.toMap()
        val fresh = notAgain.filter { it.line !in maybe || it.line in includeMaybe }
        return Check(fresh, problems, opening, emptyList(), duplicates.sorted(), unclear.toList(), namesakes.filterKeys { it !in laterParts }, skipped,
            newCategories.distinctBy { it.lowercase(Locale.ROOT) }, unknownColumns, beforeStart, start, whichLine, notBudgets, waiting,
            joined = joined - again.map { r -> joined.first { r.line in it } }.toSet(), parts = parts, maybe = maybe)
    }
}
