package mv.mns.ngo.ui.reports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivitySort
import mv.mns.ngo.data.GroupBy
import mv.mns.ngo.data.ReportBuilder
import mv.mns.ngo.data.ReportCategory
import mv.mns.ngo.data.ReportGroup
import mv.mns.ngo.data.SectionChoices
import mv.mns.ngo.data.SortItem
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.TextInput

/*
 * "Choose what goes in" (owner, 2026-11-02): before a section is filled, the report committee chooses,
 * groups and leaves out, as it did by hand; the words are still edited freely afterwards. The choices are
 * kept with the year's report ([SectionChoices]), so filling again after new records keeps them, and
 * several people can work on them at once (each change saves at once; the screen is live).
 *
 * Activities (designed with the owner 2026-10-25): one at a time, "Put under" a category, "Leave out" or
 * a new category, with progress; the app suggests the category from earlier choices and offers to move
 * all similar ones at once; a series is one item.
 */

/** Saves a section's choices one after another (a later choice never overtakes an earlier one), reverting on a problem. */
@Composable
internal fun rememberChoiceSaver(current: SectionChoices, save: suspend (SectionChoices) -> ActionResult): ChoiceSaver {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(current)
    val saver = remember { ChoiceSaver(current) }
    // Changes saved by someone else (or by this phone, coming back from the server) are shown at once.
    LaunchedEffect(current) { if (!saver.saving) saver.shown = current }
    saver.write = { new ->
        saver.shown = new
        saver.problem = null
        scope.launch {
            saver.lock.withLock {
                saver.saving = true
                val result = save(new)
                saver.saving = false
                if (result is ActionResult.Problem) { saver.problem = result.message; saver.shown = latest }
            }
        }
    }
    return saver
}

internal class ChoiceSaver(first: SectionChoices) {
    var shown by mutableStateOf(first)
    var problem by mutableStateOf<Int?>(null)
    var saving = false
    val lock = Mutex()
    var write: (SectionChoices) -> Unit = {}
}

/** Where the person is while choosing the activities. */
private sealed interface Step {
    data object Overview : Step
    /** One item at a time; [item] null when nothing is left; [single]: changing one item from the list. */
    data class Sort(val item: String?, val single: Boolean = false) : Step
    /** Naming a new category ([categoryId] null) or renaming one; [forItem]: put that item under the new one. */
    data class Name(val categoryId: String?, val forItem: String?, val back: Step) : Step
    data object Categories : Step
}

/**
 * The activities of the year sorted into the report's categories. [activities]: the year's activities;
 * [lastYear]: the categories of last year's report, offered to start with.
 */
