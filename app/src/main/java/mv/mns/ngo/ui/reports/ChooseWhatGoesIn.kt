package mv.mns.ngo.ui.reports

import mv.mns.ngo.ui.forWords
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import mv.mns.ngo.data.SortingList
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
 * all similar ones at once; a series is one item. Added 2026-11-03 (agreed with the owner; aim: an organisation
 * prepares its whole report in one day): tick several and put them under a category in one step; per category,
 * similar ones as one sentence or each on its own; under each category the report's sentences as they will read,
 * each editable, kept with the choices by its group (sorting more later changes only the sentences it touches,
 * and an edited one whose activities changed says so); categories merged.
 */

/**
 * Saves one change to a section's choices: [base], the choices as this phone had them, and the changed ones; only
 * what changed is put on what is saved now, so several people can sort at once (see [SectionChoices.merge]).
 */
internal typealias ChoiceSave = suspend (base: SectionChoices, changed: SectionChoices) -> ActionResult

/** "Ali is choosing what goes in this section.": who else works on the section now, said at the top of its pages. */
internal val LocalOthersAtWork = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Saves a section's choices one after another (a later choice never overtakes an earlier one), reverting on a problem. */
@Composable
internal fun rememberChoiceSaver(current: SectionChoices, save: ChoiceSave): ChoiceSaver {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(current)
    val saver = remember { ChoiceSaver(current) }
    // Changes saved by someone else (or by this phone, coming back from the server) are shown at once.
    LaunchedEffect(current) { if (!saver.saving) saver.shown = current }
    saver.write = { new ->
        val base = saver.shown
        saver.shown = new
        saver.problem = null
        scope.launch {
            saver.lock.withLock {
                saver.saving = true
                val result = save(base, new)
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
    /** Naming a new category ([categoryId] null) or renaming one; [forItems]: put those items under the new one. */
    data class Name(val categoryId: String?, val forItems: List<String>, val back: Step) : Step
    data object Categories : Step
    /** Ticking several items, then putting them under one category in one step. */
    data object Tick : Step
    /** A sorting list written as a document, brought in and placed in one step ([SortingList]). */
    data object FromList : Step
    /** Editing one sentence of the report ([key]: its category and group). */
    data class Words(val key: String, val categoryId: String) : Step
    /**
     * Joining items under a category into one point ([point]: its name when changing one; [suggested]: the items and
     * name a suggestion offered), or taking a point apart.
     */
    data class Join(val categoryId: String, val point: String?, val suggested: Pair<String, List<String>>? = null) : Step
}

/**
 * The activities of the year sorted into the report's categories. [activities]: the year's activities;
 * [lastYear]: the categories of last year's report, offered to start with.
 */
@Composable
internal fun ChooseActivities(year: String, current: SectionChoices, activities: List<Activity>, lastYear: List<String>,
                              save: ChoiceSave, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val items = remember(activities) { ActivitySort.items(activities) }
    var step by remember { mutableStateOf<Step>(Step.Overview) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    /** The item just sorted and where it went, for "Put under Education" and the offer to move similar ones. */
    var last by remember { mutableStateOf<Pair<String, String>?>(null) }
    var movedLike by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    /** After putting the ticked ones somewhere: how many and where, said on the page. */
    var tickedMoved by remember { mutableStateOf<Pair<Int, String>?>(null) }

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
                onNew = { step = Step.Name(null, emptyList(), Step.Overview) },
                onCategories = { returnTo = "categories"; step = Step.Categories },
                onTogether = { saver.write(c.copy(together = it)) },
                onCategoryTogether = { id, on -> returnTo = "t-$id"; saver.write(c.copy(categoryTogether = c.categoryTogether + (id to on))) },
                onTick = { returnTo = "tick"; tickedMoved = null; step = Step.Tick },
                onList = { returnTo = "list"; step = Step.FromList },
                onAreas = { returnTo = "areas"; saver.write(ActivitySort.placedByArea(items, c)) },
                onWords = { key, catId -> returnTo = key; step = Step.Words(key, catId) },
                onItem = { key -> returnTo = key; step = Step.Sort(key, single = true) },
                onJoin = { catId, point, suggested -> returnTo = "join-$catId"; step = Step.Join(catId, point, suggested) },
                onFullList = { saver.write(c.copy(fullList = it)) },
                onCounts = { saver.write(c.copy(counts = it)) },
                onBack = onBack)
        }
        is Step.Join -> {
            val cat = c.categories.firstOrNull { it.id == shown.categoryId }
            val back = { step = Step.Overview }
            BackHandler(onBack = back)
            if (cat == null) LaunchedEffect(Unit) { back() }
            else JoinPage(cat.name, items.filter { c.categoryOf(it.key)?.id == cat.id }, c, shown.point, shown.suggested,
                onJoin = { name, keys -> returnTo = "point-${name.trim().lowercase()}"; saver.write(c.joinedAsPoint(name, keys)); back() },
                onApart = { name -> saver.write(c.pointApart(name)); back() },
                onBack = back)
        }
        is Step.Sort -> {
            val item = items.firstOrNull { it.key == shown.item }
            val back = { returnTo = shown.item ?: "sort"; step = Step.Overview }
            BackHandler(onBack = back)
            SortPage(items, c, item, shown.single, saver.problem, skippedLeft = items.count { !c.isSorted(it.key) && it.key in skipped },
                last = last?.let { (key, to) -> items.firstOrNull { it.key == key }?.let { it to to } }, movedLike = movedLike,
                onPut = { to -> if (item != null) put(item, to, shown.single) },
                onNew = { if (item != null) step = Step.Name(null, listOf(item.key), shown) },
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
                val forItems = shown.forItems.filter { key -> items.any { it.key == key } }
                val item = forItems.singleOrNull()?.let { key -> items.firstOrNull { it.key == key } }
                if (shown.back == Step.Tick && forItems.isNotEmpty()) {
                    // The ticked ones, under the new category in one step.
                    saver.write(new.place(forItems, cat.id))
                    tickedMoved = forItems.size to cat.id
                    ticked = emptySet()
                    step = Step.Tick
                } else if (item != null) {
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
        Step.FromList -> {
            val back = { step = Step.Overview }
            BackHandler(onBack = back)
            SortingListPage(year, activities, saver.problem, onPlace = { read -> saver.write(SortingList.applied(read, c)); back() }, onBack = back)
        }
        Step.Categories -> {
            BackHandler { step = Step.Overview }
            CategoriesPage(items, c, saver.problem, returnTo,
                onRename = { id -> returnTo = id; step = Step.Name(id, emptyList(), Step.Categories) },
                onMove = { id, by -> returnTo = id; saver.write(c.moveCategory(id, by)) },
                onMerge = { from, into -> returnTo = into; saver.write(c.merged(from, into)) },
                onRemove = { id -> returnTo = null; saver.write(c.withoutCategory(id)) },
                onBack = { returnTo = "categories"; step = Step.Overview })
        }
        Step.Tick -> {
            val back = { returnTo = "tick"; step = Step.Overview }
            BackHandler(onBack = back)
            TickItemsPage(items, c, saver.problem, ticked, tickedMoved,
                onTick = { key, on -> tickedMoved = null; ticked = if (on) ticked + key else ticked - key },
                onPut = { to ->
                    if (to == NEW) step = Step.Name(null, ticked.toList(), Step.Tick)
                    else { saver.write(c.place(ticked, to)); tickedMoved = ticked.size to to; ticked = emptySet() }
                },
                onBack = back)
        }
        is Step.Words -> {
            val cat = c.categories.firstOrNull { it.id == shown.categoryId }
            val sentence = cat?.let { categorySentences(items, c, it) }?.firstOrNull { it.key == shown.key }
            val back = { returnTo = shown.key; step = Step.Overview }
            BackHandler(onBack = back)
            // Gone meanwhile (its activities moved elsewhere): back to the list.
            if (cat == null || sentence == null) LaunchedEffect(Unit) { back() }
            else SentencePage(cat.name, sentence, saver.problem,
                onSave = { words -> saver.write(c.edited(sentence.key, words, sentence.draft)); back() },
                onKeep = { saver.write(c.keptAgainst(sentence.key, sentence.draft)); back() },
                onTakeNew = { saver.write(c.edited(sentence.key, sentence.draft, sentence.draft)); back() },
                onBack = back)
        }
    }
}

/** One sentence of the report under a category: what the app writes ([draft]), the words used ([words]), edited ones told apart. */
internal data class Sentence(val key: String, val draft: String, val words: String, val edited: Boolean, val changed: Boolean)

/**
 * The sentences category [cat] reads as in the report: similar ones together or each on its own (the category's
 * choice), each with the committee's own words when edited. The same for the preview and for filling the section.
 */
@Composable
internal fun categorySentences(items: List<SortItem>, c: SectionChoices, cat: ReportCategory): List<Sentence> =
    // The report's sentences: in its own language (owner, 2026-12-28), in the preview here as in the section.
    inReportLanguage { categorySentencesHere(items, c, cat) }

@Composable
private fun categorySentencesHere(items: List<SortItem>, c: SectionChoices, cat: ReportCategory): List<Sentence> {
    val underItems = items.filter { c.categoryOf(it.key)?.id == cat.id }
    if (underItems.isEmpty()) return emptyList()
    // Points the committee joined are one sentence each, whatever their kinds; the rest as the category says.
    val points = underItems.filter { c.pointOf(it.key) != null }.groupBy { c.pointOf(it.key)!!.trim().lowercase() }.map { (key, joined) ->
        ReportGroup("p:$key", joined.flatMap { it.activities }.sortedBy { it.date }, GroupBy.None, key, point = c.pointOf(joined.first().key)!!.trim())
    }
    val rest = underItems.filter { c.pointOf(it.key) == null }.flatMap { it.activities }
    val others = if (rest.isEmpty()) emptyList() else if (c.togetherIn(cat.id)) ReportBuilder.groups(rest)
        else ActivitySort.items(rest).map { ReportGroup(it.key, it.activities, GroupBy.None, it.key) }
    return (points + others).sortedBy { it.dates.first() }.map { g ->
        val key = SectionChoices.sentenceKey(cat.id, g.key)
        val people = if (c.counts) mv.mns.ngo.ui.activities.peopleWords(g.activities) else null
        val draft = listOfNotNull(mv.mns.ngo.ui.activities.draftFor(g), people).joinToString(" ")
        Sentence(key, draft, c.words(key, draft), key in c.sentences, c.changedSince(key, draft))
    }
}

@Composable
private fun ChoiceHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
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
                     onCategoryTogether: (String, Boolean) -> Unit, onTick: () -> Unit, onList: () -> Unit, onAreas: () -> Unit, onWords: (String, String) -> Unit,
                     onItem: (String) -> Unit, onJoin: (String, String?, Pair<String, List<String>>?) -> Unit,
                     onFullList: (String) -> Unit, onCounts: (Boolean) -> Unit, onBack: () -> Unit) {
    val editWords = stringResource(R.string.choose_edit_words)
    val editedWord = stringResource(R.string.choose_sentence_edited)
    val changedWord = stringResource(R.string.choose_sentence_changed)
    val sentences = c.categories.associate { it.id to categorySentences(items, c, it) }
    val sorted = items.count { c.isSorted(it.key) }
    val change = stringResource(R.string.access_change)
    val others = LocalOthersAtWork.current
    val rows = buildList {
        // Someone else sorting this section too: both are kept (each change is joined to the latest), said here.
        others?.let { add(ClassicRow.Line("others", it, live = true)) }
        add(problem?.let { ClassicRow.Line("status", stringResource(it), error = true, live = true) }
            ?: ClassicRow.Line("status", stringResource(R.string.choose_sorted_of, sorted, items.size), live = true))
        add(ClassicRow.Line("intro", stringResource(R.string.choose_activities_intro, year)))
        if (items.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.choose_activities_none, year), tone = ClassicRow.EMPTY))
        else if (sorted < items.size) add(ClassicRow.Action("sort", pluralStringResource(R.plurals.choose_sort_next, items.size - sorted, items.size - sorted),
            ClassicRow.FILLED, onClick = onSort))
        else add(ClassicRow.Line("all", stringResource(R.string.choose_all_sorted)))
        // Report areas said while recording (when Set up activities asks them): placed in one step, then reviewed here.
        val withArea = ActivitySort.withArea(items, c)
        if (withArea.isNotEmpty()) add(ClassicRow.Action("areas", pluralStringResource(R.plurals.choose_by_area, withArea.size, withArea.size),
            ClassicRow.FILLED, onClick = onAreas))
        if (items.isNotEmpty()) add(ClassicRow.Action("tick", stringResource(R.string.choose_tick_several), onClick = onTick))
        // A whole year sorted at once from a list written as a document (owner, 2026-12-28).
        if (items.isNotEmpty()) add(ClassicRow.Action("list", stringResource(R.string.choose_sorting_list), onClick = onList))
        // Joining is said where it is decided, not only in a checkbox's help (owner's test of 124).
        add(ClassicRow.Line("joining", stringResource(R.string.choose_joining_explained)))
        if (c.categories.isEmpty() && lastYear.isNotEmpty())
            add(ClassicRow.Action("last-year", stringResource(R.string.choose_last_year, lastYear.joinToString(", ")), onClick = onLastYear))
        add(ClassicRow.Action("new", stringResource(R.string.choose_new_category), onClick = onNew))
        if (c.categories.isNotEmpty()) add(ClassicRow.Action("categories", stringResource(R.string.choose_categories), onClick = onCategories))
        add(ClassicRow.Toggle("together", stringResource(R.string.choose_together), stringResource(R.string.choose_together_help), c.together, onChange = onTogether))
        // How the report says who took part, and whether the full list closes the section: each organisation's choice.
        add(ClassicRow.Toggle("counts", stringResource(R.string.choose_counts), stringResource(R.string.choose_counts_help), c.counts, onChange = onCounts))
        add(ClassicRow.Choice("full-list", stringResource(R.string.choose_full_list), listOf(
            "" to stringResource(R.string.choose_full_list_none),
            SectionChoices.LIST_BY_MONTH to stringResource(R.string.choose_full_list_month),
            SectionChoices.LIST_BY_CATEGORY to stringResource(R.string.choose_full_list_category)), c.fullList, onFullList))
        c.categories.forEach { cat ->
            val under = items.filter { c.categoryOf(it.key)?.id == cat.id }
            add(ClassicRow.Heading(cat.id, pluralStringResource(R.plurals.choose_under, under.size, cat.name, under.size)))
            if (under.isEmpty()) add(ClassicRow.Line("empty-${cat.id}", stringResource(R.string.choose_nothing_under)))
            else {
                // Per category: main programmes told one by one, routine ones summed up (owner, 2026-11-03).
                add(ClassicRow.Toggle("t-${cat.id}", stringResource(R.string.choose_together_in, cat.name), null, c.togetherIn(cat.id)) { onCategoryTogether(cat.id, it) })
                // As it will read in the report, live while sorting; each sentence can be edited.
                add(ClassicRow.Line("reads-${cat.id}", stringResource(R.string.choose_it_reads)))
                sentences[cat.id].orEmpty().forEach { s ->
                    add(ClassicRow.Item(s.key, s.words, when { s.changed -> changedWord; s.edited -> editedWord; else -> null }, editWords) { onWords(s.key, cat.id) })
                }
                // Points joined here, each to change or take apart; possible ones offered; joining others by hand.
                under.mapNotNull { c.pointOf(it.key) }.distinctBy { it.trim().lowercase() }.forEach { point ->
                    val n = under.count { c.pointOf(it.key)?.trim().equals(point.trim(), ignoreCase = true) }
                    add(ClassicRow.Item("point-${point.trim().lowercase()}", pluralStringResource(R.plurals.choose_point, n, point.trim(), n), null, change) {
                        onJoin(cat.id, point, null) })
                }
                ActivitySort.pointSuggestions(under, c).forEach { suggestion ->
                    add(ClassicRow.Action("maybe-${cat.id}-${suggestion.first}", pluralStringResource(R.plurals.choose_point_maybe,
                        suggestion.second.size, suggestion.first, suggestion.second.size)) { onJoin(cat.id, null, suggestion) })
                }
                if (under.size >= 2) add(ClassicRow.Action("join-${cat.id}", stringResource(R.string.choose_join)) { onJoin(cat.id, null, null) })
                add(ClassicRow.Line("items-${cat.id}", pluralStringResource(R.plurals.choose_items_under, under.size, under.size)))
                under.forEach { add(ClassicRow.Item(it.key, itemTitle(it), null, change) { onItem(it.key) }) }
            }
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
    val others = LocalOthersAtWork.current
    val rows = buildList {
        // Someone else sorting this section too: both are kept (each change is joined to the latest), said here.
        others?.let { add(ClassicRow.Line("others", it, live = true)) }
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
                           onRename: (String) -> Unit, onMove: (String, Int) -> Unit, onMerge: (String, String) -> Unit,
                           onRemove: (String) -> Unit, onBack: () -> Unit) {
    var removing by remember { mutableStateOf<String?>(null) }
    // One row per category, its own controls on its own page (reviewer, 2026-12-29: repeated move and manage buttons
    // under every category took the whole screen); a category renamed or moved comes back to its row.
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var backTo by rememberSaveable { mutableStateOf<String?>(null) }
    val rename = stringResource(R.string.choose_rename)
    val i = c.categories.indexOfFirst { it.id == open }
    if (i >= 0) {
        val cat = c.categories[i]
        val n = items.count { c.categoryOf(it.key)?.id == cat.id }
        val close = { backTo = cat.id; open = null; removing = null }
        androidx.activity.compose.BackHandler(onBack = close)
        val rows = buildList {
            problem?.let { add(ClassicRow.Line("status", stringResource(it), error = true, live = true)) }
            add(ClassicRow.Line("count", stringResource(R.string.choose_category_place, i + 1, c.categories.size) + " " +
                pluralStringResource(R.plurals.choose_activities_count, n, n)))
            add(ClassicRow.Action("rename", rename, ClassicRow.FILLED) { onRename(cat.id) })
            if (i > 0) add(ClassicRow.Action("up", stringResource(R.string.reports_move_up, cat.name)) { onMove(cat.id, -1) })
            if (i < c.categories.lastIndex) add(ClassicRow.Action("down", stringResource(R.string.reports_move_down, cat.name)) { onMove(cat.id, 1) })
            // Two names for one area: everything under this one goes under the other, and this one is taken away.
            val others = c.categories.filter { it.id != cat.id }
            if (others.isNotEmpty()) add(ClassicRow.Choice("merge", stringResource(R.string.choose_merge_into, cat.name),
                listOf("" to stringResource(R.string.field_not_chosen)) + others.map { it.id to it.name }, "") { into ->
                    if (into.isNotEmpty()) { open = null; backTo = into; onMerge(cat.id, into) } })
            add(ClassicRow.Divider("d-remove"))
            if (removing == cat.id) {
                add(ClassicRow.Line("sure", pluralStringResource(R.plurals.choose_remove_sure, n, cat.name, n), error = true, live = true))
                add(ClassicRow.Action("yes", stringResource(R.string.choose_remove_yes, cat.name), ClassicRow.DANGER) { removing = null; open = null; onRemove(cat.id) })
                add(ClassicRow.Action("keep", stringResource(R.string.choose_remove_keep)) { removing = null })
            } else add(ClassicRow.Action("remove", stringResource(R.string.choose_remove, cat.name), ClassicRow.REMOVES) { removing = cat.id })
            add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_categories), onClick = close))
        }
        ClassicPage(top = { ChoiceHeading(cat.name) }, rows = rows, focusId = if (removing == cat.id) "sure" else null)
        return
    }
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        problem?.let { add(ClassicRow.Line("status", stringResource(it), error = true, live = true)) }
        add(ClassicRow.Line("intro", stringResource(R.string.choose_categories_intro)))
        c.categories.forEachIndexed { n0, cat ->
            val n = items.count { c.categoryOf(it.key)?.id == cat.id }
            add(ClassicRow.Item(cat.id, "${n0 + 1}. ${cat.name}", pluralStringResource(R.plurals.choose_activities_count, n, n), openWord) { open = cat.id })
        }
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_list), onClick = onBack))
    }
    ClassicPage(top = { ChoiceHeading(stringResource(R.string.choose_categories)) }, rows = rows, focusId = backTo ?: returnTo)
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
    val byCategory = c.categories.flatMap { cat ->
        val sentences = categorySentences(items, c, cat)
        if (sentences.isEmpty()) emptyList() else listOf(cat.name.trim() + ":") + sentences.map { "• " + it.words } + ""
    }.dropLastWhile { it.isEmpty() }
    return byCategory + fullListLines(items, c)
}

