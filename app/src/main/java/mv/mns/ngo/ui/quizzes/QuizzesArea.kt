package mv.mns.ngo.ui.quizzes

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
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Quiz
import mv.mns.ngo.data.QuizAnswer
import mv.mns.ngo.data.QuizMath
import mv.mns.ngo.data.QuizQuestion
import mv.mns.ngo.data.QuizSource
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.RadioChoices
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

private sealed interface Place {
    data object List : Place
    data class Run(val id: String) : Place
    data class Edit(val id: String) : Place
    data class Answer(val id: String) : Place
}

/**
 * Quizzes (owner, 2026-12-28): everyone answers the quizzes that ask them and sees their score and the winners once a
 * quiz closes; those given "Make and run quizzes" make them, choose who answers, open and close them, and read every
 * result.
 */
@Composable
fun QuizzesArea(membership: Membership, actor: Actor, myName: String, onBack: () -> Unit,
                source: QuizSource = QuizSource(), groupsSource: GroupsSource = GroupsSource()) {
    val orgId = membership.orgId
    val runs = membership.can(Permission.ManageQuizzes.id)
    var mine by remember { mutableStateOf<List<Quiz>?>(null) }
    var all by remember { mutableStateOf<List<Quiz>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    LaunchedEffect(orgId) { source.watchForMe(orgId, actor.email).collect { r -> mine = r.getOrNull() ?: mine.orEmpty() } }
    LaunchedEffect(orgId, runs) { if (runs) source.watchAll(orgId).collect { r -> r.getOrNull()?.let { all = it } } }
    LaunchedEffect(orgId, runs) { if (runs) groupsSource.watchList(orgId).collect { r -> r.getOrNull()?.let { groups = it.filter { g -> !g.closed } } } }
    var place by remember { mutableStateOf<Place>(Place.List) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    fun go(to: Place) { notice = null; place = to }
    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit = {}) {
        busy = true; notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> { then(); notice = Notice(success, isError = false) }
                is ActionResult.Problem -> notice = Notice(r.message)
            }
            busy = false
        }
    }
    val quizOf = { id: String -> all.firstOrNull { it.id == id } ?: mine?.firstOrNull { it.id == id } }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            QuizListPage(mine, all, runs, actor.email, notice, returnTo,
                onOpen = { q -> returnTo = q.id; go(if (runs) Place.Run(q.id) else Place.Answer(q.id)) },
                onAnswer = { q -> returnTo = q.id; go(Place.Answer(q.id)) },
                onMake = { returnTo = MAKE; go(Place.Edit("")) },
                onBack = onBack)
        }
        is Place.Answer -> {
            BackHandler { returnTo = shown.id; go(Place.List) }
            val quiz = quizOf(shown.id) ?: run { LaunchedEffect(Unit) { go(Place.List) }; return }
            var my by remember(shown.id) { mutableStateOf<QuizAnswer?>(null) }
            var known by remember(shown.id) { mutableStateOf(false) }
            var key by remember(shown.id) { mutableStateOf<List<Int>?>(null) }
            LaunchedEffect(shown.id) { source.watchMyAnswer(orgId, shown.id, actor.email).collect { r -> r.getOrNull().let { my = it; known = r.isSuccess } } }
            LaunchedEffect(shown.id, quiz.status) { if (quiz.status == Quiz.CLOSED || runs) source.watchKey(orgId, shown.id).collect { r -> r.getOrNull()?.let { key = it } } }
            if (!known) return
            if (my != null || quiz.status == Quiz.CLOSED) QuizResultPage(quiz, my, key.takeIf { quiz.status == Quiz.CLOSED }, notice, onBack = { returnTo = shown.id; go(Place.List) })
            else AnswerPage(quiz, busy, notice,
                onSend = { choices -> run(R.string.quiz_sent_waiting, { source.answer(orgId, quiz, choices, myName, actor) }) },
                onBack = { returnTo = shown.id; go(Place.List) })
        }
        is Place.Run -> {
            BackHandler { returnTo = shown.id; go(Place.List) }
            val quiz = quizOf(shown.id) ?: run { LaunchedEffect(Unit) { go(Place.List) }; return }
            var answers by remember(shown.id) { mutableStateOf<List<QuizAnswer>>(emptyList()) }
            var key by remember(shown.id) { mutableStateOf<List<Int>>(emptyList()) }
            LaunchedEffect(shown.id) { source.watchAnswers(orgId, shown.id).collect { r -> r.getOrNull()?.let { answers = it } } }
            LaunchedEffect(shown.id) { source.watchKey(orgId, shown.id).collect { r -> r.getOrNull()?.let { key = it } } }
            QuizRunPage(quiz, answers, key, groups, actor.email, busy, notice, returnTo,
                onChange = { returnTo = CHANGE; go(Place.Edit(quiz.id)) },
                onOpenIt = {
                    val chosen = groups.filter { it.id in quiz.groups }
                    val everyone = quiz.everyone || chosen.any { it.allMembers }
                    val emails = if (everyone) emptyList() else chosen.flatMap { g -> g.people.mapNotNull { it.email?.trim()?.lowercase()?.ifBlank { null } } }.distinct()
                    run(R.string.quiz_opened, { source.open(orgId, quiz.copy(everyone = everyone), emails, actor) })
                },
                onClose = { run(R.string.quiz_closed, { source.close(orgId, quiz, QuizMath.winners(quiz, key, answers), answers.size, actor) }) },
                onAnswerIt = { returnTo = ANSWER; go(Place.Answer(quiz.id)) },
                onBack = { returnTo = shown.id; go(Place.List) })
        }
        is Place.Edit -> {
            val before = quizOf(shown.id)
            var key by remember(shown.id) { mutableStateOf<List<Int>?>(if (before == null) emptyList() else null) }
            LaunchedEffect(shown.id) { if (before != null) source.watchKey(orgId, shown.id).collect { r -> key = r.getOrNull() ?: emptyList() } }
            val back = { if (before == null) go(Place.List) else go(Place.Run(before.id)) }
            BackHandler { back() }
            val startKey = key ?: return
            QuizFormPage(before, startKey, groups, busy, notice,
                onSave = { quiz, answers ->
                    busy = true; notice = null
                    scope.launch {
                        val (result, id) = source.save(orgId, quiz, answers, actor)
                        busy = false
                        when (result) {
                            ActionResult.Done -> { notice = Notice(R.string.quiz_saved, isError = false); returnTo = null; place = Place.Run(id) }
                            is ActionResult.Problem -> notice = Notice(result.message)
                        }
                    }
                },
                onBack = back)
        }
    }
}

