package mv.mns.ngo.ui.meetings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.SharedMeeting
import mv.mns.ngo.data.Vote
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken
import java.util.Calendar
import java.util.Locale

/**
 * A meeting held live in the app (owner, 2026-10-27). Everyone in the group sees it as it
 * happens, on one page that keeps its place as things change: who chairs it, the vote open now
 * (with For, Against and Abstain for those marked present, and how many have voted), the votes
 * taken, who is marked how, and the decisions. The one running it (a chair) marks attendance, opens
 * and closes votes, hands the chair over and ends it; the minute takers add decisions (and mark
 * attendance when the group says so). Ended, it becomes a draft record for the minute takers.
 */
@Composable
fun LiveMeetingArea(
    orgId: String,
    group: Group,
    meetingId: String,
    people: List<Pair<String, String>>,
    /** key -> email of those who use the app. */
    emails: Map<String, String>,
    rights: MeetingRights,
    actor: Actor,
    /** What the meeting shares with everyone once ended. */
    outsideOf: (Meeting) -> SharedMeeting,
    /** The number an official meeting gets when it ends ("2026/03"). */
    nextNumber: (Meeting) -> String,
    onBack: () -> Unit,
    source: MeetingsSource = MeetingsSource()
) {
    var meeting by remember { mutableStateOf<Meeting?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var voters by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    // A page opened from here: setting up a vote, a decision, handing over, or ending.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Decision?>(null) }
    var ending by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(meetingId) {
        source.watchMeeting(orgId, group.id, meetingId).collect { answer ->
            answer.fold({ meeting = it; problem = null }, { problem = messageForDatabaseError(it) })
        }
    }
    val m = meeting
    val openVote = m?.votes?.firstOrNull { it.id == m.openVote }
    // Who has voted in the vote open now (not how): said to everyone as it changes.
    LaunchedEffect(openVote?.id) {
        voters = emptySet()
        openVote?.let { v -> source.watchVoters(orgId, group.id, meetingId, v.id).collect { answer -> answer.getOrNull()?.let { voters = it } } }
    }
    fun act(done: Int?, action: suspend () -> ActionResult, then: () -> Unit = {}) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { done?.let { notice = Notice(it, isError = false) }; then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }
    fun change(done: Int? = null, history: String? = null, then: () -> Unit = {}, how: (Meeting) -> Meeting) =
        act(done, { source.changeLive(orgId, group, meetingId, actor, history, if (history == "meeting.ended") outsideOf else null, how) }, then)

    val runs = m != null && m.runner == rights.myEmail
    // The runner's phone closes a vote with a timer when its time is up.
    LaunchedEffect(m?.openVote, m?.openVoteEnds, runs) {
        val v = m ?: return@LaunchedEffect
        if (!runs || v.openVote.isEmpty() || v.openVoteEnds <= 0) return@LaunchedEffect
        delay((v.openVoteEnds - System.currentTimeMillis()).coerceAtLeast(0))
        act(R.string.live_vote_closed, { source.closeVote(orgId, group, meetingId, v.openVote, actor) })
    }

    if (m == null) {
        BackHandler(onBack = onBack)
        ClassicPage(top = { Heading(stringResource(R.string.live_heading, group.name)) }, rows = listOfNotNull(
            ClassicRow.Line("loading", problem?.let { stringResource(it) } ?: stringResource(R.string.working), error = problem != null, live = true),
            ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack)))
        return
    }
    val canMark = runs || (group.minuteTakersMarkAttendance && rights.isMinuteTaker)
    val canDecide = runs || rights.isMinuteTaker
    val myKey = emails.entries.firstOrNull { it.value == rights.myEmail }?.key
    val presentPeople = people.filter { it.first in m.present }

    editing?.let { d ->
        BackHandler { editing = null }
        DecisionPage(d, m.agenda, presentPeople.map { it.second }, shareable = m.official && m.audience == Meeting.EVERYONE,
            informal = !m.official, isNew = m.decisions.none { it.id == d.id }, canChange = !busy,
            onDone = { saved ->
                editing = null
                change(R.string.live_decision_saved) { now ->
                    now.copy(decisions = if (now.decisions.any { it.id == saved.id }) now.decisions.map { if (it.id == saved.id) saved else it }
                        else now.decisions + saved)
                }
            },
            onRemove = { editing = null; change { now -> now.copy(decisions = now.decisions.filter { it.id != d.id }) } },
            onCancel = { editing = null })
        return
    }
    if (page == PAGE_VOTE) {
        BackHandler { page = null }
        VoteSetupPage(m.agenda, presentPeople.map { it.second }, busy,
            onOpen = { vote, minutes ->
                page = null
                val ends = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
                change(R.string.live_vote_opened) { now ->
                    now.copy(votes = now.votes + vote, openVote = vote.id, openVoteSecret = vote.secret, openVoteEnds = ends)
                }
            },
            onCancel = { page = null })
        return
    }

    BackHandler(onBack = onBack)
    val said = notice
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true))
            said != null -> add(ClassicRow.Line("notice", said.spoken(), said.isError, live = true))
        }
        if (!m.live) {
            // Ended (or not started): said, and nothing more to do here.
            add(ClassicRow.Line("ended", stringResource(if (m.held) R.string.live_ended else R.string.live_not_started), live = true))
            add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
            return@buildList
        }
        add(ClassicRow.Line("state", stringResource(R.string.live_state, m.time, m.runnerName)))
        if (myKey != null) add(ClassicRow.Line("me", stringResource(R.string.live_you_are, markWords(m.markOf(myKey)))))
        m.joinLink?.takeIf { m.whereKind != Meeting.IN_PERSON }?.let { url ->
            add(ClassicRow.Action("join", stringResource(R.string.meeting_join_on, Minutes.serviceOf(url))) { runCatching { uriHandler.openUri(url) } })
        }

        // The vote open now: what it is about, how many have voted, and the buttons to vote.
        if (openVote != null) {
            add(ClassicRow.Heading("h-vote", stringResource(R.string.live_vote_open, openVote.about)))
            add(ClassicRow.Line("vote-about", listOfNotNull(
                openVote.proposedBy.ifBlank { null }?.let { stringResource(R.string.live_proposed_by, it) },
                openVote.secondedBy.ifBlank { null }?.let { stringResource(R.string.live_seconded_by, it) },
                stringResource(if (openVote.secret) R.string.live_vote_secret else R.string.live_vote_named),
                if (m.openVoteEnds > 0) stringResource(R.string.live_vote_closes_at, clock(m.openVoteEnds)) else null
            ).joinToString(". ")))
            add(ClassicRow.Line("vote-count", stringResource(R.string.live_voted_count, voters.size, m.presentEmails.size), live = true))
            when {
                rights.myEmail in voters -> add(ClassicRow.Line("voted", stringResource(R.string.live_you_voted)))
                rights.myEmail in m.presentEmails -> {
                    // The three look alike, so none is suggested over the others.
                    fun cast(choice: String) = act(R.string.live_vote_cast, {
                        source.castVote(orgId, group.id, meetingId, openVote, choice, people.firstOrNull { it.first == myKey }?.second ?: rights.myName, actor)
                    })
                    add(ClassicRow.Action("for", stringResource(R.string.live_vote_for), enabled = !busy) { cast(Vote.FOR) })
                    add(ClassicRow.Action("against", stringResource(R.string.live_vote_against), enabled = !busy) { cast(Vote.AGAINST) })
                    add(ClassicRow.Action("abstain", stringResource(R.string.live_vote_abstain), enabled = !busy) { cast(Vote.ABSTAIN) })
                }
                else -> add(ClassicRow.Line("not-present", stringResource(R.string.live_vote_present_only)))
            }
            if (runs) {
                add(ClassicRow.Action("close-vote", stringResource(R.string.live_vote_close), enabled = !busy) {
                    act(R.string.live_vote_closed, { source.closeVote(orgId, group, meetingId, openVote.id, actor) })
                })
            }
        } else if (runs) {
            // Only those present vote, so attendance comes first.
            if (m.present.isEmpty()) add(ClassicRow.Line("vote-first", stringResource(R.string.live_vote_attendance_first)))
            else add(ClassicRow.Action("open-vote", stringResource(R.string.live_vote_new), ClassicRow.FILLED, enabled = !busy) { page = PAGE_VOTE })
        }

        // Votes taken, each with its count; one not yet made a decision can be, in one tap.
        val closed = m.votes.filter { it.id != m.openVote }
        if (closed.isNotEmpty()) {
            add(ClassicRow.Heading("h-votes", pluralStringResource(R.plurals.live_votes_count, closed.size, closed.size)))
            closed.forEach { v ->
                add(ClassicRow.Line("v-${v.id}", stringResource(R.string.live_vote_result, v.about, v.inFavour, v.against, v.abstained,
                    stringResource(if (v.passed) R.string.decision_passed else R.string.decision_not_passed))))
                if (canDecide && v.decision.isEmpty()) {
                    add(ClassicRow.Action("vd-${v.id}", stringResource(R.string.live_vote_to_decision, v.about), enabled = !busy) {
                        val decision = v.toDecision()
                        change(R.string.live_decision_saved) { now ->
                            now.copy(decisions = now.decisions + decision, votes = now.votes.map { if (it.id == v.id) it.copy(decision = decision.id) else it })
                        }
                    })
                }
            }
        }

        // Attendance: everyone sees the marks; those who may, mark each person in one list.
        val counts = people.groupingBy { m.markOf(it.first) }.eachCount()
        add(ClassicRow.Heading("h-attendance", stringResource(R.string.live_attendance, counts[Meeting.PRESENT] ?: 0, counts[Meeting.LATE] ?: 0,
            counts[Meeting.APOLOGIES] ?: 0, counts[Meeting.ABSENT] ?: 0, counts[Meeting.NOT_MARKED] ?: 0)))
        if (canMark && (counts[Meeting.NOT_MARKED] ?: 0) > 0) {
            add(ClassicRow.Action("all-present", stringResource(R.string.live_mark_rest_present), enabled = !busy) {
                change { now -> people.map { it.first }.filter { now.markOf(it) == Meeting.NOT_MARKED }.fold(now) { acc, key -> acc.marked(key, Meeting.PRESENT, emails) } }
            })
        }
        val marks = listOf(Meeting.PRESENT, Meeting.LATE, Meeting.APOLOGIES, Meeting.ABSENT, Meeting.NOT_MARKED)
        val markNames = marks.map { it to markWords(it) }
        people.forEach { (key, name) ->
            if (canMark) add(ClassicRow.Choice("p-$key", name, markNames, m.markOf(key)) { mark -> change { now -> now.marked(key, mark, emails) } })
            else add(ClassicRow.Line("p-$key", "$name: ${markWords(m.markOf(key))}"))
        }

        // Decisions, as they are made.
        add(ClassicRow.Heading("h-decisions", pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)))
        m.decisions.forEachIndexed { index, d ->
            if (canDecide) add(ClassicRow.Item("d-${d.id}", "${index + 1}. ${d.text}", null, stringResource(R.string.org_open)) { editing = d })
            else add(ClassicRow.Line("d-${d.id}", "${index + 1}. ${d.text}"))
        }
        if (canDecide) add(ClassicRow.Action("add-decision", stringResource(R.string.decision_add), enabled = !busy) { editing = Decision(Decision.newId(), "") })

        // The chair's own: hand over, end.
        if (runs) {
            val others = presentPeople.filter { (rights.chairKeys.isEmpty() || it.first in rights.chairKeys) && emails[it.first] != null &&
                emails[it.first] != rights.myEmail }
            if (others.isNotEmpty()) {
                add(ClassicRow.Choice("hand-over", stringResource(R.string.live_hand_over), others.map { it.first to it.second }, null) { key ->
                    val name = others.firstOrNull { it.first == key }?.second.orEmpty()
                    change(R.string.live_handed_over) { now -> now.copy(runner = emails[key].orEmpty(), runnerName = name) }
                })
            }
            if (!ending) {
                add(ClassicRow.Action("end", stringResource(R.string.live_end), ClassicRow.DANGER, enabled = !busy) { ending = true })
            } else {
                // No decisions yet: said before it ends, so they can still be added.
                add(ClassicRow.Line("end-confirm", stringResource(if (m.decisions.isEmpty()) R.string.live_end_no_decisions else R.string.live_end_confirm),
                    error = m.decisions.isEmpty(), live = true))
                if (m.decisions.isEmpty()) add(ClassicRow.Action("end-add", stringResource(R.string.decision_add)) { ending = false; editing = Decision(Decision.newId(), "") })
                add(ClassicRow.Action("end-yes", stringResource(if (m.decisions.isEmpty()) R.string.live_end_anyway else R.string.live_end_yes),
                    ClassicRow.DANGER, enabled = !busy) {
                    ending = false
                    change(R.string.live_ended_done, history = "meeting.ended") { now ->
                        val ended = now.copy(live = false, held = true, endTime = clockNow(), runner = "", runnerName = "", openVote = "",
                            openVoteEnds = 0, votes = now.votes.map { it.copy(open = false) }, total = people.size,
                            status = if (rights.noApproval) Meeting.APPROVED else Meeting.DRAFT)
                        if (ended.official && ended.number.isBlank()) ended.copy(number = nextNumber(ended)) else ended
                    }
                })
                add(ClassicRow.Action("end-no", stringResource(R.string.live_end_not_yet)) { ending = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.live_leave), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.live_heading, group.name)) }, rows = rows)
}

