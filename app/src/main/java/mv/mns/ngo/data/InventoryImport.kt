package mv.mns.ngo.data

import mv.mns.ngo.R
import java.util.Locale

/**
 * Bringing in what an organisation already recorded about its things (owner, 2026-12-28: any NGO moving from a
 * spreadsheet, as BVISM from its asset sheet), with the same steps as the other imports. One row per thing, or per
 * size or holder of it: rows naming the same thing make one record, sizes and holders split as written. Each part
 * starts as received, on the day the sheet says it came (or the day it is brought in), so the history adds up from the first day. The sheet's own codes are not needed; a thing
 * already in Inventory is left as it is, and rows that cannot be read are listed with why.
 */
object InventoryImport {
    const val THING = "Thing"
    const val SIZE = "Size"
    const val COUNT = "How many"
    const val KEPT_BY = "Kept by"
    const val FROM = "From"
    const val NUMBER = "Its number"
    const val UNIT = "Counted in"
    const val NOTE = "Note"
    /** When it was received (bought or given), so its history starts on its real day, not the day it was brought in. */
    const val RECEIVED_ON = "Received on"

    /** The columns it reads, in the order shown and copied. */
    val COLUMN_NAMES = listOf(THING, SIZE, COUNT, KEPT_BY, FROM, RECEIVED_ON, NUMBER, UNIT, NOTE)

    /**
     * Other names the same columns often have in sheets kept before (lower case), so a sheet can be brought in as it is.
     * Checked after the exact names, in this order, so "Item name" wins over "Item".
     */
    private val OTHER_NAMES = mapOf(
        THING to listOf("item name", "name", "item", "asset", "description of item"),
        SIZE to listOf("sizes", "kind", "colour", "color"),
        COUNT to listOf("current stock", "in stock", "stock", "quantity", "qty", "count", "number of items", "left"),
        KEPT_BY to listOf("current handler / responsible person", "responsible person", "handler", "holder", "kept with", "with"),
        FROM to listOf("donor / funding source", "donor", "source", "funding source", "received from"),
        NUMBER to listOf("serial number", "serial", "asset number"),
        UNIT to listOf("unit", "units"),
        NOTE to listOf("notes", "remarks", "comment", "comments", "description"),
        RECEIVED_ON to listOf("date received", "received date", "date of purchase", "purchase date", "purchased on", "date")
    )

    /** One thing ready to add, with what it starts with. */
    data class Ready(val thing: Thing, val moves: List<ThingMove>)

    data class Check(
        val ready: List<Ready>,
        val problems: List<ImportProblem>,
        /** Columns it needs and did not find (only Thing is needed). */
        val missing: List<String>,
        /** Things already in Inventory, by name: left as they are. */
        val already: List<String>,
        /** Rows that do not say who keeps them: they need the page's choice, [check]'s keeper. */
        val unsaid: Int = 0
    )

