package mv.mns.ngo.ui.home

import mv.mns.ngo.data.TestLinks.Link as TestLink

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.TestChoices
import mv.mns.ngo.data.TestCounts
import mv.mns.ngo.data.TestEntriesSource
import mv.mns.ngo.data.TestPart
import mv.mns.ngo.data.TestPiece
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText

/** Reads the counts, then lets the owner clear what they tick (see [ClearTestsPage]). */
@Composable
internal fun ClearTestsScreen(membership: Membership, actor: Actor, onBusy: (Boolean) -> Unit, onBack: () -> Unit,
                              source: TestEntriesSource = remember { TestEntriesSource() },
                              /** After real use: deleting opened by the owner (see [DeleteRecordsScreen]); real use is not asked again. */
                              afterRealUse: Boolean = false) {
    val scope = rememberCoroutineScope()
    var counts by remember { mutableStateOf<Result<TestCounts>?>(null) }
    var reading by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<mv.mns.ngo.data.Cleared?>(null) }
    // What was asked last, so a clearing stopped partway can be tried again for the rest.
    var asked by remember { mutableStateOf<Triple<Set<TestPiece>, Boolean, TestChoices>?>(null) }
    LaunchedEffect(reading) { counts = null; counts = source.counts(membership.orgId) }
    fun run(parts: Set<TestPiece>, live: Boolean, choices: TestChoices) {
        val c = counts?.getOrNull() ?: return
        busy = true; onBusy(true); result = null; asked = Triple(parts, live, choices)
        scope.launch {
            result = source.clear(membership.orgId, parts, c, live, Conditions.today(), actor, choices)
            busy = false; onBusy(false)
            // Read again, so the page shows what is left.
            reading++
        }
    }
    ClearTestsPage(counts, busy, result, onClear = ::run,
        // Stopped partway (reviewer, 2026-12-22): the parts not yet cleared, tried again as asked.
        onRetry = asked?.takeIf { result?.failedAt != null }?.let { (parts, live, choices) -> { run(parts - result!!.cleared, live, choices) } },
        onBack = onBack, afterRealUse = afterRealUse)
}

/**
 * Deleting records after real use (owner, 2026-12-06: optional, never needed to start real use; chosen records or
 * everything): first a copy of everything is saved as a file, then the organisation's name is typed, then deleting is
 * open for 25 minutes on the same page as clearing test entries. Leaving closes it at once. The history stays.
 */
@Composable
internal fun DeleteRecordsScreen(membership: Membership, actor: Actor, onBusy: (Boolean) -> Unit, onBack: () -> Unit,
                                 source: TestEntriesSource = remember { TestEntriesSource() }) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var saved by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var typed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    val leave = { source.closeDeleting(membership.orgId); onBack() }
    // Closed whenever this page goes, however it goes.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { source.closeDeleting(membership.orgId) } }
    androidx.activity.compose.BackHandler(enabled = !busy) { leave() }
    if (open) {
        ClearTestsScreen(membership, actor, onBusy, onBack = { leave() }, source = source, afterRealUse = true)
        return
    }
    val saveFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; onBusy(true); problem = null
        scope.launch {
            val ok = runCatching {
                val text = source.copyOfEverything(membership.orgId)
                context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            }.isSuccess
            saved = ok; if (!ok) problem = R.string.delete_records_copy_failed
            busy = false; onBusy(false)
        }
    }
    val name = membership.name.orEmpty()
    val nameRight = typed.trim().equals(name.trim(), ignoreCase = true) && name.isNotBlank()
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { PageHeading(stringResource(R.string.delete_records_heading)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            problem != null -> StatusText(stringResource(problem!!), isError = true, paragraph)
            saved -> StatusText(stringResource(R.string.delete_records_copy_saved), isError = false, paragraph)
        }
        Text(stringResource(R.string.delete_records_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        SectionTitle(stringResource(R.string.delete_records_step_copy))
        Button(onClick = { saveFile.launch("${name.ifBlank { "organisation" }} - copy of everything ${Conditions.today()}.json") },
            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.delete_records_save_copy)) }
        SectionTitle(stringResource(R.string.delete_records_step_name))
        mv.mns.ngo.ui.TextInput(typed, { typed = it }, stringResource(R.string.delete_records_type_name, name), enabled = !busy && saved,
            help = if (saved) null else stringResource(R.string.delete_records_copy_first))
        Button(onClick = {
            busy = true; onBusy(true); problem = null
            scope.launch {
                when (val r = source.openDeleting(membership.orgId, actor)) {
                    mv.mns.ngo.data.ActionResult.Done -> open = true
                    is mv.mns.ngo.data.ActionResult.Problem -> problem = r.message
                }
                busy = false; onBusy(false)
            }
        }, enabled = !busy && saved && nameRight,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.delete_records_open)) }
        OutlinedButton(onClick = { leave() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tests_back)) }
    }
}

