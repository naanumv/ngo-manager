package mv.mns.ngo.ui.quizzes

import mv.mns.ngo.ui.forWords
import mv.mns.ngo.ui.inOwnDirection
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Match
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizAnswer
import mv.mns.ngo.data.QuizGiven
import mv.mns.ngo.data.QuizKey
import mv.mns.ngo.data.QuizMath
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.data.QuizSource
import mv.mns.ngo.data.QuizStanding
import mv.mns.ngo.data.SelfServiceSource
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.TimeChoice
import mv.mns.ngo.ui.spoken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Place {
    data object List : Place
    data class Run(val id: String) : Place
    /** Making or changing a quiz; [importing]: starting with questions from a document. */
    data class Edit(val id: String, val importing: Boolean = false) : Place
    data class Answer(val id: String) : Place
    data class Results(val id: String) : Place
    data class Check(val id: String) : Place
    /** Seeing it as those answering will, before it opens: nothing is sent. */
    data class Preview(val id: String) : Place
}

/**
 * Quizzes (owner, 2026-12-28): everyone answers what asks them, question by question as each opens, and sees the right
 * answers, their score and the winners once they are out; those who run quizzes make them in a few plain choices, open
 * and close them, check written answers and read every result. Every page is live and follows the clock, so a question
 * opening or closing, a fix to a question, or results coming out show at once.
 */
@Composable
fun QuizzesArea(membership: Membership, actor: Actor, myName: String, onBack: () -> Unit,
                source: QuizSource = QuizSource(), groupsSource: GroupsSource = GroupsSource(),
                /** A document shared in as quiz questions: a new quiz starts with them. */
                startShared: Pair<String, String>? = null) {
    val orgId = membership.orgId
    val runs = membership.can(Permission.ManageQuizzes.id)
    var mine by remember { mutableStateOf<List<Quiz>?>(null) }
    var all by remember { mutableStateOf<List<Quiz>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    LaunchedEffect(orgId) { source.watchForMe(orgId, actor.email).collect { r -> mine = r.getOrNull() ?: mine.orEmpty() } }
    LaunchedEffect(orgId, runs) { if (runs) source.watchAll(orgId).collect { r -> r.getOrNull()?.let { all = it } } }
    LaunchedEffect(orgId, runs) { if (runs) groupsSource.watchList(orgId).collect { r -> r.getOrNull()?.let { groups = it.filter { g -> !g.closed } } } }
    // The clock, so what opens, closes or comes out at a time shows without leaving the page.
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = Date() } }
    var place by remember { mutableStateOf<Place>(if (startShared != null && runs) Place.Edit("", importing = true) else Place.List) }
    var sharedUsed by remember { mutableStateOf(false) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    fun go(to: Place) { notice = null; place = to }
    fun run(success: Int, action: suspend () -> ActionResult) {
        busy = true; notice = null
        scope.launch {
            notice = when (val r = action()) {
                ActionResult.Done -> Notice(success, isError = false)
                is ActionResult.Problem -> Notice(r.message)
            }
            busy = false; now = Date()
        }
    }
    val listed = { id: String -> all.firstOrNull { it.id == id } ?: mine?.firstOrNull { it.id == id } }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            QuizListPage(mine, all, runs, now, notice, returnTo,
                onOpen = { q -> returnTo = q.id; go(if (runs) Place.Run(q.id) else if (q.resultsOut(now)) Place.Results(q.id) else Place.Answer(q.id)) },
                onAnswer = { q -> returnTo = "a-${q.id}"; go(if (q.resultsOut(now)) Place.Results(q.id) else Place.Answer(q.id)) },
                onMake = { returnTo = MAKE; go(Place.Edit("")) },
                onBack = onBack)
        }
        is Place.Edit -> {
            val listedBefore = listed(shown.id)
            // Its questions' words, all of them (those who run it read every one), before the form opens.
            var asks by remember(shown.id) { mutableStateOf<Map<String, QuizQuestion>?>(if (listedBefore == null) emptyMap() else null) }
            LaunchedEffect(shown.id) { if (listedBefore != null) source.watchAsks(orgId, shown.id, listedBefore.questions.map { it.id }).collect { asks = it } }
            val before = listedBefore?.let { b -> QuizMath.withAsks(b, asks ?: return) }
            var keys by remember(shown.id) { mutableStateOf<Map<String, QuizKey>?>(if (before == null) emptyMap() else null) }
            LaunchedEffect(shown.id) { if (before != null) source.watchKeys(orgId, shown.id, before.questions.map { it.id }).collect { keys = it } }
            var formFields by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
            LaunchedEffect(orgId) { PeopleSource().watchForm(orgId).collect { r -> r.getOrNull()?.let { f -> formFields = f.fields.filter { !it.retired }.map { it.id to it.label } } } }
            val back = { if (before == null) go(Place.List) else go(Place.Run(before.id)) }
            BackHandler { back() }
            val startKeys = keys ?: return
            QuizFormPage(before, startKeys, groups, formFields, busy, notice,
                onSave = { quiz, k ->
                    busy = true; notice = null
                    scope.launch {
                        val (result, id) = source.save(orgId, quiz, k, actor)
                        busy = false
                        when (result) {
                            ActionResult.Done -> { place = Place.Run(id); returnTo = null; notice = Notice(R.string.quiz_saved, isError = false) }
                            is ActionResult.Problem -> notice = Notice(result.message)
                        }
                    }
                },
                onBack = back, startImporting = shown.importing,
                // A shared document's words, once: a later quiz made here starts empty.
                sharedText = startShared?.second?.takeIf { before == null && !sharedUsed }.also { sharedUsed = true })
        }
        else -> {
            val id = when (shown) { is Place.Answer -> shown.id; is Place.Results -> shown.id; is Place.Run -> shown.id; is Place.Check -> shown.id; is Place.Preview -> shown.id; else -> "" }
            // The quiz itself, live: a question put right while it is read shows at once.
            var quiz by remember(id) { mutableStateOf(listed(id)) }
            LaunchedEffect(id) { source.watchOne(orgId, id).collect { r -> r.getOrNull()?.let { quiz = it } } }
            val bare = quiz ?: run { LaunchedEffect(Unit) { go(Place.List) }; return }
            // Each question's words as its time comes (the database gives none earlier); checked again with the clock.
            val readable = QuizMath.readable(bare, now, runs)
            var asks by remember(id) { mutableStateOf<Map<String, QuizQuestion>>(emptyMap()) }
            LaunchedEffect(id, readable) { source.watchAsks(orgId, id, readable).collect { asks = it } }
            val q = QuizMath.withAsks(bare, asks)
            // The right answers one may read now (more come as days end or results come out).
            var keys by remember(id) { mutableStateOf<Map<String, QuizKey>>(emptyMap()) }
            val unlocks = q.questions.count { q.revealed(it, now) }
            LaunchedEffect(id, q.questions.map { it.id }, unlocks) { source.watchKeys(orgId, id, q.questions.map { it.id }).collect { keys = it } }
            val seesAll = runs || q.resultsOut(now)
            var marks by remember(id) { mutableStateOf<Map<String, Map<String, Boolean>>>(emptyMap()) }
            LaunchedEffect(id, seesAll) { if (seesAll) source.watchMarks(orgId, id).collect { r -> r.getOrNull()?.let { marks = it } } }
            var answers by remember(id) { mutableStateOf<List<QuizAnswer>>(emptyList()) }
            LaunchedEffect(id, seesAll) { if (seesAll) source.watchAnswers(orgId, id).collect { r -> r.getOrNull()?.let { answers = it } } }
            var my by remember(id) { mutableStateOf<QuizAnswer?>(null) }
            var myKnown by remember(id) { mutableStateOf(false) }
            LaunchedEffect(id) { source.watchMyAnswer(orgId, id, actor.email).collect { r -> my = r.getOrNull(); myKnown = true } }
            val back = { returnTo = if (runs) id else "a-$id"; go(if (runs && shown !is Place.Run) Place.Run(id) else Place.List) }
            // The quiz's rules (owner, 2027-01-01): published for it, or for every quiz, read before its questions.
            var rules by remember(id) { mutableStateOf<List<mv.mns.ngo.data.Policy>>(emptyList()) }
            if (membership.has(mv.mns.ngo.data.Feature.Policies)) LaunchedEffect(id) {
                mv.mns.ngo.data.PoliciesSource().watch(orgId, all = false).collect { a -> a.getOrNull()?.let { all -> rules = all.filter { it.forQuiz(id) } } }
            }
            var readingRule by rememberSaveable(id) { mutableStateOf<String?>(null) }
            rules.firstOrNull { it.id == readingRule }?.let { rule ->
                val leave = { readingRule = null }
                mv.mns.ngo.ui.policies.PolicyArea(orgId, rule, actor, myName, canManage = false, source = mv.mns.ngo.data.PoliciesSource().of(rule),
                    startWriting = false, onWriting = {}, onRemoved = leave, onBack = leave, readsDraft = false)
                return
            }
            BackHandler { back() }
            when (shown) {
                is Place.Answer -> {
                    val details = rememberDetailsAsked(membership, actor, q.ask)
                    if (!myKnown) return
                    AnswerPage(q, my, keys, now, details, busy, notice, me = actor.email, rules = rules, onRule = { readingRule = it },
                        onSend = { question, given, values -> run(R.string.quiz_answer_sent) { source.answer(orgId, q, question, given, myName, values, actor) } },
                        onResults = { go(Place.Results(id)) }, onBack = back)
                }
                is Place.Preview -> {
                    // As those answering will see it (reviewer, 2026-12-30), every question open at once so each can be
                    // read; sending only says it is a preview.
                    // The details asked, shown empty (reviewer, 2026-12-31): never the organiser's own record.
                    val details = rememberDetailsAsked(membership, actor, q.ask, withRecord = false)
                    var said by remember(id) { mutableStateOf<Notice?>(Notice(
                        if (q.shuffleQuestions || q.shuffleChoices) R.string.quiz_preview_said_shuffled else R.string.quiz_preview_said, isError = false)) }
                    // In the order written: each person who answers sees their own when shuffled, said above.
                    AnswerPage(q.copy(status = Quiz.OPEN, windows = emptyMap(), opensAt = null, endsAt = null, resultsAt = null,
                        shuffleQuestions = false, shuffleChoices = false), null, emptyMap(), now, details,
                        false, said, onSend = { _, _, _ -> said = Notice(R.string.quiz_preview_not_sent, isError = false) }, onResults = {},
                        onBack = { returnTo = PREVIEW; go(Place.Run(id)) }, preview = true)
                }
                is Place.Results -> QuizResultsPage(q, keys, answers, marks, my, actor.email.lowercase(), now, onBack = back)
                is Place.Check -> CheckWrittenPage(q, keys, answers, marks, busy, notice,
                    onMark = { email, question, right -> run(R.string.quiz_marked) { source.mark(orgId, q.id, email, question, right, actor) } },
                    onBack = { returnTo = CHECK; go(Place.Run(id)) })
                else -> QuizRunPage(q, answers, keys, marks, groups, actor.email, now, busy, notice, returnTo,
                    onChange = { returnTo = CHANGE; go(Place.Edit(q.id)) },
                    onOpenIt = {
                        val chosen = groups.filter { it.id in q.groups }
                        val everyone = q.everyone || chosen.any { it.allMembers }
                        val emails = if (everyone) emptyList() else chosen.flatMap { g -> g.people.mapNotNull { it.email?.trim()?.lowercase()?.ifBlank { null } } }.distinct()
                        run(R.string.quiz_opened) { source.open(orgId, q.copy(everyone = everyone), emails, actor) }
                    },
                    onClose = { run(R.string.quiz_closed) { source.close(orgId, q, actor) } },
                    onRemoveDetails = { run(R.string.quiz_details_removed) { source.removeDetails(orgId, q, answers.map { it.email }, actor) } },
                    onAnswerIt = { returnTo = ANSWER; go(Place.Answer(q.id)) },
                    onPreview = { returnTo = PREVIEW; go(Place.Preview(q.id)) },
                    onResults = { returnTo = RESULTS; go(Place.Results(q.id)) },
                    onCheck = { returnTo = CHECK; go(Place.Check(q.id)) },
                    onBack = { returnTo = q.id; go(Place.List) })
            }
        }
    }
}

