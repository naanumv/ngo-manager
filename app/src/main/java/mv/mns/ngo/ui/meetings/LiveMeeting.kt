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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Discussed
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.SharedMeeting
import mv.mns.ngo.data.Vote
import mv.mns.ngo.data.VoteOption
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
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
    source: MeetingsSource = MeetingsSource(),
    /** At a joint meeting: each committee (id to name) with its people's keys, for a vote of one committee's members. */
    committees: List<Triple<String, String, Set<String>>> = emptyList(),
    /** How many each committee (by id) needs present now; kept with the meeting when it ends. */
    quorums: Map<String, Int> = emptyMap()
) {
    var meeting by remember { mutableStateOf<Meeting?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var voters by remember { mutableStateOf<Set<String>>(emptySet()) }
    // A named vote's choices so far, counted live for everyone (owner, 2026-12-18: as on a parliament's screen).
    var choices by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    // A page opened from here: setting up a vote, a decision, handing over, or ending.
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Decision?>(null) }
    var noting by remember { mutableStateOf<Discussed?>(null) }
    var ending by rememberSaveable { mutableStateOf(false) }
    // The chair person chosen to hand over to, before it is confirmed (key, name).
    var handingTo by remember { mutableStateOf<Pair<String, String>?>(null) }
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
    // Those who checked themselves in (emails), each on their own record (see MeetingsSource.checkIn).
    var checkedIn by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(meetingId) {
        source.watchCheckIns(orgId, group.id, meetingId).collect { answer -> answer.getOrNull()?.let { checkedIn = it } }
    }
    LaunchedEffect(openVote?.id) {
        choices = emptyList()
        openVote?.takeIf { !it.secret }?.let { v ->
            source.watchNamedChoices(orgId, group.id, meetingId, v.id).collect { answer -> answer.getOrNull()?.let { choices = it } }
        }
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
        ClassicPage(top = { Heading(stringResource(R.string.live_heading, group.shownName)) }, rows = listOfNotNull(
            ClassicRow.Line("loading", problem?.let { stringResource(it) } ?: stringResource(R.string.working), error = problem != null, live = true),
            ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack)))
        return
    }
    val canMark = runs || (group.minuteTakersMarkAttendance && rights.isMinuteTaker)
    // The one running it marks those who checked themselves in, still unmarked, as present: from one phone only, all in
    // one step, so a hall checking in at once never fights over the meeting's record (AGM, 2026-12-29).
    val keyOfEmail = emails.entries.associate { (k, e) -> e to k }
    val toMark = if (runs) checkedIn.mapNotNull { keyOfEmail[it] }.filter { k -> m.markOf(k) == Meeting.NOT_MARKED && people.any { it.first == k } } else emptyList()
    LaunchedEffect(toMark) {
        // Quietly, without holding the runner's buttons or clearing what they were just told; tried again on the next check-in.
        if (toMark.isNotEmpty() && m.live) source.changeLive(orgId, group, meetingId, actor) { now ->
            toMark.filter { now.markOf(it) == Meeting.NOT_MARKED }.fold(now) { acc, k -> acc.marked(k, Meeting.PRESENT, emails) } }
    }
    val canDecide = runs || rights.isMinuteTaker
    val myKey = emails.entries.firstOrNull { it.value == rights.myEmail }?.key
    val presentPeople = people.filter { it.first in m.present }

    noting?.let { n ->
        BackHandler { noting = null }
        DiscussedPage(n, m.agenda, isNew = m.discussed.none { it.id == n.id }, canChange = !busy, joint = m.jointWith.isNotEmpty(),
            onDone = { saved ->
                noting = null
                change(R.string.live_noted_saved) { now ->
                    now.copy(discussed = if (now.discussed.any { it.id == saved.id }) now.discussed.map { if (it.id == saved.id) saved else it }
                        else now.discussed + saved)
                }
            },
            onRemove = { noting = null; change { now -> now.copy(discussed = now.discussed.filter { it.id != n.id }) } },
            onCancel = { noting = null })
        return
    }
    editing?.let { d ->
        BackHandler { editing = null }
        DecisionPage(d, m.agenda, presentPeople.map { it.second }, shareable = m.official && m.audience == Meeting.EVERYONE,
            reportYear = if (m.kind == Meeting.ANNUAL && m.date.length >= 4) ((m.date.take(4).toIntOrNull() ?: 1) - 1).toString() else "",
            informal = !m.official, isNew = m.decisions.none { it.id == d.id }, canChange = !busy, abstain = group.offerAbstain,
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
        VoteSetupPage(m.agenda, presentPeople.map { it.second }, group.offerAbstain, busy, committees.map { it.first to it.second },
            onOpen = { vote, minutes ->
                page = null
                val ends = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
                // One committee's members present vote: their emails, as the database rules check (none: everyone present).
                val voters = committees.firstOrNull { it.first == vote.committee }?.third
                change(R.string.live_vote_opened) { now ->
                    now.copy(votes = now.votes + vote, openVote = vote.id, openVoteSecret = vote.secret, openVoteEnds = ends,
                        openVoteChoices = vote.choices,
                        openVoteEmails = voters?.let { keys -> now.present.filter { it in keys }.mapNotNull { emails[it] } }.orEmpty())
                }
            },
            onCancel = { page = null })
        return
    }

    BackHandler(onBack = onBack)
    ChairRequestDialog(m, rights.myEmail, runs, busy,
        onAccept = { offer ->
            val myName = people.firstOrNull { it.first == myKey }?.second ?: rights.myName
            if (offer) change(R.string.live_you_chair) { now -> if (now.chairOfferTo == rights.myEmail) now.takenBy(rights.myEmail, myName) else now }
            else change(R.string.live_handed_over) { now -> if (now.chairAskedBy.isNotEmpty()) now.takenBy(now.chairAskedBy, now.chairAskedByName) else now }
        },
        onDecline = { offer ->
            change { now -> if (offer) now.copy(chairOfferTo = "", chairOfferToName = "") else now.copy(chairAskedBy = "", chairAskedByName = "") }
        })
    val said = notice
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            said != null -> add(ClassicRow.Line("notice", said.spoken(), said.isError, live = true))
        }
        if (!m.live) {
            // Ended (or not started): said, and nothing more to do here.
            add(ClassicRow.Line("ended", stringResource(if (m.held) R.string.live_ended else R.string.live_not_started), live = true))
            add(ClassicRow.Action("back", stringResource(R.string.meeting_back), onClick = onBack))
            return@buildList
        }
        add(ClassicRow.Line("state", liveState(m), tone = ClassicRow.WAIT, live = true))
        // The meeting at a glance, as on a held meeting's page (owner, 2026-12-28: the live page lacked it): updated as
        // people are marked and things are discussed and decided.
        val presentNow = people.count { m.markOf(it.first) == Meeting.PRESENT || m.markOf(it.first) == Meeting.LATE }
        add(ClassicRow.Figures("figures", listOf(
            ClassicRow.Figure(stringResource(R.string.meeting_fig_present), stringResource(R.string.meeting_fig_of, presentNow, people.size)),
            ClassicRow.Figure(stringResource(R.string.meeting_fig_discussed), m.discussed.size.toString()),
            ClassicRow.Figure(stringResource(R.string.meeting_fig_decisions), m.decisions.size.toString()))))
        // Still open from an earlier day, its chair away (owner, 2026-10-31: the chair was handed
        // to someone who then fell ill): another chair takes it, to end it.
        if (!runs && rights.canStart && m.date < Conditions.today() && m.chairOfferTo.isEmpty()) {
            add(ClassicRow.Line("stuck", stringResource(R.string.live_stuck), live = true))
            add(ClassicRow.Action("take", stringResource(R.string.live_take_chair), enabled = !busy) {
                val myName = people.firstOrNull { it.first == myKey }?.second ?: rights.myName
                change(R.string.live_you_chair, history = "meeting.taken") { now -> now.takenBy(rights.myEmail, myName) }
            })
        }
        if (myKey != null) add(ClassicRow.Line("me", stringResource(R.string.live_you_are, markWords(m.markOf(myKey)))))
        m.joinLink?.takeIf { m.whereKind != Meeting.IN_PERSON }?.let { url ->
            // The first thing one does at an online meeting: the main button.
            add(ClassicRow.Action("join", stringResource(R.string.meeting_join_on, Minutes.serviceOf(url)), ClassicRow.FILLED) { runCatching { uriHandler.openUri(url) } })
        }

        // The vote open now: what it is about, how many have voted, and the buttons to vote.
        if (openVote != null) {
            add(ClassicRow.Heading("h-vote", stringResource(R.string.live_vote_open, openVote.about)))
            add(ClassicRow.Line("vote-about", listOfNotNull(
                if (openVote.betweenOptions) stringResource(R.string.live_vote_options, openVote.options.map { o ->
                    if (o.proposedBy.isBlank()) o.text else stringResource(R.string.live_option_by, o.text, o.proposedBy) }.joinToString(", ")) else null,
                openVote.proposedBy.ifBlank { null }?.let { stringResource(R.string.live_proposed_by, it) },
                openVote.secondedBy.ifBlank { null }?.let { stringResource(R.string.live_seconded_by, it) },
                stringResource(if (openVote.secret) R.string.live_vote_secret else R.string.live_vote_named),
                if (m.openVoteEnds > 0) stringResource(R.string.live_vote_closes_at, clock(m.openVoteEnds)) else null
            ).joinToString(". ")))
            if (openVote.committeeName.isNotEmpty()) add(ClassicRow.Line("vote-who", stringResource(R.string.live_vote_by_committee, openVote.committeeName)))
            add(ClassicRow.Line("vote-count", stringResource(R.string.live_voted_count, voters.size,
                m.openVoteEmails.ifEmpty { m.presentEmails }.size), live = true))
            // A named vote's count so far, said as it changes. A secret vote's is given only when it closes: counted live,
            // each change would show the choice of whoever just voted.
            if (!openVote.secret && choices.isNotEmpty()) {
                val sofar = Vote.counted(openVote, choices)
                add(ClassicRow.Line("vote-so-far", if (openVote.betweenOptions) listOfNotNull(
                    stringResource(R.string.decision_by_choice_words, sofar.options.joinToString(", ") { "${it.text} ${it.votes}" }),
                    if (sofar.abstained > 0) pluralStringResource(R.plurals.decision_abstained_count, sofar.abstained, sofar.abstained) else null
                ).joinToString(" ") else stringResource(R.string.decision_by_vote_words, sofar.inFavour, sofar.against, sofar.abstained), live = true))
            }
            when {
                rights.myEmail in voters -> add(ClassicRow.Line("voted", stringResource(R.string.live_you_voted)))
                rights.myEmail in m.openVoteEmails.ifEmpty { m.presentEmails } -> {
                    // The buttons look alike, so none is suggested over the others.
                    fun cast(choice: String) = act(R.string.live_vote_cast, {
                        source.castVote(orgId, group.id, meetingId, openVote, choice, people.firstOrNull { it.first == myKey }?.second ?: rights.myName, actor)
                    })
                    if (openVote.betweenOptions) {
                        openVote.options.forEachIndexed { index, o ->
                            add(ClassicRow.Action("o-$index", stringResource(R.string.live_vote_option, o.text), enabled = !busy) { cast(Vote.optionId(index)) })
                        }
                    } else {
                        add(ClassicRow.Action("for", stringResource(R.string.live_vote_for), enabled = !busy) { cast(Vote.FOR) })
                        add(ClassicRow.Action("against", stringResource(R.string.live_vote_against), enabled = !busy) { cast(Vote.AGAINST) })
                    }
                    if (openVote.abstain) add(ClassicRow.Action("abstain", stringResource(R.string.live_vote_abstain), enabled = !busy) { cast(Vote.ABSTAIN) })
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
                add(ClassicRow.Line("v-${v.id}", if (v.betweenOptions) "${v.about}: ${choiceWords(v.options, v.abstained)}"
                    else stringResource(R.string.live_vote_result, v.about, v.inFavour, v.against, v.abstained,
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
        // Checking oneself in: anyone of the group who uses the app and is not marked yet (AGM, 2026-12-29).
        if (myKey != null && m.live && people.any { it.first == myKey }) when {
            m.markOf(myKey) != Meeting.NOT_MARKED -> Unit
            rights.myEmail in checkedIn -> add(ClassicRow.Line("checked-in", stringResource(R.string.live_checked_in_waiting)))
            else -> add(ClassicRow.Action("check-in", stringResource(R.string.live_check_in), ClassicRow.FILLED, enabled = !busy) {
                act(R.string.live_checked_in, { source.checkIn(orgId, group.id, meetingId, actor) })
            })
        }
        // Whether enough are here, as it changes: each committee's own at a joint meeting (counted from its people).
        val counted = if (committees.isEmpty()) listOf(Triple(group.id, group.name, people.map { it.first }.toSet())) else committees
        counted.forEach { (id, name, keys) ->
            val needed = quorums[id] ?: 0
            val here = keys.count { it in m.present }
            quorumLine(here, needed)?.let { line ->
                add(ClassicRow.Line("quorum-$id", if (committees.isEmpty()) line else stringResource(R.string.meeting_joint_group_line, name, line),
                    tone = if (here >= needed) ClassicRow.GOOD else ClassicRow.WARN))
            }
        }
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

        // Discussed or noted, as the meeting goes (reviewer, 2026-12-21), only for those who record it.
        if (canDecide) {
            add(ClassicRow.Heading("h-discussed", pluralStringResource(R.plurals.meeting_discussed_count, m.discussed.size, m.discussed.size)))
            m.discussed.forEachIndexed { index, n ->
                add(ClassicRow.Item("n-${n.id}", Meeting.agendaLine(index, n.title), n.notes.ifBlank { null }, stringResource(R.string.org_open)) { noting = n })
            }
            add(ClassicRow.Action("add-discussed", stringResource(R.string.discussed_add), enabled = !busy) { noting = Discussed(Discussed.newId(), "") })
        }

        // Decisions, as they are made.
        add(ClassicRow.Heading("h-decisions", pluralStringResource(R.plurals.meeting_decisions_count, m.decisions.size, m.decisions.size)))
        m.decisions.forEachIndexed { index, d ->
            if (canDecide) add(ClassicRow.Item("d-${d.id}", numbered(index, d.text), null, stringResource(R.string.org_open)) { editing = d })
            else add(ClassicRow.Line("d-${d.id}", numbered(index, d.text)))
        }
        if (canDecide) add(ClassicRow.Action("add-decision", stringResource(R.string.decision_add), enabled = !busy) { editing = Decision(Decision.newId(), "") })

        // Handing the chair over: it changes only when the one asked accepts (owner, 2026-10-27).
        val myName = people.firstOrNull { it.first == myKey }?.second ?: rights.myName
        when {
            // Offered to me: accept or decline (a dialog says it too).
            m.chairOfferTo == rights.myEmail -> {
                add(ClassicRow.Line("offer", stringResource(R.string.live_offered_to_you, m.runnerName), live = true))
                add(ClassicRow.Action("offer-yes", stringResource(R.string.live_accept_chair), ClassicRow.FILLED, enabled = !busy) {
                    change(R.string.live_you_chair) { now -> if (now.chairOfferTo == rights.myEmail) now.takenBy(rights.myEmail, myName) else now }
                })
                add(ClassicRow.Action("offer-no", stringResource(R.string.live_decline), enabled = !busy) {
                    change { now -> now.copy(chairOfferTo = "", chairOfferToName = "") }
                })
            }
            runs && m.chairOfferTo.isNotEmpty() -> {
                add(ClassicRow.Line("offer-waiting", stringResource(R.string.live_offer_waiting, m.chairOfferToName), live = true))
                add(ClassicRow.Action("offer-back", stringResource(R.string.live_offer_withdraw), enabled = !busy) {
                    change { now -> now.copy(chairOfferTo = "", chairOfferToName = "") }
                })
            }
        }
        when {
            // Asked by a chair present: give it (the runner's answer is the confirmation) or decline.
            runs && m.chairAskedBy.isNotEmpty() -> {
                add(ClassicRow.Line("asked", stringResource(R.string.live_asked_you, m.chairAskedByName), live = true))
                add(ClassicRow.Action("asked-yes", stringResource(R.string.live_give_chair, m.chairAskedByName), ClassicRow.FILLED, enabled = !busy) {
                    change(R.string.live_handed_over) { now -> if (now.chairAskedBy.isNotEmpty()) now.takenBy(now.chairAskedBy, now.chairAskedByName) else now }
                })
                add(ClassicRow.Action("asked-no", stringResource(R.string.live_decline), enabled = !busy) {
                    change { now -> now.copy(chairAskedBy = "", chairAskedByName = "") }
                })
            }
            m.chairAskedBy == rights.myEmail -> {
                add(ClassicRow.Line("ask-waiting", stringResource(R.string.live_ask_waiting, m.runnerName), live = true))
                add(ClassicRow.Action("ask-back", stringResource(R.string.live_ask_withdraw), enabled = !busy) {
                    change { now -> now.copy(chairAskedBy = "", chairAskedByName = "") }
                })
            }
            // A chair present who is not running it may ask for the chair (a president back from a break).
            !runs && rights.canStart && rights.myEmail in m.presentEmails && m.chairAskedBy.isEmpty() && m.chairOfferTo.isEmpty() ->
                add(ClassicRow.Action("ask", stringResource(R.string.live_ask_chair), enabled = !busy) {
                    change(R.string.live_asked) { now -> now.copy(chairAskedBy = rights.myEmail, chairAskedByName = myName) }
                })
        }

        // The chair's own: hand over, end.
        if (runs) {
            val others = presentPeople.filter { (rights.chairKeys.isEmpty() || it.first in rights.chairKeys) && emails[it.first] != null &&
                emails[it.first] != rights.myEmail }
            val choosing = handingTo
            if (choosing != null) {
                // Said before it happens: the other person must accept; until then this person chairs.
                add(ClassicRow.Line("hand-confirm", stringResource(R.string.live_hand_over_confirm, choosing.second), live = true))
                add(ClassicRow.Action("hand-yes", stringResource(R.string.live_offer_yes), ClassicRow.FILLED, enabled = !busy) {
                    handingTo = null
                    change(R.string.live_offer_sent) { now -> now.copy(chairOfferTo = emails[choosing.first].orEmpty(), chairOfferToName = choosing.second) }
                })
                add(ClassicRow.Action("hand-no", stringResource(R.string.cancel)) { handingTo = null })
            } else if (others.isNotEmpty() && m.chairOfferTo.isEmpty() && m.chairAskedBy.isEmpty()) {
                add(ClassicRow.Choice("hand-over", stringResource(R.string.live_hand_over), others.map { it.first to it.second }, null) { key ->
                    handingTo = others.firstOrNull { it.first == key }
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
                            openVoteEnds = 0, votes = now.votes.map { it.copy(open = false) }, total = people.size, quorums = quorums,
                            status = if (rights.noApproval) Meeting.APPROVED else Meeting.DRAFT)
                        if (ended.official && ended.number.isBlank()) ended.copy(number = nextNumber(ended)) else ended
                    }
                })
                add(ClassicRow.Action("end-no", stringResource(R.string.live_end_not_yet)) { ending = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.live_leave), ClassicRow.QUIET, onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.live_heading, group.shownName)) }, rows = rows)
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

/** "Started at 09:30. Chaired by Ali.", with the day when it was not today. */
@Composable
internal fun liveState(m: Meeting): String = if (m.date == Conditions.today()) stringResource(R.string.live_state, m.time, m.runnerName)
    else stringResource(R.string.live_state_day, Dates.shown(m.date), m.time, m.runnerName)

/** [m] chaired from now on by [email] ([name]), with any offer or request answered. */
private fun Meeting.takenBy(email: String, name: String) =
    copy(runner = email, runnerName = name, chairOfferTo = "", chairOfferToName = "", chairAskedBy = "", chairAskedByName = "")

/**
 * The chair offered to this person, or asked of them (they run it): a dialog, so it is heard at
 * once wherever they are on the page; the same answers are on the page. It closes by itself when
 * the request is answered or taken back.
 */
@Composable
private fun ChairRequestDialog(m: Meeting, myEmail: String, runs: Boolean, busy: Boolean, onAccept: (Boolean) -> Unit, onDecline: (Boolean) -> Unit) {
    val context = LocalContext.current
    val offer = m.chairOfferTo == myEmail
    val asked = runs && m.chairAskedBy.isNotEmpty()
    val title = when {
        offer -> stringResource(R.string.live_offered_to_you, m.runnerName)
        asked -> stringResource(R.string.live_asked_you, m.chairAskedByName)
        else -> null
    }
    val yes = if (offer) stringResource(R.string.live_accept_chair) else stringResource(R.string.live_give_chair, m.chairAskedByName)
    val no = stringResource(R.string.live_decline)
    val requestKey = if (offer) "offer-${m.runner}" else if (asked) "ask-${m.chairAskedBy}" else null
    DisposableEffect(requestKey) {
        val dialog = if (title != null && !busy) mv.mns.ngo.ui.Dialogs.builder(context)
            .setMessage(title)
            .setPositiveButton(yes) { _, _ -> onAccept(offer) }
            .setNegativeButton(no) { _, _ -> onDecline(offer) }
            .show() else null
        onDispose { dialog?.dismiss() }
    }
}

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
private fun VoteSetupPage(agenda: List<String>, present: List<String>, abstain: Boolean, busy: Boolean,
                          /** At a joint meeting, the committees (id to name) whose members alone may vote; empty otherwise. */
                          committees: List<Pair<String, String>>, onOpen: (Vote, Int) -> Unit, onCancel: () -> Unit) {
    var vote by remember { mutableStateOf(Vote(Vote.newId(), "", abstain = abstain)) }
    var minutes by rememberSaveable { mutableStateOf(0) }
    var aboutError by remember { mutableStateOf(false) }
    var optionsError by remember { mutableStateOf(false) }
    // Typed as options while setting up; empty ones are left out when it opens.
    var options by remember { mutableStateOf(listOf(VoteOption(""), VoteOption(""))) }
    var betweenOptions by rememberSaveable { mutableStateOf(false) }
    val who = listOf("" to stringResource(R.string.decision_not_said)) + present.map { it to it }
    Page(top = { Heading(stringResource(R.string.live_vote_new)) }) {
        Section {
            if (agenda.isNotEmpty()) {
                DropDownChoice(stringResource(R.string.decision_agenda_item), listOf("-1" to stringResource(R.string.decision_no_item)) +
                    agenda.mapIndexed { index, item -> index.toString() to Meeting.agendaLine(index, item) }, vote.agendaItem.toString(), !busy) { chosen ->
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
            // Who votes, at a joint meeting only: everyone present, or one committee's members present.
            if (committees.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.live_vote_who), listOf("" to stringResource(R.string.live_vote_who_all)) +
                    committees.map { (id, name) -> id to stringResource(R.string.live_vote_who_committee, name) }, vote.committee, !busy) { id ->
                    vote = vote.copy(committee = id, committeeName = committees.firstOrNull { it.first == id }?.second.orEmpty())
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.live_vote_kind), listOf("yes" to stringResource(R.string.live_vote_kind_for_against),
                "options" to stringResource(R.string.live_vote_kind_options)), if (betweenOptions) "options" else "yes", !busy) {
                betweenOptions = it == "options"; optionsError = false
            }
            if (!betweenOptions) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.decision_proposed_by), who, vote.proposedBy, !busy) { vote = vote.copy(proposedBy = it) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropDownChoice(stringResource(R.string.decision_seconded_by), who, vote.secondedBy, !busy) { vote = vote.copy(secondedBy = it) }
            }
        }
        if (betweenOptions) {
            SectionTitle(stringResource(R.string.live_vote_options_heading))
            options.forEachIndexed { index, option -> key(index) {
                val n = index + 1
                fun changed(o: VoteOption) { options = options.mapIndexed { i, old -> if (i == index) o else old }; optionsError = false }
                Section {
                    Column(Modifier.padding(16.dp)) {
                        TextInput(option.text, { changed(option.copy(text = it)) }, stringResource(R.string.decision_option, n),
                            error = if (optionsError && option.text.isBlank()) stringResource(R.string.error_option_text) else null, enabled = !busy)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DropDownChoice(stringResource(R.string.decision_option_proposed, n), who, option.proposedBy, !busy) { changed(option.copy(proposedBy = it)) }
                    if (options.size > 2) {
                        TextButton(onClick = { options = options.filterIndexed { i, _ -> i != index } },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.decision_option_remove, n)) }
                    }
                }
            } }
            if (options.size < Vote.MOST_OPTIONS) {
                OutlinedButton(onClick = { options = options + VoteOption("") }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.decision_option_add))
                }
            } else {
                StatusText(stringResource(R.string.live_vote_options_most, Vote.MOST_OPTIONS), isError = false, Modifier.padding(horizontal = 4.dp))
            }
        }
        Section {
            // Secret votes are offered again once a server counts them (security review 2026-12-18: counted on the
            // phones, the database tells each voter the new total, so the next voter can work out the last one's choice).
            // Until then every new vote is named, and says so.
            Text(stringResource(R.string.live_vote_named_help), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DropDownChoice(stringResource(R.string.live_vote_timer), listOf(0, 1, 2, 5, 10).map { n ->
                n.toString() to (if (n == 0) stringResource(R.string.live_vote_no_timer) else pluralStringResource(R.plurals.live_vote_minutes, n, n))
            }, minutes.toString(), !busy) { minutes = it.toInt() }
        }
        StatusText(stringResource(R.string.live_vote_present_only), isError = false, Modifier.padding(horizontal = 4.dp))
        Button(onClick = {
            val filled = options.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
            when {
                vote.about.isBlank() -> aboutError = true
                betweenOptions && filled.size < 2 -> optionsError = true
                else -> onOpen(vote.copy(about = vote.about.trim(), options = if (betweenOptions) filled else emptyList(),
                    proposedBy = if (betweenOptions) "" else vote.proposedBy, secondedBy = if (betweenOptions) "" else vote.secondedBy), minutes)
            }
        }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.live_vote_open_button)) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

private const val PAGE_VOTE = "vote"
