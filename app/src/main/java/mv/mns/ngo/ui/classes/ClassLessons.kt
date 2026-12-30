package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassLesson
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.LessonsSource
import mv.mns.ngo.data.NoticeText
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.tapRows

private const val NEW_LESSON = "@new"

/**
 * A class's lesson notes (owner, 2026-12-06): the list, newest first; each read line by line, its phone numbers,
 * emails and links to tap. Its teachers and those who look after it ([canWrite]) write, change, share and remove
 * them; a student ([sharedOnly]) reads those shared.
 */
@Composable
internal fun LessonsArea(orgId: String, c: SchoolClass, canWrite: Boolean, sharedOnly: Boolean, actor: Actor, onBack: () -> Unit,
                         source: LessonsSource = remember { LessonsSource() }) {
    var lessons by remember(c.id) { mutableStateOf<List<ClassLesson>?>(null) }
    LaunchedEffect(c.id, sharedOnly) { source.watch(orgId, c.id, sharedOnly).collect { a -> a.getOrNull()?.let { lessons = it } } }
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var writing by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember(c.id) { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun run(action: suspend () -> ActionResult, done: Int, then: () -> Unit) {
        busy = true; notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> { then(); notice = Notice(done, isError = false) }
                is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
            }
            busy = false
        }
    }

    writing?.let { id ->
        val existing = lessons?.firstOrNull { it.id == id }
        val writer = c.teachers.firstOrNull { it.email == actor.email }?.name ?: actor.email
        LessonFormPage(c, existing, busy, notice, onSave = { l ->
            val lesson = l.copy(id = existing?.id ?: ClassLesson.newId(), byName = existing?.byName ?: writer, byEmail = existing?.byEmail ?: actor.email)
            run({ source.save(orgId, c.id, lesson, actor) }, R.string.lesson_saved) { writing = null; open = lesson.id }
        }, onBack = { writing = null; notice = null })
        return
    }
    val shown = open?.let { id -> lessons?.firstOrNull { it.id == id } }
    if (shown != null) {
        LessonPage(c, shown, canWrite, busy, notice, onChange = { writing = shown.id; notice = null },
            onRemove = { run({ source.remove(orgId, c.id, shown, actor) }, R.string.lesson_removed) { open = null; returnTo = null } },
            onNoApp = { notice = Notice(R.string.notice_tap_no_app) },
            onBack = { returnTo = "l-${shown.id}"; open = null; notice = null })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice!!.spoken(), notice!!.isError, live = true))
        }
        if (canWrite) add(ClassicRow.Action("add", stringResource(R.string.lesson_add), ClassicRow.FILLED, enabled = !busy) { writing = NEW_LESSON; notice = null })
        val list = lessons
        when {
            list == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            list.isEmpty() -> add(ClassicRow.Line("none", stringResource(if (canWrite) R.string.lessons_none else R.string.lessons_none_student), tone = ClassicRow.EMPTY))
        }
        list.orEmpty().forEach { l ->
            add(ClassicRow.Item("l-${l.id}", l.title, listOfNotNull(l.date.ifBlank { null }?.let { Dates.shown(it) },
                if (!l.shared) stringResource(R.string.lesson_not_shared) else null).joinToString(". "), openWord) { open = l.id; notice = null })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.lessons_heading, c.name)) }, rows = rows, focusId = returnTo)
}

/** One lesson: who wrote it and for which day, then each line on its own with what it has to tap. */
@Composable
private fun LessonPage(c: SchoolClass, l: ClassLesson, canWrite: Boolean, busy: Boolean, notice: Notice?, onChange: () -> Unit,
                       onRemove: () -> Unit, onNoApp: () -> Unit, onBack: () -> Unit) {
    var removing by remember(l.id) { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("about", listOfNotNull(stringResource(R.string.lesson_by, l.byName.ifBlank { l.byEmail }, Dates.shown(l.date)),
            if (!l.shared) stringResource(R.string.lesson_not_shared) else null).joinToString(". ")))
        NoticeText.paragraphs(l.text).forEachIndexed { i, p ->
            add(ClassicRow.Line("p-$i", p, paragraph = true))
            addAll(tapRows("t-$i", p, onNoApp))
        }
        if (canWrite) {
            add(ClassicRow.Action("change", stringResource(R.string.lesson_change), enabled = !busy, onClick = onChange))
            add(ClassicRow.Action("remove", stringResource(R.string.lesson_remove), ClassicRow.DANGER, enabled = !busy) { removing = true })
        }
        add(ClassicRow.Action("back", stringResource(R.string.lessons_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(l.title) }, rows = rows)
    if (removing) ConfirmDialog(stringResource(R.string.lesson_remove), stringResource(R.string.lesson_remove_ask, l.title),
        yes = stringResource(R.string.policy_remove_yes), no = stringResource(R.string.cancel), onYes = { removing = false; onRemove() },
        onDismiss = { removing = false })
}

/** Writing or changing a lesson: its title, its day, the lesson itself, and whether students read it now. */
@Composable
private fun LessonFormPage(c: SchoolClass, existing: ClassLesson?, busy: Boolean, notice: Notice?, onSave: (ClassLesson) -> Unit, onBack: () -> Unit) {
    val key = existing?.id ?: NEW_LESSON
    var title by rememberSaveable(key) { mutableStateOf(existing?.title.orEmpty()) }
    var date by rememberSaveable(key) { mutableStateOf(existing?.date ?: Conditions.today()) }
    var text by rememberSaveable(key) { mutableStateOf(existing?.text.orEmpty()) }
    var shared by rememberSaveable(key) { mutableStateOf(existing?.shared ?: true) }
    var checked by rememberSaveable(key) { mutableStateOf(false) }
    BackHandler(enabled = !busy, onBack = onBack)
    val lesson = ClassLesson(key, title, date, text, shared)
    val problem = ClassLesson.problem(lesson)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(existing?.title ?: stringResource(R.string.lesson_add)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Section {
            Column(Modifier.padding(16.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.lesson_title), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.lesson_title_help), error = if (checked && problem == R.string.lesson_error_title) stringResource(problem) else null)
            }
            DateChoice(stringResource(R.string.lesson_date), date, enabled = !busy) { picked -> picked?.let { date = it } }
            Column(Modifier.padding(16.dp)) {
                TextInput(text, { text = it }, stringResource(R.string.lesson_text), kind = InputKind.Lines, enabled = !busy,
                    help = stringResource(R.string.lesson_text_help), error = if (checked && problem == R.string.lesson_error_text) stringResource(problem) else null)
            }
            CheckRow(stringResource(R.string.lesson_shared), stringResource(R.string.lesson_shared_help, c.name), shared, enabled = !busy) { shared = it }
        }
        if (checked && problem != null) StatusText(stringResource(problem), isError = true, paragraph)
        Button(onClick = { checked = true; if (problem == null) onSave(lesson) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.access_save_button)) }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}
