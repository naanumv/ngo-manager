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
    Email("email", R.string.field_type_email),
    Link("link", R.string.field_type_link),
    Country("country", R.string.field_type_country),
    /**
     * Several choices, ticked (owner, 2026-11-02: who approved in the bank). Stored as the chosen words, so
     * answers already saved keep their words when the choices change later.
     */
    Choices("choices", R.string.field_type_choices),
    /** A time of day ("14:05", as a bank statement shows it), stored as hours and minutes. */
    Time("time", R.string.field_type_time);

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
    val retired: Boolean = false,
    /** No two members may give the same answer (for example an ID card number); the database checks it. */
    val unique: Boolean = false,
    /** Shown only when the field [showWhenField] has the answer [showWhenValue] (for example Country = MV). */
    val showWhenField: String? = null,
    val showWhenValue: String? = null,
    /**
     * Choices that depend on another choice field's answer (for example islands by atoll):
     * [choicesFrom] is that field, and [choiceGroups] gives the choices for each of its answers, in
     * the order the admin entered them. [choices] then holds all of them together.
     */
    val choicesFrom: String? = null,
    val choiceGroups: Map<String, List<String>> = emptyMap(),
    /** For a link: the words people see instead of the address, for example "Open ID card". */
    val linkText: String = "",
    /**
     * How a choice question is answered: [SHOW_AUTO] (round buttons for a few choices, a page with
     * a search box for many), [SHOW_DROPDOWN] or [SHOW_PAGE], as the organisation prefers.
     */
    val showAs: String = SHOW_AUTO,
    /**
     * The question in the app's other languages (language tag -> words), so each person reads it in
     * the language they chose. [label] is the organisation's own words, shown where a language has
     * none. Any language added to the app (Languages.supported) can be given words without a change here.
     */
    val words: Map<String, String> = emptyMap(),
    /**
     * Each choice in other languages: the choice as stored -> (language tag -> words). Answers stay
     * stored once, in the choice's own words, so changing a translation never changes an answer.
     */
    val choiceWords: Map<String, Map<String, String>> = emptyMap(),
    /**
     * Whom a question about people is asked of (People's questions, settings/peopleForm; owner, 2026-12-01): group
     * ids, "@members" for members ([Everyone.MEMBERS]) and each role's id. Empty on the other forms (members' own
     * questions, activities, finance), which say whom they are for by where they are kept.
     */
    val askedOf: List<String> = emptyList(),
    /** The answer is sensitive (health, for example): kept apart, seen only with the group's "See sensitive details". */
    val sensitive: Boolean = false,
    /**
     * People's questions: the groups it must be answered for (owner, 2026-12-02: "ID card required for members, not
     * for others"). Empty: [required] says it for every group it is asked of, as questions saved before this did.
     */
    val requiredOf: List<String> = emptyList()
) {

    /** Whether it must be answered for someone in any of [groups]. */
    fun requiredIn(groups: Collection<String>): Boolean = if (requiredOf.isEmpty()) required else requiredOf.any { it in groups }

    /** The question in [language], or the organisation's own words when it has none in that language. */
    fun labelIn(language: String): String = words[language]?.trim()?.takeIf { it.isNotEmpty() } ?: label

    /** A stored choice in [language], or as stored when it has no words in that language. */
    fun choiceIn(choice: String, language: String): String =
        choiceWords[choice]?.get(language)?.trim()?.takeIf { it.isNotEmpty() } ?: choice

    /** Whether a column heading names this question, in its own words or any language's (imports). */
    fun isNamed(heading: String): Boolean {
        val wanted = heading.trim()
        return (listOf(label) + words.values).any { it.trim().isNotEmpty() && it.trim().equals(wanted, ignoreCase = true) }
    }

    /** Whether [typed] (an import's cell) is the stored [choice], in its own words or any language's. */
    fun isChoice(choice: String, typed: String): Boolean {
        val wanted = typed.trim()
        return (listOf(choice) + choiceWords[choice]?.values.orEmpty()).any { it.trim().isNotEmpty() && it.trim().equals(wanted, ignoreCase = true) }
    }

    /** Only these kinds of answer can be unique; choices and yes/no are shared by many members by nature. */
    val canBeUnique: Boolean get() = type in UNIQUE_TYPES

    /** Whether the given answer must be unique and is worth checking. */
    fun uniqueValue(answer: Any?): String? =
        if (unique) answerText(answer)?.trim()?.lowercase()?.replace(Regex("\\s+"), "")?.takeIf { it.isNotEmpty() } else null

    companion object {
        /** Up to this many choices are shown on the form; longer lists open as a page with a search box. */
        const val SHORT_LIST = 7
        const val SHOW_AUTO = ""
        const val SHOW_DROPDOWN = "dropdown"
        const val SHOW_PAGE = "page"
        val UNIQUE_TYPES = setOf(FieldType.Text, FieldType.Number, FieldType.Phone, FieldType.Email, FieldType.Link)
        fun newId(): String = "f" + UUID.randomUUID().toString().replace("-", "").take(10)

        /** Yes/no answers are compared as "yes" and "no"; everything else as text. */
        fun answerText(answer: Any?): String? = when (answer) {
            null -> null
            is Boolean -> if (answer) "yes" else "no"
            is Number -> answer.toDouble().let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
            is List<*> -> answer.filterIsInstance<String>().joinToString(", ")
            else -> answer.toString()
        }
    }
}

