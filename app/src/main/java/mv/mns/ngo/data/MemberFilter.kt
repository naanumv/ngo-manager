package mv.mns.ngo.data

import java.util.Calendar

/**
 * One condition of a members filter, on one question ([field]), read by the question's kind:
 * a choice or country: the answer is one of [values]; yes/no: [values] is ["yes"] or ["no"];
 * a number: from [from] to [to]; a date: between the dates [from] and [to] ("2026-10-25"), or,
 * with [age], an age in years from [from] to [to] (for a date of birth); anything else: the
 * answer contains [text] (or, with [notContains], does not; no answer counts as not containing it).
 * An empty [from] or [to] means no limit on that side.
 */
data class Condition(
    val field: String,
    val values: List<String> = emptyList(),
    val text: String = "",
    val from: String = "",
    val to: String = "",
    val age: Boolean = false,
    /** [FILLED]: any answer at all; [EMPTY]: no answer (for example members with no email); "" by value. */
    val presence: String = "",
    val notContains: Boolean = false
) {
    companion object {
        const val FILLED = "filled"
        const val EMPTY = "empty"
    }
}

/**
 * Which members to show or export: current, former or everyone, and conditions that must all
 * match. Nothing about an organisation's questions is fixed in the code: the conditions follow
 * whatever its member form asks.
 */
data class MemberFilter(val who: String = CURRENT, val conditions: List<Condition> = emptyList()) {

    /** Whether [person], with all the answers this person may see, passes the filter. [today]: "2026-10-25". */
    fun matches(form: MemberForm, person: Person, answers: Map<String, Any>, today: String): Boolean {
        if (who == CURRENT && !person.current) return false
        if (who == FORMER && person.current) return false
        return conditions.all { condition ->
            val field = form.field(condition.field) ?: return@all true
            Conditions.matches(field, condition, answers[field.id], today)
        }
    }

    /** Whether any condition needs answers kept outside the members list (the private part). */
    fun needsDetails(form: MemberForm): Boolean = conditions.any { c -> form.field(c.field)?.inList != true }

    companion object {
        const val CURRENT = "current"
        const val FORMER = "former"
        const val EVERYONE = "everyone"
    }
}

object Conditions {
    fun matches(field: FormField, condition: Condition, answer: Any?, today: String): Boolean = when {
        condition.presence == Condition.FILLED -> !FormField.answerText(answer).isNullOrBlank()
        condition.presence == Condition.EMPTY -> FormField.answerText(answer).isNullOrBlank()
        else -> byValue(field, condition, answer, today)
    }

    private fun byValue(field: FormField, condition: Condition, answer: Any?, today: String): Boolean = when (field.type) {
        FieldType.Choice, FieldType.Country -> answer is String && condition.values.any { it.equals(answer, ignoreCase = true) }
        // Several choices: any of the ticked ones.
        FieldType.Choices -> (answer as? List<*>).orEmpty().filterIsInstance<String>().any { a -> condition.values.any { it.equals(a, ignoreCase = true) } }
        FieldType.YesNo -> answer is Boolean && condition.values.firstOrNull() == (if (answer) "yes" else "no")
        FieldType.Number -> (answer as? Number)?.toDouble()?.let { n ->
            condition.from.toDoubleOrNull()?.let { n >= it } != false && condition.to.toDoubleOrNull()?.let { n <= it } != false
        } == true
        FieldType.Date -> (answer as? String)?.takeIf { it.length >= 10 }?.let { date ->
            if (condition.age) {
                val age = ageOn(date, today)
                condition.from.toIntOrNull()?.let { age >= it } != false && condition.to.toIntOrNull()?.let { age <= it } != false
            } else {
                (condition.from.isEmpty() || date >= condition.from) && (condition.to.isEmpty() || date <= condition.to)
            }
        } == true
        else -> (FormField.answerText(answer)?.contains(condition.text.trim(), ignoreCase = true) == true) != condition.notContains
    }

    /** Full years from [born] to [today], both "2026-10-25". */
    fun ageOn(born: String, today: String): Int {
        val (by, bm, bd) = born.take(10).split('-').map { it.toInt() }
        val (ty, tm, td) = today.take(10).split('-').map { it.toInt() }
        return ty - by - if (tm < bm || (tm == bm && td < bd)) 1 else 0
    }

    fun today(): String = daysAgo(0)

    /** The date [days] days before today, "2026-09-26". */
    fun daysAgo(days: Int): String = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -days) }.let {
        "%04d-%02d-%02d".format(java.util.Locale.ROOT, it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH))
    }
}

/**
 * What an export takes out: the members (by filter, then any left out by hand), the columns, and
 * the form it takes. Kept per organisation on the phone as the last choices and as named quick
 * exports.
 */
data class ExportChoice(
    /** Null: the members as the list shows them now. */
    val filter: MemberFilter? = null,
    /** Column ids: [NAME], [ACTIVE] and field ids; empty means every column. */
    val columns: List<String> = emptyList(),
    /** Members left out by hand (ids). */
    val leftOut: Set<String> = emptySet(),
    val format: String = XLSX
) {
    companion object {
        const val NAME = "@name"
        const val ACTIVE = "@active"
        const val JOINED = "@joined"
        const val LEFT = "@left"
        const val XLSX = "xlsx"
        const val CSV = "csv"
        const val TEXT = "text"
    }
}

/** The export's table: a first row of column names, then one row per member, as import reads it. */
object ExportTable {
    fun rows(
        fields: List<FormField>,
        columns: List<String>,
        members: List<Pair<Person, Map<String, Any>>>,
        nameColumn: String,
        activeColumn: String,
        joinedColumn: String = "Joined on",
        leftColumn: String = "Left on"
    ): List<List<String>> {
        // The same columns the import reads, so a filled-in copy imports back (the dates as 2019-03-01).
        val all = listOf(ExportChoice.NAME, ExportChoice.ACTIVE, ExportChoice.JOINED, ExportChoice.LEFT) + fields.map { it.id }
        val chosen = if (columns.isEmpty()) all else all.filter { it in columns }
        fun title(id: String) = when (id) {
            ExportChoice.NAME -> nameColumn
            ExportChoice.ACTIVE -> activeColumn
            ExportChoice.JOINED -> joinedColumn
            ExportChoice.LEFT -> leftColumn
            else -> fields.first { it.id == id }.label
        }
        return listOf(chosen.map(::title)) + members.sortedBy { it.first.name.lowercase() }.map { (person, values) ->
            chosen.map { id ->
                when (id) {
                    ExportChoice.NAME -> person.name
                    ExportChoice.ACTIVE -> if (person.current) "yes" else "no"
                    ExportChoice.JOINED -> person.joinedOn
                    ExportChoice.LEFT -> person.leftOn
                    else -> FormField.answerText(values[id]).orEmpty()
                }
            }
        }
    }

    fun csv(rows: List<List<String>>): String =
        // The mark at the start tells Excel the file is UTF-8, so Dhivehi names show correctly.
        "﻿" + rows.joinToString("\r\n") { Table.line(it) } + "\r\n"

    /** For pasting into a message: one member per line, their answers after the name, no column names. */
    fun text(rows: List<List<String>>): String =
        rows.drop(1).joinToString("\n") { row -> row.filter { it.isNotBlank() }.joinToString(" – ") }
}