/** "Present", "Came late", "Sent apologies", "Absent", "Not marked yet". */
@Composable
private fun markWords(mark: String): String = stringResource(when (mark) {
    Meeting.PRESENT -> R.string.live_mark_present
    Meeting.LATE -> R.string.live_mark_late
    Meeting.APOLOGIES -> R.string.live_mark_apologies
    Meeting.ABSENT -> R.string.live_mark_absent
    else -> R.string.live_mark_not_marked
})

/** The time now as stored, "20:31". */
internal fun clockNow(): String = Calendar.getInstance().let { "%02d:%02d".format(Locale.ROOT, it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE)) }

/** A moment (milliseconds) as a time of day, "20:45". */
private fun clock(millis: Long): String = Calendar.getInstance().apply { timeInMillis = millis }
    .let { "%02d:%02d".format(Locale.ROOT, it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE)) }

/**
 * Opening a vote: what it is about (an agenda item, its words tidied as needed, or a few words),
 * who proposed and seconded it (from those present), named or secret, and a timer if wanted.
 */
@Composable
private fun VoteSetupPage(agenda: List<String>, present: List<String>, busy: Boolean, onOpen: (Vote, Int) -> Unit, onCancel: () -> Unit) {
    var vote by remember { mutableStateOf(Vote(Vote.newId(), "")) }
    var minutes by rememberSaveable { mutableStateOf(0) }
    var aboutError by remember { mutableStateOf(false) }
    val who = listOf("" to stringResource(R.string.decision_not_said)) + present.map { it to it }
    Page(top = { Heading(stringResource(R.string.live_vote_new)) }) {
        Section {
            if (agenda.isNotEmpty()) {
                DropDownChoice(stringResource(R.string.decision_agenda_item), listOf("-1" to stringResource(R.string.decision_no_item)) +
                    agenda.mapIndexed { index, item -> index.toString() to "${index + 1}. $item" }, vote.agendaItem.toString(), !busy) { chosen ->
                    val item = chosen.toInt()
                    vote = vote.copy(agendaItem = item, about = vote.about.ifBlank { agenda.getOrNull(item).orEmpty() })
                    aboutError = false
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.padding(16.dp)) {
                TextInput(vote.about, { vote = vote.copy(about = it); aboutError = false }, stringResource(R.string.live_vote_about), kind = InputKind.Lines,
                    error = if (aboutError) stringResource(R.string.error_vote_about) else null, help = stringResource(R.string.live_vote_about_help), enabled = !busy)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.decision_proposed_by), who, vote.proposedBy, !busy) { vote = vote.copy(proposedBy = it) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.decision_seconded_by), who, vote.secondedBy, !busy) { vote = vote.copy(secondedBy = it) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.live_vote_how), listOf("named" to stringResource(R.string.live_vote_named),
                "secret" to stringResource(R.string.live_vote_secret)), if (vote.secret) "secret" else "named", !busy) { vote = vote.copy(secret = it == "secret") }
            Text(stringResource(if (vote.secret) R.string.live_vote_secret_help else R.string.live_vote_named_help), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.live_vote_timer), listOf(0, 1, 2, 5, 10).map { n ->
                n.toString() to (if (n == 0) stringResource(R.string.live_vote_no_timer) else pluralStringResource(R.plurals.live_vote_minutes, n, n))
            }, minutes.toString(), !busy) { minutes = it.toInt() }
        }
        StatusText(stringResource(R.string.live_vote_present_only), isError = false, Modifier.padding(horizontal = 4.dp))
        Button(onClick = { if (vote.about.isBlank()) aboutError = true else onOpen(vote.copy(about = vote.about.trim()), minutes) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.live_vote_open_button)) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

private const val PAGE_VOTE = "vote"