private const val MAKE = "make"
private const val CHANGE = "change"
private const val ANSWER = "answer"
private const val PREVIEW = "preview"
private const val RESULTS = "results"
private const val CHECK = "check"

/** The details a quiz asks for: (field, label, what this person's record says), live. */
@Composable
private fun rememberDetailsAsked(membership: Membership, actor: Actor, ask: List<String>,
                                 /** Filled from this person's own record (answering); false for a preview. */
                                 withRecord: Boolean = true): List<Triple<String, String, String>> {
    var labels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var values by remember { mutableStateOf<Map<String, Any>>(emptyMap()) }
    var memberId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(membership.orgId, ask.isEmpty()) {
        if (ask.isNotEmpty()) PeopleSource().watchForm(membership.orgId).collect { r -> r.getOrNull()?.let { f -> labels = f.fields.associate { it.id to it.label } } }
    }
    LaunchedEffect(membership.orgId, ask.isEmpty()) {
        if (ask.isNotEmpty() && withRecord) SelfServiceSource().watchMyMember(membership.orgId, actor.email).collect { r -> memberId = r.getOrNull() }
    }
    val id = memberId
    if (id != null) LaunchedEffect(id) { SelfServiceSource().watchMyRecord(membership.orgId, id).collect { r -> r.getOrNull()?.let { values = it.second } } }
    return ask.map { f -> Triple(f, labels[f] ?: f, values[f]?.toString().orEmpty()) }
}

@Composable
private fun QuizHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

internal fun dayShown(d: Date): String = Dates.shown(SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(d))
internal fun timeShown(d: Date): String = Dates.shown(SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(d)) + ", " + SimpleDateFormat("HH:mm", Locale.ROOT).format(d)

/** Where a quiz stands, in a few words ([my]: the questions this person has answered). */
@Composable
internal fun quizSaid(q: Quiz, now: Date, my: Set<String> = emptySet()): String = when {
    q.status == Quiz.DRAFT -> stringResource(R.string.quiz_status_draft)
    q.resultsOut(now) -> stringResource(R.string.quiz_status_results)
    !q.takesAnswers(now) -> q.resultsAt?.let { stringResource(R.string.quiz_results_at, timeShown(it)) } ?: stringResource(R.string.quiz_status_ended)
    // Set to open later: when, so no one opens it to find nothing (reviewer, 2026-12-28: every state said).
    q.opensAt?.after(now) == true -> stringResource(R.string.quiz_opens_said, timeShown(q.opensAt))
    q.schedule == Quiz.DAILY -> {
        val today = q.questions.firstOrNull { q.openFor(it, now) }
        val next = q.questions.mapNotNull { q.windows[it.id]?.from }.filter { it.after(now) }.minOrNull()
        when {
            today != null && today.id !in my -> listOfNotNull(stringResource(R.string.quiz_today_waiting), q.windows[today.id]?.to?.let { timeLeft(it, now) }).joinToString(". ")
            today != null -> stringResource(R.string.quiz_today_done)
            next != null -> stringResource(R.string.quiz_next_on, dayShown(next))
            else -> stringResource(R.string.quiz_status_open)
        }
    }
    else -> listOfNotNull(pluralStringResource(R.plurals.quiz_questions_count, q.questions.size, q.questions.size),
        q.endsAt?.let { stringResource(R.string.quiz_until, timeShown(it)) }, q.endsAt?.let { timeLeft(it, now) }).joinToString(". ")
}

/** Where a quiz stands, for sorting the lists into parts (open now first). */
internal object QuizStage {
    const val OPEN = 0
    const val SCHEDULED = 1
    const val DRAFT = 2
    const val ENDED = 3
    const val RESULTS = 4

    fun of(q: Quiz, now: Date): Int = when {
        q.status == Quiz.DRAFT -> DRAFT
        q.resultsOut(now) -> RESULTS
        !q.takesAnswers(now) -> ENDED
        q.opensAt?.after(now) == true -> SCHEDULED
        else -> OPEN
    }
}

/** Time left before [end], said only on its last day (hours, then minutes), when it helps one hurry. */
@Composable
internal fun timeLeft(end: Date, now: Date): String? {
    val minutes = ((end.time - now.time) / 60_000L).toInt()
    return when {
        minutes <= 0 || minutes >= 24 * 60 -> null
        minutes >= 60 -> pluralStringResource(R.plurals.quiz_hours_left, minutes / 60, minutes / 60)
        else -> pluralStringResource(R.plurals.quiz_minutes_left, minutes, minutes)
    }
}

