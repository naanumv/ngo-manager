package mv.mns.ngo.ui.members

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.Languages
import mv.mns.ngo.data.ChoiceText
import mv.mns.ngo.data.ChoiceWords
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ChoiceButton
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.Countries
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput

/**
 * Setting up the members register: the form's fields and their order, and how the members list is
 * sorted. Each change is saved at once and said aloud. [focusField] is the field just changed or
 * moved, so focus stays with it.
 */
@Composable
fun MembersSetupScreen(
    form: MemberForm,
    busy: Boolean,
    notice: Notice?,
    focusField: String?,
    onField: (FormField?) -> Unit,
    onMove: (FormField, Int) -> Unit,
    onSortBy: (String) -> Unit,
    onBack: () -> Unit,
    onImportOn: (Boolean) -> Unit = {},
    onApproval: (Boolean) -> Unit = {},
    /** Website forms and other sources whose answers arrive as new members waiting for approval. */
    connections: List<mv.mns.ngo.data.Connection> = emptyList(),
    canConnect: Boolean = false,
    onConnection: (mv.mns.ngo.data.Connection?) -> Unit = {},
    onMatch: (mv.mns.ngo.data.Connection) -> Unit = {},
    onNameCheck: (Boolean) -> Unit = {},
    onReasons: (List<String>) -> Unit = {},
    /** Starts categories: a new choice question with these categories, used as the category. */
    onCreateCategories: (List<String>) -> Unit = {},
    /** Which choice question says the category (null: no categories). */
    onCategoryField: (String?) -> Unit = {},
    /** The order of the answers on each row of the members list (field ids). */
    onListOrder: (List<String>) -> Unit = {},
    /** The question the annual report takes each member's number from (null: none). */
    onNumberField: (String?) -> Unit = {},
    /** Opens the member card's design (owner, 2026-12-20). */
    onCardDesign: (() -> Unit)? = null,
    /** Members' photos (owner, 2026-12-18): on or off, whether a new one needs approval, and the organisation's rules. */
    onPhotos: (Boolean) -> Unit = {},
    onPhotoApproval: (Boolean) -> Unit = {},
    onPhotoRules: (String) -> Unit = {}
) {
    var reasons by rememberSaveable(form.leaveReasons) { mutableStateOf(form.leaveReasons.joinToString("\n")) }
    var newCategories by rememberSaveable { mutableStateOf("") }
    var photoRules by rememberSaveable(form.photoRules) { mutableStateOf(form.photoRules) }
    Page {
        Heading(stringResource(R.string.setup_heading))
        Text(
            stringResource(R.string.setup_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, modifier = Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }

        SectionTitle(stringResource(R.string.setup_form_heading))
        Text(
            stringResource(R.string.setup_name_always),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        // The full name is fixed (every feature finds a member by it); only how repeats are handled is the organisation's choice.
        Section {
            CheckRow(stringResource(R.string.setup_name_check_title), stringResource(R.string.setup_name_check_description),
                form.nameCheck, !busy, onChange = onNameCheck)
        }
        FieldRows(form, busy, focusField, onField, onMove)
        Button(onClick = { onField(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.setup_add_field))
        }

        // Member categories (General member, Volunteer member...): an ordinary choice question that
        // the organisation names as its category, so nothing about categories is fixed in the code.
        SectionTitle(stringResource(R.string.categories_heading))
        val categories = form.categories
        val choiceFields = form.inUse.filter { it.type == FieldType.Choice }
        if (categories == null) {
            Text(stringResource(R.string.categories_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            TextInput(newCategories, { newCategories = it }, stringResource(R.string.categories_names), kind = InputKind.Lines,
                help = stringResource(R.string.categories_names_help), enabled = !busy)
            Button(
                onClick = { onCreateCategories(newCategories.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()); newCategories = "" },
                enabled = !busy && newCategories.lines().count { it.isNotBlank() } >= 2,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.categories_create)) }
        } else {
            Text(stringResource(R.string.categories_now, categories.label, (categories.choices + categories.choiceGroups.values.flatten()).distinct().joinToString(", ")),
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            OutlinedButton(onClick = { onField(categories) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.categories_change))
            }
        }
        if (choiceFields.isNotEmpty()) {
            Section {
                DropDownChoice(
                    label = stringResource(R.string.categories_question),
                    options = listOf("" to stringResource(R.string.categories_none)) + choiceFields.map { it.id to it.label },
                    selected = categories?.id.orEmpty(),
                    enabled = !busy
                ) { onCategoryField(it.ifEmpty { null }) }
            }
        }

        // The member card: what it shows, decided by the organisation (owner, 2026-12-20).
        if (onCardDesign != null) OutlinedButton(onClick = onCardDesign, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.member_card_design_open))
        }

        // For the annual report: which of the organisation's own questions holds the member number.
        SectionTitle(stringResource(R.string.setup_report_heading))
        Text(stringResource(R.string.setup_report_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            DropDownChoice(
                label = stringResource(R.string.setup_report_number),
                options = listOf("" to stringResource(R.string.setup_report_none)) +
                    form.inUse.filter { it.type in MemberForm.NUMBER_TYPES }.map { it.id to it.label },
                selected = form.memberNumber?.id.orEmpty(),
                enabled = !busy
            ) { onNumberField(it.ifEmpty { null }) }
        }

        SectionTitle(stringResource(R.string.setup_list_heading))
        Text(
            if (form.listFields.isEmpty()) stringResource(R.string.setup_list_only_names)
            else stringResource(R.string.setup_list_shows, form.listFields.joinToString(", ") { it.label }),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        val listFields = form.listFields
        if (listFields.size > 1) {
            // The order of the answers on each row, apart from the order of the questions on the form.
            SectionTitle(stringResource(R.string.setup_list_order))
            Section {
                listFields.forEachIndexed { index, field -> key(field.id) {
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(field.label, style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
                    MoveButtons(field.label, canUp = index > 0, canDown = index < listFields.lastIndex, enabled = !busy) { by ->
                        onListOrder(listFields.map { it.id }.toMutableList().apply { add(index + by, removeAt(index)) })
                    }
                } }
            }
        }
        Section {
            DropDownChoice(
                label = stringResource(R.string.setup_sort_by),
                options = listOf(MemberForm.SORT_BY_NAME to stringResource(R.string.member_name)) +
                    form.listFields.map { it.id to it.label },
                selected = form.sortBy,
                enabled = !busy,
                onSelect = onSortBy
            )
        }
        SectionTitle(stringResource(R.string.setup_reasons_heading))
        Text(
            stringResource(R.string.setup_reasons_ready, MemberForm.READY_REASONS.map { reasonName(it) }.joinToString(", ")),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        TextInput(reasons, { reasons = it }, stringResource(R.string.setup_reasons_own),
            kind = InputKind.Lines, help = stringResource(R.string.setup_reasons_own_help), enabled = !busy)
        OutlinedButton(
            onClick = { onReasons(reasons.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text(stringResource(R.string.setup_reasons_save)) }

        SectionTitle(stringResource(R.string.import_heading))
        Section {
            CheckRow(stringResource(R.string.setup_import_title), stringResource(R.string.setup_import_description),
                form.importOn, !busy, onChange = onImportOn)
        }

        SectionTitle(stringResource(R.string.setup_approval_heading))
        Section {
            CheckRow(stringResource(R.string.setup_approval_title), stringResource(R.string.setup_approval_description),
                form.approval, !busy, onChange = onApproval)
        }

        SectionTitle(stringResource(R.string.setup_photos_heading))
        Section {
            CheckRow(stringResource(R.string.setup_photos_title), stringResource(R.string.setup_photos_description),
                form.photos, !busy, onChange = onPhotos)
            if (form.photos) CheckRow(stringResource(R.string.setup_photo_approval_title), stringResource(R.string.setup_photo_approval_description),
                form.photoApproval, !busy, onChange = onPhotoApproval)
        }
        if (form.photos) {
            TextInput(photoRules, { photoRules = it }, stringResource(R.string.setup_photo_rules),
                kind = InputKind.Lines, help = stringResource(R.string.setup_photo_rules_help), enabled = !busy)
            OutlinedButton(onClick = { onPhotoRules(photoRules.trim()) }, enabled = !busy && photoRules.trim() != form.photoRules,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.setup_photo_rules_save)) }
        }

        // Website forms (owner, 2026-12-02): their answers arrive as new members waiting for approval.
        SectionTitle(stringResource(R.string.connections_heading))
        Text(stringResource(R.string.connections_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        connections.forEach { c ->
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                    Text(connectionStatus(c), style = MaterialTheme.typography.bodyLarge)
                    OutlinedButton(onClick = { onMatch(c) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (c.unmatched.isEmpty()) stringResource(R.string.connection_match_open, c.name)
                            else stringResource(R.string.connection_match_open_count, c.name, c.unmatched.size))
                    }
                    if (canConnect) OutlinedButton(onClick = { onConnection(c) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.connection_change, c.name))
                    }
                }
            }
        }
        if (canConnect) OutlinedButton(onClick = { onConnection(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.connection_add))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_members))
        }
    }
}

/** The form's fields with Move up and Move down; [forMembers] off for other forms (no members list there). */
@Composable
internal fun FieldRows(
    form: MemberForm,
    busy: Boolean,
    focusField: String?,
    onField: (FormField) -> Unit,
    onMove: (FormField, Int) -> Unit,
    forMembers: Boolean = true,
    fixed: List<mv.mns.ngo.data.FixedCondition> = emptyList(),
    /** Only these of the form's questions are listed (People's questions filtered to one group); all when null. */
    only: ((FormField) -> Boolean)? = null,
    /** More to say about each question after its summary ("Asked of: Members, Volunteers. Sensitive."). */
    extra: @Composable (FormField) -> String? = { null }
) {
    val fields = form.inUse.filter { only?.invoke(it) ?: true }
    val returnFocus = remember { FocusRequester() }
    val changeLabel = stringResource(R.string.access_change)
    Section {
        fields.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val about = listOfNotNull(fieldSummary(form, field, forMembers, fixed), extra(field)).joinToString(" ")
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (field.id == focusField) Modifier.focusRequester(returnFocus) else Modifier)
                    .clickable(enabled = !busy, onClickLabel = changeLabel, role = Role.Button) { onField(field) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(field.label, style = MaterialTheme.typography.titleMedium)
                Text(about, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MoveButtons(field.label, canUp = index > 0, canDown = index < fields.lastIndex, enabled = !busy) { by -> onMove(field, by) }
        }
    }
    LaunchedEffect(focusField, fields) {
        if (focusField != null && fields.any { it.id == focusField }) runCatching { returnFocus.requestFocus() }
    }
}

/**
 * Move up and Move down for one item of an ordered list, each saying what it moves ("Move Phone
 * up"). Moving with buttons, not dragging, so it works the same with every screen reader.
 */
@Composable
internal fun MoveButtons(name: String, canUp: Boolean, canDown: Boolean, enabled: Boolean, onMove: (Int) -> Unit) {
    if (!canUp && !canDown) return
    Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        if (canUp) {
            val spoken = stringResource(R.string.setup_move_up_named, name)
            TextButton(onClick = { onMove(-1) }, enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                Text(stringResource(R.string.setup_move_up))
            }
        }
        if (canDown) {
            val spoken = stringResource(R.string.setup_move_down_named, name)
            TextButton(onClick = { onMove(1) }, enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
                Text(stringResource(R.string.setup_move_down))
            }
        }
    }
}

