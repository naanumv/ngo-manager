package mv.mns.ngo.ui.home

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
                              source: TestEntriesSource = remember { TestEntriesSource() }) {
    val scope = rememberCoroutineScope()
    var counts by remember { mutableStateOf<Result<TestCounts>?>(null) }
    var reading by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<mv.mns.ngo.data.Cleared?>(null) }
    LaunchedEffect(reading) { counts = null; counts = source.counts(membership.orgId) }
    ClearTestsPage(counts, busy, result,
        onClear = { parts, live ->
            val c = counts?.getOrNull() ?: return@ClearTestsPage
            busy = true; onBusy(true); result = null
            scope.launch {
                result = source.clear(membership.orgId, parts, c, live, Conditions.today(), actor)
                busy = false; onBusy(false)
                // Read again, so the page shows what is left.
                reading++
            }
        },
        onBack = onBack)
}

/**
 * Clearing test entries (owner, 2026-10-27, 2026-11-03 and 2026-11-08): each module with how much it holds; ticking
 * a module ticks all its parts, listed under it, and any part can be unticked. Then asked again with the total.
 * People with access, positions, groups, set-ups and the accounts stay; the history stays and gets one line.
 * Ticking "Real use starts now" turns clearing off for good, in the database itself.
 */
@Composable
internal fun ClearTestsPage(counts: Result<TestCounts>?, busy: Boolean, result: mv.mns.ngo.data.Cleared?,
                            onClear: (Set<TestPiece>, Boolean) -> Unit, onBack: () -> Unit) {
    var ticked by remember { mutableStateOf(emptySet<TestPiece>()) }
    var live by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { PageHeading(stringResource(R.string.tests_heading)) }) {
        // What happened, said at once (a live line): what was cleared, and the part it stopped at with the reason.
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            result == null -> Unit
            result.failedAt != null -> StatusText(listOfNotNull(
                if (result.cleared.isEmpty()) null else stringResource(R.string.tests_cleared_parts, result.cleared.map { pieceName(it) }.joinToString(", ")),
                stringResource(R.string.tests_failed_part, pieceName(result.failedAt)),
                result.reason?.let { stringResource(it) }).joinToString(" "), isError = true, paragraph)
            result.reason != null -> StatusText(stringResource(result.reason), isError = true, paragraph)
            else -> StatusText(stringResource(if (live) R.string.tests_cleared_live else R.string.tests_cleared), isError = false, paragraph)
        }
        Text(stringResource(R.string.tests_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        val c = counts?.getOrNull()
        when {
            counts == null -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            c == null -> StatusText(stringResource(R.string.tests_unreadable), isError = true, paragraph)
            else -> {
                SectionTitle(stringResource(R.string.tests_what))
                Section {
                    TestPart.entries.forEach { part ->
                        val pieces = part.pieces.filter { c.of(it) > 0 }
                        val chosen = pieces.filter { it in ticked }
                        // The module: ticked when any of its parts is; ticking it ticks every part that holds something.
                        CheckRow(partName(part), partCount(part, c), chosen.isNotEmpty(), enabled = !busy && pieces.isNotEmpty()) { on ->
                            sure = false
                            ticked = if (on) ticked + pieces else ticked - part.pieces.toSet()
                        }
                        // Its parts, right under it while it is ticked, so the owner keeps what they want.
                        if (part.pieces.size > 1 && chosen.isNotEmpty()) {
                            pieces.forEach { piece ->
                                CheckRow(pieceName(piece), pieceCount(piece, c), piece in ticked, enabled = !busy,
                                    modifier = Modifier.padding(start = 24.dp)) { on ->
                                    sure = false
                                    ticked = if (on) ticked + piece else ticked - piece
                                }
                            }
                        }
                    }
                }
                SectionTitle(stringResource(R.string.tests_real_use))
                Section {
                    CheckRow(stringResource(R.string.tests_live), stringResource(R.string.tests_live_help), live, !busy) { live = it; sure = false }
                }
                val total = c.total(ticked)
                if (!sure) {
                    Button(onClick = { sure = true }, enabled = !busy && (ticked.isNotEmpty() || live),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tests_clear)) }
                } else {
                    // Asked again with what it means, in one sentence, before anything is removed.
                    StatusText(when {
                        ticked.isEmpty() -> stringResource(R.string.tests_sure_live_only)
                        live -> pluralStringResource(R.plurals.tests_sure_and_live, total, total)
                        else -> pluralStringResource(R.plurals.tests_sure, total, total)
                    }, isError = true, paragraph)
                    Button(onClick = { sure = false; onClear(ticked, live); ticked = emptySet() }, enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tests_clear_yes)) }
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
    TestPart.PAST_HOLDERS -> R.string.tests_past_holders
})

/** A part's name; a module with one part is named as the module. */
@Composable
internal fun pieceName(piece: TestPiece): String = when (piece) {
    TestPiece.MEMBER_RECORDS -> stringResource(R.string.tests_piece_member_records)
    TestPiece.MEMBER_CHANGES -> stringResource(R.string.tests_piece_member_changes)
    TestPiece.MEMBER_LETTERS -> stringResource(R.string.tests_piece_member_letters)
    TestPiece.MEETINGS_HELD -> stringResource(R.string.tests_piece_meetings)
    TestPiece.MEETING_NOTICES -> stringResource(R.string.tests_piece_notices)
    TestPiece.FINANCE_ENTRIES -> stringResource(R.string.tests_piece_entries)
    TestPiece.FINANCE_REQUESTS -> stringResource(R.string.tests_piece_requests)
    TestPiece.FINANCE_BUDGETS -> stringResource(R.string.tests_piece_budgets)
    TestPiece.FINANCE_CONTACTS -> stringResource(R.string.tests_piece_contacts)
    TestPiece.FINANCE_STARTS -> stringResource(R.string.tests_piece_starts)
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
    }
}