@Composable
internal fun QuizListPage(mine: List<Quiz>?, all: List<Quiz>, runs: Boolean, now: Date, notice: Notice?, returnTo: String?,
                          onOpen: (Quiz) -> Unit, onAnswer: (Quiz) -> Unit, onMake: () -> Unit, onBack: () -> Unit) {
    val open = stringResource(R.string.org_open)
    // Each quiz once (reviewer, build 304: an open quiz showed under "Open for you" and again under "Every quiz"): a
    // quiz this person runs is under "Every quiz" only, said there to be open for them too, and its page has "Answer
    // it" and its results; the sections above are for quizzes they answer and do not run.
    val runIds = if (runs) all.map { it.id }.toSet() else emptySet()
    val forMe = mine.orEmpty().filter { it.id !in runIds }
    val alsoMine = if (runs) mine.orEmpty().filter { it.id in runIds && QuizStage.of(it, now) == QuizStage.OPEN && it.takesAnswers(now) }.map { it.id }.toSet() else emptySet()
    // Each quiz under where it stands (reviewer: scheduled, open and completed told apart at a glance).
    val toAnswer = forMe.filter { QuizStage.of(it, now) == QuizStage.OPEN }
    val comingUp = forMe.filter { QuizStage.of(it, now) == QuizStage.SCHEDULED }
    val ended = forMe.filter { QuizStage.of(it, now) == QuizStage.ENDED }
    val out = forMe.filter { it.resultsOut(now) }
    ClassicPage(top = { QuizHeading(stringResource(R.string.quizzes_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (runs) {
            add(ClassicRow.Action(MAKE, stringResource(R.string.quiz_make), ClassicRow.FILLED, onClick = onMake))
        }
        if (mine == null) add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        if (toAnswer.isNotEmpty()) {
            add(ClassicRow.Heading("h-open", stringResource(R.string.quiz_open_for_you)))
            toAnswer.forEach { q -> add(ClassicRow.Item("a-${q.id}", q.title, quizSaid(q, now), stringResource(R.string.quiz_answer_open), R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onAnswer(q) }) }
        }
        if (comingUp.isNotEmpty()) {
            add(ClassicRow.Heading("h-soon", stringResource(R.string.quiz_stage_scheduled)))
            comingUp.forEach { q -> add(ClassicRow.Item("a-${q.id}", q.title, quizSaid(q, now), stringResource(R.string.quiz_answer_open), R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onAnswer(q) }) }
        }
        if (ended.isNotEmpty()) {
            add(ClassicRow.Heading("h-ended", stringResource(R.string.quiz_stage_ended)))
            ended.forEach { q -> add(ClassicRow.Item("a-${q.id}", q.title, quizSaid(q, now), stringResource(R.string.quiz_answer_open), R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onAnswer(q) }) }
        }
        if (out.isNotEmpty()) {
            add(ClassicRow.Heading("h-out", stringResource(R.string.quiz_results_heading)))
            out.forEach { q -> add(ClassicRow.Item("a-${q.id}", q.title, stringResource(R.string.quiz_status_results), stringResource(R.string.quiz_result_open),
                R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onAnswer(q) }) }
        }
        if (mine != null && forMe.isEmpty() && !runs) add(ClassicRow.Line("none", stringResource(R.string.quiz_none_for_you), tone = ClassicRow.EMPTY))
        if (runs) {
            add(ClassicRow.Heading("h-all", stringResource(R.string.quiz_all_heading)))
            if (all.isEmpty()) add(ClassicRow.Line("none-all", stringResource(R.string.quiz_none_made), tone = ClassicRow.EMPTY))
            // Those who run quizzes see each under where it stands, with how many: open now first, then set to open
            // later, being made, ended (results to come) and with results out.
            val stageNames = mapOf(QuizStage.OPEN to R.string.quiz_stage_open, QuizStage.SCHEDULED to R.string.quiz_stage_scheduled,
                QuizStage.DRAFT to R.string.quiz_stage_draft, QuizStage.ENDED to R.string.quiz_stage_ended, QuizStage.RESULTS to R.string.quiz_results_heading)
            all.groupBy { QuizStage.of(it, now) }.toSortedMap().forEach { (stage, list) ->
                add(ClassicRow.Heading("h-stage-$stage", stringResource(R.string.quiz_stage_count, stringResource(stageNames.getValue(stage)), list.size)))
                list.sortedBy { it.title.lowercase() }.forEach { q ->
                    val said = if (q.id in alsoMine) stringResource(R.string.quiz_open_for_you) + ". " + runSaid(q, now) else runSaid(q, now)
                    add(ClassicRow.Item(q.id, q.title, said, open, R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onOpen(q) })
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/**
 * How a quiz is going, for those who run it (self-review, 2026-12-28: "Every quiz" repeated the answerer's words above
 * it): being made, open with how many questions and until when, closed, or its results out.
 */
@Composable
private fun runSaid(q: Quiz, now: Date): String = when {
    q.status == Quiz.DRAFT -> stringResource(R.string.quiz_status_draft)
    q.resultsOut(now) -> stringResource(R.string.quiz_status_results)
    !q.takesAnswers(now) -> q.resultsAt?.let { stringResource(R.string.quiz_status_ended) + ". " + stringResource(R.string.quiz_results_at, timeShown(it)) }
        ?: stringResource(R.string.quiz_status_ended)
    q.opensAt?.after(now) == true -> stringResource(R.string.quiz_opens_said, timeShown(q.opensAt))
    else -> listOfNotNull(stringResource(R.string.quiz_status_open), pluralStringResource(R.plurals.quiz_questions_count, q.questions.size, q.questions.size),
        q.endsAt?.let { stringResource(R.string.quiz_until, timeShown(it)) }).joinToString(". ")
}

/** An answer given, in words: the options picked, or what was written. */
internal fun givenSaid(q: QuizQuestion, g: QuizGiven): String =
    if (q.kind == QuizQuestion.WRITTEN) g.text else g.picks.mapNotNull { q.options.getOrNull(it) }.joinToString(", ")

internal fun keySaid(q: QuizQuestion, k: QuizKey): String =
    if (q.kind == QuizQuestion.WRITTEN) k.texts.firstOrNull().orEmpty() else k.picks.mapNotNull { q.options.getOrNull(it) }.joinToString(", ")

/**
 * Answering (owner, 2026-12-28: easy for anyone): the details asked first, filled in from one's record; then each
 * question open now, sent one by one; those sent say what one answered and, once shown, whether it was right; what
 * comes later says how many and when. A question that closes while one is on it says so at once.
 */
@Composable
internal fun AnswerPage(quiz: Quiz, my: QuizAnswer?, keys: Map<String, QuizKey>, now: Date, details: List<Triple<String, String, String>>,
                        busy: Boolean, notice: Notice?, onSend: (QuizQuestion, QuizGiven, Map<String, String>?) -> Unit,
                        onResults: () -> Unit, onBack: () -> Unit,
                        /** Who answers: their own order when the quiz shuffles. */
                        me: String = "",
                        /** Those who run it trying it out: said at the top, nothing sent, the details asked shown empty. */
                        preview: Boolean = false,
                        /** The quiz's rules, each opened to read (and confirm, when it asks). */
                        rules: List<mv.mns.ngo.data.Policy> = emptyList(), onRule: (String) -> Unit = {}) {
    val picks = remember(quiz.id) { mutableStateMapOf<String, Set<Int>>() }
    val texts = remember(quiz.id) { mutableStateMapOf<String, String>() }
    val detailValues = remember(quiz.id) { mutableStateMapOf<String, String>() }
    // A preview is tried through to the end (reviewer, build 304): an answer "sent" there is kept on this page only, so
    // the next question comes as it would; nothing is saved, counted or sent.
    val tried = remember(quiz.id) { mutableStateMapOf<String, QuizGiven>() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val given = if (preview) tried.toMap() else my?.given.orEmpty()
    val needsDetails = details.isNotEmpty() && my == null
    val total = quiz.questions.size
    // Back at the top as on every page (reviewer, 2026-12-31: the preview was left only from its bottom).
    Page(top = {
        mv.mns.ngo.ui.BackAtTop(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.quiz_back), onClick = onBack))
        QuizHeading(quiz.title)
    }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        if (quiz.about.isNotBlank()) Text(quiz.about, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        if (rules.isNotEmpty()) {
            SectionTitle(stringResource(R.string.quiz_rules_heading))
            rules.forEach { r ->
                OutlinedButton(onClick = { onRule(r.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(r.title) }
            }
        }
        // A preview's banner already says what it is; how many were answered is for those really answering (reviewer, 305).
        if (!preview) StatusText(stringResource(R.string.quiz_answered_so_far, given.size, total) + ". " + quizSaid(quiz, now, given.keys), isError = false)
        if (quiz.resultsOut(now)) Button(onClick = onResults, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_see_results)) }
        if (needsDetails && quiz.takesAnswers(now)) {
            SectionTitle(stringResource(R.string.quiz_your_details))
            // Why they are asked and who sees them, before anything is given (reviewer, 2026-12-30).
            Text(stringResource(R.string.quiz_your_details_why), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            // Each detail its own field with room around it (reviewer, 2026-12-31: the fields ran into each other).
            Section {
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                    details.forEach { (id, label, fromRecord) ->
                        TextInput(detailValues[id] ?: fromRecord, { detailValues[id] = it.take(300) }, label)
                    }
                    // Made-up details for trying it, never anyone's real ones (reviewer, build 304).
                    if (preview) OutlinedButton(onClick = { details.forEach { (id, label, _) -> detailValues[id] = context.getString(R.string.quiz_preview_sample, label) } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_preview_fill)) }
                }
            }
        }
        // Arranged as a participant needs it (reviewer, 2026-12-28): what can be answered now first, with the time
        // left; then one's answers so far, with whether each was right once shown; what comes later is counted below.
        // In this person's own order when the quiz shuffles, numbered as they see them.
        val places = remember(quiz.id, quiz.shuffleQuestions, quiz.questions.map { it.id }, quiz.windows, me) { QuizMath.places(quiz, me) }
        val ordered = quiz.questions.sortedBy { places[it.id] ?: 0 }
        val answerNow = ordered.filter { given[it.id] == null && quiz.openFor(it, now) }
        val history = ordered.filter { q -> given[q.id] != null || (!quiz.openFor(q, now) && quiz.windows[q.id]?.from?.after(now) != true) }
        @Composable
        fun question(q: QuizQuestion) {
            val i = places[q.id] ?: quiz.questions.indexOf(q)
            val order = QuizMath.choiceOrder(quiz, q, me)
            val mine = given[q.id]
            val opens = quiz.windows[q.id]?.from
            val isOpen = quiz.openFor(q, now)
            SectionTitle(stringResource(R.string.quiz_question_of, i + 1, total) + (if (quiz.schedule == Quiz.DAILY && opens != null) ". " + dayShown(opens) else ""))
            Section {
                Text(q.text, style = MaterialTheme.typography.titleMedium.inOwnDirection(), modifier = Modifier.padding(16.dp))
                if (mine == null && isOpen) (quiz.windows[q.id]?.to ?: quiz.endsAt)?.let { timeLeft(it, now) }?.let {
                    StatusText(it, isError = false, Modifier.padding(horizontal = 16.dp))
                }
                when {
                    mine != null -> {
                        val k = keys[q.id]
                        StatusText(stringResource(R.string.quiz_your_answer, givenSaid(q, mine)), isError = false, Modifier.padding(horizontal = 16.dp))
                        if (k != null && quiz.revealed(q, now)) {
                            val right = QuizMath.right(q, k, mine, null)
                            StatusText(stringResource(R.string.quiz_right_is, keySaid(q, k)) + " " +
                                stringResource(if (right) R.string.quiz_you_were_right else R.string.quiz_you_were_not_right), isError = !right, Modifier.padding(16.dp))
                        } else StatusText(stringResource(R.string.quiz_answer_kept), isError = false, Modifier.padding(16.dp))
                    }
                    !isOpen -> StatusText(stringResource(R.string.quiz_time_up), isError = true, Modifier.padding(16.dp))
                    else -> {
                        when (q.kind) {
                            QuizQuestion.WRITTEN -> TextInput(texts[q.id].orEmpty(), { texts[q.id] = it.take(1000) }, stringResource(R.string.quiz_write_answer))
                            QuizQuestion.MANY -> {
                                Text(stringResource(R.string.quiz_choose_all), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp))
                                // Picks are kept by each choice's place as written, whatever order they are shown in.
                                order.forEach { j ->
                                    CheckRow(q.options[j], null, j in picks[q.id].orEmpty(), enabled = !busy) { on -> picks[q.id] = picks[q.id].orEmpty().let { if (on) it + j else it - j } }
                                }
                            }
                            else -> RadioChoices(stringResource(R.string.quiz_choose_one), order.map { j -> j.toString() to q.options[j] },
                                picks[q.id]?.firstOrNull()?.toString(), enabled = !busy) { picks[q.id] = setOf(it.toInt()) }
                        }
                        val ready = if (q.kind == QuizQuestion.WRITTEN) texts[q.id].orEmpty().isNotBlank() else picks[q.id].orEmpty().isNotEmpty()
                        // A preview asks for nothing first (owner's recording, build 305: the answer could not be tried
                        // until the details were filled): the details can be left empty or filled with made-up ones.
                        val detailsReady = preview || !needsDetails || details.all { (id, _, rec) -> (detailValues[id] ?: rec).isNotBlank() }
                        if (!detailsReady) StatusText(stringResource(R.string.quiz_details_first), isError = false, Modifier.padding(horizontal = 16.dp))
                        Button(onClick = {
                            val g = QuizGiven(picks[q.id].orEmpty().sorted(), texts[q.id].orEmpty())
                            if (preview) tried[q.id] = g
                            onSend(q, g, if (needsDetails) details.associate { (id, _, rec) -> id to (detailValues[id] ?: rec).trim() } else null)
                        }, enabled = !busy && ready && detailsReady, modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.quiz_send_answer))
                        }
                        Text(stringResource(R.string.quiz_once_only), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                    }
                }
            }
        }
        if (answerNow.isNotEmpty()) {
            SectionTitle(stringResource(R.string.quiz_answer_now))
            answerNow.forEach { question(it) }
        }
        if (history.isNotEmpty()) {
            SectionTitle(stringResource(R.string.quiz_your_answers))
            history.forEach { question(it) }
        }
        val later = quiz.questions.count { given[it.id] == null && quiz.windows[it.id]?.from?.after(now) == true }
        if (later > 0) StatusText(pluralStringResource(R.plurals.quiz_more_later, later, later), isError = false)
        // A long preview says again, at its end, that nothing was sent.
        if (preview) StatusText(stringResource(R.string.quiz_preview_not_sent), isError = false)
    }
}

/**
 * The results, once out (and always for those who run it): one's own score and place, the winners of the whole quiz
 * and, if chosen, of each week, chosen as the quiz says (points, answers given, or days in a row), and the right answers.
 */
@Composable
internal fun QuizResultsPage(quiz: Quiz, keys: Map<String, QuizKey>, answers: List<QuizAnswer>, marks: Map<String, Map<String, Boolean>>,
                             my: QuizAnswer?, me: String, now: Date, onBack: () -> Unit) {
    val all = QuizMath.ranking(quiz, QuizMath.standings(quiz, quiz.questions, keys, answers, marks))
    val place = all.indexOfFirst { it.email == me }
    val winnersTitle = stringResource(R.string.quiz_winners)
    val weekTitles = QuizMath.weeks(quiz).indices.map { stringResource(R.string.quiz_week_winners, it + 1) }
    val said = all.associate { it.email to measureSaid(quiz, it) }
    val weekSaid = if (quiz.weekly) QuizMath.weeks(quiz).map { qs -> QuizMath.ranking(quiz, QuizMath.standings(quiz, qs, keys, answers, marks)).let { r -> r to r.associate { it.email to measureSaid(quiz, it) } } } else emptyList()
    ClassicPage(top = { QuizHeading(quiz.title) }, rows = buildList {
        if (!quiz.resultsOut(now)) add(ClassicRow.Line("not-out", quiz.resultsAt?.let { stringResource(R.string.quiz_results_at, timeShown(it)) }
            ?: stringResource(R.string.quiz_results_when_closed), tone = ClassicRow.WAIT))
        val mineStanding = all.getOrNull(place)
        add(ClassicRow.Figures("figures", listOfNotNull(
            mineStanding?.let { ClassicRow.Figure(stringResource(R.string.quiz_fig_your_score), stringResource(R.string.quiz_score_of, it.points, quiz.points)) },
            if (place >= 0) ClassicRow.Figure(stringResource(R.string.quiz_fig_your_place), (place + 1).toString()) else null,
            ClassicRow.Figure(stringResource(R.string.quiz_fig_answered), answers.size.toString()))))
        if (my == null && quiz.asks(me)) add(ClassicRow.Line("not-answered", stringResource(R.string.quiz_you_did_not_answer), tone = ClassicRow.EMPTY))
        add(ClassicRow.Line("by", stringResource(when (quiz.winnersBy) {
            Quiz.BY_ANSWERS -> R.string.quiz_winners_by_answers_said
            Quiz.BY_STREAK -> R.string.quiz_winners_by_streak_said
            else -> R.string.quiz_winners_by_points_said
        })))
        fun winnersOf(id: String, title: String, ranked: List<QuizStanding>, words: Map<String, String>) {
            val w = QuizMath.winners(quiz, ranked)
            if (w.isEmpty()) return
            add(ClassicRow.Heading(id, title))
            w.forEachIndexed { i, s -> add(ClassicRow.Line("$id-$i", "${i + 1}. ${s.name.ifBlank { s.email }}: ${words[s.email].orEmpty()}", tone = if (i == 0) ClassicRow.GOOD else ClassicRow.PLAIN)) }
        }
        winnersOf("h-winners", winnersTitle, all, said)
        weekSaid.forEachIndexed { w, (ranked, words) -> winnersOf("h-week-$w", weekTitles[w], ranked, words) }
        add(ClassicRow.Heading("h-answers", stringResource(R.string.quiz_right_answers)))
        quiz.questions.forEachIndexed { i, q ->
            val k = keys[q.id]
            val mine = my?.given?.get(q.id)
            val right = mine != null && QuizMath.right(q, k, mine, marks[me]?.get(q.id))
            add(ClassicRow.Line("q-${q.id}", "${i + 1}. ${q.text} " + (k?.let { stringResource(R.string.quiz_right_is, keySaid(q, it)) } ?: "") +
                (mine?.let { " " + stringResource(R.string.quiz_you_answered, givenSaid(q, it)) } ?: ""),
                tone = when { mine == null -> ClassicRow.PLAIN; right -> ClassicRow.GOOD; else -> ClassicRow.WARN }))
        }
        add(ClassicRow.Action("back", stringResource(R.string.quiz_back), ClassicRow.QUIET, onClick = onBack))
    })
}

@Composable
private fun measureSaid(quiz: Quiz, s: QuizStanding): String = when (quiz.winnersBy) {
    Quiz.BY_ANSWERS -> pluralStringResource(R.plurals.quiz_answers_given, s.answered, s.answered)
    Quiz.BY_STREAK -> pluralStringResource(R.plurals.quiz_days_in_a_row, s.streak, s.streak)
    else -> pluralStringResource(R.plurals.quiz_points_said, s.points, s.points)
}

/** For those who run it: where it stands, its figures, and what to do next, one main button at a time. */
@Composable
internal fun QuizRunPage(quiz: Quiz, answers: List<QuizAnswer>, keys: Map<String, QuizKey>, marks: Map<String, Map<String, Boolean>>, groups: List<Group>,
                         myEmail: String, now: Date, busy: Boolean, notice: Notice?, returnTo: String?,
                         onChange: () -> Unit, onOpenIt: () -> Unit, onClose: () -> Unit, onAnswerIt: () -> Unit,
                         onResults: () -> Unit, onCheck: () -> Unit, onBack: () -> Unit, onRemoveDetails: () -> Unit = {}, onPreview: () -> Unit = {}) {
    var closing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    val toCheck = writtenToCheck(quiz, keys, answers, marks)
    ClassicPage(top = { QuizHeading(quiz.title) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        add(ClassicRow.Line("status", quizSaid(quiz, now), tone = when {
            quiz.resultsOut(now) -> ClassicRow.GOOD; quiz.status == Quiz.OPEN -> ClassicRow.WAIT; else -> ClassicRow.PLAIN }, live = true))
        add(ClassicRow.Figures("figures", listOf(
            ClassicRow.Figure(stringResource(R.string.quiz_fig_questions), quiz.questions.size.toString()),
            ClassicRow.Figure(stringResource(R.string.quiz_fig_answered), answers.size.toString()),
            ClassicRow.Figure(stringResource(R.string.quiz_fig_to_check), toCheck.toString()))))
        add(ClassicRow.Line("who", if (quiz.everyone) stringResource(R.string.quiz_for_everyone)
            else stringResource(R.string.quiz_for_groups, groups.filter { it.id in quiz.groups }.joinToString(", ") { it.name })))
        add(ClassicRow.Line("how", stringResource(if (quiz.schedule == Quiz.DAILY) R.string.quiz_runs_by_day else R.string.quiz_runs_once) +
            (if (quiz.schedule == Quiz.DAILY && quiz.firstDay.isNotBlank()) ". " + stringResource(R.string.quiz_from_day, Dates.shown(quiz.firstDay)) else "") +
            ". " + (quiz.resultsAt?.let { stringResource(R.string.quiz_results_at, timeShown(it)) } ?: stringResource(R.string.quiz_results_when_closed))))
        val problem = QuizMath.problem(quiz, keys)
        when (quiz.status) {
            Quiz.DRAFT -> {
                problem?.let { add(ClassicRow.Line("problem", stringResource(R.string.quiz_draft_until, stringResource(it)), tone = ClassicRow.WARN)) }
                add(ClassicRow.Action("open-it", stringResource(R.string.quiz_open_it), ClassicRow.FILLED, enabled = !busy && problem == null, onClick = onOpenIt))
                add(ClassicRow.Action(PREVIEW, stringResource(R.string.quiz_preview), enabled = !busy && quiz.questions.isNotEmpty(), onClick = onPreview))
            }
            Quiz.OPEN -> {
                if (quiz.asks(myEmail) && quiz.takesAnswers(now)) add(ClassicRow.Action(ANSWER, stringResource(R.string.quiz_answer_open), ClassicRow.FILLED, onClick = onAnswerIt))
                if (!closing) add(ClassicRow.Action("close", stringResource(R.string.quiz_close), ClassicRow.REMOVES, enabled = !busy) { closing = true })
                else {
                    add(ClassicRow.Line("close-ask", pluralStringResource(R.plurals.quiz_close_ask, answers.size, answers.size), live = true))
                    add(ClassicRow.Action("close-yes", stringResource(R.string.quiz_close_yes), ClassicRow.FILLED, enabled = !busy) { closing = false; onClose() })
                    add(ClassicRow.Action("close-no", stringResource(R.string.quiz_send_not_yet), ClassicRow.QUIET) { closing = false })
                }
            }
        }
        if (toCheck > 0) add(ClassicRow.Action(CHECK, pluralStringResource(R.plurals.quiz_check_written, toCheck, toCheck), enabled = !busy, onClick = onCheck))
        if (answers.isNotEmpty()) {
            add(ClassicRow.Action(RESULTS, stringResource(R.string.quiz_see_results), onClick = onResults))
            add(ClassicRow.Heading("h-questions", stringResource(R.string.quiz_how_questions_went)))
            QuizMath.rightShare(quiz, keys, answers, marks).forEachIndexed { i, (gave, share) ->
                add(ClassicRow.Line("share-$i", stringResource(R.string.quiz_question_went, i + 1, quiz.questions[i].text, gave, share)))
            }
        }
        // Details asked (ID card, address): kept with the quiz, seen only by those who run it, removed by them once closed.
        if (quiz.status == Quiz.CLOSED && quiz.ask.isNotEmpty() && answers.isNotEmpty()) {
            if (!removing) add(ClassicRow.Action("remove-details", stringResource(R.string.quiz_details_remove), ClassicRow.REMOVES, enabled = !busy) { removing = true })
            else {
                add(ClassicRow.Line("remove-details-ask", pluralStringResource(R.plurals.quiz_details_remove_ask, answers.size, answers.size), live = true))
                add(ClassicRow.Action("remove-details-yes", stringResource(R.string.quiz_details_remove_yes), ClassicRow.DANGER, enabled = !busy) { removing = false; onRemoveDetails() })
                add(ClassicRow.Action("remove-details-no", stringResource(R.string.quiz_send_not_yet), ClassicRow.QUIET) { removing = false })
            }
        }
        if (quiz.status != Quiz.CLOSED) add(ClassicRow.Action(CHANGE, stringResource(R.string.quiz_change), ClassicRow.QUIET, enabled = !busy, onClick = onChange))
        add(ClassicRow.Action("back", stringResource(R.string.quiz_back), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/** Written answers not decided yet that do not plainly match: those who run it decide them. */
internal fun writtenToCheck(quiz: Quiz, keys: Map<String, QuizKey>, answers: List<QuizAnswer>, marks: Map<String, Map<String, Boolean>>): Int =
    quiz.questions.filter { it.kind == QuizQuestion.WRITTEN }.sumOf { q ->
        answers.count { a -> a.given[q.id]?.let { g -> marks[a.email]?.get(q.id) == null && QuizMath.match(g.text, keys[q.id]?.texts.orEmpty()) != Match.RIGHT } == true }
    }

/**
 * Checking written answers: each one not plainly matching, with what the app thinks (close to the right answer, a
 * spelling difference, or different), decided Right or Not right in one tap.
 */
@Composable
internal fun CheckWrittenPage(quiz: Quiz, keys: Map<String, QuizKey>, answers: List<QuizAnswer>, marks: Map<String, Map<String, Boolean>>,
                              busy: Boolean, notice: Notice?, onMark: (String, String, Boolean) -> Unit, onBack: () -> Unit) {
    val closeLabel = stringResource(R.string.quiz_looks_close)
    val differentLabel = stringResource(R.string.quiz_looks_different)
    val rightLabel = stringResource(R.string.quiz_mark_right)
    val wrongLabel = stringResource(R.string.quiz_mark_wrong)
    val rightIs = quiz.questions.associate { q -> q.id to stringResource(R.string.quiz_right_is, keys[q.id]?.texts.orEmpty().joinToString(", ")) }
    ClassicPage(top = { QuizHeading(stringResource(R.string.quiz_check_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        var any = false
        quiz.questions.forEachIndexed { i, q ->
            if (q.kind != QuizQuestion.WRITTEN) return@forEachIndexed
            val k = keys[q.id]?.texts.orEmpty()
            val waiting = answers.mapNotNull { a -> a.given[q.id]?.let { a to it } }
                .filter { (a, g) -> marks[a.email]?.get(q.id) == null && QuizMath.match(g.text, k) != Match.RIGHT }
            if (waiting.isEmpty()) return@forEachIndexed
            any = true
            add(ClassicRow.Heading("h-${q.id}", "${i + 1}. ${q.text}"))
            add(ClassicRow.Line("k-${q.id}", rightIs[q.id].orEmpty()))
            waiting.forEach { (a, g) ->
                val close = QuizMath.match(g.text, k) == Match.CLOSE
                add(ClassicRow.Line("a-${q.id}-${a.email}", "${a.name.ifBlank { a.email }}: ${g.text}", label = if (close) closeLabel else differentLabel,
                    tone = if (close) ClassicRow.WAIT else ClassicRow.PLAIN))
                add(ClassicRow.Chips("c-${q.id}-${a.email}", listOf(
                    ClassicRow.Chip("right-${q.id}-${a.email}", rightLabel, R.drawable.ic_tone_good) { if (!busy) onMark(a.email, q.id, true) },
                    ClassicRow.Chip("wrong-${q.id}-${a.email}", wrongLabel, R.drawable.ic_tone_warn) { if (!busy) onMark(a.email, q.id, false) })))
            }
        }
        if (!any) add(ClassicRow.Line("none", stringResource(R.string.quiz_nothing_to_check), tone = ClassicRow.GOOD, live = true))
        add(ClassicRow.Action("back", stringResource(R.string.quiz_back_to_quiz), ClassicRow.QUIET, onClick = onBack))
    })
}

/**
 * Making or changing a quiz, in plain steps: what it is, who answers, how the questions come, the questions, when the
 * results come out, how winners are chosen, and the details asked. Saved as it is; opening waits until it is complete.
 */
@Composable
internal fun QuizFormPage(before: Quiz?, startKeys: Map<String, QuizKey>, groups: List<Group>, formFields: List<Pair<String, String>>, busy: Boolean,
                          notice: Notice?, onSave: (Quiz, Map<String, QuizKey>) -> Unit, onBack: () -> Unit,
                          /** Opened to bring in questions first (from Quizzes, or a document shared in, [sharedText]). */
                          startImporting: Boolean = false, sharedText: String? = null) {
    val dayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.ROOT) }
    var title by rememberSaveable { mutableStateOf(before?.title.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(before?.about.orEmpty()) }
    var everyone by rememberSaveable { mutableStateOf(before?.everyone ?: true) }
    var chosen by rememberSaveable { mutableStateOf(before?.groups.orEmpty().toSet()) }
    var schedule by rememberSaveable { mutableStateOf(before?.schedule ?: Quiz.ALL_AT_ONCE) }
    var firstDay by rememberSaveable { mutableStateOf(before?.firstDay.orEmpty()) }
    var endsDay by rememberSaveable { mutableStateOf(before?.endsAt?.let { dayFmt.format(it) }.orEmpty()) }
    var endsTime by rememberSaveable { mutableStateOf(before?.endsAt?.let { timeFmt.format(it) } ?: "23:59") }
    var endsWhen by rememberSaveable { mutableStateOf(if (before?.endsAt != null) AT_TIME else WHEN_CLOSED) }
    // When answers open, all at once (owner, 2026-12-28): at once when it is opened, or at a day and time.
    var opensWhen by rememberSaveable { mutableStateOf(if (before?.opensAt != null) AT_TIME else WHEN_CLOSED) }
    var opensDay by rememberSaveable { mutableStateOf(before?.opensAt?.let { dayFmt.format(it) }.orEmpty()) }
    var opensTime by rememberSaveable { mutableStateOf(before?.opensAt?.let { timeFmt.format(it) } ?: "08:00") }
    var dayOpens by rememberSaveable { mutableStateOf(before?.dayOpens ?: "00:00") }
    var dayCloses by rememberSaveable { mutableStateOf(before?.dayCloses ?: "23:59") }
    var perDayText by rememberSaveable { mutableStateOf((before?.perDay ?: 1).toString()) }
    val perDay = perDayText.toIntOrNull()?.coerceIn(1, QuizMath.MOST_PER_DAY) ?: 1
    var resultsWhen by rememberSaveable { mutableStateOf(if (before?.resultsAt != null) AT_TIME else WHEN_CLOSED) }
    var resultsDay by rememberSaveable { mutableStateOf(before?.resultsAt?.let { dayFmt.format(it) }.orEmpty()) }
    var resultsTime by rememberSaveable { mutableStateOf(before?.resultsAt?.let { timeFmt.format(it) } ?: "20:00") }
    var revealEach by rememberSaveable { mutableStateOf(before?.revealEach ?: true) }
    var shuffleQuestions by rememberSaveable { mutableStateOf(before?.shuffleQuestions ?: false) }
    var shuffleChoices by rememberSaveable { mutableStateOf(before?.shuffleChoices ?: false) }
    var winnersBy by rememberSaveable { mutableStateOf(before?.winnersBy ?: Quiz.BY_POINTS) }
    var winnersText by rememberSaveable { mutableStateOf((before?.winners ?: 3).toString()) }
    var weekly by rememberSaveable { mutableStateOf(before?.weekly ?: false) }
    var ask by rememberSaveable { mutableStateOf(before?.ask.orEmpty().toSet()) }
    val ids = remember { mutableStateListOf<String>().apply { addAll(before?.questions?.map { it.id }?.ifEmpty { null } ?: listOf(newId())) } }
    val texts = remember { mutableStateMapOf<String, String>().apply { before?.questions?.forEach { put(it.id, it.text) } } }
    val kinds = remember { mutableStateMapOf<String, String>().apply { before?.questions?.forEach { put(it.id, it.kind) } } }
    val options = remember { mutableStateMapOf<String, String>().apply { before?.questions?.forEach { put(it.id, it.options.joinToString("\n")) } } }
    val points = remember { mutableStateMapOf<String, String>().apply { before?.questions?.forEach { put(it.id, it.points.toString()) } } }
    val rightPicks = remember { mutableStateMapOf<String, Set<Int>>().apply { startKeys.forEach { (k, v) -> put(k, v.picks.toSet()) } } }
    val rightTexts = remember { mutableStateMapOf<String, String>().apply { startKeys.forEach { (k, v) -> put(k, v.texts.joinToString("\n")) } } }
    var tried by remember { mutableStateOf(false) }
    var moved by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Bringing questions in from a document, inside this form so nothing written here is lost.
    var importing by rememberSaveable { mutableStateOf(startImporting || sharedText != null) }
    if (importing) {
        QuizImportPage(sharedText, busy, onAdd = { read ->
            // A new quiz's empty first question gives way to those brought in.
            ids.firstOrNull()?.takeIf { ids.size == 1 && texts[it].isNullOrBlank() }?.let { ids.remove(it) }
            read.questions.take(Quiz.MOST_QUESTIONS - ids.size).forEach { q ->
                ids.add(q.id); texts[q.id] = q.text; kinds[q.id] = q.kind; options[q.id] = q.options.joinToString("\n"); points[q.id] = q.points.toString()
                read.keys[q.id]?.let { k -> rightPicks[q.id] = k.picks.toSet(); rightTexts[q.id] = k.texts.joinToString("\n") }
            }
            if (ids.isEmpty()) ids.add(newId())
            importing = false
        }, onBack = { importing = false; if (startImporting && before == null && ids.all { texts[it].isNullOrBlank() }) onBack() })
        return
    }
    // Once open, its questions stay (answers to them would be lost); new ones may be added and removed.
    val fixed = before?.takeIf { it.status != Quiz.DRAFT }?.questions?.map { it.id }?.toSet().orEmpty()
    // Each question's options as boxes, empty ones kept while writing (a new question starts with two).
    fun boxes(id: String): List<String> = options[id]?.split("\n") ?: listOf("", "")
    fun filled(id: String) = boxes(id).withIndex().filter { it.value.isNotBlank() }
    fun at(day: String, time: String): Date? = runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).parse("$day ${time.ifBlank { "00:00" }}") }.getOrNull()
    fun quiz() = (before ?: Quiz("", "")).copy(title = title.trim(), about = about.trim(), everyone = everyone, groups = if (everyone) emptyList() else chosen.toList(),
        schedule = schedule, firstDay = if (schedule == Quiz.DAILY) firstDay else "", dayOpens = dayOpens, dayCloses = dayCloses, perDay = perDay,
        endsAt = if (schedule == Quiz.ALL_AT_ONCE && endsWhen == AT_TIME && endsDay.isNotBlank()) at(endsDay, endsTime) else null,
        opensAt = if (schedule == Quiz.ALL_AT_ONCE && opensWhen == AT_TIME && opensDay.isNotBlank()) at(opensDay, opensTime) else null,
        resultsAt = if (resultsWhen == AT_TIME && resultsDay.isNotBlank()) at(resultsDay, resultsTime) else null,
        revealEach = schedule == Quiz.DAILY && revealEach, shuffleQuestions = shuffleQuestions, shuffleChoices = shuffleChoices, winnersBy = winnersBy, winners = winnersText.toIntOrNull()?.coerceIn(0, 20) ?: 3,
        weekly = schedule == Quiz.DAILY && weekly, ask = ask.toList(),
        questions = ids.map { id ->
            val kind = kinds[id] ?: QuizQuestion.ONE
            QuizQuestion(id, texts[id].orEmpty().trim(), kind,
                if (kind == QuizQuestion.WRITTEN) emptyList() else filled(id).map { it.value.trim() }.take(Quiz.MOST_OPTIONS),
                points[id]?.toIntOrNull()?.coerceIn(1, 100) ?: 1)
        })
    fun keys() = ids.associateWith { id ->
        val kind = kinds[id] ?: QuizQuestion.ONE
        if (kind == QuizQuestion.WRITTEN) QuizKey(texts = rightTexts[id].orEmpty().lines().map(String::trim).filter(String::isNotEmpty))
        else {
            // The right ones are kept by their box; the quiz keeps only the filled boxes, so each is counted among those.
            val boxes = filled(id).map { it.index }
            QuizKey(picks = rightPicks[id].orEmpty().mapNotNull { b -> boxes.indexOf(b).takeIf { it >= 0 } }.sorted().let { if (kind == QuizQuestion.ONE) it.take(1) else it })
        }
    }
    val problem = QuizMath.problem(quiz(), keys())
    // The quiz in parts (reviewer, 2026-12-28: not one long form): each part opened from the overview, which says what
    // each holds and what is still missing; parts not every quiz uses (winners, details asked) stay closed until opened.
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    var lastPart by rememberSaveable { mutableStateOf<String?>(null) }
    fun close() { lastPart = part; part = null }
    val back: () -> Unit = { if (part?.startsWith(Q_PART) == true) { lastPart = part; part = PART_QUESTIONS } else close() }
    val shownPart = part
    if (shownPart != null) BackHandler { back() }
    when {
        shownPart == null -> {
            val q = quiz()
            val windows = if (q.schedule == Quiz.DAILY) QuizMath.dailyWindows(q) else emptyMap()
            val first = ids.firstOrNull()?.let { windows[it] }
            val last = ids.lastOrNull()?.let { windows[it] }
            val needing = ids.count { QuizMath.questionProblem(q.questions.first { x -> x.id == it }, keys()[it]) != null }
            val rows = buildList {
                add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.cancel), onClick = onBack))
                notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
                problem?.let { add(ClassicRow.Line("problem", stringResource(R.string.quiz_draft_until, stringResource(it)))) }
                add(partRow(PART_DETAILS, stringResource(R.string.quiz_step_what), title.ifBlank { null } ?: stringResource(R.string.quiz_part_no_name), title.isBlank()) { part = it })
                add(partRow(PART_WHO, stringResource(R.string.quiz_who),
                    if (everyone) stringResource(R.string.quiz_for_everyone) else groups.filter { it.id in chosen }.joinToString(", ") { it.name }.ifBlank { stringResource(R.string.quiz_who_needed) },
                    !everyone && chosen.isEmpty()) { part = it })
                add(partRow(PART_SCHEDULE, stringResource(R.string.quiz_step_how),
                    if (schedule == Quiz.DAILY) { if (first == null || last == null) stringResource(R.string.quiz_first_day_needed)
                        else dailySaid(timeShown(first.from), timeShown(first.to), ids.size, timeShown(last.to)) }
                    else mv.mns.ngo.ui.meetings.sentences(listOf(q.opensAt?.let { stringResource(R.string.quiz_opens_said, timeShown(it)) } ?: stringResource(R.string.quiz_opens_at_once),
                        q.endsAt?.let { stringResource(R.string.quiz_closes_said, timeShown(it)) } ?: stringResource(R.string.quiz_results_when_closed_choice))),
                    schedule == Quiz.DAILY && firstDay.isBlank()) { part = it })
                add(partRow(PART_QUESTIONS, stringResource(R.string.quiz_part_questions),
                    listOfNotNull(pluralStringResource(R.plurals.quiz_questions_count, ids.size, ids.size),
                        needing.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.quiz_part_questions_missing, it, it) }).joinToString(". "), needing > 0) { part = it })
                add(partRow(PART_RESULTS, stringResource(R.string.quiz_step_results),
                    q.resultsAt?.let { stringResource(R.string.quiz_results_at, timeShown(it)) } ?: stringResource(R.string.quiz_results_when_closed_choice), false) { part = it })
                add(partRow(PART_WINNERS, stringResource(R.string.quiz_step_winners),
                    // The choice's name read inside a sentence: "by the most points".
                    stringResource(R.string.quiz_part_winners_said, q.winners, stringResource(when (winnersBy) {
                        Quiz.BY_ANSWERS -> R.string.quiz_by_answers; Quiz.BY_STREAK -> R.string.quiz_by_streak; else -> R.string.quiz_by_points })
                        .replaceFirstChar { it.lowercase() }), false) { part = it })
                if (formFields.isNotEmpty()) add(partRow(PART_INFO, stringResource(R.string.quiz_step_details),
                    formFields.filter { it.first in ask }.joinToString(", ") { it.second }.ifBlank { stringResource(R.string.quiz_part_asks_nothing) }, false) { part = it })
                if (tried && title.isBlank()) add(ClassicRow.Line("title-needed", stringResource(R.string.quiz_title_needed), error = true, live = true))
                add(ClassicRow.Action("save", stringResource(R.string.quiz_save), ClassicRow.FILLED) { if (!busy) { tried = true; if (title.isNotBlank()) onSave(quiz(), keys()) } })
            }
            ClassicPage(top = { QuizHeading(stringResource(if (before == null) R.string.quiz_make else R.string.quiz_change)) }, rows = rows, focusId = lastPart)
        }
        shownPart == PART_QUESTIONS -> {
            val q = quiz()
            val rows = buildList {
                add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.quiz_part_back), onClick = back))
                moved?.let { (id, _) -> val at = ids.indexOf(id); if (at >= 0) add(ClassicRow.Line("moved", stringResource(R.string.quiz_moved_to, at + 1, ids.size), live = true)) }
                // Each person's own order, both off unless chosen (owner, 2026-12-30); a written answer has no choices.
                add(ClassicRow.Toggle("shuffle-q", stringResource(R.string.quiz_shuffle_questions), stringResource(R.string.quiz_shuffle_questions_help),
                    shuffleQuestions) { shuffleQuestions = it })
                add(ClassicRow.Toggle("shuffle-c", stringResource(R.string.quiz_shuffle_choices), stringResource(R.string.quiz_shuffle_choices_help),
                    shuffleChoices) { shuffleChoices = it })
                ids.forEachIndexed { i, id ->
                    val question = q.questions.first { it.id == id }
                    val missing = QuizMath.questionProblem(question, keys()[id])
                    add(ClassicRow.Item(Q_PART + id, stringResource(R.string.quiz_question_of, i + 1, ids.size) + ". " + question.text.ifBlank { stringResource(R.string.quiz_part_no_words) },
                        listOfNotNull(stringResource(when (question.kind) { QuizQuestion.MANY -> R.string.quiz_kind_many; QuizQuestion.WRITTEN -> R.string.quiz_kind_written; else -> R.string.quiz_kind_one }),
                            pluralStringResource(R.plurals.quiz_points_count, question.points, question.points), missing?.let { stringResource(it) }).joinToString(". "),
                        stringResource(R.string.org_open), R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { lastPart = null; part = Q_PART + id })
                }
                if (ids.size < Quiz.MOST_QUESTIONS) add(ClassicRow.Action("add", stringResource(R.string.quiz_add_question), ClassicRow.FILLED) {
                    val id = newId(); ids.add(id); part = Q_PART + id })
                if (fixed.isEmpty() && ids.size < Quiz.MOST_QUESTIONS) add(ClassicRow.Action("import", stringResource(R.string.quiz_import)) { importing = true })
            }
            ClassicPage(top = { QuizHeading(stringResource(R.string.quiz_part_questions)) }, rows = rows, focusId = lastPart)
        }
        shownPart.startsWith(Q_PART) -> {
            val id = shownPart.removePrefix(Q_PART)
            val i = ids.indexOf(id)
            if (i < 0) { LaunchedEffect(id) { part = PART_QUESTIONS }; return }
            QuestionPart(i, ids.size, id, texts, kinds, options, points, rightPicks, rightTexts, busy, canMove = fixed.isEmpty(), canRemove = ids.size > 1 && id !in fixed,
                onMove = { by -> ids.removeAt(i); ids.add(i + by, id); moved = id to "" },
                onRemove = { ids.remove(id); lastPart = null; part = PART_QUESTIONS }, onDone = back)
        }
        else -> Page(top = { QuizHeading(stringResource(when (shownPart) {
            PART_DETAILS -> R.string.quiz_step_what; PART_WHO -> R.string.quiz_who; PART_SCHEDULE -> R.string.quiz_step_how
            PART_RESULTS -> R.string.quiz_step_results; PART_WINNERS -> R.string.quiz_step_winners; else -> R.string.quiz_step_details })) }) {
            when (shownPart) {
                PART_DETAILS -> {
                    TextInput(title, { title = it.take(200) }, stringResource(R.string.quiz_title))
                    TextInput(about, { about = it.take(4000) }, stringResource(R.string.quiz_about), help = stringResource(R.string.quiz_about_help), kind = InputKind.Lines)
                }
                PART_WHO -> {
                    RadioChoices(null, listOf(EVERYONE to stringResource(R.string.quiz_for_everyone), SOME to stringResource(R.string.quiz_for_chosen)),
                        if (everyone) EVERYONE else SOME) { everyone = it == EVERYONE }
                    if (!everyone) MultiDropDownChoice(stringResource(R.string.quiz_which_groups), groups.map { it.id to it.name }, chosen) { chosen = it }
                }
                PART_SCHEDULE -> {
                    RadioChoices(null, listOf(Quiz.ALL_AT_ONCE to stringResource(R.string.quiz_runs_once), Quiz.DAILY to stringResource(R.string.quiz_runs_by_day)), schedule) { schedule = it }
                    // Every time it needs, in one place, then one sentence saying exactly what will happen (owner, 2026-12-28).
                    if (schedule == Quiz.DAILY) {
                        DateChoice(stringResource(R.string.quiz_first_day), firstDay.ifBlank { null }) { firstDay = it.orEmpty() }
                        TextInput(perDayText, { perDayText = it.filter(Char::isDigit).take(2) }, stringResource(R.string.quiz_per_day), kind = InputKind.Number,
                            help = stringResource(R.string.quiz_per_day_help))
                        TimeChoice(stringResource(R.string.quiz_day_opens), dayOpens) { dayOpens = it ?: "00:00" }
                        TimeChoice(stringResource(R.string.quiz_day_closes), dayCloses) { dayCloses = it ?: "23:59" }
                        val windows = QuizMath.dailyWindows(quiz())
                        val first = ids.firstOrNull()?.let { windows[it] }
                        val last = ids.lastOrNull()?.let { windows[it] }
                        StatusText(if (first == null || last == null) stringResource(R.string.quiz_by_day_help)
                            else dailySaid(timeShown(first.from), timeShown(first.to), ids.size, timeShown(last.to)), isError = false)
                        CheckRow(stringResource(R.string.quiz_reveal_each), stringResource(R.string.quiz_reveal_each_help), revealEach) { revealEach = it }
                    } else {
                        RadioChoices(stringResource(R.string.quiz_opens_how), listOf(WHEN_CLOSED to stringResource(R.string.quiz_opens_at_once),
                            AT_TIME to stringResource(R.string.quiz_results_at_choice)), opensWhen) { opensWhen = it }
                        if (opensWhen == AT_TIME) {
                            DateChoice(stringResource(R.string.quiz_first_day_to_answer), opensDay.ifBlank { null }) { opensDay = it.orEmpty() }
                            TimeChoice(stringResource(R.string.quiz_first_time_to_answer), opensTime) { opensTime = it ?: "08:00" }
                            at(opensDay, opensTime)?.let { StatusText(stringResource(R.string.quiz_opens_said, timeShown(it)), isError = false) }
                        }
                        RadioChoices(stringResource(R.string.quiz_closes_how), listOf(WHEN_CLOSED to stringResource(R.string.quiz_results_when_closed_choice),
                            AT_TIME to stringResource(R.string.quiz_results_at_choice)), endsWhen) { endsWhen = it }
                        if (endsWhen == AT_TIME) {
                            DateChoice(stringResource(R.string.quiz_last_day), endsDay.ifBlank { null }) { endsDay = it.orEmpty() }
                            TimeChoice(stringResource(R.string.quiz_last_time), endsTime) { endsTime = it ?: "23:59" }
                            at(endsDay, endsTime)?.let { StatusText(stringResource(R.string.quiz_closes_said, timeShown(it)), isError = false) }
                        }
                    }
                }
                PART_RESULTS -> {
                    RadioChoices(null, listOf(WHEN_CLOSED to stringResource(R.string.quiz_results_when_closed_choice),
                        AT_TIME to stringResource(R.string.quiz_results_at_choice)), resultsWhen) { resultsWhen = it }
                    if (resultsWhen == AT_TIME) {
                        DateChoice(stringResource(R.string.quiz_results_day), resultsDay.ifBlank { null }) { resultsDay = it.orEmpty() }
                        TimeChoice(stringResource(R.string.quiz_results_time_full), resultsTime) { resultsTime = it ?: "20:00" }
                    }
                }
                PART_WINNERS -> {
                    DropDownChoice(stringResource(R.string.quiz_winners_by), listOf(Quiz.BY_POINTS to stringResource(R.string.quiz_by_points),
                        Quiz.BY_ANSWERS to stringResource(R.string.quiz_by_answers), Quiz.BY_STREAK to stringResource(R.string.quiz_by_streak)), winnersBy) { winnersBy = it }
                    TextInput(winnersText, { winnersText = it.filter(Char::isDigit).take(2) }, stringResource(R.string.quiz_winners_count), kind = InputKind.Number,
                        help = stringResource(R.string.quiz_winners_count_help))
                    // How a tie is decided, said where winners are chosen (reviewer, 2026-12-28).
                    StatusText(stringResource(R.string.quiz_ties_said), isError = false)
                    if (schedule == Quiz.DAILY) CheckRow(stringResource(R.string.quiz_weekly), stringResource(R.string.quiz_weekly_days_help), weekly) { weekly = it }
                }
                else -> {
                    MultiDropDownChoice(stringResource(R.string.quiz_details_asked), formFields, ask) { ask = it }
                    Text(stringResource(R.string.quiz_details_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            Button(onClick = back, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_part_back)) }
        }
    }
}

/** One part of the quiz on its overview: its name, what it holds now, and whether something is missing. */
@Composable
private fun partRow(id: String, name: String, said: String, missing: Boolean, open: (String) -> Unit): ClassicRow.Item =
    ClassicRow.Item(id, name, if (missing) stringResource(R.string.quiz_part_missing, said) else said, stringResource(R.string.org_open),
        partIcon(id), QUIZ_COLOUR) { open(id) }

/** Each part its own picture (reviewer, 2026-12-30: all seven were the same quiz picture), so they are told apart at a glance. */
private fun partIcon(id: String): Int = when (id) {
    PART_DETAILS -> R.drawable.ic_action_edit
    PART_WHO -> R.drawable.ic_tool_people
    PART_SCHEDULE -> R.drawable.ic_part_schedule
    PART_RESULTS -> R.drawable.ic_tool_reports
    PART_WINNERS -> R.drawable.ic_part_winners
    PART_INFO -> R.drawable.ic_set_privacy
    else -> R.drawable.ic_tool_quizzes
}

/**
 * One question: its words, how it is answered, and its options each in its own box (reviewer, 2026-12-28) with the right
 * ones ticked, moved and removed one by one; or typed one per line, the quick way. Points, its place, removing it.
 */
@Composable
private fun QuestionPart(i: Int, total: Int, id: String, texts: MutableMap<String, String>, kinds: MutableMap<String, String>,
                         options: MutableMap<String, String>, points: MutableMap<String, String>, rightPicks: MutableMap<String, Set<Int>>,
                         rightTexts: MutableMap<String, String>, busy: Boolean, canMove: Boolean, canRemove: Boolean,
                         onMove: (Int) -> Unit, onRemove: () -> Unit, onDone: () -> Unit) {
    val kind = kinds[id] ?: QuizQuestion.ONE
    var asLines by rememberSaveable(id) { mutableStateOf(false) }
    val boxes = options[id]?.split("\n") ?: listOf("", "")
    fun setBoxes(list: List<String>) { options[id] = list.joinToString("\n") }
    val picks = rightPicks[id].orEmpty()
    fun tick(j: Int, on: Boolean) {
        rightPicks[id] = if (kind == QuizQuestion.MANY) (if (on) picks + j else picks - j) else (if (on) setOf(j) else emptySet())
    }
    Page(top = { QuizHeading(stringResource(R.string.quiz_question_of, i + 1, total)) }) {
        TextInput(texts[id].orEmpty(), { texts[id] = it.take(500) }, stringResource(R.string.quiz_question_text))
        DropDownChoice(stringResource(R.string.quiz_answered_how), listOf(QuizQuestion.ONE to stringResource(R.string.quiz_kind_one),
            QuizQuestion.MANY to stringResource(R.string.quiz_kind_many), QuizQuestion.WRITTEN to stringResource(R.string.quiz_kind_written)), kind) {
            kinds[id] = it
            if (it == QuizQuestion.ONE) rightPicks[id] = picks.take(1).toSet()
        }
        if (kind == QuizQuestion.WRITTEN) {
            TextInput(rightTexts[id].orEmpty(), { rightTexts[id] = it.take(1000) }, stringResource(R.string.quiz_right_written),
                help = stringResource(R.string.quiz_right_written_help), kind = InputKind.Lines)
        } else if (asLines) {
            TextInput(boxes.joinToString("\n"), { v -> setBoxes(v.take(2000).split("\n")); rightPicks[id] = picks.filter { it < v.split("\n").size }.toSet() },
                stringResource(R.string.quiz_options), help = stringResource(R.string.quiz_options_lines), kind = InputKind.Lines)
            TextButton(onClick = { asLines = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_options_as_boxes)) }
        } else {
            SectionTitle(stringResource(R.string.quiz_options))
            boxes.forEachIndexed { j, o ->
                TextInput(o, { v -> setBoxes(boxes.toMutableList().also { it[j] = v.replace("\n", " ").take(200) }) }, stringResource(R.string.quiz_option_n, j + 1))
                CheckRow(stringResource(R.string.quiz_option_right, j + 1), null, j in picks) { on -> tick(j, on) }
                if (j > 0) TextButton(onClick = {
                    setBoxes(boxes.toMutableList().also { val t = it[j]; it[j] = it[j - 1]; it[j - 1] = t })
                    rightPicks[id] = picks.map { when (it) { j -> j - 1; j - 1 -> j; else -> it } }.toSet()
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_option_up, j + 1)) }
                if (boxes.size > 2) TextButton(onClick = {
                    setBoxes(boxes.toMutableList().also { it.removeAt(j) })
                    rightPicks[id] = picks.filter { it != j }.map { if (it > j) it - 1 else it }.toSet()
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_option_remove, j + 1)) }
            }
            if (boxes.size < Quiz.MOST_OPTIONS) OutlinedButton(onClick = { setBoxes(boxes + "") }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_option_add)) }
            TextButton(onClick = { asLines = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_options_as_lines)) }
        }
        TextInput(points[id] ?: "1", { points[id] = it.filter(Char::isDigit).take(3) }, stringResource(R.string.quiz_points), kind = InputKind.Number)
        // Their order is the order they go out in: changed only before it opens (owner, 2026-12-28).
        if (canMove && total > 1) {
            if (i > 0) TextButton(onClick = { onMove(-1) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_move_up, i + 1)) }
            if (i < total - 1) TextButton(onClick = { onMove(1) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_move_down, i + 1)) }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_part_back_questions)) }
        if (canRemove) TextButton(onClick = onRemove, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.quiz_remove_question, i + 1), color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun newId(): String = java.util.UUID.randomUUID().toString().take(8)

private const val PART_DETAILS = "part-details"
private const val PART_WHO = "part-who"
private const val PART_SCHEDULE = "part-schedule"
private const val PART_QUESTIONS = "part-questions"
private const val PART_RESULTS = "part-results"
private const val PART_WINNERS = "part-winners"
private const val PART_INFO = "part-info"
private const val Q_PART = "q-"
private const val EVERYONE = "everyone"
private const val SOME = "some"
private const val WHEN_CLOSED = "closed"
private const val AT_TIME = "time"
private const val QUIZ_COLOUR = 0xFF7B3FA0.toInt()

/**
 * A question a day said in one sentence or two (reviewer, 2026-12-30: "the last of the 1 questions", and with one
 * question its closing said twice): one question opens and closes; more say the first and when the last closes.
 */
@Composable
private fun dailySaid(firstOpens: String, firstCloses: String, count: Int, lastCloses: String): String =
    if (count <= 1 || firstCloses == lastCloses) stringResource(R.string.quiz_daily_said_one, firstOpens, firstCloses)
    else pluralStringResource(R.plurals.quiz_daily_said_many, count, firstOpens, firstCloses, count, lastCloses)