private const val MAKE = "make"
private const val CHANGE = "change"
private const val ANSWER = "answer"

@Composable
private fun QuizHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** A quiz's state in words. */
@Composable
internal fun statusSaid(q: Quiz): String = stringResource(when (q.status) {
    Quiz.OPEN -> R.string.quiz_status_open
    Quiz.CLOSED -> R.string.quiz_status_closed
    else -> R.string.quiz_status_draft
})

@Composable
internal fun QuizListPage(mine: List<Quiz>?, all: List<Quiz>, runs: Boolean, email: String, notice: Notice?, returnTo: String?,
                          onOpen: (Quiz) -> Unit, onAnswer: (Quiz) -> Unit, onMake: () -> Unit, onBack: () -> Unit) {
    val open = stringResource(R.string.org_open)
    val forMe = mine.orEmpty()
    val toAnswer = forMe.filter { it.status == Quiz.OPEN }
    val closed = forMe.filter { it.status == Quiz.CLOSED }
    ClassicPage(top = { QuizHeading(stringResource(R.string.quizzes_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (runs) add(ClassicRow.Action(MAKE, stringResource(R.string.quiz_make), ClassicRow.FILLED, onClick = onMake))
        if (mine == null) add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        if (toAnswer.isNotEmpty()) {
            add(ClassicRow.Heading("h-open", stringResource(R.string.quiz_open_for_you)))
            toAnswer.forEach { q -> add(ClassicRow.Item("a-${q.id}", q.title, pluralStringResource(R.plurals.quiz_questions_count, q.questions.size, q.questions.size),
                stringResource(R.string.quiz_answer_open), R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onAnswer(q) }) }
        }
        if (closed.isNotEmpty()) {
            add(ClassicRow.Heading("h-closed", stringResource(R.string.quiz_results_heading)))
            closed.forEach { q -> add(ClassicRow.Item("r-${q.id}", q.title, q.results.firstOrNull()?.let { stringResource(R.string.quiz_winner_said, it.name) }
                ?: statusSaid(q), stringResource(R.string.quiz_result_open), R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onAnswer(q) }) }
        }
        if (mine != null && forMe.isEmpty() && !runs) add(ClassicRow.Line("none", stringResource(R.string.quiz_none_for_you), tone = ClassicRow.EMPTY))
        if (runs) {
            add(ClassicRow.Heading("h-all", stringResource(R.string.quiz_all_heading)))
            if (all.isEmpty()) add(ClassicRow.Line("none-all", stringResource(R.string.quiz_none_made), tone = ClassicRow.EMPTY))
            all.sortedWith(compareBy<Quiz> { listOf(Quiz.OPEN, Quiz.DRAFT, Quiz.CLOSED).indexOf(it.status) }.thenBy { it.title.lowercase() }).forEach { q ->
                add(ClassicRow.Item(q.id, q.title, listOf(statusSaid(q), pluralStringResource(R.plurals.quiz_questions_count, q.questions.size, q.questions.size))
                    .joinToString(". "), open, R.drawable.ic_tool_quizzes, QUIZ_COLOUR) { onOpen(q) })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.menu_close), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/**
 * Answering: every question with its options as one choice each, how many are answered so far, and sending once, after
 * saying it cannot be changed.
 */
@Composable
internal fun AnswerPage(quiz: Quiz, busy: Boolean, notice: Notice?, onSend: (List<Int>) -> Unit, onBack: () -> Unit) {
    val choices = remember(quiz.id) { mutableStateListOf<Int>().apply { repeat(quiz.questions.size) { add(-1) } } }
    var confirming by remember { mutableStateOf(false) }
    val done = choices.count { it >= 0 }
    Page(top = { QuizHeading(quiz.title) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        if (quiz.about.isNotBlank()) Text(quiz.about, style = MaterialTheme.typography.bodyLarge)
        quiz.questions.forEachIndexed { i, q ->
            SectionTitle(stringResource(R.string.quiz_question_of, i + 1, quiz.questions.size))
            RadioChoices(q.text, q.options.mapIndexed { j, o -> j.toString() to o }, choices[i].takeIf { it >= 0 }?.toString(), enabled = !busy) {
                choices[i] = it.toInt(); confirming = false
            }
        }
        StatusText(stringResource(R.string.quiz_answered_so_far, done, quiz.questions.size), isError = false)
        if (!confirming) Button(onClick = { confirming = true }, enabled = !busy && done > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.quiz_send))
        } else {
            StatusText(if (done < quiz.questions.size) stringResource(R.string.quiz_send_ask_some, quiz.questions.size - done) else stringResource(R.string.quiz_send_ask), isError = false)
            Button(onClick = { onSend(choices.toList()) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_send_yes)) }
            OutlinedButton(onClick = { confirming = false }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_send_not_yet)) }
        }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_back)) }
    }
}