/**
 * The full list of the activities in the report (owner, 2026-11-16), when the committee asks for it: numbered lines,
 * not a table, so it reads well aloud and with a screen reader; under a small heading per month or per category.
 * Activities left out of the report are left out here too; joined ones are each their own line.
 */
@Composable
private fun fullListLines(items: List<SortItem>, c: SectionChoices): List<String> {
    if (c.fullList.isEmpty()) return emptyList()
    val placed = items.mapNotNull { item -> c.categoryOf(item.key)?.let { cat -> item to cat } }
    if (placed.isEmpty()) return emptyList()
    val groups: List<Pair<String, List<Activity>>> = if (c.fullList == SectionChoices.LIST_BY_CATEGORY)
        c.categories.map { cat -> cat.name.trim() to placed.filter { it.second.id == cat.id }.flatMap { it.first.activities }.sortedBy { it.date } }
    else placed.flatMap { it.first.activities }.sortedBy { it.date }.groupBy { it.date.take(7) }.map { (month, list) -> Dates.month(month) to list }
    var n = 0
    val lines = mutableListOf("", stringResource(R.string.choose_full_list_heading) + ":")
    groups.filter { it.second.isNotEmpty() }.forEach { (name, list) ->
        lines += ""
        lines += "$name:"
        list.forEach { a -> n++; lines += "$n. " + mv.mns.ngo.ui.activities.listLine(a) }
    }
    return lines
}