@Composable
internal fun ChooseActivities(year: String, current: SectionChoices, activities: List<Activity>, lastYear: List<String>,
                              save: suspend (SectionChoices) -> ActionResult, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val items = remember(activities) { ActivitySort.items(activities) }
    var step by remember { mutableStateOf<Step>(Step.Overview) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    /** The item just sorted and where it went, for "Put under Education" and the offer to move similar ones. */
    var last by remember { mutableStateOf<Pair<String, String>?>(null) }
    var movedLike by remember { mutableStateOf<Pair<Int, String>?>(null) }

    fun firstStep(): Step = Step.Sort(ActivitySort.next(items, c, null, skipped)?.key)
    fun put(item: SortItem, to: String, single: Boolean) {
        val new = c.place(listOf(item.key), to)
        saver.write(new)
        if (single) { returnTo = item.key; step = Step.Overview; return }
        last = item.key to to
        movedLike = null
        step = Step.Sort(ActivitySort.next(items, new, item.key, skipped)?.key)
    }

    when (val shown = step) {
        Step.Overview -> {
            BackHandler(onBack = onBack)
            Overview(year, items, c, saver.problem, lastYear, returnTo,
                onSort = { skipped = emptySet(); last = null; step = firstStep() },
                onLastYear = { saver.write(c.copy(categories = c.categories + lastYear.map { ReportCategory(ReportCategory.newId(), it) })) },
                onNew = { step = Step.Name(null, null, Step.Overview) },
                onCategories = { returnTo = "categories"; step = Step.Categories },
                onTogether = { saver.write(c.copy(together = it)) },
                onItem = { key -> returnTo = key; step = Step.Sort(key, single = true) },
                onBack = onBack)
        }
        is Step.Sort -> {
            val item = items.firstOrNull { it.key == shown.item }
            val back = { returnTo = shown.item ?: "sort"; step = Step.Overview }
            BackHandler(onBack = back)
            SortPage(items, c, item, shown.single, saver.problem, skippedLeft = items.count { !c.isSorted(it.key) && it.key in skipped },
                last = last?.let { (key, to) -> items.firstOrNull { it.key == key }?.let { it to to } }, movedLike = movedLike,
                onPut = { to -> if (item != null) put(item, to, shown.single) },
                onNew = { if (item != null) step = Step.Name(null, item.key, shown) },
                onSimilar = { similar, to ->
                    saver.write(c.place(similar.map { it.key }, to))
                    movedLike = similar.size to to
                    last = null
                },
                onSkip = { if (item != null) { skipped = skipped + item.key; last = null; step = Step.Sort(ActivitySort.next(items, c, item.key, skipped + item.key)?.key) } },
                onSkippedAgain = { skipped = emptySet(); step = firstStep() },
                onBack = back)
        }
        is Step.Name -> {
            val existing = shown.categoryId?.let { id -> c.categories.firstOrNull { it.id == id } }
            BackHandler { step = shown.back }
            CategoryNamePage(existing, onSave = { name ->
                // A name already used is that category, not a second one with the same name.
                val same = c.categories.firstOrNull { it.name.trim().equals(name, ignoreCase = true) && it.id != existing?.id }
                val cat = same ?: ReportCategory(existing?.id ?: ReportCategory.newId(), name)
                var new = if (same != null) c else c.withCategory(cat)
                val item = shown.forItem?.let { key -> items.firstOrNull { it.key == key } }
                if (item != null) {
                    new = new.place(listOf(item.key), cat.id)
                    saver.write(new)
                    val back = shown.back
                    if (back is Step.Sort && back.single) { returnTo = item.key; step = Step.Overview }
                    else { last = item.key to cat.id; movedLike = null; step = Step.Sort(ActivitySort.next(items, new, item.key, skipped)?.key) }
                } else {
                    saver.write(new)
                    returnTo = cat.id
                    step = shown.back
                }
            }, onCancel = { step = shown.back })
        }
        Step.Categories -> {
            BackHandler { step = Step.Overview }
            CategoriesPage(items, c, saver.problem, returnTo,
                onRename = { id -> returnTo = id; step = Step.Name(id, null, Step.Categories) },
                onMove = { id, by -> returnTo = id; saver.write(c.moveCategory(id, by)) },
                onRemove = { id -> returnTo = null; saver.write(c.withoutCategory(id)) },
                onBack = { returnTo = "categories"; step = Step.Overview })
        }
    }
}

@Composable
private fun ChoiceHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** An item's short name: the series, else its title, else its kind; with its first date. */
@Composable
private fun itemTitle(item: SortItem): String {
    val name = item.first.series.trim().ifBlank { item.first.title.trim() }.ifBlank { mv.mns.ngo.ui.activities.kindName(item.first.kind) }
    return stringResource(R.string.choose_item_title, name, Dates.shown(item.firstDate))
}

/** The sentence the report would say about an item (the same draft the report uses). */
@Composable
private fun itemDraft(item: SortItem): String = mv.mns.ngo.ui.activities.draftFor(ReportGroup(item.key, item.activities, GroupBy.None, item.key))

/** The categories, the items under each, those left out and those still to sort; tools at the top. */
@Composable
private fun Overview(year: String, items: List<SortItem>, c: SectionChoices, problem: Int?, lastYear: List<String>, returnTo: String?,
                     onSort: () -> Unit, onLastYear: () -> Unit, onNew: () -> Unit, onCategories: () -> Unit, onTogether: (Boolean) -> Unit,
                     onItem: (String) -> Unit, onBack: () -> Unit) {
    val sorted = items.count { c.isSorted(it.key) }
    val change = stringResource(R.string.access_change)
    val rows = buildList {
        add(problem?.let { ClassicRow.Line("status", stringResource(it), error = true, live = true) }
            ?: ClassicRow.Line("status", stringResource(R.string.choose_sorted_of, sorted, items.size), live = true))
        add(ClassicRow.Line("intro", stringResource(R.string.choose_activities_intro, year)))
        if (items.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.choose_activities_none, year)))
        else if (sorted < items.size) add(ClassicRow.Action("sort", pluralStringResource(R.plurals.choose_sort_next, items.size - sorted, items.size - sorted),
            ClassicRow.FILLED, onClick = onSort))
        else add(ClassicRow.Line("all", stringResource(R.string.choose_all_sorted)))
        if (c.categories.isEmpty() && lastYear.isNotEmpty())
            add(ClassicRow.Action("last-year", stringResource(R.string.choose_last_year, lastYear.joinToString(", ")), onClick = onLastYear))
        add(ClassicRow.Action("new", stringResource(R.string.choose_new_category), onClick = onNew))
        if (c.categories.isNotEmpty()) add(ClassicRow.Action("categories", stringResource(R.string.choose_categories), onClick = onCategories))
        add(ClassicRow.Toggle("together", stringResource(R.string.choose_together), stringResource(R.string.choose_together_help), c.together, onChange = onTogether))
        c.categories.forEach { cat ->
            val under = items.filter { c.categoryOf(it.key)?.id == cat.id }
            add(ClassicRow.Heading(cat.id, pluralStringResource(R.plurals.choose_under, under.size, cat.name, under.size)))
            if (under.isEmpty()) add(ClassicRow.Line("empty-${cat.id}", stringResource(R.string.choose_nothing_under)))
            under.forEach { add(ClassicRow.Item(it.key, itemTitle(it), itemDraft(it), change) { onItem(it.key) }) }
        }
        val out = items.filter { c.isLeftOut(it.key) }
        if (out.isNotEmpty()) {
            add(ClassicRow.Heading("h-out", pluralStringResource(R.plurals.choose_left_out_count, out.size, out.size)))
            out.forEach { add(ClassicRow.Item(it.key, itemTitle(it), itemDraft(it), change) { onItem(it.key) }) }
        }
        val open = items.filter { !c.isSorted(it.key) }
        if (open.isNotEmpty() && sorted > 0) {
            add(ClassicRow.Heading("h-open", pluralStringResource(R.plurals.choose_not_sorted_count, open.size, open.size)))
            open.forEach { add(ClassicRow.Item(it.key, itemTitle(it), itemDraft(it), stringResource(R.string.choose_sort_this)) { onItem(it.key) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_section), onClick = onBack))
    }
    ClassicPage(top = { ChoiceHeading(stringResource(R.string.choose_heading)) }, rows = rows, focusId = returnTo)
}