/** "Choice from a list, required, choices depend on Atoll, asked only when Country is Maldives, private" */
@Composable
internal fun fieldSummary(form: MemberForm, field: FormField, forMembers: Boolean, fixed: List<mv.mns.ngo.data.FixedCondition>): String = buildList {
    add(stringResource(field.type.title))
    if (field.required) add(stringResource(R.string.setup_summary_required))
    if (field.unique) add(stringResource(R.string.setup_summary_unique))
    field.choicesFrom?.let { form.field(it) }?.let { add(stringResource(R.string.setup_summary_choices_from, it.label)) }
    field.showWhenField?.let { form.field(it) }?.let { parent ->
        val value = field.showWhenValue.orEmpty()
        val shown = when {
            parent.type == FieldType.Country -> Countries.name(value)
            parent.type == FieldType.YesNo -> stringResource(if (value == "yes") R.string.yes else R.string.no)
            else -> value
        }
        add(stringResource(R.string.setup_summary_condition, parent.label, shown))
    }
    fixed.firstOrNull { it.id == field.showWhenField }?.let { c ->
        add(stringResource(R.string.setup_summary_condition, c.label, c.options.firstOrNull { it.first == field.showWhenValue }?.second.orEmpty()))
    }
    if (forMembers) add(stringResource(if (field.inList) R.string.setup_summary_in_list else R.string.setup_summary_private))
}.joinToString(", ")