/** One's own result: sent and waiting, or once closed, one's score, the winners and each question with the right answer. */
@Composable
internal fun QuizResultPage(quiz: Quiz, my: QuizAnswer?, key: List<Int>?, notice: Notice?, onBack: () -> Unit) {
    ClassicPage(top = { QuizHeading(quiz.title) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        when {
            quiz.status != Quiz.CLOSED -> add(ClassicRow.Line("sent", stringResource(R.string.quiz_sent_waiting), tone = ClassicRow.GOOD, live = true))
            my == null -> add(ClassicRow.Line("not-answered", stringResource(R.string.quiz_you_did_not_answer), tone = ClassicRow.EMPTY))
            key != null -> add(ClassicRow.Figures("score", listOf(
                ClassicRow.Figure(stringResource(R.string.quiz_fig_your_score), stringResource(R.string.quiz_score_of, QuizMath.score(quiz, key, my.choices), quiz.points)),
                ClassicRow.Figure(stringResource(R.string.quiz_fig_answered), quiz.answered.toString()))))
        }
        if (quiz.status == Quiz.CLOSED && quiz.results.isNotEmpty()) {
            add(ClassicRow.Heading("h-winners", stringResource(R.string.quiz_winners)))
            quiz.results.forEachIndexed { i, r -> add(ClassicRow.Line("w-$i", stringResource(R.string.quiz_place_line, i + 1, r.name, r.score), tone = if (i == 0) ClassicRow.GOOD else ClassicRow.PLAIN)) }
        }
        if (quiz.status == Quiz.CLOSED && key != null) {
            add(ClassicRow.Heading("h-answers", stringResource(R.string.quiz_right_answers)))
            quiz.questions.forEachIndexed { i, q ->
                val right = q.options.getOrNull(key.getOrNull(i) ?: -1).orEmpty()
                val chose = my?.choices?.getOrNull(i)?.let { q.options.getOrNull(it) }
                add(ClassicRow.Line("q-$i", "${i + 1}. ${q.text} " + stringResource(R.string.quiz_right_is, right) +
                    (chose?.let { " " + stringResource(if (it == right) R.string.quiz_you_got_it else R.string.quiz_you_chose, it) } ?: ""),
                    tone = when { chose == null -> ClassicRow.PLAIN; chose == right -> ClassicRow.GOOD; else -> ClassicRow.WARN }))
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.quiz_back), ClassicRow.QUIET, onClick = onBack))
    })
}

