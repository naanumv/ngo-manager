package mv.mns.ngo.ui.people

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.LikelySame
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.home.PageHeading

/**
 * Someone a search box can find where people are added (an activity's guests, a committee's people): [key] picks them,
 * [about] tells them from a namesake (their groups), [first]: shown before the rest (the Guests group for guests,
 * members for a committee).
 */
data class Findable(val key: String, val name: String, val about: String?, val first: Boolean = false) {
    val words: String get() = listOfNotNull(name, about?.takeIf { it.isNotBlank() }).joinToString(", ")
}

/**
 * One way of finding people wherever they are added (owner, 2026-12-06: "a search box as Finance's contacts have";
 * "one person, one central record"): every word typed is in the name, those shown first before the rest, A to Z.
 * Pure, so it is tested.
 */
object PersonSearch {
    /** Every word of [query] is somewhere in [name], case aside ("ali moh" finds "Mohamed Ali"). */
    fun matches(name: String, query: String): Boolean {
        val words = SamePeople.simple(query).split(' ').filter { it.isNotEmpty() }
        val n = SamePeople.simple(name)
        return words.isNotEmpty() && words.all { it in n }
    }

    /** Those found for [query] ([all] when nothing is typed): the first ones, then the rest, each A to Z. */
    fun find(all: List<Findable>, query: String): List<Findable> =
        (if (query.isBlank()) all else all.filter { matches(it.name, query) })
            .sortedWith(compareByDescending<Findable> { it.first }.thenBy { SamePeople.simple(it.name) })

    /** Those with [name], or a name written alike: asked "the same person?" before someone new is added. */
    fun alike(all: List<Findable>, name: String): List<Findable> =
        SamePeople.simple(name).takeIf { it.isNotEmpty() }?.let { n -> all.filter { SamePeople.simple(it.name) == n || LikelySame.alike(it.name, name) } }.orEmpty()
}

/**
 * Finding someone to add, or adding someone new (owner, 2026-12-06). Nothing typed: [firstHeading]'s people, then the
 * rest under [restHeading]. Typed: those found, the first ones, then the rest said as maybe the same person
 * ([elsewhereHeading]), and "Add <name>" ([addNew], with the typed name). Adding a new name like someone's asks first
 * whether it is the same person, never joined by itself. [onPick] gets the one chosen, [onNew] the new name.
 */
@Composable
fun PersonFindPage(
    heading: String,
    all: List<Findable>,
    firstHeading: String,
    restHeading: String,
    elsewhereHeading: String,
    addNew: Int,
    onPick: (Findable) -> Unit,
    onNew: (String) -> Unit,
    onCancel: () -> Unit,
    /** Adding several (a committee's people): the page stays open after each, its last button "Done". */
    keepsOpen: Boolean = false,
    /** Said as it changes: who was just added, when the page stays open. */
    said: String? = null
) {
    BackHandler(onBack = onCancel)
    var query by rememberSaveable { mutableStateOf("") }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val q = query.trim()
    val choose = stringResource(R.string.choice_choose)
    // Asked "the same person?", focus goes to the first answer (the question itself is said as it appears).
    val askFocus = asking?.let { PersonSearch.alike(all, it).firstOrNull() }?.let { "same-${it.key}" }
    // Staying open, the search is cleared after each one added, ready for the next.
    val pick: (Findable) -> Unit = { f -> onPick(f); if (keepsOpen) { query = ""; asking = null } }
    val addNamed: (String) -> Unit = { n -> onNew(n); if (keepsOpen) { query = ""; asking = null } }
    val rows = buildList {
        if (said != null && asking == null) add(ClassicRow.Line("said", said, live = true))
        val same = asking?.let { PersonSearch.alike(all, it) }.orEmpty()
        val name = asking
        if (name != null && same.isNotEmpty()) {
            // The same person? Each one like the name, then someone new.
            add(ClassicRow.Line("same", stringResource(R.string.people_same_question, name), live = true))
            same.forEach { f -> add(ClassicRow.Action("same-${f.key}", stringResource(R.string.people_same_yes, f.words)) { pick(f) }) }
            add(ClassicRow.Action("same-no", stringResource(R.string.people_same_no)) { asking = null; addNamed(name) })
            add(ClassicRow.Action("same-back", stringResource(R.string.find_back_to_search)) { asking = null })
            return@buildList
        }
        val found = PersonSearch.find(all, q)
        val (first, rest) = found.partition { it.first }
        if (q.isNotEmpty()) add(ClassicRow.Line("found", pluralStringResource(R.plurals.find_found, found.size, found.size), live = true))
        if (first.isNotEmpty()) add(ClassicRow.Heading("h-first", firstHeading))
        first.forEach { f -> add(ClassicRow.Item(f.key, f.name, f.about, choose) { pick(f) }) }
        if (rest.isNotEmpty()) add(ClassicRow.Heading("h-rest", if (q.isEmpty()) restHeading else elsewhereHeading))
        rest.forEach { f -> add(ClassicRow.Item(f.key, f.name, f.about, choose) { pick(f) }) }
        if (q.isNotEmpty()) add(ClassicRow.Action("new", stringResource(addNew, q)) {
            if (PersonSearch.alike(all, q).isEmpty()) addNamed(q) else asking = q
        })
        add(ClassicRow.Action("cancel", stringResource(if (keepsOpen) R.string.choice_done else R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = {
        PageHeading(heading)
        if (asking == null) TextInput(query, { query = it }, stringResource(R.string.find_search), kind = InputKind.Words,
            help = stringResource(R.string.find_search_help))
    }, rows = rows, focusId = askFocus, findable = false)
}
