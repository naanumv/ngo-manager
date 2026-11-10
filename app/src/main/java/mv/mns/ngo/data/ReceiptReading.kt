package mv.mns.ngo.data

import java.util.Locale

/**
 * What a receipt says (owner, 2026-11-10: "enter records within a few seconds"): the text the phone read on a
 * bank's transfer receipt (BML, MIB, Fahipay...) turned into the entry's date, amount, reference, who it was to
 * or from, and its remarks. Every value found is offered, never chosen silently: when a receipt shows two
 * amounts or two dates, the person picks one. Reading itself happens on the phone (ReceiptText); this part only
 * understands the words, so it is tested without a phone.
 */
object ReceiptReading {
    /** One line of text as read, with where it is on the picture (pixels), to pair a label with the value beside it. */
    data class Line(val text: String, val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0) {
        val middle: Int get() = (top + bottom) / 2
        val height: Int get() = (bottom - top).coerceAtLeast(1)
    }

    /** Everything found, each a list of what it could be (most likely first); empty: not found. */
    data class Found(
        val dates: List<String> = emptyList(),
        /** Amounts in hundredths (laari, cents). */
        val amounts: List<Long> = emptyList(),
        /** "MVR", "USD": the currency written next to the amount, when written. */
        val currency: String = "",
        val references: List<String> = emptyList(),
        /** Who received the money (for money out). */
        val to: List<String> = emptyList(),
        /** Who sent it (for money in). */
        val from: List<String> = emptyList(),
        val remarks: List<String> = emptyList()
    ) {
        val isEmpty: Boolean get() = dates.isEmpty() && amounts.isEmpty() && references.isEmpty() && to.isEmpty() && from.isEmpty() && remarks.isEmpty()
    }

    private enum class Field { DATE, AMOUNT, REFERENCE, TO, FROM, REMARKS }

    /** Labels as banks write them (lower case, longest first so "transaction date" wins over "date"). */
    private val LABELS: List<Pair<String, Field>> = listOf(
        "transaction date" to Field.DATE, "transfer date" to Field.DATE, "post date" to Field.DATE, "posting date" to Field.DATE, "value date" to Field.DATE, "date & time" to Field.DATE,
        "date and time" to Field.DATE, "date" to Field.DATE,
        "transfer amount" to Field.AMOUNT, "amount paid" to Field.AMOUNT, "total amount" to Field.AMOUNT, "amount" to Field.AMOUNT,
        "transaction reference" to Field.REFERENCE, "reference number" to Field.REFERENCE, "reference no" to Field.REFERENCE,
        "reference #" to Field.REFERENCE, "ref no" to Field.REFERENCE, "transaction id" to Field.REFERENCE, "reference" to Field.REFERENCE,
        "beneficiary name" to Field.TO, "beneficiary" to Field.TO, "paid to" to Field.TO, "receiver" to Field.TO, "to account" to Field.TO,
        "to" to Field.TO,
        "sender name" to Field.FROM, "sender" to Field.FROM, "paid by" to Field.FROM, "from account" to Field.FROM, "from" to Field.FROM,
        "purpose" to Field.REMARKS, "remarks" to Field.REMARKS, "remark" to Field.REMARKS, "narration" to Field.REMARKS,
        "description" to Field.REMARKS, "details" to Field.REMARKS
    ).sortedByDescending { it.first.length }