/**
 * An organisation's member form and list settings (organizations/{org}/settings/memberForm).
 * The full name is always asked and is not part of [fields].
 */
data class MemberForm(
    val fields: List<FormField>,
    val sortBy: String = SORT_BY_NAME,
    /** Import members is offered (to people who may change members) only while this is on. */
    val importOn: Boolean = false,
    /**
     * New members need approval (owner, 2026-12-02): someone given "Approve new members" adds them, and anyone
     * else's new member waits as an application ([Application]) until approved. The database rules enforce it.
     */
    val approval: Boolean = false,
    /**
     * Whether a member with a name already in the register needs confirming (and is left out of an
     * import). Off for organisations where different members may share a name.
     */
    val nameCheck: Boolean = true,
    /** Members may have a photo (owner, 2026-12-18); on unless the organisation turns it off. */
    val photos: Boolean = true,
    /** A member's own new photo waits for approval, like other changes; the organisation may turn that off. */
    val photoApproval: Boolean = true,
    /** The organisation's own rules for photos ("Face clearly seen, no sunglasses"), shown before choosing one. */
    val photoRules: String = "",
    /** Reasons for leaving the organisation added to the ready-made ones ([READY_REASONS]). */
    val leaveReasons: List<String> = emptyList(),
    /**
     * The choice question that says each member's category (General member, Volunteer member...),
     * if the organisation uses categories. An ordinary question, so it is asked, shown in the list,
     * filtered, imported and exported like any other; this says which one other features (rights
     * at meetings, giving access by category) use.
     */
    val categoryField: String? = null,
    /**
     * The question holding each member's number (owner, 2026-11-02), chosen once: the annual report shows it next
     * to each name, so namesakes are told apart. When someone joined and left are built in ([Person.joinedOn]).
     */
    val numberField: String? = null,
    /**
     * The order of the answers each row of the members list shows (field ids), chosen apart from
     * the order of the questions on the form; questions not in it follow in the form's order.
     */
    val listOrder: List<String> = emptyList(),
    /** How the member card looks (owner, 2026-12-20: each organisation decides what its card shows). */
    val card: MemberCardDesign = MemberCardDesign()
) {
    /** The category question, while it is a choice question in use. */
    val categories: FormField? get() = categoryField?.let { field(it) }?.takeIf { !it.retired && it.type == FieldType.Choice }

    /** The member-number question, while it is a text or number question in use. */
    val memberNumber: FormField? get() = numberField?.let { field(it) }?.takeIf { !it.retired && it.type in NUMBER_TYPES }

    /** Every reason a member can leave for: the ready-made ones first, then the organisation's own. */
    val allLeaveReasons: List<String> get() = READY_REASONS + leaveReasons


    /** The fields in use, in the order the organisation chose. */
    val inUse: List<FormField> get() = fields.filter { !it.retired }
    /** The answers the members list shows, in the order chosen for the list ([listOrder]). */
    val listFields: List<FormField> get() {
        val shown = inUse.filter { it.inList }
        val ordered = listOrder.mapNotNull { id -> shown.firstOrNull { it.id == id } }
        return ordered + shown.filter { it !in ordered }
    }

    fun field(id: String): FormField? = fields.firstOrNull { it.id == id }

    /**
     * Whether [field] is asked, given the answers so far. A condition on a field no longer in use
     * is ignored, so a field never disappears because another one was retired.
     */
    fun shows(field: FormField, answers: Map<String, Any?>): Boolean {
        val fixed = field.showWhenField?.takeIf { FixedCondition.isFixed(it) }
        if (fixed != null && !FixedCondition.matches(answers[fixed] ?: FixedCondition.DEFAULTS[fixed], field.showWhenValue)) return false
        val condition = field.showWhenField?.let { inUseField(it) }
        if (condition != null && (!shows(condition, answers) || FormField.answerText(answers[condition.id]) != field.showWhenValue)) return false
        // Choices that depend on another answer appear once that answer is given and has choices.
        val source = field.choicesFrom?.let { inUseField(it) } ?: return true
        return shows(source, answers) && options(field, answers).isNotEmpty()
    }

    /** The choices [field] offers, given the answers so far. */
    fun options(field: FormField, answers: Map<String, Any?>): List<String> {
        val source = field.choicesFrom?.let { inUseField(it) } ?: return field.choices
        return field.choiceGroups[FormField.answerText(answers[source.id])].orEmpty()
    }

    private fun inUseField(id: String): FormField? = inUse.firstOrNull { it.id == id }

    /** Whether [field] depends, directly or through others, on the field [id]. */
    private fun dependsOn(field: FormField, id: String, seen: Set<String> = emptySet()): Boolean {
        if (field.id in seen) return false
        return listOfNotNull(field.showWhenField, field.choicesFrom).any { parent ->
            parent == id || field(parent)?.let { dependsOn(it, id, seen + field.id) } == true
        }
    }

    /**
     * Fields that [forField] can be shown depending on: answers with a fixed set of values. Fields
     * that themselves depend on [forField] are left out, so no two fields wait for each other.
     */
    fun possibleConditions(forField: String?): List<FormField> =
        inUse.filter { it.id != forField && it.type in setOf(FieldType.Choice, FieldType.YesNo, FieldType.Country) &&
            (forField == null || !dependsOn(it, forField)) }

    /** Choice fields whose answer can decide the choices of [forField]. */
    fun possibleChoiceSources(forField: String?): List<FormField> =
        possibleConditions(forField).filter { it.type == FieldType.Choice }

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

    /**
     * Adds or replaces a field. A choice whose spelling was corrected is corrected too where other
     * fields depend on it, so "Show only when" and dependent choices keep working.
     */
    fun withField(field: FormField): MemberForm {
        val renamed = ChoiceRename.between(field(field.id), field).filter { it.whenField == null }.associate { it.from to it.to }
        fun follow(other: FormField): FormField = if (renamed.isEmpty()) other else other.copy(
            showWhenValue = if (other.showWhenField == field.id) other.showWhenValue?.let { renamed[it] ?: it } else other.showWhenValue,
            choiceGroups = if (other.choicesFrom == field.id) other.choiceGroups.mapKeys { renamed[it.key] ?: it.key } else other.choiceGroups
        )
        return if (fields.any { it.id == field.id }) copy(fields = fields.map { if (it.id == field.id) field else follow(it) })
        else copy(fields = inUse + field + fields.filter { it.retired })
    }

    companion object {
        const val SORT_BY_NAME = "name"
        /** Kinds of question that can hold a member number. */
        val NUMBER_TYPES = setOf(FieldType.Text, FieldType.Number)

        /** Ready-made reasons for leaving, named in the person's language by the app. */
        val READY_REASONS = listOf("@resigned", "@removed", "@suspended", "@died")

        /** What changed between two versions of the form, for the activity history (see HistoryEntry.details). */
        fun changes(before: MemberForm, after: MemberForm): List<String> = buildList {
            for (field in after.fields) {
                val old = before.field(field.id)
                when {
                    old == null -> add("+" + field.label)
                    field.retired && !old.retired -> add("-" + field.label)
                    field != old -> add(field.label)
                }
            }
            val kept = after.inUse.map { it.id }.filter { id -> before.inUse.any { it.id == id } }
            if (kept != before.inUse.map { it.id }.filter { id -> kept.contains(id) }) add("@order")
            if (before.sortBy != after.sortBy) add("@sort")
            if (before.importOn != after.importOn) add(if (after.importOn) "@import:on" else "@import:off")
            if (before.approval != after.approval) add(if (after.approval) "@approval:on" else "@approval:off")
            if (before.nameCheck != after.nameCheck) add(if (after.nameCheck) "@name:on" else "@name:off")
            if (before.photos != after.photos) add(if (after.photos) "@photos:on" else "@photos:off")
            if (before.photoApproval != after.photoApproval) add(if (after.photoApproval) "@photoapproval:on" else "@photoapproval:off")
            if (before.photoRules != after.photoRules) add("@photorules")
            if (before.leaveReasons != after.leaveReasons) add("@reasons")
            if (before.categoryField != after.categoryField) add("@category")
            if (before.numberField != after.numberField) add("@reportfields")
            if (before.card != after.card) add("@card")
            if (before.listFields.map { it.id } != after.listFields.map { it.id } &&
                before.listFields.map { it.id }.toSet() == after.listFields.map { it.id }.toSet()) add("@listorder")
        }

        /** The answers that differ between two versions of a member, by field name; "@name" for the full name. */
        fun answerChanges(form: MemberForm, beforeName: String?, name: String, before: Map<String, Any>, after: Map<String, Any>): List<String> =
            buildList {
                if (beforeName != null && beforeName != name) add("@name")
                form.inUse.filter { FormField.answerText(before[it.id]) != FormField.answerText(after[it.id]) }.forEach { add(it.label) }
            }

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

/**
 * A choice whose spelling was corrected: when exactly one choice is replaced by exactly one new
 * choice (in the same group, for dependent choices), members' answers are corrected with it.
 * Anything else changes no answers: a removed choice stays on the members who chose it.
 */
data class ChoiceRename(val fieldId: String, val from: String, val to: String, val whenField: String? = null, val whenValue: String? = null) {
    companion object {
        fun between(before: FormField?, after: FormField): List<ChoiceRename> {
            if (before == null || after.type != FieldType.Choice || before.choicesFrom != after.choicesFrom) return emptyList()
            fun one(old: List<String>, new: List<String>, whenValue: String?): ChoiceRename? {
                val removed = old - new.toSet()
                val added = new - old.toSet()
                return if (removed.size == 1 && added.size == 1)
                    ChoiceRename(after.id, removed.single(), added.single(), after.choicesFrom, whenValue) else null
            }
            return if (after.choicesFrom == null) listOfNotNull(one(before.choices, after.choices, null))
            else after.choiceGroups.mapNotNull { (group, new) -> before.choiceGroups[group]?.let { one(it, new, group) } }
        }
    }
}

/**
 * Choices as the admin types or pastes them. A simple list: one choice per line (commas also
 * separate). Choices that depend on another field: one line per answer of that field, then a
 * colon, then its choices separated by commas, for example "Seenu: Hithadhoo, Maradhoo".
 */
object ChoiceText {
    sealed interface Parsed {
        data class Groups(val groups: Map<String, List<String>>) : Parsed
        data class Problem(val message: Int, val args: List<String> = emptyList()) : Parsed
    }

    fun list(text: String): List<String> = text.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** The field's choices as text, ready to change. */
    fun of(field: FormField): String =
        if (field.choicesFrom == null) field.choices.joinToString("\n")
        else field.choiceGroups.entries.joinToString("\n") { (group, choices) -> "$group: ${choices.joinToString(", ")}" }

    /** Reads dependent choices. Each group must be one of [sourceChoices], written in any case. */
    fun groups(text: String, sourceLabel: String, sourceChoices: List<String>): Parsed {
        val groups = LinkedHashMap<String, List<String>>()
        for (line in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val colon = line.indexOf(':')
            if (colon < 0) return Parsed.Problem(R.string.error_choices_colon, listOf(line))
            val typed = line.substring(0, colon).trim()
            val group = sourceChoices.firstOrNull { it.equals(typed, ignoreCase = true) }
                ?: return Parsed.Problem(R.string.error_choices_unknown_group, listOf(typed, sourceLabel))
            val choices = line.substring(colon + 1).split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (choices.isEmpty()) return Parsed.Problem(R.string.error_choices_group_empty, listOf(group))
            groups[group] = (groups[group].orEmpty() + choices).distinct()
        }
        return if (groups.isEmpty()) Parsed.Problem(R.string.error_choices_groups_missing, listOf(sourceLabel)) else Parsed.Groups(groups)
    }
}

/** Checks one answer against its field. Returns a text resource, or null when fine. */
object FieldInput {
    private val LINK = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
    private val TIME = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

    fun problem(field: FormField, value: Any?): Int? {
        val text = (value as? String)?.trim()
        val empty = value == null || text?.isEmpty() == true || (value as? List<*>)?.isEmpty() == true
        return when {
            empty && field.required && field.type != FieldType.YesNo -> R.string.error_field_required
            empty -> null
            field.type == FieldType.Email -> SignInInput.emailProblem(text.orEmpty())
            field.type == FieldType.Number && text != null && text.toDoubleOrNull() == null -> R.string.error_field_number
            field.type == FieldType.Link && text != null && !LINK.matches(text) -> R.string.error_field_link
            field.type == FieldType.Time && text != null && !TIME.matches(text) -> R.string.error_field_time
            else -> null
        }
    }

    /** What is stored for an answer: numbers as numbers, empty answers not at all. */
    fun stored(field: FormField, value: Any?): Any? = when {
        value is Boolean -> value
        // Several choices: the chosen words, in the order of the field's choices (an ArrayList, as the database and saved state want).
        value is List<*> -> value.filterIsInstance<String>().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .sortedBy { field.choices.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }.takeIf { it.isNotEmpty() }?.let { ArrayList(it) }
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

/**
 * How form fields are kept in the database, the same for every form (members, activities...), so
 * each form gets every kind of answer, condition and dependent choice the field builder offers.
 */
/**
 * A question's choices in another language, typed as one line per choice in the same order as the
 * choices (the way the choices themselves are typed). A blank line leaves that choice in its own words.
 */
object ChoiceWords {
    sealed interface Read {
        /** Choice -> its words in the language; choices left blank are not in it. */
        data class Words(val words: Map<String, String>) : Read
        /** The lines don't match the choices one for one, so none are taken (a missed line would shift them all). */
        data class WrongCount(val lines: Int, val choices: Int) : Read
    }

    fun read(text: String, choices: List<String>): Read {
        val lines = text.split('\n').map { it.trim() }.toMutableList()
        // An empty line left at the end (Enter after the last line) is not a choice of its own.
        while (lines.size > choices.size && lines.lastOrNull()?.isEmpty() == true) lines.removeAt(lines.lastIndex)
        if (lines.all { it.isEmpty() }) return Read.Words(emptyMap())
        if (lines.size != choices.size) return Read.WrongCount(lines.size, choices.size)
        return Read.Words(choices.zip(lines).filter { it.second.isNotEmpty() }.toMap())
    }

    /** What [field] already has in [language], one line per choice, ready to change; empty when it has none. */
    fun text(field: FormField, language: String): String {
        val lines = field.choices.map { field.choiceWords[it]?.get(language).orEmpty() }
        return if (lines.all { it.isBlank() }) "" else lines.joinToString("\n")
    }

    /** Words per language (language -> choice -> words) turned into the field's shape (choice -> language -> words). */
    fun byChoice(byLanguage: Map<String, Map<String, String>>): Map<String, Map<String, String>> =
        byLanguage.flatMap { (language, words) -> words.map { (choice, w) -> Triple(choice, language, w) } }
            .groupBy({ it.first }, { it.second to it.third }).mapValues { it.value.toMap() }
}

object FormFields {
    fun toStored(fields: List<FormField>): List<Map<String, Any?>> = fields.map { field ->
        mapOf(
            "id" to field.id, "label" to field.label, "type" to field.type.id,
            "required" to field.required, "inList" to field.inList,
            "choices" to field.choices, "retired" to field.retired,
            "unique" to field.unique,
            "showWhenField" to field.showWhenField, "showWhenValue" to field.showWhenValue,
            "choicesFrom" to field.choicesFrom,
            "linkText" to field.linkText,
            "showAs" to field.showAs,
            // A list, not a map, so the groups keep the order the admin entered.
            "choiceGroups" to field.choiceGroups.map { (group, choices) -> mapOf("group" to group, "choices" to choices) },
            // Language tags are safe map keys; choices are not (they may hold dots), so choices go in a list.
            "words" to field.words.filterValues { it.isNotBlank() },
            "choiceWords" to field.choiceWords.mapValues { it.value.filterValues { w -> w.isNotBlank() } }.filterValues { it.isNotEmpty() }
                .map { (choice, words) -> mapOf("choice" to choice, "words" to words) },
            "askedOf" to field.askedOf,
            "sensitive" to field.sensitive,
            "requiredOf" to field.requiredOf
        )
    }

    fun fromStored(stored: Any?): List<FormField> = (stored as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>().map {
        FormField(
            id = it["id"] as? String ?: FormField.newId(),
            label = it["label"] as? String ?: "",
            type = FieldType.byId(it["type"] as? String),
            required = it["required"] == true,
            inList = it["inList"] == true,
            choices = (it["choices"] as? List<*>).orEmpty().filterIsInstance<String>(),
            retired = it["retired"] == true,
            unique = it["unique"] == true,
            showWhenField = it["showWhenField"] as? String,
            showWhenValue = it["showWhenValue"] as? String,
            choicesFrom = it["choicesFrom"] as? String,
            linkText = it["linkText"] as? String ?: "",
            showAs = it["showAs"] as? String ?: FormField.SHOW_AUTO,
            choiceGroups = (it["choiceGroups"] as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
                .mapNotNull { g -> (g["group"] as? String)?.let { name -> name to (g["choices"] as? List<*>).orEmpty().filterIsInstance<String>() } }
                .toMap(LinkedHashMap()),
            words = wordsOf(it["words"]),
            choiceWords = (it["choiceWords"] as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
                .mapNotNull { c -> (c["choice"] as? String)?.let { choice -> choice to wordsOf(c["words"]) } }
                .filter { (_, words) -> words.isNotEmpty() }.toMap(),
            askedOf = (it["askedOf"] as? List<*>).orEmpty().filterIsInstance<String>(),
            sensitive = it["sensitive"] == true,
            requiredOf = (it["requiredOf"] as? List<*>).orEmpty().filterIsInstance<String>()
        )
    }

    private fun wordsOf(stored: Any?): Map<String, String> = (stored as? Map<*, *>).orEmpty()
        .mapNotNull { (k, v) -> if (k is String && v is String && v.isNotBlank()) k to v else null }.toMap()
}

/**
 * A condition the app answers by itself instead of a question on the form: on a money entry,
 * whether it is money in or money out, and its kinds (owner, build 114: a question asked only on
 * money out, or only for travel). Its id starts with "@", which question ids never do, and the
 * answer is put in with the form's answers ("@type" -> "out", "@kind" -> the kinds of its parts).
 */
data class FixedCondition(val id: String, val label: String, val options: List<Pair<String, String>>) {
    companion object {
        fun isFixed(id: String) = id.startsWith("@")

        /**
         * Whether someone paid or paying is a person or a shop, company or office (owner, 2026-12-06: "a person: ID card;
         * a company: registration number"), asked when Finance adds them; a question asked of Paid or paying can be
         * shown for one or the other. Everyone kept in People is a person, so that is the answer when none is given.
         */
        const val PAYEE_KIND = "@payeeKind"
        const val PERSON = "person"
        const val COMPANY = "company"
        val DEFAULTS: Map<String, String> = mapOf(PAYEE_KIND to PERSON)

        /** An answer of several values (the kinds of an entry's parts) matches when one of them is [wanted]. */
        fun matches(answer: Any?, wanted: String?): Boolean = when (answer) {
            is Collection<*> -> answer.any { it == wanted }
            else -> FormField.answerText(answer) == wanted
        }
    }
}

/**
 * What the member card shows besides the organisation, the member's name, number, since when and whether they are a
 * member now (owner, 2026-12-20: "why can't the one who sets up members design it"): a [title] ("Membership card"; ""
 * the app's), the answers of chosen questions ([fields], in the form's order; none at first, since the card is shared
 * as a picture), the member's [photo], until when it is valid ([validUntil]: "" not said, [END_OF_YEAR], or a date
 * "2027-06-30"), a line on it ([back]: "If found, please return to…") and where the organisation's band is ([layout]:
 * "" across the top, [SIDE] down the side).
 */
data class MemberCardDesign(val title: String = "", val fields: List<String> = emptyList(), val photo: Boolean = false,
                            val validUntil: String = "", val back: String = "", val layout: String = "") {
    fun stored(): Map<String, Any> = mapOf("title" to title.trim().take(60), "fields" to fields.take(MOST_FIELDS), "photo" to photo,
        "validUntil" to validUntil, "back" to back.trim().take(200), "layout" to layout)

    /** The day it is valid until, "2026-12-31", from [today]; null when not said. */
    fun validOn(today: String): String? = when {
        validUntil.isEmpty() -> null
        validUntil == END_OF_YEAR -> today.take(4) + "-12-31"
        else -> validUntil
    }

    companion object {
        const val END_OF_YEAR = "@year"
        /** The band down the side of the card. */
        const val SIDE = "side"
        /** At most this many answers on a card; the card makes its words smaller and uses two columns to fit them. */
        const val MOST_FIELDS = 8

        fun read(value: Any?): MemberCardDesign {
            val m = value as? Map<*, *> ?: return MemberCardDesign()
            return MemberCardDesign(m["title"] as? String ?: "", (m["fields"] as? List<*>).orEmpty().filterIsInstance<String>().take(MOST_FIELDS),
                m["photo"] == true, m["validUntil"] as? String ?: "", m["back"] as? String ?: "",
                (m["layout"] as? String)?.takeIf { it == SIDE } ?: "")
        }
    }
}