/**
 * Ticking several items, then "Put the ticked under" one category, Leave out or a new category, in one step
 * (owner, 2026-11-03); those not sorted yet first. One at a time stays for those who prefer it.
 */
@Composable
private fun TickItemsPage(items: List<SortItem>, c: SectionChoices, problem: Int?, ticked: Set<String>, moved: Pair<Int, String>?,
                          onTick: (String, Boolean) -> Unit, onPut: (String) -> Unit, onBack: () -> Unit) {
    fun nameOf(to: String) = c.categories.firstOrNull { it.id == to }?.name.orEmpty()
    var noneTicked by remember { mutableStateOf(false) }
    val rows = buildList {
        add(problem?.let { ClassicRow.Line("status", stringResource(it), error = true, live = true) }
            ?: moved?.let { (n, to) -> ClassicRow.Line("status", if (to == SectionChoices.LEFT_OUT) pluralStringResource(R.plurals.choose_ticked_out, n, n)
                else pluralStringResource(R.plurals.choose_ticked_put, n, n, nameOf(to)), live = true) }
            ?: ClassicRow.Line("status", if (noneTicked && ticked.isEmpty()) stringResource(R.string.choose_tick_first)
                else pluralStringResource(R.plurals.choose_ticked, ticked.size, ticked.size), error = noneTicked && ticked.isEmpty(), live = true))
        add(ClassicRow.Line("intro", stringResource(R.string.choose_tick_intro)))
        add(ClassicRow.Choice("put", stringResource(R.string.choose_put_ticked),
            c.categories.map { it.id to it.name } + (SectionChoices.LEFT_OUT to stringResource(R.string.choose_leave_out)) +
                (NEW to stringResource(R.string.choose_new_category)), null) { to -> if (ticked.isEmpty()) noneTicked = true else { noneTicked = false; onPut(to) } })
        val open = items.filter { !c.isSorted(it.key) }
        val done = items.filter { c.isSorted(it.key) }
        if (open.isNotEmpty()) add(ClassicRow.Heading("h-open", pluralStringResource(R.plurals.choose_not_sorted_count, open.size, open.size)))
        open.forEach { add(ClassicRow.Toggle(it.key, itemTitle(it), itemDraft(it), it.key in ticked) { on -> onTick(it.key, on) }) }
        if (done.isNotEmpty()) add(ClassicRow.Heading("h-done", pluralStringResource(R.plurals.choose_sorted_count, done.size, done.size)))
        done.forEach {
            val now = if (c.isLeftOut(it.key)) stringResource(R.string.choose_now_left_out) else stringResource(R.string.choose_now_under, nameOf(c.placed[it.key].orEmpty()))
            add(ClassicRow.Toggle(it.key, itemTitle(it), now, it.key in ticked) { on -> onTick(it.key, on) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_list), onClick = onBack))
    }
    ClassicPage(top = { ChoiceHeading(stringResource(R.string.choose_tick_heading)) }, rows = rows)
}