/**
 * One item at a time: what it was (the report's own sentence about it), the suggested category as one
 * button, "Put under" with every category, Leave out and New category, and Skip for now. After each, a
 * line says where it went, and the similar ones still to sort can follow it in one step.
 */
@Composable
private fun SortPage(items: List<SortItem>, c: SectionChoices, item: SortItem?, single: Boolean, problem: Int?, skippedLeft: Int,
                     last: Pair<SortItem, String>?, movedLike: Pair<Int, String>?, onPut: (String) -> Unit, onNew: () -> Unit,
                     onSimilar: (List<SortItem>, String) -> Unit, onSkip: () -> Unit, onSkippedAgain: () -> Unit, onBack: () -> Unit) {
    val sorted = items.count { c.isSorted(it.key) }
    fun nameOf(to: String) = c.categories.firstOrNull { it.id == to }?.name
    val leaveOut = stringResource(R.string.choose_leave_out)
    val rows = buildList {
        add(problem?.let { ClassicRow.Line("status", stringResource(it), error = true, live = true) }
            ?: ClassicRow.Line("status", stringResource(R.string.choose_sorted_of, sorted, items.size), live = true))
        if (last != null) {
            val (done, to) = last
            add(ClassicRow.Line("last", if (to == SectionChoices.LEFT_OUT) stringResource(R.string.choose_was_left_out, itemTitle(done))
                else stringResource(R.string.choose_was_put, itemTitle(done), nameOf(to).orEmpty()), live = true))
            val like = ActivitySort.similar(done, items, c)
            if (like.isNotEmpty()) {
                add(ClassicRow.Line("like", stringResource(R.string.choose_like_it, like.map { itemTitle(it) }.joinToString("; "))))
                add(ClassicRow.Action("similar", if (to == SectionChoices.LEFT_OUT) pluralStringResource(R.plurals.choose_leave_out_like, like.size, like.size)
                    else pluralStringResource(R.plurals.choose_put_like, like.size, like.size, nameOf(to).orEmpty())) { onSimilar(like, to) })
            }
        }
        movedLike?.let { (n, to) ->
            add(ClassicRow.Line("moved", if (to == SectionChoices.LEFT_OUT) pluralStringResource(R.plurals.choose_moved_out, n, n)
                else pluralStringResource(R.plurals.choose_moved, n, n, nameOf(to).orEmpty()), live = true))
        }
        if (item == null) {
            add(ClassicRow.Heading("h-done", stringResource(if (skippedLeft > 0) R.string.choose_only_skipped else R.string.choose_all_sorted_heading)))
            if (skippedLeft > 0) add(ClassicRow.Action("skipped", pluralStringResource(R.plurals.choose_skipped_again, skippedLeft, skippedLeft),
                ClassicRow.FILLED, onClick = onSkippedAgain))
            else add(ClassicRow.Line("all", stringResource(R.string.choose_all_sorted)))
        } else {
            add(ClassicRow.Heading("h-${item.key}", itemTitle(item)))
            add(ClassicRow.Line("d-${item.key}", itemDraft(item)))
            item.activities.map { it.notes.trim() }.filter { it.isNotEmpty() }.joinToString(" ").take(300).takeIf { it.isNotEmpty() }?.let {
                add(ClassicRow.Line("n-${item.key}", stringResource(R.string.choose_notes, it)))
            }
            c.categoryOf(item.key)?.let { add(ClassicRow.Line("now-${item.key}", stringResource(R.string.choose_now_under, it.name))) }
            if (c.isLeftOut(item.key)) add(ClassicRow.Line("now-${item.key}", stringResource(R.string.choose_now_left_out)))
            val suggested = ActivitySort.suggestion(item, items, c)?.takeIf { it.id != c.placed[item.key] }
            suggested?.let { s -> add(ClassicRow.Action("suggested", stringResource(R.string.choose_put_under, s.name), ClassicRow.FILLED) { onPut(s.id) }) }
            add(ClassicRow.Choice("put", stringResource(R.string.choose_put_under_label),
                c.categories.map { it.id to it.name } + (SectionChoices.LEFT_OUT to leaveOut) + (NEW to stringResource(R.string.choose_new_category)),
                c.placed[item.key]) { to -> if (to == NEW) onNew() else onPut(to) })
            if (!c.isLeftOut(item.key)) add(ClassicRow.Action("out", leaveOut) { onPut(SectionChoices.LEFT_OUT) })
            if (!single) add(ClassicRow.Action("skip", stringResource(R.string.choose_skip), onClick = onSkip))
        }
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_list), onClick = onBack))
    }
    ClassicPage(top = { ChoiceHeading(stringResource(R.string.choose_sort_heading)) }, rows = rows, focusId = item?.let { "h-${it.key}" } ?: "h-done")
}