/**
 * Adding a field ([existing] null) or changing one. The kind of answer is chosen once: changing it
 * later would make answers already recorded meaningless. A field no longer needed is retired,
 * never deleted, so recorded answers are kept. [form] is the whole form, for the fields this one
 * can depend on.
 */
@Composable
fun FieldEditScreen(
    form: MemberForm,
    existing: FormField?,
    canMoveAnswers: Boolean,
    busy: Boolean,
    notice: Notice?,
    onSave: (FormField) -> Unit,
    onCancel: () -> Unit,
    /**
     * Off for forms other than the members register (activities): no members list to show the
     * field in, and no unique answers there.
     */
    forMembers: Boolean = true,
    /** What "Required" means on this form ("An activity can't be saved..."); the members form has its own words. */
    requiredHelp: Int = R.string.field_required_activity,
    /** Conditions the app answers by itself (money in or out, the kind), offered before the form's questions. */
    fixed: List<mv.mns.ngo.data.FixedCondition> = emptyList(),
    /**
     * People's questions: the groups it can be asked of (id to name), ticked as the person chooses, at least one;
     * null on the other forms. [startGroups]: ticked for a new question (the group the questions were filtered to).
     */
    askGroups: List<Pair<String, String>>? = null,
    startGroups: List<String> = emptyList(),
    /** People's questions: whether the answer can be marked sensitive (kept apart, seen only with the group's permission). */
    offerSensitive: Boolean = false,
    /**
     * Members' own questions: the other groups it can also be asked of (owner, 2026-12-03: "I bring that question
     * there"), each ticked and each required or not on its own; null where not offered. It stays one of members' own.
     */
    alsoGroups: List<Pair<String, String>>? = null
) {
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var askedOf by rememberSaveable { mutableStateOf(existing?.askedOf ?: startGroups) }
    var sensitive by rememberSaveable { mutableStateOf(existing?.sensitive ?: false) }
    var groupsError by remember { mutableStateOf(false) }
    var type by rememberSaveable { mutableStateOf(existing?.type?.id ?: FieldType.Text.id) }
    var choicesFrom by rememberSaveable { mutableStateOf(existing?.choicesFrom.orEmpty()) }
    var choices by rememberSaveable { mutableStateOf(existing?.let { ChoiceText.of(it) }.orEmpty()) }
    var required by rememberSaveable { mutableStateOf(existing?.required ?: false) }
    // People's questions: required per group it is asked of; one saved before this was required for all of them.
    var requiredOf by rememberSaveable { mutableStateOf(existing?.let { f -> f.requiredOf.ifEmpty { if (f.required && alsoGroups == null) f.askedOf else emptyList() } }.orEmpty()) }
    var inList by rememberSaveable { mutableStateOf(existing?.inList ?: false) }
    var retired by rememberSaveable { mutableStateOf(existing?.retired ?: false) }
    var unique by rememberSaveable { mutableStateOf(existing?.unique ?: false) }
    var linkText by rememberSaveable { mutableStateOf(existing?.linkText.orEmpty()) }
    var showAs by rememberSaveable { mutableStateOf(existing?.showAs ?: FormField.SHOW_AUTO) }
    var showWhenField by rememberSaveable { mutableStateOf(existing?.showWhenField.orEmpty()) }
    var showWhenValue by rememberSaveable { mutableStateOf(existing?.showWhenValue.orEmpty()) }
    // The field and its choices in each of the app's languages; a language added to the app appears here by itself.
    val languages = Languages.supported
    val wordsIn = languages.associate { it.tag to rememberSaveable(it.tag) { mutableStateOf(existing?.words?.get(it.tag).orEmpty()) } }
    val choiceWordsIn = languages.associate {
        it.tag to rememberSaveable("c-" + it.tag) { mutableStateOf(existing?.let { f -> ChoiceWords.text(f, it.tag) }.orEmpty()) }
    }
    val choiceWordsFocus = languages.associate { it.tag to remember { InputFocus() } }
    var choiceWordsError by remember { mutableStateOf<Pair<String, ChoiceWords.Read.WrongCount>?>(null) }
    var pickingValue by rememberSaveable { mutableStateOf(false) }
    var backFromPicking by remember { mutableStateOf(false) }
    var labelError by remember { mutableStateOf<Int?>(null) }
    var choicesError by remember { mutableStateOf<Notice?>(null) }
    var conditionError by remember { mutableStateOf<Int?>(null) }
    val labelFocus = remember { InputFocus() }
    val choicesFocus = remember { InputFocus() }
    val valueFocus = remember { FocusRequester() }
    val fieldType = FieldType.byId(type)
    val isChoice = fieldType == FieldType.Choice
    // Several choices (tick boxes): its own list of choices, without depending on another answer or a way of showing.
    val isMulti = fieldType == FieldType.Choices
    val source = form.field(choicesFrom).takeIf { isChoice && choicesFrom.isNotEmpty() }
    val condition = form.field(showWhenField).takeIf { showWhenField.isNotEmpty() }
    val fixedCondition = fixed.firstOrNull { it.id == showWhenField }

    fun save() {
        labelError = if (label.isBlank()) R.string.error_field_label_missing else null
        var groups = emptyMap<String, List<String>>()
        var choiceList = emptyList<String>()
        choicesError = null
        if (isChoice && source != null) {
            when (val parsed = ChoiceText.groups(choices, source.label, source.choices)) {
                is ChoiceText.Parsed.Problem -> choicesError = Notice(parsed.message, args = parsed.args)
                is ChoiceText.Parsed.Groups -> { groups = parsed.groups; choiceList = groups.values.flatten().distinct() }
            }
        } else if (isChoice || isMulti) {
            choiceList = ChoiceText.list(choices)
            if (choiceList.size < 2) choicesError = Notice(R.string.error_field_choices)
        }
        conditionError = if ((condition != null || fixedCondition != null) && showWhenValue.isEmpty()) R.string.error_field_condition_value else null
        groupsError = askGroups != null && askedOf.none { id -> askGroups.any { it.first == id } }
        // Choices in other languages are read only once the choices themselves are right.
        choiceWordsError = null
        val choiceWordsByLanguage = mutableMapOf<String, Map<String, String>>()
        if ((isChoice || isMulti) && choicesError == null) for (language in languages) {
            when (val read = ChoiceWords.read(choiceWordsIn.getValue(language.tag).value, choiceList)) {
                is ChoiceWords.Read.Words -> choiceWordsByLanguage[language.tag] = read.words
                is ChoiceWords.Read.WrongCount -> if (choiceWordsError == null) choiceWordsError = language.tag to read
            }
        }
        when {
            labelError != null -> labelFocus.request()
            choicesError != null -> choicesFocus.request()
            choiceWordsError != null -> choiceWordsError?.first?.let { choiceWordsFocus[it]?.request() }
            conditionError != null -> Unit // said aloud where the answer is chosen
            groupsError -> Unit // said aloud under the groups
            else -> onSave(
                FormField(
                    id = existing?.id ?: FormField.newId(),
                    label = label.trim(),
                    type = fieldType,
                    required = if (askGroups != null) requiredOf.any { it in askedOf } else required,
                    requiredOf = if (askGroups != null || alsoGroups != null) requiredOf.filter { it in askedOf } else emptyList(),
                    // A retired field's answers go back to the private part, out of the list.
                    inList = inList && !retired,
                    choices = choiceList,
                    retired = retired,
                    unique = unique && fieldType in FormField.UNIQUE_TYPES && !(offerSensitive && sensitive),
                    showWhenField = condition?.id ?: fixedCondition?.id,
                    showWhenValue = showWhenValue.takeIf { condition != null || fixedCondition != null },
                    choicesFrom = source?.id,
                    choiceGroups = groups,
                    linkText = if (fieldType == FieldType.Link) linkText.trim() else "",
                    showAs = if (isChoice) showAs else FormField.SHOW_AUTO,
                    words = wordsIn.mapValues { it.value.value.trim() }.filterValues { it.isNotEmpty() },
                    choiceWords = ChoiceWords.byChoice(choiceWordsByLanguage),
                    askedOf = when {
                        askGroups != null -> askedOf.filter { id -> askGroups.any { it.first == id } }
                        alsoGroups != null -> askedOf.filter { id -> alsoGroups.any { it.first == id } }
                        else -> existing?.askedOf.orEmpty()
                    },
                    sensitive = if (offerSensitive) sensitive else existing?.sensitive ?: false
                )
            )
        }
    }

    // The answer that shows this field, chosen from a long list or from all countries.
    if (pickingValue && condition != null) {
        BackHandler { pickingValue = false; backFromPicking = true }
        ChoicePage(
            title = stringResource(R.string.field_condition_value, condition.label),
            options = if (condition.type == FieldType.Country) Countries.all() else condition.choices.map { it to it },
            selected = showWhenValue,
            noneLabel = null,
            onPick = { showWhenValue = it; conditionError = null; pickingValue = false; backFromPicking = true },
            onCancel = { pickingValue = false; backFromPicking = true }
        )
        return
    }

    Page {
        Heading(if (existing == null) stringResource(R.string.setup_add_field) else existing.label)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(label, { label = it; labelError = null }, stringResource(R.string.field_label),
                    error = labelError?.let { stringResource(it) }, help = stringResource(R.string.field_label_help),
                    enabled = !busy, focus = labelFocus)
            }
        }
        Section {
            if (existing == null) {
                DropDownChoice(
                    label = stringResource(R.string.field_type_heading),
                    options = FieldType.entries.map { it.id to stringResource(it.title) },
                    selected = type,
                    enabled = !busy
                ) { type = it }
            } else {
                Text(
                    stringResource(R.string.field_type_fixed, stringResource(existing.type.title)),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
        if (isChoice || isMulti) {
            val sources = if (isChoice) form.possibleChoiceSources(existing?.id) else emptyList()
            if (sources.isNotEmpty()) {
                Section {
                    DropDownChoice(
                        label = stringResource(R.string.field_choices_from),
                        options = listOf("" to stringResource(R.string.field_choices_same)) +
                            sources.map { it.id to stringResource(R.string.field_choices_depend_on, it.label) },
                        selected = choicesFrom,
                        enabled = !busy
                    ) { choicesFrom = it; choicesError = null }
                }
            }
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(
                        choices, { choices = it; choicesError = null }, stringResource(R.string.field_choices),
                        kind = InputKind.Lines,
                        error = choicesError?.spoken(),
                        help = if (source == null) stringResource(R.string.field_choices_help)
                        else stringResource(R.string.field_choices_groups_help, source.label, source.choices.firstOrNull().orEmpty()),
                        enabled = !busy, focus = choicesFocus
                    )
                }
            }
            if (isChoice) Section {
                DropDownChoice(
                    label = stringResource(R.string.field_show_as),
                    options = listOf(
                        FormField.SHOW_AUTO to stringResource(R.string.field_show_auto),
                        FormField.SHOW_DROPDOWN to stringResource(R.string.field_show_dropdown),
                        FormField.SHOW_PAGE to stringResource(R.string.field_show_page)
                    ),
                    selected = showAs,
                    enabled = !busy
                ) { showAs = it }
            }
        }
        if (fieldType == FieldType.Link) {
            Section {
                Column(Modifier.padding(16.dp)) {
                    TextInput(linkText, { linkText = it }, stringResource(R.string.field_link_text),
                        help = stringResource(R.string.field_link_text_help), enabled = !busy)
                }
            }
        }
        SectionTitle(stringResource(R.string.field_languages_heading))
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.field_languages_help), style = MaterialTheme.typography.bodyMedium)
                for (language in languages) {
                    val words = wordsIn.getValue(language.tag)
                    TextInput(words.value, { words.value = it }, stringResource(R.string.field_words_in, language.nativeName), enabled = !busy)
                    if (isChoice || isMulti) {
                        val choiceWords = choiceWordsIn.getValue(language.tag)
                        val wrong = choiceWordsError?.takeIf { it.first == language.tag }?.second
                        TextInput(
                            choiceWords.value, { choiceWords.value = it; choiceWordsError = null },
                            stringResource(R.string.field_choice_words_in, language.nativeName),
                            kind = InputKind.Lines,
                            error = wrong?.let { stringResource(R.string.error_field_choice_words, it.choices, it.lines, language.nativeName) },
                            help = stringResource(R.string.field_choice_words_help),
                            enabled = !busy, focus = choiceWordsFocus.getValue(language.tag)
                        )
                    }
                }
            }
        }
        val conditions = form.possibleConditions(existing?.id)
        if (conditions.isNotEmpty() || fixed.isNotEmpty()) {
            Section {
                DropDownChoice(
                    label = stringResource(R.string.field_condition_heading),
                    options = listOf("" to stringResource(R.string.field_condition_always)) +
                        fixed.map { it.id to stringResource(R.string.field_condition_depends, it.label) } +
                        conditions.map { it.id to stringResource(R.string.field_condition_depends, it.label) },
                    selected = showWhenField,
                    enabled = !busy
                ) { if (it != showWhenField) { showWhenField = it; showWhenValue = ""; conditionError = null } }
                if (fixedCondition != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.field_condition_value, fixedCondition.label), fixedCondition.options,
                        showWhenValue.ifEmpty { null }, !busy, error = conditionError?.let { stringResource(it) }) {
                        showWhenValue = it; conditionError = null
                    }
                }
                if (condition != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val valueLabel = stringResource(R.string.field_condition_value, condition.label)
                    val error = conditionError?.let { stringResource(it) }
                    when {
                        condition.type == FieldType.YesNo -> RadioChoices(valueLabel,
                            listOf("yes" to stringResource(R.string.yes), "no" to stringResource(R.string.no)), showWhenValue, !busy, error) {
                            showWhenValue = it; conditionError = null
                        }
                        condition.type == FieldType.Choice && condition.choices.size <= FormField.SHORT_LIST ->
                            RadioChoices(valueLabel, condition.choices.map { it to it }, showWhenValue, !busy, error) {
                                showWhenValue = it; conditionError = null
                            }
                        else -> ChoiceButton(
                            valueLabel,
                            when {
                                showWhenValue.isEmpty() -> stringResource(R.string.field_not_chosen)
                                condition.type == FieldType.Country -> Countries.name(showWhenValue)
                                else -> showWhenValue
                            },
                            !busy, error, Modifier.focusRequester(valueFocus)
                        ) { pickingValue = true }
                    }
                }
            }
        }
        // Whom it is asked of: each group the organisation has, ticked (owner, 2026-12-01).
        if (askGroups != null) {
            SectionTitle(stringResource(R.string.field_asked_of))
            Section {
                askGroups.forEachIndexed { index, (id, name) ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(name, null, id in askedOf, !busy) { on ->
                        askedOf = if (on) askedOf + id else askedOf - id
                        groupsError = false
                    }
                }
            }
            if (groupsError) StatusText(stringResource(R.string.field_asked_of_missing), isError = true, Modifier.padding(horizontal = 4.dp))
        }
        Section {
            if (offerSensitive) {
                CheckRow(stringResource(R.string.field_sensitive_title), stringResource(R.string.field_sensitive_description),
                    sensitive, !busy) { sensitive = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (askGroups == null) CheckRow(stringResource(R.string.field_required_title),
                stringResource(if (forMembers) R.string.field_required_description else requiredHelp),
                required, !busy) { required = it }
            else {
                // Required for each group it is asked of, on its own (owner, 2026-12-02: one question, a setting per group).
                val asking = askGroups.filter { it.first in askedOf }
                if (asking.isEmpty()) Text(stringResource(R.string.field_required_groups_none), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp))
                asking.forEachIndexed { index, (id, name) ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(stringResource(R.string.field_required_for, name), stringResource(requiredHelp), id in requiredOf, !busy) { on ->
                        requiredOf = if (on) requiredOf + id else requiredOf - id
                    }
                }
            }
            if ((forMembers || askGroups != null) && fieldType in FormField.UNIQUE_TYPES && !(offerSensitive && sensitive)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.field_unique_title),
                    stringResource(if (forMembers) R.string.field_unique_description else R.string.field_unique_people_description),
                    unique, !busy) { unique = it }
            }
            if (forMembers) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(
                    stringResource(R.string.field_in_list_title),
                    stringResource(if (canMoveAnswers) R.string.field_in_list_description else R.string.field_in_list_needs_edit),
                    inList,
                    enabled = !busy && canMoveAnswers
                ) { inList = it }
            }
            if (existing != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.field_retire_title), stringResource(R.string.field_retire_description),
                    retired, !busy) { retired = it }
            }
        }
        // A members' question asked of other groups too: the same question there, required or not in each.
        if (alsoGroups != null && alsoGroups.isNotEmpty()) {
            SectionTitle(stringResource(R.string.field_also_asked_of))
            Text(stringResource(R.string.field_also_asked_of_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            Section {
                alsoGroups.forEachIndexed { index, (id, name) ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CheckRow(name, null, id in askedOf, !busy) { on ->
                        askedOf = if (on) askedOf + id else askedOf - id
                        if (!on) requiredOf = requiredOf - id
                    }
                    if (id in askedOf) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CheckRow(stringResource(R.string.field_required_for, name), stringResource(R.string.field_required_person), id in requiredOf, !busy) { on ->
                            requiredOf = if (on) requiredOf + id else requiredOf - id
                        }
                    }
                }
            }
        }
        Button(onClick = { save() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (existing == null) R.string.access_add_button else R.string.access_save_button))
        }
        when {
            conditionError != null -> StatusText(stringResource(R.string.member_check_answers), isError = true)
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
    // Back from choosing the answer: focus returns to that button.
    LaunchedEffect(backFromPicking) {
        if (backFromPicking) runCatching { valueFocus.requestFocus() }
    }
}