/**
 * One sentence of the report, to edit (as the activities quick report is edited). When its activities changed after
 * it was edited, what the app writes now is shown, with "Keep my words" and "Take the new words".
 */
@Composable
private fun SentencePage(categoryName: String, s: Sentence, problem: Int?, onSave: (String) -> Unit, onKeep: () -> Unit,
                         onTakeNew: () -> Unit, onBack: () -> Unit) {
    var words by rememberSaveable(s.key) { mutableStateOf(s.words) }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ChoiceHeading(stringResource(R.string.choose_sentence_heading, categoryName)) }) {
        problem?.let { mv.mns.ngo.ui.StatusText(stringResource(it), isError = true, paragraph) }
        if (s.changed) {
            mv.mns.ngo.ui.StatusText(stringResource(R.string.choose_sentence_changed_long, s.draft), isError = false, paragraph)
            Button(onClick = onKeep, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.choose_keep_mine)) }
            OutlinedButton(onClick = onTakeNew, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.choose_take_new)) }
        }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(words, { words = it }, stringResource(R.string.choose_sentence_words), kind = mv.mns.ngo.ui.InputKind.Lines,
                    help = stringResource(R.string.choose_sentence_help))
            }
        }
        Button(onClick = { onSave(words.ifBlank { s.draft }) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.reports_save)) }
        if (s.edited && !s.changed) OutlinedButton(onClick = onTakeNew, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.choose_use_app_words))
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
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
        LocalOthersAtWork.current?.let { add(ClassicRow.Line("others", it, live = true)) }
        saver.problem?.let { add(ClassicRow.Line("status", stringResource(it), error = true, live = true)) }
        add(ClassicRow.Line("intro", intro))
        addAll(rows)
        add(ClassicRow.Action("back", stringResource(R.string.choose_back_to_section), onClick = onBack))
    })
}