/** The value in "Put under" that opens a new category instead of choosing one. */
private const val NEW = "+"

/** Naming a new category, or renaming one. */
@Composable
private fun CategoryNamePage(existing: ReportCategory?, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    Page(top = { ChoiceHeading(stringResource(if (existing == null) R.string.choose_new_category else R.string.choose_rename_heading)) }) {
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(name, { name = it }, stringResource(R.string.choose_category_name), help = stringResource(R.string.choose_category_name_help),
                    onDone = { if (name.isNotBlank()) onSave(name.trim()) })
            }
        }
        Button(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.reports_save))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** The categories in the report's order: rename, move up or down, remove (asked first). */
@Composable
private fun CategoriesPage(items: List<SortItem>, c: SectionChoices, problem: Int?, returnTo: String?,
                           onRename: (String) -> Unit, onMove: (String, Int) -> Unit, onRemove: (String) -> Unit, onBack: () -> Unit) {
    var removing by remember { mutableStateOf<String?>(null) }
    val rename = stringResource(R.string.choose_rename)
    val rows = buildList {
        problem?.let { add(ClassicRow.Line("status", stringResource(it), error = true, live = true)) }
        add(ClassicRow.Line("intro", stringResource(R.string.choose_categories_intro)))
        c.categories.forEachIndexed { i, cat ->
            val n = items.count { c.categoryOf(it.key)?.id == cat.id }
            add(ClassicRow.Item(cat.id, "${i + 1}. ${cat.name}", pluralStringResource(R.plurals.choose_activities_count, n, n), rename) { onRename(cat.id) })
            if (i > 0) add(ClassicRow.Action("up-${cat.id}", stringResource(R.string.reports_move_up, cat.name)) { onMove(cat.id, -1) })
            if (i < c.categories.lastIndex) add(ClassicRow.Action("down-${cat.id}", stringResource(R.string.reports_move_down, cat.name)) { onMove(cat.id, 1) })
            if (removing == cat.id) {
                add(ClassicRow.Line("sure-${cat.id}", pluralStringResource(R.plurals.choose_remove_sure, n, cat.name, n), error = true, live = true))
                add(ClassicRow.Action("yes-${cat.id}", stringResource(R.string.choose_remove_yes, cat.name), ClassicRow.DANGER) { removing = null; onRemove(cat.id) })
                add(ClassicRow.Action("keep-${cat.id}", stringResource(R.string.choose_remove_keep)) { removing = null })
            } else add(ClassicRow.Action("remove-${cat.id}", stringResource(R.string.choose_remove, cat.name)) { removing = cat.id })
        }
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_list), onClick = onBack))
    }
    ClassicPage(top = { ChoiceHeading(stringResource(R.string.choose_categories)) }, rows = rows, focusId = removing?.let { "sure-$it" } ?: returnTo)
}