    private val CURRENCIES = listOf("MVR", "USD", "EUR", "GBP", "INR", "LKR", "AED", "MRF", "RF")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** Reads [lines] (in reading order). */
    fun read(lines: List<Line>): Found {
        val clean = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        val byField = mutableMapOf<Field, MutableList<String>>()
        // References: what a receipt calls "Reference" first, then transaction IDs and the like (owner, 2026-11-10).
        val referenceFirst = mutableListOf<String>()
        clean.forEachIndexed { i, line ->
            val (field, rest) = labelOf(line.text) ?: return@forEachIndexed
            val value = rest.ifEmpty { valueLines(clean, i).joinToString(" ") { clean[it].text } }
            if (value.isEmpty()) return@forEachIndexed
            if (field == Field.REFERENCE && line.text.lowercase(Locale.ROOT).startsWith("ref")) referenceFirst += value
            else byField.getOrPut(field) { mutableListOf() } += value
        }
        byField[Field.REFERENCE] = (referenceFirst + byField[Field.REFERENCE].orEmpty()).toMutableList()
        val all = clean.map { it.text }
        // Labelled values first; then the same kinds of value anywhere on the receipt, in case a label was misread.
        val labelledDates = byField[Field.DATE].orEmpty().mapNotNull { dateIn(it) }
        val dates = (labelledDates + all.mapNotNull { dateIn(it) }).distinct()
        val amountTexts = byField[Field.AMOUNT].orEmpty() + all.filter { text -> CURRENCIES.any { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) } }
        val amounts = amountTexts.mapNotNull { amountIn(it) }.distinct()
        val currency = amountTexts.firstNotNullOfOrNull { text -> CURRENCIES.firstOrNull { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) } }
            ?.let { if (it == "RF" || it == "MRF") "MVR" else it }.orEmpty()
        val references = (byField[Field.REFERENCE].orEmpty().map { ref ->
            // A reference has no spaces: pieces the engine read apart ("BLAZ3888849 17976") are one.
            if (ref.matches(Regex("[A-Za-z0-9 ]{4,60}"))) ref.replace(" ", "") else ref.substringBefore(' ').trim()
        } +
            all.flatMap { Regex("\\bFT[0-9A-Z]{6,}\\b").findAll(it).map { m -> m.value }.toList() })
            .filter { it.length >= 4 && it.any(Char::isDigit) }.distinct()
            // A piece of a longer one (FT26312QLVWK of FT26312QLVWK\B26) is the same reference.
            .let { all -> all.filter { r -> all.none { other -> other != r && other.contains(r) } } }
        return Found(
            dates = dates,
            amounts = amounts,
            currency = currency,
            references = references,
            to = byField[Field.TO].orEmpty().map { person(it) }.filter { it.isNotEmpty() }.distinct(),
            from = byField[Field.FROM].orEmpty().map { person(it) }.filter { it.isNotEmpty() }.distinct(),
            remarks = byField[Field.REMARKS].orEmpty().distinct()
        )
    }

    /** The field a line names, and what follows the label on the same line ("Amount MVR 1,500.00" -> MVR 1,500.00). */
    private fun labelOf(text: String): Pair<Field, String>? {
        val lower = text.lowercase(Locale.ROOT)
        for ((label, field) in LABELS) {
            if (!lower.startsWith(label)) continue
            val after = text.substring(label.length)
            // A whole word only: "Today" is not "To", "Datewise" not "Date".
            if (after.isNotEmpty() && after.first().isLetterOrDigit()) continue
            return field to after.trimStart(' ', ':', '-', '.', '\t').trim()
        }
        return null
    }

    /**
     * The lines holding the value of the label at [i] when it is written apart (owner, 2026-11-10: on a BML receipt
     * the labels are one column and the values another, and a remark runs over several lines). The values' lines
     * are grouped into blocks of lines running on (no gap wider than one and a half lines, and never two lines each
     * level with a different label); a block belongs to the label level with one of its lines, or else whose middle
     * falls within the block (a remark of seven lines is centred on its label, so its first line is nearer the label
     * above: the block decides, not the line). Without places (a plain list), the line after the label.
     */
    private fun valueLines(lines: List<Line>, i: Int): List<Int> {
        val label = lines[i]
        if (label.right <= 0) return listOf(i + 1).filter { it < lines.size && labelOf(lines[it].text) == null }
        val column = lines.indices.filter { kotlin.math.abs(lines[it].left - label.left) <= 2 * label.height }
        val values = lines.indices.filter { it !in column && lines[it].left >= label.right - label.height }.sortedBy { lines[it].top }
        // The label level with a line: its middle within the line's height.
        fun level(j: Int): Int? = column.filter { c -> lines[c].middle in lines[j].top..lines[j].bottom }
            .minByOrNull { c -> kotlin.math.abs(lines[c].middle - lines[j].middle) }
        val blocks = mutableListOf<MutableList<Int>>()
        for (j in values) {
            val last = blocks.lastOrNull()?.last()
            val apart = last == null || lines[j].top - lines[last].bottom > lines[last].height * 3 / 2 ||
                (level(last) != null && level(j) != null && level(last) != level(j))
            if (apart) blocks += mutableListOf(j) else blocks.last() += j
        }
        val mine = blocks.firstOrNull { b ->
            val levels = b.mapNotNull { level(it) }.distinct()
            if (levels.isNotEmpty()) levels == listOf(i)
            else {
                val range = lines[b.first()].top - label.height / 2..lines[b.last()].bottom + label.height / 2
                column.filter { lines[it].middle in range }.minByOrNull { c ->
                    kotlin.math.abs(lines[c].middle - (lines[b.first()].top + lines[b.last()].bottom) / 2)
                } == i
            }
        } ?: return emptyList()
        return inRows(lines, mine)
    }

    /** [indices] in reading order: row by row (middles within half a line), left to right in a row. */
    private fun inRows(lines: List<Line>, indices: List<Int>): List<Int> {
        val rows = mutableListOf<MutableList<Int>>()
        for (j in indices.sortedBy { lines[it].middle }) {
            val row = rows.lastOrNull()
            if (row != null && kotlin.math.abs(lines[j].middle - lines[row.first()].middle) <= lines[row.first()].height / 2) row += j
            else rows += mutableListOf(j)
        }
        return rows.flatMap { row -> row.sortedBy { lines[it].left } }
    }

    /**
     * The receipt's text as people see it, for reading out (owner, 2026-11-10: the engine's own order mixed the
     * footer into the remarks): top to bottom, each label with its value ("Remarks: ..."), other lines row by row.
     */
    fun readable(lines: List<Line>): List<String> {
        val clean = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        if (clean.none { it.right > 0 }) return clean.map { it.text }
        val used = mutableSetOf<Int>()
        val items = mutableListOf<Pair<Int, String>>()
        // The labels' column: where the labels the app knows are, so others there (Status) are labels too.
        val known = clean.filter { labelOf(it.text)?.second?.isEmpty() == true && it.right > 0 }
        val column = clean.indices.filter { j -> known.any { k -> kotlin.math.abs(k.left - clean[j].left) <= 2 * k.height } }.toSet()
        for (i in column.sortedBy { clean[it].middle }) {
            val value = valueLines(clean, i).filter { it !in used && it !in column }
            used += i
            used += value
            items += clean[i].middle to (if (value.isEmpty()) clean[i].text else "${clean[i].text}: " + value.joinToString(" ") { clean[it].text })
        }
        // The rest, row by row (lines whose middles are within half a line of each other), left to right.
        val rest = clean.indices.filter { it !in used }.sortedBy { clean[it].middle }
        var row = mutableListOf<Int>()
        fun flush() { if (row.isNotEmpty()) items += clean[row.first()].middle to row.sortedBy { clean[it].left }.joinToString(" ") { clean[it].text }; row = mutableListOf() }
        for (j in rest) {
            if (row.isNotEmpty() && kotlin.math.abs(clean[j].middle - clean[row.first()].middle) > clean[row.first()].height / 2) flush()
            row += j
        }
        flush()
        return items.sortedBy { it.first }.map { it.second }
    }

    /** A date in [text] in any usual way ("02/02/2026 17:05", "2 Feb 2026", "Feb 02, 2026", "2026-02-02"), stored form. */
    fun dateIn(text: String): String? {
        Regex("(?<!\\d)\\d{4}-\\d{2}-\\d{2}(?!\\d)").find(text)?.let { m -> FinanceImport.date(m.value)?.let { return it } }
        Regex("(?<!\\d)\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{4}(?!\\d)").find(text)?.let { m -> FinanceImport.date(m.value)?.let { return it } }
        Regex("\\b\\d{1,2}[ -][A-Za-z]{3,9}[ -,]*\\d{4}\\b").find(text)?.let { m -> FinanceImport.date(m.value)?.let { return it } }
        Regex("\\b([A-Za-z]{3,9})\\.? (\\d{1,2}),? (\\d{4})\\b").find(text)?.let { m ->
            val month = MONTHS.indexOf(m.groupValues[1].take(3).lowercase(Locale.ROOT))
            if (month >= 0) return FinanceImport.date("${m.groupValues[2]} ${MONTHS[month]} ${m.groupValues[3]}")
        }
        return null
    }

    /**
     * The amount in [text] ("MVR 1,500.00", "1500", "Rf 1,500", "MVR -3,100.00"), in hundredths; null when none or
     * zero. A minus sign is how a bank shows money going out: the amount is the same (the form says in or out). A
     * number is only taken whole, never its end ("100.00" of "3,100.00"), and never part of a date or time.
     */
    fun amountIn(text: String): Long? {
        val m = Regex("(?<![\\d,./:-])-?((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{1,2})?)(?![\\d,/:-])").findAll(text)
            .map { it.groupValues[1] }
            // Account and phone numbers are long runs of digits, never amounts.
            .filter { it.substringBefore('.').replace(",", "").length <= 9 }
            .filter { it.contains('.') || it.contains(',') || CURRENCIES.any { c -> text.contains(c, ignoreCase = true) } }
            .firstOrNull() ?: return null
        return Money.parse(m)?.takeIf { it > 0 }
    }

    /** A name as receipts print it ("HASSAN ALI  7730000000017") as people write it ("Hassan Ali"). */
    fun person(text: String): String = text.split(Regex("\\s+"))
        .filter { word -> word.none(Char::isDigit) && word.length > 1 || word.length == 1 && word[0].isLetter() }
        .joinToString(" ") { word -> if (word.all { !it.isLetter() || it.isUpperCase() }) word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) } else word }
        .trim()
}