/** Each committee's meetings of the year, each to tick, and under a ticked meeting its decisions, each to tick. */
@Composable
internal fun ChooseMeetings(current: SectionChoices, meetings: List<Pair<mv.mns.ngo.data.Group, List<ReportMeeting>>>,
                            save: ChoiceSave, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val rows = buildList {
        if (meetings.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.choose_meetings_none), tone = ClassicRow.EMPTY))
        meetings.forEach { (group, list) ->
            add(ClassicRow.Heading("g-${group.id}", pluralStringResource(R.plurals.reports_fill_group_meetings, list.size, group.shownName, list.size).trimEnd('.', ':')))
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
                           save: ChoiceSave, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    fun named(m: mv.mns.ngo.data.ReportMember) = if (m.number.isEmpty()) m.name else "${m.number}, ${m.name}"
    val rows = buildList {
        add(ClassicRow.Line("from", stringResource(R.string.choose_members_from_dates)))
        add(ClassicRow.Heading("h-joined", pluralStringResource(R.plurals.choose_joined_in, changes.joined.size, year, changes.joined.size)))
        changes.joined.forEach { m -> add(ClassicRow.Toggle("j:" + m.id, named(m), null, "j:" + m.id !in c.leftOut) { saver.write(c.toggled("j:" + m.id, it)) }) }
        add(ClassicRow.Heading("h-left", pluralStringResource(R.plurals.choose_left_in, changes.left.size, year, changes.left.size)))
        changes.left.forEach { m -> add(ClassicRow.Toggle("l:" + m.id, named(m), null, "l:" + m.id !in c.leftOut) { saver.write(c.toggled("l:" + m.id, it)) }) }
    }
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_members_intro), rows, onBack)
}