/**
 * The words for an activities section from its choices: each category in order as a small heading, then
 * its activities as report sentences (similar ones together, or each on its own; a series is always one).
 * Null when nothing has been sorted yet (the whole year is then filled as before).
 */
@Composable
internal fun sortedActivityLines(activities: List<Activity>, c: SectionChoices): List<String>? {
    if (c.categories.isEmpty()) return null
    val items = ActivitySort.items(activities)
    return c.categories.flatMap { cat ->
        val under = items.filter { c.categoryOf(it.key)?.id == cat.id }.flatMap { it.activities }
        if (under.isEmpty()) emptyList()
        else {
            val parts = if (c.together) ReportBuilder.groups(under)
                else ActivitySort.items(under).map { ReportGroup(it.key, it.activities, GroupBy.None, it.key) }
            listOf(cat.name.trim() + ":") + parts.map { "• " + mv.mns.ngo.ui.activities.draftFor(it) } + ""
        }
    }
}

/** How many of [activities] are still to sort for [c]: said on the section page. */
internal fun unsortedCount(activities: List<Activity>, c: SectionChoices): Int = ActivitySort.items(activities).count { !c.isSorted(it.key) }

// ---- Meetings, members, finance and plans: tick what goes in, choose how it is grouped -------------

/** A page of things to tick in or out of the report, and choices of how it is grouped; each change saves at once. */
@Composable
private fun TickPage(heading: String, saver: ChoiceSaver, intro: String, rows: List<ClassicRow>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    ClassicPage(top = { ChoiceHeading(heading) }, rows = buildList {
        saver.problem?.let { add(ClassicRow.Line("status", stringResource(it), error = true, live = true)) }
        add(ClassicRow.Line("intro", intro))
        addAll(rows)
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_section), onClick = onBack))
    })
}

/** Each committee's meetings of the year, each to tick, and under a ticked meeting its decisions, each to tick. */
@Composable
internal fun ChooseMeetings(current: SectionChoices, meetings: List<Pair<mv.mns.ngo.data.Group, List<ReportMeeting>>>,
                            save: suspend (SectionChoices) -> ActionResult, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val rows = buildList {
        if (meetings.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.choose_meetings_none)))
        meetings.forEach { (group, list) ->
            add(ClassicRow.Heading("g-${group.id}", pluralStringResource(R.plurals.reports_fill_group_meetings, list.size, group.name, list.size).trimEnd('.', ':')))
            list.forEach { m ->
                add(ClassicRow.Toggle(m.key, stringResource(R.string.choose_meeting_on, Dates.shown(m.date)),
                    pluralStringResource(R.plurals.choose_decisions_count, m.decisions.size, m.decisions.size), m.key !in c.leftOut) { saver.write(c.toggled(m.key, it)) })
                if (m.key !in c.leftOut) m.decisions.forEach { (key, text) ->
                    add(ClassicRow.Toggle(key, text, null, key !in c.leftOut) { saver.write(c.toggled(key, it)) })
                }
            }
        }
    }
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_meetings_intro), rows, onBack)
}