/** For those who run quizzes: a quiz's state and figures, opening and closing it, and every result once answered. */
@Composable
internal fun QuizRunPage(quiz: Quiz, answers: List<QuizAnswer>, key: List<Int>, groups: List<Group>, myEmail: String, busy: Boolean, notice: Notice?, returnTo: String?,
                         onChange: () -> Unit, onOpenIt: () -> Unit, onClose: () -> Unit, onAnswerIt: () -> Unit, onBack: () -> Unit) {
    var closing by remember { mutableStateOf(false) }
    val ranking = QuizMath.ranking(quiz, key, answers)
    ClassicPage(top = { QuizHeading(quiz.title) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (busy) add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        add(ClassicRow.Line("status", statusSaid(quiz), tone = when (quiz.status) { Quiz.OPEN -> ClassicRow.WAIT; Quiz.CLOSED -> ClassicRow.GOOD; else -> ClassicRow.PLAIN }))
        add(ClassicRow.Figures("figures", listOf(
            ClassicRow.Figure(stringResource(R.string.quiz_fig_questions), quiz.questions.size.toString()),
            ClassicRow.Figure(stringResource(R.string.quiz_fig_answered), answers.size.toString()),
            ClassicRow.Figure(stringResource(R.string.quiz_fig_best), ranking.firstOrNull()?.second?.let { stringResource(R.string.quiz_score_of, it, quiz.points) } ?: "-"))))
        add(ClassicRow.Line("who", if (quiz.everyone) stringResource(R.string.quiz_for_everyone)
            else stringResource(R.string.quiz_for_groups, groups.filter { it.id in quiz.groups }.joinToString(", ") { it.name })))
        val problem = QuizMath.problem(quiz, key)
        when (quiz.status) {
            Quiz.DRAFT -> {
                problem?.let { add(ClassicRow.Line("problem", stringResource(it), tone = ClassicRow.WARN)) }
                add(ClassicRow.Action("open-it", stringResource(R.string.quiz_open_it), ClassicRow.FILLED, enabled = !busy && problem == null, onClick = onOpenIt))
                add(ClassicRow.Action(CHANGE, stringResource(R.string.quiz_change), enabled = !busy, onClick = onChange))
            }
            Quiz.OPEN -> {
                if (quiz.asks(myEmail)) add(ClassicRow.Action(ANSWER, stringResource(R.string.quiz_answer_open), onClick = onAnswerIt))
                if (!closing) add(ClassicRow.Action("close", stringResource(R.string.quiz_close), ClassicRow.REMOVES, enabled = !busy) { closing = true })
                else {
                    add(ClassicRow.Line("close-ask", pluralStringResource(R.plurals.quiz_close_ask, answers.size, answers.size), live = true))
                    add(ClassicRow.Action("close-yes", stringResource(R.string.quiz_close_yes), ClassicRow.FILLED, enabled = !busy) { closing = false; onClose() })
                    add(ClassicRow.Action("close-no", stringResource(R.string.quiz_send_not_yet), ClassicRow.QUIET) { closing = false })
                }
            }
        }
        if (ranking.isNotEmpty()) {
            add(ClassicRow.Heading("h-ranking", stringResource(R.string.quiz_ranking)))
            ranking.forEachIndexed { i, (a, score) -> add(ClassicRow.Line("rank-${a.email}", stringResource(R.string.quiz_place_line, i + 1, a.name.ifBlank { a.email }, score),
                tone = if (i < quiz.winners && score > 0) ClassicRow.GOOD else ClassicRow.PLAIN)) }
            add(ClassicRow.Heading("h-questions", stringResource(R.string.quiz_how_questions_went)))
            QuizMath.rightShare(quiz, key, answers).forEachIndexed { i, share ->
                add(ClassicRow.Line("share-$i", stringResource(R.string.quiz_question_share, i + 1, quiz.questions[i].text, share)))
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.quiz_back), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/**
 * Making or changing a quiz: its title, what it is about, who answers, how many winners, and its questions, each with
 * its options (one a line), the right one and its points.
 */
@Composable
internal fun QuizFormPage(before: Quiz?, startKey: List<Int>, groups: List<Group>, busy: Boolean, notice: Notice?,
                          onSave: (Quiz, List<Int>) -> Unit, onBack: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(before?.title.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(before?.about.orEmpty()) }
    var everyone by rememberSaveable { mutableStateOf(before?.everyone ?: true) }
    var chosen by rememberSaveable { mutableStateOf(before?.groups.orEmpty().toSet()) }
    var winnersText by rememberSaveable { mutableStateOf((before?.winners ?: 3).toString()) }
    val texts = remember { mutableStateListOf<String>().apply { addAll(before?.questions?.map { it.text } ?: listOf("")) } }
    val options = remember { mutableStateListOf<String>().apply { addAll(before?.questions?.map { it.options.joinToString("\n") } ?: listOf("")) } }
    val rights = remember { mutableStateListOf<Int>().apply { addAll(before?.questions?.indices?.map { startKey.getOrElse(it) { -1 } } ?: listOf(-1)) } }
    val points = remember { mutableStateListOf<String>().apply { addAll(before?.questions?.map { it.points.toString() } ?: listOf("1")) } }
    var tried by remember { mutableStateOf(false) }
    fun quiz() = (before ?: Quiz("", "")).copy(title = title.trim(), about = about.trim(), everyone = everyone, groups = if (everyone) emptyList() else chosen.toList(),
        winners = winnersText.toIntOrNull()?.coerceIn(0, 20) ?: 3,
        questions = texts.indices.map { i -> QuizQuestion(texts[i].trim(), options[i].lines().map(String::trim).filter(String::isNotEmpty).take(Quiz.MOST_OPTIONS),
            points[i].toIntOrNull()?.coerceIn(1, 100) ?: 1) })
    val problem = QuizMath.problem(quiz(), rights.toList())
    Page(top = { QuizHeading(stringResource(if (before == null) R.string.quiz_make else R.string.quiz_change)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        TextInput(title, { title = it.take(200) }, stringResource(R.string.quiz_title))
        TextInput(about, { about = it.take(4000) }, stringResource(R.string.quiz_about), help = stringResource(R.string.quiz_about_help), kind = InputKind.Lines)
        RadioChoices(stringResource(R.string.quiz_who), listOf(EVERYONE to stringResource(R.string.quiz_for_everyone), SOME to stringResource(R.string.quiz_for_chosen)),
            if (everyone) EVERYONE else SOME) { everyone = it == EVERYONE }
        if (!everyone) MultiDropDownChoice(stringResource(R.string.quiz_which_groups), groups.map { it.id to it.name }, chosen) { chosen = it }
        TextInput(winnersText, { winnersText = it.filter(Char::isDigit).take(2) }, stringResource(R.string.quiz_winners_count), kind = InputKind.Number,
            help = stringResource(R.string.quiz_winners_help))
        texts.indices.forEach { i ->
            SectionTitle(stringResource(R.string.quiz_question_of, i + 1, texts.size))
            TextInput(texts[i], { texts[i] = it.take(500) }, stringResource(R.string.quiz_question_text))
            TextInput(options[i], { options[i] = it.take(2000) }, stringResource(R.string.quiz_options), help = stringResource(R.string.quiz_options_help), kind = InputKind.Lines)
            val opts = options[i].lines().map(String::trim).filter(String::isNotEmpty)
            if (opts.size >= 2) DropDownChoice(stringResource(R.string.quiz_right_option), opts.mapIndexed { j, o -> j.toString() to o }, rights[i].takeIf { it in opts.indices }?.toString()) { rights[i] = it.toInt() }
            TextInput(points[i], { points[i] = it.filter(Char::isDigit).take(3) }, stringResource(R.string.quiz_points), kind = InputKind.Number)
            if (texts.size > 1) TextButton(onClick = { texts.removeAt(i); options.removeAt(i); rights.removeAt(i); points.removeAt(i) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.quiz_remove_question, i + 1)) }
        }
        if (texts.size < Quiz.MOST_QUESTIONS) OutlinedButton(onClick = { texts.add(""); options.add(""); rights.add(-1); points.add("1") }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.quiz_add_question)) }
        // Saved as a draft whatever is missing; opening it waits until it is complete.
        if (tried && title.isBlank()) StatusText(stringResource(R.string.quiz_title_needed), isError = true)
        problem?.takeIf { title.isNotBlank() }?.let { StatusText(stringResource(R.string.quiz_draft_until, stringResource(it)), isError = false) }
        Button(onClick = { tried = true; if (title.isNotBlank()) onSave(quiz(), rights.toList()) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.quiz_save))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

private const val EVERYONE = "everyone"
private const val SOME = "some"
private const val QUIZ_COLOUR = 0xFF7B3FA0.toInt()