/**
 * Who signs the report (owner's 2026 report: the ministry's form has four rows, president, vice president, secretary
 * and treasurer; BVISM has more single positions): each holder ticked in or off by their position.
 */
@Composable
internal fun ChooseSigners(current: SectionChoices, signers: List<mv.mns.ngo.data.OfficeHolder>, save: ChoiceSave, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val rows = buildList {
        if (signers.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.choose_signers_none), tone = ClassicRow.EMPTY))
        signers.forEach { h ->
            val key = mv.mns.ngo.data.ReportSigners.key(h.positionId)
            add(ClassicRow.Toggle(key, h.position, h.name, key !in c.leftOut) { saver.write(c.toggled(key, it)) })
        }
    }
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_signers_intro), rows, onBack)
}

/**
 * Finance: for each kind of money received, each giver on its own line (sponsors), one line with how many gave
 * (many small gifts), or each event with its total (a sausage sizzle, a chocolate day); and how the money spent is grouped.
 */
@Composable
internal fun ChooseFinance(current: SectionChoices, income: List<Pair<String, Int>>, save: ChoiceSave, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val each = stringResource(R.string.choose_each_giver)
    val one = stringResource(R.string.choose_one_line)
    val byEvent = stringResource(R.string.choose_by_event)
    val eventGivers = stringResource(R.string.choose_event_givers)
    val rows = buildList {
        add(ClassicRow.Heading("h-in", stringResource(R.string.reports_fill_money_in)))
        if (income.isEmpty()) add(ClassicRow.Line("none-in", stringResource(R.string.choose_nothing_received), tone = ClassicRow.EMPTY))
        income.forEach { (kind, givers) ->
            add(ClassicRow.Choice("in-$kind", pluralStringResource(R.plurals.choose_kind_givers, givers, mv.mns.ngo.ui.finance.kindName(kind), givers),
                listOf(SectionChoices.EACH_GIVER to each, SectionChoices.EVENT_GIVERS to eventGivers, SectionChoices.ONE_LINE to one,
                    SectionChoices.BY_EVENT to byEvent), c.incomeShown(kind)) { v ->
                saver.write(c.copy(incomeAs = c.incomeAs + (kind to v)))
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
internal fun ChoosePlans(current: SectionChoices, save: ChoiceSave, onBack: () -> Unit) {
    val saver = rememberChoiceSaver(current, save)
    val c = saver.shown
    val rows = listOf(ClassicRow.Choice("plans-by", stringResource(R.string.choose_plans_by), listOf(
        SectionChoices.BY_PROGRAMME to stringResource(R.string.choose_by_programme),
        SectionChoices.BY_NONE to stringResource(R.string.choose_one_list)), c.groupBy.ifEmpty { SectionChoices.BY_PROGRAMME }) { saver.write(c.copy(groupBy = it)) })
    TickPage(stringResource(R.string.choose_heading), saver, stringResource(R.string.choose_plans_intro), rows, onBack)
}

/**
 * Joining several items under one category into one point of the report, by name (owner, 2026-11-16: "we took part in
 * the NAPDI meetings ..." said once); or changing a point, or taking it apart. Only the report changes.
 */
@Composable
private fun JoinPage(categoryName: String, under: List<SortItem>, c: SectionChoices, point: String?, suggested: Pair<String, List<String>>?,
                     onJoin: (String, Set<String>) -> Unit, onApart: (String) -> Unit, onBack: () -> Unit) {
    val start = point?.let { p -> under.filter { c.pointOf(it.key)?.trim().equals(p.trim(), ignoreCase = true) }.map { it.key }.toSet() }
        ?: suggested?.second?.toSet().orEmpty()
    var name by rememberSaveable { mutableStateOf(point ?: suggested?.first.orEmpty()) }
    var ticked by remember { mutableStateOf(start.toList()) }
    var tried by remember { mutableStateOf(false) }
    val problem = when {
        !tried -> null
        name.isBlank() -> R.string.choose_join_need_name
        ticked.size < 2 -> R.string.choose_join_need_two
        else -> null
    }
    val rows = buildList {
        add(ClassicRow.Line("help", stringResource(R.string.choose_join_help, categoryName)))
        problem?.let { add(ClassicRow.Line("problem", stringResource(it), error = true, live = true)) }
        add(ClassicRow.Line("count", pluralStringResource(R.plurals.choose_join_ticked, ticked.size, ticked.size), live = true))
        under.forEach { item ->
            val elsewhere = c.pointOf(item.key)?.takeIf { !it.trim().equals(point?.trim(), ignoreCase = true) }
            add(ClassicRow.Toggle(item.key, itemTitle(item), elsewhere?.let { stringResource(R.string.choose_join_in_other, it) }, item.key in ticked) { on ->
                ticked = if (on) ticked + item.key else ticked - item.key })
        }
        add(ClassicRow.Action("join", stringResource(R.string.choose_join_save), ClassicRow.FILLED) {
            tried = true
            if (name.isNotBlank() && ticked.size >= 2) onJoin(name, ticked.toSet())
        })
        if (point != null) add(ClassicRow.Action("apart", stringResource(R.string.choose_join_apart)) { onApart(point) })
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onBack))
    }
    ClassicPage(top = {
        ChoiceHeading(stringResource(if (point == null) R.string.choose_join_heading else R.string.choose_join_change_heading))
        TextInput(name, { name = it }, stringResource(R.string.choose_join_name), help = stringResource(R.string.choose_join_name_help))
    }, rows = rows, focusId = if (problem != null) "problem" else null, findable = false)
}

/**
 * Bringing in a sorting list (owner, 2026-12-28): how to write it, with an example; a Word or text file, or the list
 * pasted; Check says how many activities each group gets and every line no activity was found for; nothing changes
 * until "Place them" is pressed.
 */
@Composable
private fun SortingListPage(year: String, activities: List<Activity>, problem: Int?, onPlace: (SortingList.Read) -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var unreadable by remember { mutableStateOf(false) }
    var read by remember { mutableStateOf<SortingList.Read?>(null) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            text = if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
                mv.mns.ngo.ui.home.SharedContent.docxText(bytes).orEmpty() else bytes.toString(Charsets.UTF_8)
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            read = SortingList.read(text, activities)
            unreadable = false
        }.onFailure { unreadable = true }
    }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    mv.mns.ngo.ui.Page(top = { ChoiceHeading(stringResource(R.string.choose_sorting_list)) }) {
        problem?.let { mv.mns.ngo.ui.StatusText(stringResource(it), isError = true, paragraph) }
        Text(stringResource(R.string.choose_sorting_list_how, year), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        mv.mns.ngo.ui.SectionTitle(stringResource(R.string.quiz_import_example_title))
        Text(stringResource(R.string.choose_sorting_list_example, year), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        mv.mns.ngo.ui.SectionTitle(stringResource(R.string.import_add_heading))
        fileName?.let { Text(stringResource(R.string.import_file_name, it), style = MaterialTheme.typography.bodyLarge, modifier = paragraph) }
        Button(onClick = { chooseFile.launch(arrayOf("text/plain", mv.mns.ngo.ui.home.SharedContent.DOCX, "application/octet-stream")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_choose_document)) }
        mv.mns.ngo.ui.TextInput(text, { text = it; read = null }, stringResource(R.string.choose_sorting_list_paste), kind = mv.mns.ngo.ui.InputKind.Lines)
        if (unreadable) mv.mns.ngo.ui.StatusText(stringResource(R.string.import_file_unreadable), isError = true, paragraph)
        OutlinedButton(onClick = { read = SortingList.read(text, activities) }, enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_check)) }
        read?.let { r ->
            mv.mns.ngo.ui.SectionTitle(stringResource(R.string.import_check_heading))
            mv.mns.ngo.ui.StatusText(pluralStringResource(R.plurals.choose_sorting_list_matched, r.lines, r.lines, r.activities),
                isError = r.placed == 0, paragraph)
            r.twice.forEach { (key, group) ->
                mv.mns.ngo.ui.StatusText(stringResource(R.string.choose_sorting_list_twice, SortingList.nameOf(key, activities), group), isError = true, paragraph)
            }
            r.groups.forEach { g ->
                Text(if (g.leaveOut) pluralStringResource(R.plurals.choose_sorting_list_left_out, g.items.size, g.items.size)
                    else stringResource(R.string.choose_sorting_list_group, g.name, pluralStringResource(R.plurals.choose_activities_count, g.items.size, g.items.size)),
                    style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            }
            if (r.notFound.isNotEmpty()) {
                mv.mns.ngo.ui.StatusText(pluralStringResource(R.plurals.choose_sorting_list_not_found, r.notFound.size, r.notFound.size), isError = true, paragraph)
                r.notFound.forEach { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = paragraph) }
            }
            if (r.placed > 0) Button(onClick = { onPlace(r) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.choose_sorting_list_place))
            }
        }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