/** Who joined and who left, each to tick (a record entered by mistake, a test member), with where joining comes from. */
@Composable
internal fun ChooseMembers(year: String, current: SectionChoices, changes: mv.mns.ngo.data.MemberChanges,
                           save: suspend (SectionChoices) -> ActionResult, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    fun named(m: mv.mns.ngo.data.ReportMember) = if (m.number.isEmpty()) m.name else "${m.number}, ${m.name}"
    val rows = buildList {
        add(ClassicRow.Line("from", if (changes.joinedQuestion.isNotEmpty()) stringResource(R.string.choose_members_from_question, changes.joinedQuestion)
            else stringResource(R.string.choose_members_from_history)))
        add(ClassicRow.Heading("h-joined", pluralStringResource(R.plurals.choose_joined_in, changes.joined.size, year, changes.joined.size)))
        changes.joined.forEach { m -> add(ClassicRow.Toggle("j:" + m.id, named(m), null, "j:" + m.id !in c.leftOut) { saver.write(c.toggled("j:" + m.id, it)) }) }
        add(ClassicRow.Heading("h-left", pluralStringResource(R.plurals.choose_left_in, changes.left.size, year, changes.left.size)))
        changes.left.forEach { m -> add(ClassicRow.Toggle("l:" + m.id, named(m), null, "l:" + m.id !in c.leftOut) { saver.write(c.toggled("l:" + m.id, it)) }) }
    }
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_members_intro), rows, onBack)
}

/**
 * Finance: for each kind of money received, each giver on its own line (sponsors) or one line with how
 * many gave (a sale's many small gifts); and how the money spent is grouped.
 */
@Composable
internal fun ChooseFinance(current: SectionChoices, income: List<Pair<String, Int>>, save: suspend (SectionChoices) -> ActionResult, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val each = stringResource(R.string.choose_each_giver)
    val one = stringResource(R.string.choose_one_line)
    val rows = buildList {
        add(ClassicRow.Heading("h-in", stringResource(R.string.reports_fill_money_in)))
        if (income.isEmpty()) add(ClassicRow.Line("none-in", stringResource(R.string.choose_nothing_received)))
        income.forEach { (kind, givers) ->
            add(ClassicRow.Choice("in-$kind", pluralStringResource(R.plurals.choose_kind_givers, givers, mv.mns.ngo.ui.finance.kindName(kind), givers),
                listOf("each" to each, "one" to one), if (kind in c.oneLine) "one" else "each") { v ->
                saver.write(c.copy(oneLine = if (v == "one") c.oneLine + kind else c.oneLine - kind))
            })
        }
        add(ClassicRow.Heading("h-out", stringResource(R.string.reports_fill_money_out)))
        add(ClassicRow.Choice("spend-by", stringResource(R.string.choose_spending_by), listOf(
            SectionChoices.BY_BUDGET to stringResource(R.string.choose_by_budget),
            SectionChoices.BY_PROGRAMME to stringResource(R.string.choose_by_programme),
            SectionChoices.BY_KIND to stringResource(R.string.choose_by_kind)), c.groupBy.ifEmpty { SectionChoices.BY_BUDGET }) { saver.write(c.copy(groupBy = it)) })
    }
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_finance_intro), rows, onBack)
}

/** Next year's plans: grouped by programme, or one list. */
@Composable
internal fun ChoosePlans(current: SectionChoices, save: suspend (SectionChoices) -> ActionResult, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val rows = listOf(ClassicRow.Choice("plans-by", stringResource(R.string.choose_plans_by), listOf(
        SectionChoices.BY_PROGRAMME to stringResource(R.string.choose_by_programme),
        SectionChoices.BY_NONE to stringResource(R.string.choose_one_list)), c.groupBy.ifEmpty { SectionChoices.BY_PROGRAMME }) { saver.write(c.copy(groupBy = it)) })
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_plans_intro), rows, onBack)
}
