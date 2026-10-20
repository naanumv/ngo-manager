package mv.mns.ngo.data

import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput
import java.util.UUID

/** What kind of answer a member form field takes. [id] is what is stored; it never changes. */
enum class FieldType(val id: String, val title: Int) {
    Text("text", R.string.field_type_text),
    Number("number", R.string.field_type_number),
    Date("date", R.string.field_type_date),
    Choice("choice", R.string.field_type_choice),
    YesNo("yesno", R.string.field_type_yesno),
    Phone("phone", R.string.field_type_phone),
    Email("email", R.string.field_type_email);

    companion object {
        fun byId(id: String?): FieldType = entries.firstOrNull { it.id == id } ?: Text
    }
}

/**
 * One field of an organisation's member form. [id] is permanent: values are stored under it, so a
 * field can be renamed or moved without losing anything, and other features can always find it.
 * [inList]: shown in the members list (stored in the list part); otherwise private.
 * [retired]: no longer used; hidden everywhere, but the values already recorded are kept.
 */
data class FormField(
    val id: String,
    val label: String,
    val type: FieldType,
    val required: Boolean = false,
    val inList: Boolean = false,
    val choices: List<String> = emptyList(),
    val retired: Boolean = false
) {
    companion object {
        fun newId(): String = "f" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * An organisation's member form and list settings (organizations/{org}/settings/memberForm).
 * The full name is always asked and is not part of [fields].
 */
data class MemberForm(val fields: List<FormField>, val sortBy: String = SORT_BY_NAME) {

    /** The fields in use, in the order the organisation chose. */
    val inUse: List<FormField> get() = fields.filter { !it.retired }
    val listFields: List<FormField> get() = inUse.filter { it.inList }

    fun field(id: String): FormField? = fields.firstOrNull { it.id == id }

    /** Moves a field one place up (-1) or down (+1) among the fields in use. */
    fun move(id: String, by: Int): MemberForm {
        val order = inUse.map { it.id }.toMutableList()
        val from = order.indexOf(id)
        val to = from + by
        if (from < 0 || to !in order.indices) return this
        order.add(to, order.removeAt(from))
        val byId = fields.associateBy { it.id }
        return copy(fields = order.mapNotNull { byId[it] } + fields.filter { it.retired })
    }

    fun withField(field: FormField): MemberForm =
        if (fields.any { it.id == field.id }) copy(fields = fields.map { if (it.id == field.id) field else it })
        else copy(fields = inUse + field + fields.filter { it.retired })

    companion object {
        const val SORT_BY_NAME = "name"

        /** Until an organisation sets up its own form: the details the first version asked for. */
        val starter = MemberForm(
            listOf(
                FormField("phone", "Phone", FieldType.Phone),
                FormField("email", "Email", FieldType.Email),
                FormField("note", "Note", FieldType.Text)
            )
        )
    }
}

/** Checks one answer against its field. Returns a text resource, or null when fine. */
object FieldInput {
    fun problem(field: FormField, value: Any?): Int? {
        val text = (value as? String)?.trim()
        val empty = value == null || text?.isEmpty() == true
        return when {
            empty && field.required && field.type != FieldType.YesNo -> R.string.error_field_required
            empty -> null
            field.type == FieldType.Email -> SignInInput.emailProblem(text.orEmpty())
            field.type == FieldType.Number && text != null && text.toDoubleOrNull() == null -> R.string.error_field_number
            else -> null
        }
    }

    /** What is stored for an answer: numbers as numbers, empty answers not at all. */
    fun stored(field: FormField, value: Any?): Any? = when {
        value is Boolean -> value
        value !is String || value.isBlank() -> null
        field.type == FieldType.Number -> value.trim().toDoubleOrNull()
        field.type == FieldType.Email -> SignInInput.cleanEmail(value).lowercase()
        else -> value.trim()
    }

    /** Compares two members by one field for sorting; members without an answer come last. */
    fun compare(a: Any?, b: Any?): Int = when {
        a == null && b == null -> 0
        a == null -> 1
        b == null -> -1
        a is Number && b is Number -> a.toDouble().compareTo(b.toDouble())
        else -> a.toString().lowercase().compareTo(b.toString().lowercase())
    }
}
