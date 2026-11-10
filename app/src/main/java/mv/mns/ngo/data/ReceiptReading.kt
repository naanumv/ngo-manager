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
        "transaction date" to Field.DATE, "transfer date" to Field.DATE, "value date" to Field.DATE, "date & time" to Field.DATE,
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
        val labelLines = mutableSetOf<Int>()
        clean.forEachIndexed { i, line ->
            val (field, rest) = labelOf(line.text) ?: return@forEachIndexed
            labelLines += i
            val value = rest.ifEmpty { valueBeside(clean, i)?.let { clean[it].text }.orEmpty() }
            if (value.isNotEmpty()) byField.getOrPut(field) { mutableListOf() } += value
        }
        val all = clean.map { it.text }
        // Labelled values first; then the same kinds of value anywhere on the receipt, in case a label was misread.
        val labelledDates = byField[Field.DATE].orEmpty().mapNotNull { dateIn(it) }
        val dates = (labelledDates + all.mapNotNull { dateIn(it) }).distinct()
        val amountTexts = byField[Field.AMOUNT].orEmpty() + all.filter { text -> CURRENCIES.any { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) } }
        val amounts = amountTexts.mapNotNull { amountIn(it) }.distinct()
        val currency = amountTexts.firstNotNullOfOrNull { text -> CURRENCIES.firstOrNull { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) } }
            ?.let { if (it == "RF" || it == "MRF") "MVR" else it }.orEmpty()
        val references = (byField[Field.REFERENCE].orEmpty().map { it.substringBefore(' ').trim() } +
            all.flatMap { Regex("\\bFT[0-9A-Z]{6,}\\b").findAll(it).map { m -> m.value }.toList() })
            .filter { it.length >= 4 && it.any(Char::isDigit) }.distinct()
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

    /** The value of the label at [i] when written apart: on the same row to its right, else the line just below it. */
    private fun valueBeside(lines: List<Line>, i: Int): Int? {
        val label = lines[i]
        if (label.right > 0) {
            lines.indices.filter { j -> j != i && labelOf(lines[j].text) == null && lines[j].left >= label.right - label.height &&
                kotlin.math.abs(lines[j].middle - label.middle) <= label.height / 2 + 2 }
                .minByOrNull { lines[it].left }?.let { return it }
        }
        return (i + 1).takeIf { it < lines.size && labelOf(lines[it].text) == null }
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

    /** The amount in [text] ("MVR 1,500.00", "1500", "Rf 1,500"), in hundredths; null when none or zero. */
    fun amountIn(text: String): Long? {
        val m = Regex("(?<![\\d/.:-])(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d{1,2})?(?![\\d/:-])").findAll(text)
            .map { it.value }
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