    /**
     * Reads [table]: its first row naming a Thing column (or one of its other names) names the columns. [existing]: the
     * things already in Inventory; [members]: the current members, to find who keeps what; [keeper] and [keeperName]:
     * who keeps what a row does not say; [today] the date each part is received on, with [note] saying it came from
     * earlier records and [byName] who brought it in.
     */
    fun check(
        table: List<List<String>>, existing: List<Thing>, members: List<Person>, keeper: String, keeperName: String,
        today: String, note: String, byName: String
    ): Check {
        val start = table.take(30).indexOfFirst { row -> columns(row)[THING] != null }
        if (start < 0) return Check(emptyList(), emptyList(), listOf(THING), emptyList())
        val at = columns(table[start])
        val problems = mutableListOf<ImportProblem>()
        val groups = linkedMapOf<String, MutableList<Pair<Int, List<String>>>>()
        table.drop(start + 1).forEachIndexed { index, row ->
            val line = start + index + 2
            fun cell(column: String) = at[column]?.let { row.getOrNull(it) }.orEmpty().trim()
            if (row.all { it.isBlank() }) return@forEachIndexed
            val name = cell(THING)
            if (name.isEmpty()) { problems += ImportProblem(line, R.string.inventory_import_problem_name); return@forEachIndexed }
            groups.getOrPut(name.lowercase(Locale.ROOT)) { mutableListOf() } += line to COLUMN_NAMES.map { cell(it) }
        }
        val already = mutableListOf<String>()
        var unsaid = 0
        val ready = mutableListOf<Ready>()
        groups.values.forEach { rows ->
            val firstName = rows.first().second[0]
            if (existing.any { it.name.equals(firstName, ignoreCase = true) }) { already += firstName; return@forEach }
            fun value(row: List<String>, column: String) = row[COLUMN_NAMES.indexOf(column)]
            val sizes = rows.map { value(it.second, SIZE) }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }
            val moves = mutableListOf<ThingMove>()
            var bad = false
            rows.forEach { (line, row) ->
                val size = value(row, SIZE).let { s -> sizes.firstOrNull { it.equals(s, ignoreCase = true) }.orEmpty() }
                if (sizes.isNotEmpty() && size.isEmpty()) {
                    problems += ImportProblem(line, R.string.inventory_import_problem_size, listOf(firstName)); bad = true; return@forEach
                }
                val count = count(value(row, COUNT))
                if (count == null) {
                    problems += ImportProblem(line, R.string.inventory_import_problem_count, listOf(value(row, COUNT))); bad = true; return@forEach
                }
                if (count == 0) return@forEach
                // Its real day when the sheet says it; the day it is brought in otherwise (reviewer, 2026-12-28).
                val written = value(row, RECEIVED_ON)
                val date = if (written.isEmpty()) today else MemberImport.date(written)?.takeIf { it <= today } ?: run {
                    problems += ImportProblem(line, R.string.inventory_import_problem_date, listOf(written)); bad = true; return@forEach
                }
                val (to, toName) = holder(value(row, KEPT_BY), members) ?: run { unsaid++; keeper to keeperName }
                moves += ThingMove(id = "", item = "", itemName = firstName, kind = ThingMove.RECEIVED, count = count, date = date,
                    to = to, toName = toName, source = value(row, FROM).take(200), note = note, byName = byName, size = size)
            }
            if (bad) return@forEach
            val serial = rows.map { value(it.second, NUMBER) }.firstOrNull { it.isNotEmpty() }.orEmpty()
            // One with its own number, and only one of it, is kept one by one, as a laptop added by hand.
            val single = serial.isNotEmpty() && sizes.isEmpty() && moves.sumOf { it.count } <= 1
            val notes = rows.map { value(it.second, NOTE) }.filter { it.isNotEmpty() }.distinct().joinToString("\n").take(2000)
            ready += Ready(Thing(id = "", name = firstName.take(120), single = single, unit = rows.map { value(it.second, UNIT) }.firstOrNull { it.isNotEmpty() }.orEmpty().take(40),
                serial = if (single) serial.take(80) else "", note = notes, sizes = sizes), moves)
        }
        return Check(ready, problems, emptyList(), already, unsaid)
    }

    /** Which column is which in a header [row]: the exact names first, then the other names, each column used once. */
    private fun columns(row: List<String>): Map<String, Int> {
        val cells = row.map { it.trim().lowercase(Locale.ROOT) }
        val found = mutableMapOf<String, Int>()
        COLUMN_NAMES.forEach { c -> cells.indexOf(c.lowercase(Locale.ROOT)).takeIf { it >= 0 }?.let { found[c] = it } }
        COLUMN_NAMES.forEach { c ->
            if (c in found) return@forEach
            OTHER_NAMES[c].orEmpty().firstNotNullOfOrNull { other -> cells.indexOf(other).takeIf { it >= 0 && it !in found.values } }?.let { found[c] = it }
        }
        return found
    }

    /** "89", "89 pieces" or "" (one); null when no number can be read. */
    fun count(text: String): Int? {
        if (text.isBlank()) return 1
        val digits = Regex("^\\s*(\\d{1,7})").find(text)?.groupValues?.get(1) ?: return null
        return digits.toInt().takeIf { it <= InventoryRules.MOST }
    }

    /**
     * Who keeps it: a member when the name (without a role in brackets, "Saddam (General Secretary)") is a member's
     * whole name, or the start of exactly one member's name; otherwise a place or someone else, by the name written.
     * Null when the row does not say.
     */
    fun holder(text: String, members: List<Person>): Pair<String, String>? {
        val written = text.trim()
        if (written.isEmpty()) return null
        val name = written.replace(Regex("\\s*\\([^)]*\\)"), "").trim().ifEmpty { written }
        fun words(s: String) = s.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val wanted = words(name)
        val exact = members.filter { words(it.name) == wanted }
        val starts = members.filter { p -> words(p.name).let { it.size > wanted.size && it.take(wanted.size) == wanted } }
        val member = exact.singleOrNull() ?: starts.singleOrNull()?.takeIf { exact.isEmpty() && name.length >= 3 }
        return member?.let { it.id to it.name } ?: (Thing.otherKey(name) to name.take(120))
    }
}