/**
 * Clearing test entries (owner, 2026-10-27, 2026-11-03 and 2026-11-08): each module with how much it holds; ticking
 * a module ticks all its parts, listed under it, and any part can be unticked. Then asked again, with everything listed.
 * People with access, positions, groups, set-ups and the accounts stay; the history stays and gets one line.
 * Ticking "Real use starts now" turns clearing off for good, in the database itself.
 */
@Composable
internal fun ClearTestsPage(counts: Result<TestCounts>?, busy: Boolean, result: mv.mns.ngo.data.Cleared?,
                            onClear: (Set<TestPiece>, Boolean, TestChoices) -> Unit, onBack: () -> Unit, afterRealUse: Boolean = false,
                            onRetry: (() -> Unit)? = null) {
    var ticked by remember { mutableStateOf(emptySet<TestPiece>()) }
    // Inside "who served before": the people to take off in each group, by group id (owner, 2026-12-06: only those
    // added for testing); all of them unless some are unticked. Inside "groups made for testing": none until chosen.
    var pastOf by remember { mutableStateOf<Map<String, Set<Int>>>(emptyMap()) }
    var wholeGroups by remember { mutableStateOf(emptySet<String>()) }
    // Inside "classes made for testing": none until chosen (owner, 2026-12-21: one class, not the real ones).
    var wholeClasses by remember { mutableStateOf(emptySet<String>()) }
    var reportYears by remember { mutableStateOf(emptySet<String>()) }
    var opened by remember { mutableStateOf(emptySet<TestPart>()) }
    var live by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { PageHeading(stringResource(if (afterRealUse) R.string.delete_records_heading else R.string.tests_heading)) }) {
        // What happened, said at once (a live line): what was cleared, and the part it stopped at with the reason.
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            result == null -> Unit
            result.failedAt == null && result.reason != null -> StatusText(stringResource(result.reason), isError = true, paragraph)
            else -> {
                // A structured result (reviewer, 2026-12-27): said at once in one line, then part by part what was
                // removed, what was not and why, and that everything not chosen stayed.
                StatusText(if (result.failedAt != null) stringResource(R.string.tests_failed_part, pieceName(result.failedAt))
                    else stringResource(if (live) R.string.tests_cleared_live else R.string.tests_cleared), isError = result.failedAt != null, paragraph)
                if (result.cleared.isNotEmpty() || result.failedAt != null) {
                    SectionTitle(stringResource(R.string.tests_result_heading))
                    Section {
                        result.cleared.forEach { piece ->
                            Text(stringResource(R.string.tests_result_removed, pieceName(piece)), style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                        result.failedAt?.let { piece ->
                            Text(listOfNotNull(stringResource(R.string.tests_result_not_removed, pieceName(piece)), result.reason?.let { stringResource(it) })
                                .joinToString(" "), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                        Text(stringResource(R.string.tests_review_rest), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(16.dp))
                    }
                }
            }
        }
        if (onRetry != null && !busy) Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.tests_retry))
        }
        // Two stages (reviewer, 2026-12-22): choosing, then the review and the red button alone on the page; "Keep
        // them" goes back to the choices as they were.
        // Short at first (reviewer, 2026-12-27); each part says what it holds as it is opened.
        if (!sure) Text(stringResource(if (afterRealUse) R.string.delete_records_open_intro else R.string.tests_intro_honest), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        val c = counts?.getOrNull()
        when {
            counts == null -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            c == null -> StatusText(stringResource(R.string.tests_unreadable), isError = true, paragraph)
            else -> {
                if (!sure) {
                SectionTitle(stringResource(R.string.tests_what))
                Section {
                    TestPart.entries.forEach { part ->
                        val pieces = part.pieces.filter { c.of(it) > 0 }
                        val chosen = pieces.filter { it in ticked }
                        // The module opens to show its parts; opening it ticks nothing (reviewer, 2026-12-21: choosing a
                        // module must not choose real records with it; everything starts unticked). It says how many of
                        // its parts are ticked.
                        val isOpen = part in opened || chosen.isNotEmpty()
                        ModuleRow(partName(part), partCount(part, c), chosen.size, pieces.size, isOpen, enabled = !busy && pieces.isNotEmpty()) {
                            opened = if (part in opened) opened - part else opened + part
                        }
                        // Its parts, right under it while it is open, each ticked on its own.
                        if (isOpen && pieces.isNotEmpty()) {
                            pieces.forEach { piece ->
                                CheckRow(pieceName(piece), pieceCount(piece, c), piece in ticked, enabled = !busy,
                                    modifier = Modifier.padding(start = 24.dp)) { on ->
                                    sure = false
                                    ticked = if (on) ticked + piece else ticked - piece
                                }
                                // Finer still (owner, 2026-12-06): each group's former people, and whole test groups. None of the
                                // former people is chosen to begin with (owner, 2026-12-07: clear one person, not everyone's history).
                                if (piece == TestPiece.GROUP_PAST && piece in ticked) c.groups.filter { it.past.isNotEmpty() }.forEach { g ->
                                    val drop = pastOf[g.id].orEmpty()
                                    CheckRow(g.name, pluralStringResource(R.plurals.tests_count_past_people, drop.size, drop.size, g.past.size), drop.isNotEmpty(),
                                        enabled = !busy, modifier = Modifier.padding(start = 48.dp)) { on ->
                                        sure = false
                                        pastOf = pastOf + (g.id to if (on) g.past.indices.toSet() else emptySet())
                                    }
                                    g.past.forEachIndexed { i, person ->
                                        CheckRow(person, null, i in drop, enabled = !busy, modifier = Modifier.padding(start = 72.dp)) { on ->
                                            sure = false
                                            pastOf = pastOf + (g.id to if (on) drop + i else drop - i)
                                        }
                                    }
                                }
                                // Each class on its own, unless every class is going anyway.
                                // Only those made for testing: real classes stay unless ticked (reviewer, 2026-12-27).
                                if (piece == TestPiece.TEST_CLASSES && piece in ticked && TestPiece.CLASSES !in ticked)
                                    Text(stringResource(R.string.tests_classes_help), style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(start = 48.dp, end = 16.dp))
                                if (piece == TestPiece.TEST_CLASSES && piece in ticked && TestPiece.CLASSES !in ticked) c.classes.forEach { k ->
                                    CheckRow(k.name, null, k.id in wholeClasses, enabled = !busy, modifier = Modifier.padding(start = 48.dp)) { on ->
                                        sure = false
                                        wholeClasses = if (on) wholeClasses + k.id else wholeClasses - k.id
                                    }
                                }
                                // Each year's report on its own, unless every report is going anyway (owner, 2026-12-31).
                                if (piece == TestPiece.TEST_REPORTS && piece in ticked && TestPiece.ANNUAL_REPORTS !in ticked) {
                                    Text(stringResource(R.string.tests_reports_help), style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(start = 48.dp, end = 16.dp))
                                    c.reportYears.forEach { y ->
                                        CheckRow(y, null, y in reportYears, enabled = !busy, modifier = Modifier.padding(start = 48.dp)) { on ->
                                            sure = false
                                            reportYears = if (on) reportYears + y else reportYears - y
                                        }
                                    }
                                }
                                if (piece == TestPiece.TEST_GROUPS && piece in ticked) {
                                    Text(stringResource(R.string.tests_groups_whole_help), style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(start = 48.dp, end = 16.dp))
                                    c.groups.filter { !it.hasGroupsUnder }.forEach { g ->
                                        CheckRow(g.name, null, g.id in wholeGroups, enabled = !busy, modifier = Modifier.padding(start = 48.dp)) { on ->
                                            sure = false
                                            wholeGroups = if (on) wholeGroups + g.id else wholeGroups - g.id
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                if (!sure) {
                    Button(onClick = { live = false; sure = true }, enabled = !busy && ticked.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tests_clear)) }
                    // Real use as its own step (reviewer, 2026-12-22), never ticked along with a clearing: its own page,
                    // its own question. Real use already started: not offered again.
                    if (!afterRealUse) {
                        SectionTitle(stringResource(R.string.tests_real_use))
                        Text(stringResource(R.string.tests_real_use_help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                        OutlinedButton(onClick = { ticked = emptySet(); live = true; sure = true }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tests_start_real_use)) }
                    }
                } else {
                    // The review (reviewer, 2026-12-21): exactly what goes, part by part with what was chosen in it,
                    // and that everything else stays; then the question, then the red button.
                    if (ticked.isNotEmpty()) {
                        SectionTitle(stringResource(R.string.tests_review_heading))
                        Section {
                            TestPiece.entries.filter { it in ticked }.forEach { piece ->
                                val named = when (piece) {
                                    // By name, under a heading that says everything in them goes (reviewer, 2026-12-27: not "1 entry").
                                    TestPiece.TEST_CLASSES -> if (TestPiece.CLASSES in ticked) emptyList() else c.classes.filter { it.id in wholeClasses }.map { it.name }
                                    TestPiece.TEST_REPORTS -> if (TestPiece.ANNUAL_REPORTS in ticked) emptyList() else c.reportYears.filter { it in reportYears }
                                    TestPiece.TEST_GROUPS -> c.groups.filter { it.id in wholeGroups }.map { it.name }
                                    TestPiece.GROUP_PAST -> c.groups.flatMap { g -> pastOf[g.id].orEmpty().mapNotNull { g.past.getOrNull(it) } }
                                    else -> null
                                }
                                if (named == null || named.isNotEmpty()) Text(listOfNotNull(pieceName(piece),
                                    named?.joinToString(", ") ?: pieceCount(piece, c)).joinToString(": "),
                                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                            Text(stringResource(R.string.tests_review_rest), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(16.dp))
                        }
                        // What stays but may still name or point to what goes, said before it goes.
                        val links = mv.mns.ngo.data.TestLinks.leftBehind(ticked)
                        if (links.isNotEmpty()) {
                            SectionTitle(stringResource(R.string.tests_linked_heading))
                            Section {
                                links.forEach { link ->
                                    Text(stringResource(linkWords(link)), style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                            }
                        }
                    }
                    // Asked again with what it means, in one sentence, before anything is removed.
                    StatusText(stringResource(if (live) R.string.tests_sure_live_only else R.string.tests_sure_listed), isError = true, paragraph)
                    Button(onClick = { sure = false; onClear(ticked, live, TestChoices(pastOf, wholeGroups, wholeClasses, reportYears)); ticked = emptySet(); pastOf = emptyMap()
                        wholeGroups = emptySet(); wholeClasses = emptySet(); reportYears = emptySet() },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        // Says exactly what it does (reviewer, 2026-12-22: "Yes, go ahead" did not).
                        Text(stringResource(if (live) R.string.tests_real_use_now else R.string.tests_remove_permanently))
                    }
                    OutlinedButton(onClick = { sure = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.tests_clear_keep))
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tests_back)) }
    }
}

@Composable
internal fun partName(part: TestPart): String = stringResource(when (part) {
    TestPart.MEMBERS -> R.string.tests_members
    TestPart.ACTIVITIES -> R.string.tests_activities
    TestPart.MEETINGS -> R.string.tests_meetings
    TestPart.FINANCE -> R.string.tests_finance
    TestPart.ANNUAL_REPORTS -> R.string.tests_reports
    TestPart.CLASSES -> R.string.tests_classes
    TestPart.TASKS -> R.string.tests_tasks
    TestPart.FEES -> R.string.tests_fees
    TestPart.INVENTORY -> R.string.tests_inventory
    TestPart.QUIZZES -> R.string.tests_quizzes
    TestPart.MESSAGES -> R.string.tests_messages
    TestPart.NOTICES -> R.string.tests_notices
    TestPart.NOTES -> R.string.tests_notes
    TestPart.POLICIES -> R.string.tests_policies
    TestPart.GROUPS -> R.string.tests_groups
    TestPart.PAST_HOLDERS -> R.string.tests_past_holders
})

/** A part's name; a module with one part is named as the module. */
@Composable
internal fun pieceName(piece: TestPiece): String = when (piece) {
    TestPiece.MEMBER_RECORDS -> stringResource(R.string.tests_piece_member_records)
    TestPiece.MEMBER_CHANGES -> stringResource(R.string.tests_piece_member_changes)
    TestPiece.MEMBER_LETTERS -> stringResource(R.string.tests_piece_member_letters)
    TestPiece.MEMBER_CERTIFICATES -> stringResource(R.string.tests_piece_member_certificates)
    TestPiece.MEETINGS_HELD -> stringResource(R.string.tests_piece_meetings)
    TestPiece.MEETING_NOTICES -> stringResource(R.string.tests_piece_notices)
    TestPiece.FINANCE_ENTRIES -> stringResource(R.string.tests_piece_entries)
    TestPiece.FINANCE_REQUESTS -> stringResource(R.string.tests_piece_requests)
    TestPiece.FINANCE_BUDGETS -> stringResource(R.string.tests_piece_budgets)
    TestPiece.FINANCE_CONTACTS -> stringResource(R.string.tests_piece_contacts)
    TestPiece.FINANCE_STARTS -> stringResource(R.string.tests_piece_starts)
    TestPiece.MEMBER_PRESENCE -> stringResource(R.string.tests_piece_presence)
    TestPiece.NOTICE_BOARD -> stringResource(R.string.tests_piece_notice_board)
    TestPiece.GROUP_NOTICES -> stringResource(R.string.tests_piece_group_notices)
    TestPiece.CLASSES -> stringResource(R.string.tests_piece_classes)
    TestPiece.TEST_CLASSES -> stringResource(R.string.tests_piece_test_classes)
    TestPiece.TEST_REPORTS -> stringResource(R.string.tests_piece_test_reports)
    TestPiece.CALENDAR -> stringResource(R.string.tests_piece_calendar)
    TestPiece.GROUP_PAST -> stringResource(R.string.tests_piece_group_past)
    TestPiece.TEST_GROUPS -> stringResource(R.string.tests_piece_test_groups)
    else -> partName(piece.part)
}

/** "12 members", "140 entries, 4 budgets": what the module holds, part by part. */
@Composable
private fun partCount(part: TestPart, c: TestCounts): String =
    part.pieces.filter { c.of(it) > 0 }.map { pieceCount(it, c) }.joinToString(", ").ifEmpty { stringResource(R.string.tests_nothing) }

@Composable
private fun pieceCount(piece: TestPiece, c: TestCounts): String {
    val n = c.of(piece)
    return when (piece) {
        TestPiece.MEMBER_RECORDS -> pluralStringResource(R.plurals.tests_count_members, n, n)
        TestPiece.MEMBER_CHANGES -> pluralStringResource(R.plurals.tests_count_changes, n, n)
        TestPiece.MEMBER_LETTERS -> pluralStringResource(R.plurals.tests_count_letters, n, n)
        TestPiece.MEMBER_CERTIFICATES -> pluralStringResource(R.plurals.tests_count_certificates, n, n)
        TestPiece.ACTIVITIES -> pluralStringResource(R.plurals.tests_count_activities, n, n)
        TestPiece.MEETINGS_HELD -> pluralStringResource(R.plurals.tests_count_meetings, n, n)
        TestPiece.MEETING_NOTICES -> pluralStringResource(R.plurals.tests_count_notices, n, n)
        TestPiece.FINANCE_ENTRIES -> pluralStringResource(R.plurals.tests_count_entries, n, n)
        TestPiece.FINANCE_REQUESTS -> pluralStringResource(R.plurals.tests_count_requests, n, n)
        TestPiece.FINANCE_BUDGETS -> pluralStringResource(R.plurals.tests_count_budgets, n, n)
        TestPiece.FINANCE_CONTACTS -> pluralStringResource(R.plurals.tests_count_contacts, n, n)
        TestPiece.FINANCE_STARTS -> pluralStringResource(R.plurals.tests_count_starts, n, n)
        TestPiece.ANNUAL_REPORTS -> pluralStringResource(R.plurals.tests_count_reports, n, n)
        TestPiece.PAST_HOLDERS -> pluralStringResource(R.plurals.tests_count_past, n, n)
        TestPiece.CLASSES -> pluralStringResource(R.plurals.tests_count_classes, n, n)
        TestPiece.TEST_CLASSES -> pluralStringResource(R.plurals.tests_count_classes_chosen, n, n)
        TestPiece.TEST_REPORTS -> pluralStringResource(R.plurals.tests_count_reports_chosen, n, n)
        TestPiece.MEMBER_PRESENCE, TestPiece.GROUP_PAST -> pluralStringResource(R.plurals.tests_count_records, n, n)
        TestPiece.NOTICE_BOARD, TestPiece.GROUP_NOTICES -> pluralStringResource(R.plurals.tests_count_notices, n, n)
        TestPiece.GROUP_NOTES -> pluralStringResource(R.plurals.tests_count_posts, n, n)
        TestPiece.POLICIES -> pluralStringResource(R.plurals.tests_count_policies, n, n)
        TestPiece.CALENDAR -> pluralStringResource(R.plurals.tests_count_entries_calendar, n, n)
        TestPiece.TEST_GROUPS -> pluralStringResource(R.plurals.tests_count_groups, n, n)
        TestPiece.TASKS -> pluralStringResource(R.plurals.tests_count_tasks, n, n)
        TestPiece.FEE_PAYMENTS -> pluralStringResource(R.plurals.tests_count_fee_payments, n, n)
        TestPiece.INVENTORY -> pluralStringResource(R.plurals.tests_count_inventory, n, n)
        TestPiece.QUIZZES -> pluralStringResource(R.plurals.tests_count_quizzes, n, n)
        TestPiece.MESSAGES -> pluralStringResource(R.plurals.tests_count_messages, n, n)
    }
}

/**
 * A module of the clearing page: its name, what it holds, and how many of its parts are ticked; it opens and closes
 * its parts, and is never itself a tick (so opening it removes nothing).
 */
@Composable
private fun ModuleRow(title: String, holds: String?, ticked: Int, of: Int, open: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val state = when {
        of == 0 -> null
        ticked == 0 -> stringResource(R.string.tests_module_none)
        ticked == of -> stringResource(R.string.tests_module_all)
        else -> stringResource(R.string.tests_module_some, ticked, of)
    }
    val said = listOfNotNull(title, holds, state).joinToString(". ")
    // Said as open or closed in words, as permission groups are (stateDescription), with expand and collapse.
    val openWords = stringResource(if (open) R.string.perm_area_open else R.string.perm_area_closed)
    androidx.compose.foundation.layout.Row(
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onToggle)
            .clearAndSetSemantics {
                contentDescription = said; stateDescription = openWords
                if (enabled) { if (open) collapse { onToggle(); true } else expand { onToggle(); true } }
            }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            listOfNotNull(holds, state).joinToString(". ").takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (enabled) androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_expand), contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp).size(28.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
    }
}

private fun linkWords(link: TestLink): Int = when (link) {
    TestLink.MEMBERS_IN_ACTIVITIES -> R.string.tests_linked_members_activities
    TestLink.MEMBERS_IN_MEETINGS -> R.string.tests_linked_members_meetings
    TestLink.BUDGETS_IN_ENTRIES -> R.string.tests_linked_budgets_entries
    TestLink.CONTACTS_IN_ENTRIES -> R.string.tests_linked_contacts_entries
    TestLink.MEETINGS_IN_ACTIVITIES -> R.string.tests_linked_meetings_activities
}
