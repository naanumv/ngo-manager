package mv.mns.ngo.ui.classes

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.ClassAttendanceImport
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ClassResults
import mv.mns.ngo.data.ClassCalendar
import mv.mns.ngo.data.AssessmentPlan
import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ManyDaysParticipation
import mv.mns.ngo.data.ClassTest
import mv.mns.ngo.data.SitCondition
import mv.mns.ngo.data.SitStanding
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.data.TeacherAttendance
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/**
 * A class's sessions, newest first, each with how many were present; a teacher adds one and marks who came and, for
 * each one present, the participation mark of the day.
 */
@Composable
internal fun SessionsArea(orgId: String, c: SchoolClass, sessions: List<ClassSession>?, keeps: Boolean, actor: Actor, source: ClassesSource,
                          onBack: () -> Unit,
                          /** Every session of the class, in any term: days already kept are never brought in twice. */
                          allSessions: List<ClassSession>? = null,
                          /** Requests to be excused that were accepted: a new day's marking starts with them. */
                          accepted: List<mv.mns.ngo.data.ExcuseRequest> = emptyList(),
                          /** Joined into another class: its days kept are filled in or brought in, no new day is added. */
                          pastOnly: Boolean = false,
                          /** Days holding only the teachers' attendance: a students' day marked on one of them becomes that day. */
                          teacherDays: List<ClassSession> = emptyList(),
                          /** Opened from "Mark today's class" (reviewer, 2026-12-27: the teacher's day in one tap): today's
                           *  marking starts at once, for those who keep the class. */
                          startToday: Boolean = false) {
    val myName = LocalMyName.current
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(if (startToday && keeps) NEW else null) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val session = if (open == NEW || open == IMPORT) null else sessions?.firstOrNull { it.id == open }
    // The timetable (owner, 2026-12-05: marking connected to it): the days it met and nobody marked yet, each started
    // from there. Only those days are marked (owner, 2026-12-07): a class held another day is first moved or added.
    val entries = rememberEntries(orgId)
    val changes = rememberChanges(orgId, listOf(c), source)[c.id].orEmpty()
    var newDay by rememberSaveable(c.id) { mutableStateOf<String?>(if (startToday && keeps) Conditions.today() else null) }
    // The buttons a day not on the timetable is first moved or added with, named in the message that says so.
    val dayButtons = listOf(stringResource(R.string.class_change_move), stringResource(R.string.class_change_extra),
        stringResource(R.string.class_days_changed))
    val unmarked = if (keeps && !pastOnly && !c.finished && allSessions != null) ClassCalendar.unmarked(c, Conditions.today(), allSessions, entries, changes) else emptyList()
    if (open == IMPORT) {
        AttendanceImportPage(c, (allSessions ?: sessions).orEmpty(), busy, notice,
            onImport = { list, joinedBack ->
                busy = true; notice = null
                scope.launch {
                    // Students added after kept days now have marks on them: their joined date moves back first.
                    var problem: ActionResult.Problem? = if (joinedBack.isEmpty()) null
                        else source.saveStudentDates(orgId, c, joinedBack, actor) as? ActionResult.Problem
                    // One after another, as each is saved by hand: each also goes to the students' own views.
                    for (s in list) { if (problem != null) break; (source.saveSession(orgId, c, s, actor, myName) as? ActionResult.Problem)?.let { problem = it } }
                    problem?.let { notice = Notice(it.message, args = it.args) }
                        ?: run { returnTo = IMPORT; open = null; notice = Notice(R.string.class_import_done, args = listOf(list.size.toString()), isError = false) }
                    busy = false
                }
            },
            onBack = { returnTo = IMPORT; open = null; notice = null })
        return
    }
    if (open != null && (open == NEW || session != null)) {
        val close = { returnTo = session?.let { "s-${it.id}" } ?: "add"; open = null; notice = null }
        // Teachers' attendance is changed only by those chosen to mark it (owner, 2026-12-05: a teacher marking the
        // students saw themselves to mark); with no one chosen, by those who look after the class and do not teach it.
        val marksTeachers = if (c.teacherMarkers.isNotEmpty()) actor.email in c.teacherMarkers
            else keeps && c.teachers.none { it.email == actor.email }
        val startDay = newDay
        val startTopic = startDay?.let { d -> ClassCalendar.meetingsOn(d, listOf(c), entries, mapOf(c.id to changes)).firstOrNull()?.slot?.subject }.orEmpty()
        SessionPage(c, session, sessions.orEmpty(), keeps, busy, notice, accepted, marksTeachers, startDay, startTopic,
            onSave = { marked ->
                busy = true; notice = null
                // A new day on a date whose teachers were marked already becomes that day, keeping their marks (but for
                // those marked here).
                val held = if (session == null) teacherDays.firstOrNull { it.date == marked.date } else null
                val s = (held?.let { h -> c.teachers.fold(marked.copy(id = h.id, teachersOnly = false)) { d, t ->
                    if (TeacherAttendance.markOf(t.key, d) != null) d else TeacherAttendance.marked(d, t.key, TeacherAttendance.markOf(t.key, h))
                } } ?: marked).let { d -> TeacherAttendance.signed(d, session ?: held, actor.email, System.currentTimeMillis()) }
                val wrongDay = if (session == null) ClassCalendar.markingProblem(c, s.date, Conditions.today(), entries, changes) else null
                if (wrongDay != null) { notice = Notice(wrongDay, args = listOf(Dates.shown(s.date)) + dayButtons); busy = false; return@SessionPage }
                scope.launch {
                    when (val r = source.saveSession(orgId, c, s, actor, myName)) {
                        ActionResult.Done -> { returnTo = "s-${s.id}"; open = null; notice = Notice(R.string.class_session_saved, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onRemove = session?.takeIf { keeps }?.let { s -> {
                busy = true; notice = null
                scope.launch {
                    when (val r = source.removeSession(orgId, c, s, actor)) {
                        ActionResult.Done -> { returnTo = "add"; open = null; notice = Notice(R.string.class_session_removed, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            } },
            onBack = close)
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        // Each day the timetable met and nobody marked yet, today's first.
        unmarked.forEach { d ->
            val m = ClassCalendar.meetingsOn(d, listOf(c), entries, mapOf(c.id to changes)).firstOrNull()
            add(ClassicRow.Action("mark-$d", stringResource(R.string.class_mark_day, listOfNotNull(dayName(d), m?.let { meetingWords(it, showClass = false) })
                .joinToString(", ")), if (d == unmarked.first()) ClassicRow.FILLED else ClassicRow.OUTLINED) { newDay = d; open = NEW; notice = null })
        }
        if (keeps && !pastOnly && !c.finished) add(ClassicRow.Action("add", stringResource(R.string.class_session_add_other),
            if (unmarked.isEmpty()) ClassicRow.FILLED else ClassicRow.OUTLINED) { newDay = null; open = NEW; notice = null })
        if (keeps && !c.finished && c.attendanceImport) add(ClassicRow.Action(IMPORT, stringResource(R.string.class_import_open)) { open = IMPORT; notice = null })
        when {
            sessions == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            sessions.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.class_sessions_none), tone = ClassicRow.EMPTY))
        }
        sessions.orEmpty().sortedByDescending { it.date }.forEach { s ->
            add(ClassicRow.Item("s-${s.id}", listOfNotNull(Dates.shown(s.date), s.topic.ifBlank { null }).joinToString(", "),
                c.studentsOn(s.date).filter { it.key !in s.away }.let { there ->
                    stringResource(R.string.class_session_present, s.present.count { k -> there.any { it.key == k } }, there.size) }, openWord) {
                open = s.id; notice = null
            })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_sessions_heading, c.name)) }, rows = rows, focusId = returnTo)
}

private const val NEW = "@new"

/**
 * One session, as a list (owner's hard rule: a long screen is a list, not one long form): its day and topic, everyone
 * present at once, each student ticked present or not, and for each one present a short page with the participation
 * mark and the lesson of the day (with "Next student", so a whole class is marked in a row).
 */
@Composable
internal fun SessionPage(c: SchoolClass, existing: ClassSession?, all: List<ClassSession>, keeps: Boolean, busy: Boolean, notice: Notice?,
                        accepted: List<mv.mns.ngo.data.ExcuseRequest>, marksTeachers: Boolean, startDay: String?, startTopic: String,
                        onSave: (ClassSession) -> Unit, onRemove: (() -> Unit)?, onBack: () -> Unit) {
    var date by rememberSaveable { mutableStateOf(existing?.date ?: startDay ?: Conditions.today()) }
    var topic by rememberSaveable { mutableStateOf(existing?.topic ?: startTopic) }
    var present by remember { mutableStateOf(existing?.present ?: emptySet()) }
    var marks by remember { mutableStateOf(existing?.participation ?: emptyMap()) }
    var notes by remember { mutableStateOf(existing?.notes ?: emptyMap()) }
    // Each teacher's mark that day (owner, 2026-12-07: present, absent, on leave, or not marked).
    var teacherMarks by remember { mutableStateOf(c.teachers.associate { t -> t.key to existing?.let { TeacherAttendance.markOf(t.key, it) } }) }
    var excused by remember { mutableStateOf(existing?.excused ?: emptySet()) }
    // Those not counted that day (not in the class then, or a sheet left them unmarked).
    var away by remember { mutableStateOf(existing?.away ?: emptySet()) }
    // Why each excused student was away (owner, 2026-12-03: the teacher writes the reason).
    var reasons by remember { mutableStateOf(existing?.reasons ?: emptyMap()) }
    // Live while open (owner, 2026-12-05: two people on one page see each other's saves): the students this person
    // has changed keep their changes; everyone else follows the day as saved by anyone.
    var touched by remember { mutableStateOf(emptySet<String>()) }
    androidx.compose.runtime.LaunchedEffect(existing) {
        val saved = existing ?: return@LaunchedEffect
        fun mine(k: String) = k in touched
        present = present.filter(::mine).toSet() + saved.present.filterNot(::mine)
        excused = excused.filter(::mine).toSet() + saved.excused.filterNot(::mine)
        away = away.filter(::mine).toSet() + saved.away.filterNot(::mine)
        marks = marks.filterKeys(::mine) + saved.participation.filterKeys { !mine(it) }
        notes = notes.filterKeys(::mine) + saved.notes.filterKeys { !mine(it) }
        reasons = reasons.filterKeys(::mine) + saved.reasons.filterKeys { !mine(it) }
    }
    // Only those in the class that day: one who left before it, or came after it, is not on its list (owner, 2026-12-05).
    val inClass = c.studentsOn(date)
    // A new day starts with those whose request to be excused was accepted for it, with their reason; still the
    // teacher's to change (one who comes after all is marked present).
    if (existing == null) androidx.compose.runtime.LaunchedEffect(date) {
        accepted.filter { !it.teacher && it.date == date && it.key !in present && inClass.any { s -> s.key == it.key } }.forEach { e ->
            excused = excused + e.key; away = away - e.key
            if (reasons[e.key].isNullOrBlank()) reasons = reasons + (e.key to e.reason)
        }
        // Teachers whose request for the day was accepted start on leave, for those who mark the teachers here.
        accepted.filter { it.teacher && it.status == mv.mns.ngo.data.ExcuseRequest.ACCEPTED && it.date == date && teacherMarks[it.key] == null }
            .forEach { e -> teacherMarks = teacherMarks + (e.key to ClassAttendanceImport.EXCUSED) }
    }
    var confirming by rememberSaveable { mutableStateOf(false) }
    // A day from the timetable starts on its students; another day starts on its date and topic.
    var details by rememberSaveable { mutableStateOf(existing == null && startDay == null) }
    var student by rememberSaveable { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable { mutableStateOf<String?>(null) }
    val edit = keeps && !busy
    val participation = c.plan.parts.any { it.kind == mv.mns.ngo.data.AssessmentPart.PARTICIPATION }
    val outOf = c.plan.participationOutOf
    val markWords = (0..outOf).map { it.toString() to stringResource(R.string.class_mark_out_of, it.toString(), outOf.toString()) }

    if (details && keeps) {
        val done = { details = false; backFrom = "details" }
        BackHandler(enabled = !busy, onBack = done)
        Page(top = { ClassHeading(stringResource(R.string.class_session_details)) }) {
            Section {
                DateChoice(stringResource(R.string.class_session_date), date, enabled = edit) { picked -> picked?.let { date = it } }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(16.dp)) {
                    TextInput(topic, { topic = it }, stringResource(R.string.class_session_topic), enabled = edit)
                }
            }
            Button(onClick = done, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
        }
        return
    }
    val p = inClass.firstOrNull { it.key == student }
    if (p != null && keeps) {
        // One student of the day: their mark and lesson (or, excused, why they were away), then the next one.
        val isExcused = p.key in excused && p.key !in present
        val inOrder = inClass.filter { if (isExcused) it.key in excused && it.key !in present else it.key in present }
        val next = inOrder.getOrNull(inOrder.indexOfFirst { it.key == p.key } + 1)
        // A stretch of verses typed wrong holds the page (owner and reviewer, 2026-12-27: an impossible verse let Done
        // keep the last right stretch, unseen): nothing goes on until it is put right or "Not marked" is chosen.
        var rangeWrong by remember(p.key) { mutableStateOf(false) }
        val done = { student = null; backFrom = "d-${p.key}" }
        BackHandler(enabled = !busy, onBack = done)
        Page(top = { ClassHeading(p.name) }) {
            if (isExcused) Section {
                Column(Modifier.padding(16.dp)) {
                    androidx.compose.runtime.key(p.key) {
                        TextInput(reasons[p.key].orEmpty(), { t -> touched = touched + p.key; reasons = reasons + (p.key to t) }, stringResource(R.string.class_session_reason),
                            enabled = edit, help = stringResource(R.string.class_session_reason_help))
                    }
                }
            } else Section {
                if (participation) {
                    DropDownChoice(stringResource(R.string.class_session_participation_mark), listOf("" to stringResource(R.string.class_not_marked)) + markWords,
                        marks[p.key]?.toString().orEmpty(), edit) { v -> touched = touched + p.key; marks = if (v.isEmpty()) marks - p.key else marks + (p.key to v.toInt()) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                // What they did today, starting from where they stopped last time (owner: "this student has last read here").
                val last = ClassResults.lastNote(p.key, all.filter { it.id != existing?.id }, before = date)
                // A class that memorises chooses the surah and its verses (owner, 2026-12-12: typed by hand, names were
                // spelt differently each time); the note is written from the choice, and can still be added to.
                if (c.recitation) {
                    val res = androidx.compose.ui.platform.LocalContext.current.resources
                    val chosen = mv.mns.ngo.data.Quran.recited(notes[p.key].orEmpty())
                    // Where they go on from: the verse after the last day's, when it was chosen this way.
                    val goOn = last?.second?.let { mv.mns.ngo.data.Quran.recited(it) }?.let { mv.mns.ngo.data.Quran.next(it) }
                    fun note(surah: Int, from: Int, to: Int, toSurah: Int = surah) {
                        touched = touched + p.key
                        notes = notes + (p.key to recitedWords(res, mv.mns.ngo.data.Quran.Recited(surah, from, to, toSurah)))
                    }
                    androidx.compose.runtime.key(p.key, "surah") {
                        // Found by typing its number or part of its name (owner, 2026-12-12).
                        DropDownChoice(stringResource(R.string.class_recited_surah), listOf("" to stringResource(R.string.class_not_marked)) +
                            mv.mns.ngo.data.Quran.SURAHS.map { it.number.toString() to "${it.number}. ${it.name}" },
                            chosen?.surah?.toString().orEmpty(), edit, search = true) { v ->
                            val n = v.toIntOrNull()
                            if (n == null) { touched = touched + p.key; notes = notes - p.key }
                            else { val from = goOn?.takeIf { it.surah == n }?.from ?: 1; note(n, from, from) }
                        }
                    }
                    if (chosen == null) androidx.compose.runtime.SideEffect { rangeWrong = false }
                    if (chosen != null) androidx.compose.runtime.key(p.key, chosen.surah) {
                        // The verses typed, not chosen from a list of hundreds (owner, 2026-12-12); the note follows
                        // once the stretch is real. It can end in a later surah (owner, 2026-12-16: from Al-Fatihah 2 to
                        // Al-Baqarah 10): the end's verse is then of that surah.
                        val verses = mv.mns.ngo.data.Quran.SURAHS[chosen.surah - 1].verses
                        var fromText by rememberSaveable { mutableStateOf(chosen.from.toString()) }
                        var toText by rememberSaveable { mutableStateOf(chosen.to.toString()) }
                        var endSurah by rememberSaveable { mutableStateOf(chosen.toSurah) }
                        val endVerses = mv.mns.ngo.data.Quran.SURAHS[endSurah - 1].verses
                        val from = fromText.trim().toIntOrNull()?.takeIf { it in 1..verses }
                        fun stretch(f: Int?, e: Int?) = if (f != null && e != null) mv.mns.ngo.data.Quran.Recited(chosen.surah, f, e, endSurah).takeIf { it.fits } else null
                        val to = stretch(from, toText.trim().toIntOrNull())?.to
                        val wrong = stringResource(R.string.class_recited_verses_wrong, verses)
                        val wrongEnd = stringResource(R.string.class_recited_verses_wrong, endVerses)
                        val nowWrong = from == null || to == null
                        androidx.compose.runtime.SideEffect { rangeWrong = nowWrong }
                        Column(Modifier.padding(16.dp)) {
                            TextInput(fromText, { t -> fromText = t; val f = t.trim().toIntOrNull()?.takeIf { it in 1..verses }
                                if (f != null) (stretch(f, toText.trim().toIntOrNull()) ?: stretch(f, f.takeIf { endSurah == chosen.surah }))
                                    ?.let { r -> note(r.surah, r.from, r.to, r.toSurah) } },
                                stringResource(R.string.class_recited_from), kind = InputKind.Number, enabled = edit,
                                error = if (from == null && fromText.isNotBlank()) wrong else null)
                            DropDownChoice(stringResource(R.string.class_recited_to_surah),
                                mv.mns.ngo.data.Quran.SURAHS.drop(chosen.surah - 1).map { it.number.toString() to "${it.number}. ${it.name}" },
                                endSurah.toString(), edit, search = true) { v ->
                                endSurah = v.toIntOrNull() ?: chosen.surah
                                // Written from the new end at once; with a verse that end does not have, the error says so.
                                stretch(from, toText.trim().toIntOrNull())?.let { r -> note(r.surah, r.from, r.to, r.toSurah) }
                            }
                            TextInput(toText, { t -> toText = t; stretch(from, t.trim().toIntOrNull())?.let { r -> note(r.surah, r.from, r.to, r.toSurah) } },
                                stringResource(R.string.class_recited_to), kind = InputKind.Number, enabled = edit,
                                error = if (to == null && toText.isNotBlank()) wrongEnd else null)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Column(Modifier.padding(16.dp)) {
                    androidx.compose.runtime.key(p.key) {
                        TextInput(notes[p.key].orEmpty(), { t -> touched = touched + p.key; notes = notes + (p.key to t) }, stringResource(R.string.class_session_lesson),
                            enabled = edit, help = last?.let { (day, note) -> stringResource(R.string.class_session_note_last, Dates.shown(day), note) }
                                ?: stringResource(R.string.class_session_note_help))
                    }
                }
            }
            if (rangeWrong) StatusText(stringResource(R.string.class_recited_fix_first), isError = true, Modifier.padding(horizontal = 16.dp))
            if (next != null) Button(onClick = { student = next.key }, enabled = !busy && !rangeWrong, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.class_next_student, next.name))
            }
            OutlinedButton(onClick = done, enabled = !busy && !rangeWrong, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_part_done)) }
        }
        return
    }
    BackHandler(enabled = !busy, onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    // What a shortcut just did, said at once (owner and reviewer, 2026-12-27): marking everyone together is meant, and
    // the page says so, so a whole class with one mark reads as the teacher's choice, not a mistake.
    var bulkSaid by remember { mutableStateOf<String?>(null) }
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("summary", listOfNotNull(Dates.shown(date), topic.ifBlank { null }).joinToString(", ")))
        if (keeps) add(ClassicRow.Item("details", stringResource(R.string.class_session_details), null, openWord) { details = true })
        add(ClassicRow.Heading("h-who", stringResource(R.string.class_session_who)))
        add(ClassicRow.Line("count", stringResource(R.string.class_session_present, present.count { k -> inClass.any { it.key == k } }, inClass.size)))
        if (inClass.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_students_none), tone = ClassicRow.EMPTY))
        if (keeps && inClass.isNotEmpty()) add(ClassicRow.Line("shortcuts", stringResource(R.string.class_session_shortcuts_help)))
        if (keeps && inClass.isNotEmpty()) add(ClassicRow.Action("all", stringResource(R.string.class_session_all_present), enabled = edit) {
            present = inClass.map { it.key }.toSet(); excused = emptySet(); away = away - present; touched = touched + present
            bulkSaid = res.getString(R.string.class_session_all_present_done)
        })
        // The same participation mark for everyone present at once; then only the few who differ are changed.
        if (keeps && participation && present.isNotEmpty()) add(ClassicRow.Choice("same", stringResource(R.string.class_session_same_mark), markWords, null) { v ->
            marks = marks + present.associateWith { v.toInt() }; touched = touched + present
            bulkSaid = res.getQuantityString(R.plurals.class_session_same_mark_done, present.size, present.size, v, outOf.toString())
        })
        bulkSaid?.let { add(ClassicRow.Line("bulk-said", it, live = true, tone = ClassicRow.GOOD)) }
        // Each student one choice (owner, 2026-12-03: "what if they are absent?"): present, absent, excused, or not
        // counted that day; everyone present first, then only those who differ.
        val marks4 = attendanceWords()
        inClass.forEach { s ->
            val now = ClassAttendanceImport.markOf(s.key, present, excused, away)
            if (keeps) add(ClassicRow.Choice("p-${s.key}", s.name, marks4, now) { m ->
                touched = touched + s.key
                present = if (m == ClassAttendanceImport.PRESENT) present + s.key else present - s.key
                excused = if (m == ClassAttendanceImport.EXCUSED) excused + s.key else excused - s.key
                away = if (m == ClassAttendanceImport.AWAY) away + s.key else away - s.key
            }) else add(ClassicRow.Line("p-${s.key}", "${s.name}: ${marks4.first { it.first == now }.second}"))
            if (s.key in excused && s.key !in present && (keeps || !reasons[s.key].isNullOrBlank())) {
                add(ClassicRow.Item("d-${s.key}", stringResource(R.string.class_session_reason_of, s.name),
                    reasons[s.key]?.ifBlank { null } ?: stringResource(R.string.class_no_reason), if (keeps) openWord else null,
                    onClick = if (keeps) ({ student = s.key }) else null))
            }
            if (s.key in present && (keeps || marks[s.key] != null || !notes[s.key].isNullOrBlank())) {
                add(ClassicRow.Item("d-${s.key}", stringResource(R.string.class_session_of, s.name), listOfNotNull(
                    if (participation) marks[s.key]?.let { stringResource(R.string.class_mark_out_of, it.toString(), outOf.toString()) }
                        ?: stringResource(R.string.class_not_marked) else null,
                    notes[s.key]?.ifBlank { null }).joinToString(". "), if (keeps) openWord else null,
                    onClick = if (keeps) ({ student = s.key }) else null))
            }
        }
        if (c.teacherAttendance && c.teachers.isNotEmpty()) {
            add(ClassicRow.Heading("h-teachers", stringResource(R.string.class_teachers_attendance)))
            val words = teacherWords()
            c.teachers.forEach { t ->
                val now = teacherMarks[t.key] ?: ClassAttendanceImport.AWAY
                if (!marksTeachers) add(ClassicRow.Line("t-${t.key}", "${t.name}: ${words.first { it.first == now }.second}"))
                else add(ClassicRow.Choice("t-${t.key}", t.name, words, now) { m -> if (edit) teacherMarks = teacherMarks + (t.key to m) })
            }
        }
        if (keeps) add(ClassicRow.Action("save", stringResource(R.string.notice_save), ClassicRow.FILLED, enabled = !busy) {
            val day = ClassSession(existing?.id ?: ClassSession.newId(), date, topic.trim(), present,
                marks.filterKeys { it in present }, notes.filterKeys { it in present }.filterValues { it.isNotBlank() },
                existing?.teachersPresent ?: emptySet(), excused - present, away - present - excused,
                reasons.filterKeys { it in excused && it !in present }.filterValues { it.isNotBlank() },
                existing?.teachersExcused ?: emptySet(), existing?.teachersAbsent ?: emptySet())
            onSave(if (!marksTeachers) day else c.teachers.fold(day) { d, t -> TeacherAttendance.marked(d, t.key, teacherMarks[t.key]) })
        })
        if (onRemove != null) {
            if (!confirming) add(ClassicRow.Action("remove", stringResource(R.string.class_session_remove), enabled = !busy) { confirming = true })
            else {
                add(ClassicRow.Line("remove-ask", stringResource(R.string.class_session_remove_ask), live = true))
                add(ClassicRow.Action("remove-yes", stringResource(R.string.class_remove_yes), ClassicRow.DANGER, enabled = !busy) { confirming = false; onRemove() })
                add(ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { confirming = false })
            }
        }
        add(ClassicRow.Action("back", stringResource(if (keeps) R.string.notice_cancel else R.string.class_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(if (existing == null) R.string.class_session_add else R.string.class_session_heading)) },
        rows = rows, focusId = backFrom)
}

/**
 * The students: each with their attendance, their last lesson, and, where a part has conditions to sit it, where they
 * stand and what it takes to get there, so a teacher sees who to help before a test.
 */
@Composable
internal fun StudentsPage(c: SchoolClass, sessions: List<ClassSession>, tests: List<ClassTest>, onBack: () -> Unit,
                          /** Sessions still planned before the class ends, when known (its end date and timetable). */
                          remaining: Int? = null,
                          /** Changes one session's attendance (teachers and those who look after the class); null to see only. */
                          onSaveSession: ((ClassSession) -> Unit)? = null, busy: Boolean = false, notice: Notice? = null,
                          /** Saves the day a student left ("" still in it); null when this person cannot. */
                          onLeft: ((key: String, leftOn: String) -> Unit)? = null) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val student = c.students.firstOrNull { it.key == open }
    if (student != null) {
        StudentAttendancePage(c, student, sessions, onSaveSession, busy, notice, tests = tests, remaining = remaining, onLeft = onLeft?.let { save -> { on: String -> save(student.key, on) } },
            onBack = { backFrom = "p-${student.key}"; open = null })
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    // Those in the class now first, counted; those who left or moved on apart (owner, 2026-12-05).
    val today = Conditions.today()
    val (current, former) = c.students.sortedBy { it.name.lowercase() }.partition { it.leftOn.isEmpty() || it.leftOn >= today }
    val rows = buildList {
        if (c.students.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_students_none), tone = ClassicRow.EMPTY))
        (current + former).forEach { p ->
            if (p.key == former.firstOrNull()?.key)
                add(ClassicRow.Heading("h-former", pluralStringResource(R.plurals.class_former_students, former.size, former.size)))
            val (attended, held) = ClassResults.attendance(c.plan, p.key, sessions)
            // Short rows (reviewer, 2026-12-27): attendance, then where they stand to sit each part in a few words; the
            // day-by-day detail and the path to a part are on the student's own page.
            val about = listOfNotNull(
                if (held == 0) stringResource(R.string.class_no_sessions_yet)
                else stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / held), attended, held),
                c.cameFrom(p)?.let { stringResource(R.string.class_came_from, it.name, Dates.shown(it.on)) },
                c.movedTo(p)?.let { stringResource(R.string.class_moved_to, it.name, Dates.shown(it.on)) }
                    ?: p.leftOn.ifBlank { null }?.let { stringResource(R.string.class_left_on_said, Dates.shown(it)) }
            )
            // Only what needs the teacher's eye: a part they may not sit yet, or are close to missing; its first line.
            val warnings = if (p in former) emptyList() else c.plan.sitRules.mapNotNull { rule ->
                val st = ClassResults.standing(c.plan, rule.part, p.key, sessions, tests, remaining = remaining) ?: return@mapNotNull null
                if (ClassResults.warns(st)) standingLines(c.plan, st, forStudent = false).first() else null
            }
            // Each opens their attendance day by day (owner, 2026-12-03: change it from the student too).
            add(ClassicRow.Item("p-${p.key}", p.name, (about + warnings).joinToString(" "), openWord) { open = p.key })
        }
        // Said once, not on every line (owner, 2026-12-05: heard again and again with a screen reader).
        val noApp = current.count { it.email == null }
        if (noApp > 0) add(ClassicRow.Line("no-app", pluralStringResource(R.plurals.class_students_no_app, noApp, noApp)))
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(pluralStringResource(R.plurals.class_students_open, current.size, current.size)) }, rows = rows, focusId = backFrom)
}

/**
 * One student's days, newest first: each day present, absent, excused or not counted, and, present, their
 * participation mark (owner, 2026-12-03: "how do I see that day's participation?"); excused, why. Changed here and saved
 * to that day's session, the same record the session page shows (so results and their own view follow).
 */
@Composable
private fun StudentAttendancePage(c: SchoolClass, p: mv.mns.ngo.data.ClassPerson, sessions: List<ClassSession>, onSave: ((ClassSession) -> Unit)?,
                                  busy: Boolean, notice: Notice?, tests: List<ClassTest> = emptyList(), remaining: Int? = null, onLeft: ((String) -> Unit)?, onBack: () -> Unit) {
    var choosingLeft by rememberSaveable(p.key) { mutableStateOf(false) }
    if (choosingLeft && onLeft != null) {
        LeftPage(p, busy, onSave = { on -> onLeft(on); choosingLeft = false }, onCancel = { choosingLeft = false })
        return
    }
    BackHandler(enabled = !busy, onBack = onBack)
    val marks4 = attendanceWords()
    val (attended, held) = ClassResults.attendance(c.plan, p.key, sessions)
    val participation = c.plan.parts.any { it.kind == mv.mns.ngo.data.AssessmentPart.PARTICIPATION }
    val outOf = c.plan.participationOutOf
    val markWords = listOf("" to stringResource(R.string.class_not_marked)) +
        (0..outOf).map { it.toString() to stringResource(R.string.class_mark_out_of, it.toString(), outOf.toString()) }
    val changes = onSave != null && !c.finished
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("sum", if (held == 0) stringResource(R.string.class_no_sessions_yet)
            else stringResource(R.string.class_attendance_said, ClassResults.percent(attended * 100.0 / held), attended, held)))
        // The day they left (owner, 2026-12-05), said to all; changed by those who look after the class.
        val leftWords = p.leftOn.ifBlank { null }?.let { Dates.shown(it) } ?: stringResource(R.string.class_still_in)
        // Where they stand to sit each part, in full: the path to it, or that it is out of reach before the class ends.
        c.plan.sitRules.forEach { rule ->
            ClassResults.standing(c.plan, rule.part, p.key, sessions, tests, remaining = remaining)?.let { st ->
                add(ClassicRow.Line("sit-${rule.part}", standingLines(c.plan, st, forStudent = false).joinToString(" "), error = !st.meets))
            }
        }
        ClassResults.lastNote(p.key, sessions)?.let { (day, note) -> add(ClassicRow.Line("last-note", stringResource(R.string.class_last_lesson, Dates.shown(day), note))) }
        if (onLeft != null) add(ClassicRow.Action("left", stringResource(R.string.class_left_on) + ": " + leftWords, enabled = !busy) { choosingLeft = true })
        else if (p.leftOn.isNotBlank()) add(ClassicRow.Line("left", stringResource(R.string.class_left_on_said, leftWords)))
        // As the points of its weight, as on the results (owner, 2026-12-06: "Participation 100%" was unclear).
        val partPart = c.plan.parts.firstOrNull { it.kind == mv.mns.ngo.data.AssessmentPart.PARTICIPATION }
        if (participation) add(ClassicRow.Line("rate", ClassResults.participation(c.plan, p.key, sessions)
            ?.let { rate -> partPart?.let { partWords(it, rate) } ?: stringResource(R.string.class_participation_rate, ClassResults.percent(rate)) }
            ?: stringResource(R.string.class_participation_none)))
        if (p.email == null) add(ClassicRow.Line("no-app", stringResource(R.string.class_student_no_app)))
        // Only the days they were in the class (owner, 2026-12-05: nothing after they left, nor before they came),
        // with their days in a class joined into this one.
        sessions.filter { s -> p.inClassOn(s.date) || c.joinedFrom.any { j -> s.id.startsWith("${mv.mns.ngo.data.ClassJoins.FROM}${j.classId}:") } }
            .sortedByDescending { it.date }.forEach { s ->
            val day = Dates.shown(s.date)
            val label = listOfNotNull(day, s.topic.ifBlank { null }).joinToString(", ")
            val now = ClassAttendanceImport.markOf(p.key, s.present, s.excused, s.away)
            val mark = s.participation[p.key]?.takeIf { now == ClassAttendanceImport.PRESENT }
            val reason = s.reasons[p.key]?.takeIf { now == ClassAttendanceImport.EXCUSED }
            // A day in a class joined into this one: said with that class's name, changed only there.
            val joinedFrom = c.joinedFrom.firstOrNull { s.id.startsWith("${mv.mns.ngo.data.ClassJoins.FROM}${it.classId}:") }
            if (joinedFrom != null) add(ClassicRow.Line("s-${s.id}", dayWords(stringResource(R.string.class_day_in, label, joinedFrom.name),
                marks4.first { it.first == now }.second, mark?.takeIf { participation }, outOf, null)))
            else if (changes) {
                add(ClassicRow.Choice("s-${s.id}", label, marks4, now) { m ->
                    if (m != now) onSave!!(s.copy(
                        present = if (m == ClassAttendanceImport.PRESENT) s.present + p.key else s.present - p.key,
                        excused = if (m == ClassAttendanceImport.EXCUSED) s.excused + p.key else s.excused - p.key,
                        away = if (m == ClassAttendanceImport.AWAY) s.away + p.key else s.away - p.key,
                        participation = if (m == ClassAttendanceImport.PRESENT) s.participation else s.participation - p.key,
                        reasons = if (m == ClassAttendanceImport.EXCUSED) s.reasons else s.reasons - p.key))
                })
                if (participation && now == ClassAttendanceImport.PRESENT) add(ClassicRow.Choice("m-${s.id}",
                    stringResource(R.string.class_participation_on, day), markWords, mark?.toString().orEmpty()) { v ->
                    if (v != mark?.toString().orEmpty()) onSave!!(s.copy(participation = if (v.isEmpty()) s.participation - p.key else s.participation + (p.key to v.toInt())))
                })
            } else add(ClassicRow.Line("s-${s.id}", dayWords(label, marks4.first { it.first == now }.second,
                mark?.takeIf { participation }, outOf, null)))
            if (reason != null) add(ClassicRow.Line("r-${s.id}", stringResource(R.string.class_reason_said, reason)))
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(p.name) }, rows = rows)
}

/** The day a student left the class, chosen; or cleared, still in it. */
@Composable
private fun LeftPage(p: mv.mns.ngo.data.ClassPerson, busy: Boolean, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var day by rememberSaveable(p.key) { mutableStateOf(p.leftOn.ifBlank { Conditions.today() }) }
    BackHandler(enabled = !busy, onBack = onCancel)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(p.name) }) {
        Text(stringResource(R.string.class_left_help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            DateChoice(stringResource(R.string.class_left_on), day, enabled = !busy) { picked -> picked?.let { day = it } }
        }
        Button(onClick = { onSave(day) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_left_save))
        }
        if (p.leftOn.isNotBlank()) OutlinedButton(onClick = { onSave("") }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_left_clear))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** "1 Feb 2026, class 2: Present, participation 3 out of 3. Reason: sick." */
@Composable
internal fun dayWords(label: String, attendance: String, mark: Int?, outOf: Int, reason: String?): String = listOfNotNull(
    "$label: $attendance",
    mark?.let { stringResource(R.string.class_participation_mark_said, stringResource(R.string.class_mark_out_of, it.toString(), outOf.toString())) },
    reason?.let { stringResource(R.string.class_reason_said, it) }
).joinToString(". ")

/** The four ways a day can be for a student, in words. */
@Composable
internal fun attendanceWords(): List<Pair<String, String>> = listOf(
    ClassAttendanceImport.PRESENT to stringResource(R.string.class_import_means_present),
    ClassAttendanceImport.ABSENT to stringResource(R.string.class_import_means_absent),
    ClassAttendanceImport.EXCUSED to stringResource(R.string.class_import_means_excused),
    ClassAttendanceImport.AWAY to stringResource(R.string.class_import_means_away))

/** The four ways a day can be for a teacher, in words (not marked: not counted for them). */
@Composable
internal fun teacherWords(): List<Pair<String, String>> = listOf(
    ClassAttendanceImport.PRESENT to stringResource(R.string.class_import_means_present),
    ClassAttendanceImport.ABSENT to stringResource(R.string.class_import_means_absent),
    ClassAttendanceImport.EXCUSED to stringResource(R.string.teacher_on_leave),
    ClassAttendanceImport.AWAY to stringResource(R.string.teacher_not_marked))

/**
 * Where someone stands to sit a part, in words: may sit it or not yet; each condition not met, with where they are;
 * and the path to it ("Attending the next 2 sessions reaches it"), or that attendance can no longer reach it. Said to
 * the student themselves ([forStudent]) or about them.
 */
@Composable
internal fun standingLines(plan: AssessmentPlan, st: SitStanding, forStudent: Boolean): List<String> {
    val part = plan.parts.firstOrNull { it.id == st.part }?.name.orEmpty()
    st.allowedBecause?.let { reason -> return listOf(stringResource(R.string.class_sit_allowed, part, reason.ifBlank { "-" })) }
    val attendanceWord = stringResource(R.string.class_part_attendance)
    fun sourceName(source: String) = if (source == SitCondition.ATTENDANCE) attendanceWord else plan.parts.firstOrNull { it.id == source }?.name.orEmpty()
    val nothingYet = stringResource(R.string.class_cond_nothing_yet)
    val lines = mutableListOf(stringResource(if (st.meetsAll) R.string.class_sit_may else R.string.class_sit_may_not, part))
    st.conditions.filter { !it.meets }.forEach { c ->
        lines += stringResource(R.string.class_cond_line, sourceName(c.source), c.min, c.value?.let { ClassResults.percent(it) } ?: nothingYet)
    }
    val attendance = st.conditions.firstOrNull { it.source == SitCondition.ATTENDANCE }
    when {
        attendance == null -> Unit
        !attendance.meets && st.sessionsToGo == null -> lines += stringResource(if (forStudent) R.string.class_my_path_never else R.string.class_path_never)
        !attendance.meets && (st.sessionsToGo ?: 0) > 0 -> lines += pluralStringResource(
            if (forStudent) R.plurals.class_my_path else R.plurals.class_path, st.sessionsToGo!!, st.sessionsToGo)
        attendance.meets && ClassResults.warns(st) -> lines += stringResource(if (forStudent) R.string.class_my_close else R.string.class_close, attendance.min)
    }
    return lines
}

/**
 * The teachers' attendance of a class (owner, 2026-12-07): each teacher's totals and each day's marks. Those who may
 * mark it ([marks]) add and change days; those who look after the class may bring it in from a file ([imports]); a
 * teacher ([onlyOf], their key) sees only their own. One chosen only to mark it (a committee member, or even a student)
 * sees nothing else of the class.
 */
@Composable
internal fun TeacherAttendanceArea(orgId: String, c: SchoolClass, sessions: List<ClassSession>?, actor: Actor, source: ClassesSource, onBack: () -> Unit,
                                   marks: Boolean = true, onlyOf: String? = null, imports: Boolean = false,
                                   /** Days holding only the teachers' attendance may be moved to another date (those who look after the class). */
                                   moves: Boolean = false,
                                   /** Opens this person's own record as a student of the class; null when they are not one. */
                                   onMine: (() -> Unit)? = null,
                                   /** Requests to be excused: a new day starts with the teachers whose request for it was accepted. */
                                   accepted: List<mv.mns.ngo.data.ExcuseRequest> = emptyList()) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var date by rememberSaveable(c.id) { mutableStateOf(Conditions.today()) }
    var returnTo by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (open == IMPORT && imports) {
        TeacherImportPage(c, sessions.orEmpty(), busy, notice,
            onImport = { fresh, kept ->
                busy = true; notice = null
                val now = System.currentTimeMillis()
                val signedFresh = fresh.map { TeacherAttendance.signed(it, null, actor.email, now) }
                val signedKept = kept.map { k -> TeacherAttendance.signed(k, sessions?.firstOrNull { it.id == k.id }, actor.email, now) }
                scope.launch {
                    when (val r = source.saveTeacherDays(orgId, c, signedFresh, signedKept, actor)) {
                        ActionResult.Done -> { returnTo = IMPORT; open = null
                            notice = Notice(R.string.teacher_import_done, args = listOf(fresh.size.toString(), kept.size.toString()), isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            },
            onBack = { returnTo = IMPORT; open = null; notice = null })
        return
    }
    // The days the class meets: a new day is only one of them.
    val entries = rememberEntries(orgId)
    val changes = rememberChanges(orgId, listOf(c), source)[c.id].orEmpty()
    val daysChanged = stringResource(R.string.class_days_changed)
    // A new day keeps one id while it is being marked; a date that already has a day marks that day.
    val newId = rememberSaveable(open) { ClassSession.newId() }
    val session = if (open == NEW) sessions?.firstOrNull { it.date == date } ?: ClassSession(newId, date, teachersOnly = true)
        else sessions?.firstOrNull { it.id == open }
    if (open != null && session != null && marks) {
        val isNew = sessions?.none { it.id == session.id } ?: true
        var day by remember(session.id, session.date) { mutableStateOf(if (isNew) TeacherAttendance.withExcused(session, accepted) else session) }
        // A day holding only the teachers' attendance, written on the wrong date, is moved to its own by those who look
        // after the class (owner, 2026-12-07: "2 November" was 22 November): to a day the class meets; when the class has
        // a day there already, its teachers' marks join that day and this one goes.
        val movable = !isNew && moves && session.teachersOnly
        var moveTo by remember(session.id) { mutableStateOf(session.date) }
        val back = { returnTo = if (open == NEW) "add" else "s-${session.id}"; open = null }
        BackHandler(enabled = !busy, onBack = back)
        val words = teacherWords()
        Page(top = { ClassHeading(stringResource(R.string.class_teachers_attendance)) }) {
            Section {
                DateChoice(stringResource(R.string.class_session_date), if (open == NEW) date else moveTo, enabled = (open == NEW || movable) && !busy) { picked ->
                    picked?.let { if (open == NEW) date = it else moveTo = it }
                }
                if (movable) Text(stringResource(R.string.teacher_day_move_help), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            Section {
                c.teachers.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        DropDownChoice(t.name, words, TeacherAttendance.markOf(t.key, day) ?: ClassAttendanceImport.AWAY, !busy) { m ->
                            day = TeacherAttendance.marked(day, t.key, m)
                        }
                    }
                }
            }
            if (notice != null) StatusText(notice!!.spoken(), isError = notice!!.isError)
            Button(onClick = {
                val now = System.currentTimeMillis()
                val moving = movable && moveTo != session.date
                val saved = TeacherAttendance.signed(day.copy(date = if (open == NEW) date else session.date),
                    sessions?.firstOrNull { it.id == session.id }, actor.email, now)
                // A new day, or a day moved, only on a day the class meets (owner, 2026-12-07), as for the students' attendance.
                val checkDay = if (moving) moveTo else saved.date
                val wrongDay = if (isNew || moving) ClassCalendar.markingProblem(c, checkDay, Conditions.today(), entries, changes) else null
                if (wrongDay != null) {
                    notice = Notice(if (wrongDay == R.string.class_day_not_yet) wrongDay else R.string.teacher_day_not_a_class,
                        args = listOf(Dates.shown(checkDay), daysChanged)); return@Button
                }
                busy = true; notice = null
                scope.launch {
                    val there = if (moving) sessions?.firstOrNull { it.date == moveTo && it.id != session.id } else null
                    val r = if (!moving) source.saveTeacherAttendance(orgId, c, saved, isNew, actor) else {
                        // The day's marks, on the day the class has there (each teacher marked here taking this mark), or this day moved.
                        val onto = there?.let { t -> c.teachers.fold(t) { d, teacher ->
                            TeacherAttendance.markOf(teacher.key, day)?.let { m -> TeacherAttendance.marked(d, teacher.key, m) } ?: d
                        } } ?: day.copy(date = moveTo)
                        // Moving is a change of who marked what, so it is signed by who moved it.
                        source.moveTeacherDay(orgId, c, session, onto.copy(teachersMarkedBy = actor.email, teachersMarkedAt = now), there != null, actor)
                    }
                    when (r) {
                        ActionResult.Done -> {
                            returnTo = "s-${if (moving) there?.id ?: session.id else saved.id}"; open = null
                            notice = if (moving) Notice(R.string.teacher_day_moved, args = listOf(Dates.shown(session.date), Dates.shown(moveTo)), isError = false)
                                else Notice(R.string.class_session_saved, isError = false)
                        }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
            OutlinedButton(onClick = back, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.notice_cancel))
            }
        }
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val words = teacherWords().toMap()
    val shown = c.teachers.filter { onlyOf == null || it.key == onlyOf }
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / (mv.mns.ngo.ui.Display.textScale * it.fontScale) >= 340 }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (sessions == null) add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        else {
            add(ClassicRow.Heading("h-totals", stringResource(if (onlyOf != null) R.string.teacher_your_attendance else R.string.teacher_totals)))
            // Scorecards (reviewer, 2026-12-27): each teacher's attendance large, with present, absent and leave days
            // under it; two side by side where there is room. Read as "name, percent, the days".
            val cards = TeacherAttendance.totals(shown, sessions).map { t ->
                val name = shown.first { it.key == t.key }.name
                t.percent?.let { p -> ClassicRow.Figure(name, mv.mns.ngo.data.ClassResults.percent(p),
                    stringResource(R.string.teacher_total_note, t.present, t.days, t.absent, t.onLeave)) }
                    ?: ClassicRow.Figure(name, "-", stringResource(R.string.teacher_total_nothing))
            }
            cards.chunked(if (wide) 2 else 1).forEachIndexed { i, pair -> add(ClassicRow.Figures("total-$i", pair)) }
        }
        if (marks && !c.finished) add(ClassicRow.Action("add", stringResource(R.string.teacher_mark_day), ClassicRow.FILLED) {
            date = Conditions.today(); open = NEW; notice = null
        })
        if (imports) add(ClassicRow.Action(IMPORT, stringResource(R.string.teacher_import_open)) { open = IMPORT; notice = null })
        // Each day, newest first: a teacher sees only the days they are marked.
        val days = sessions.orEmpty().filter { s -> onlyOf == null || TeacherAttendance.markOf(onlyOf, s) != null }.sortedByDescending { it.date }
        // The days the teachers were marked apart from the class's days still waiting for them (owner, 2026-12-22: the
        // students' days, each "No teacher marked", looked like records that had lost their marks).
        val (markedDays, waitingDays) = days.partition { s -> shown.any { t -> TeacherAttendance.markOf(t.key, s) != null } }
        val marked = pluralStringResource(R.plurals.teacher_days_marked, markedDays.size, markedDays.size)
        val waiting = pluralStringResource(R.plurals.teacher_days_waiting, waitingDays.size, waitingDays.size)
        listOf(Triple("h-days", marked, markedDays), Triple("h-waiting", waiting, waitingDays)).forEach { (heading, title, list) ->
            if (list.isNotEmpty()) add(ClassicRow.Heading(heading, title))
            list.forEach { s ->
                val said = shown.mapNotNull { t -> TeacherAttendance.markOf(t.key, s)?.let { m -> if (onlyOf != null) words[m] else "${t.name}: ${words[m]}" } }
                    .joinToString(", ").ifBlank { stringResource(R.string.class_no_teacher_marked) }
                val by = s.teachersMarkedBy.takeIf { it.isNotEmpty() && onlyOf == null }?.let { who ->
                    stringResource(R.string.teacher_marked_by, if (who == actor.email) stringResource(R.string.teacher_marked_by_you) else who,
                        Dates.moment(s.teachersMarkedAt)) }
                add(ClassicRow.Item("s-${s.id}", Dates.shown(s.date), listOfNotNull(said, by).joinToString(". "), if (marks) openWord else null,
                    onClick = if (marks) ({ open = s.id; notice = null }) else null))
            }
        }
        if (onMine != null) add(ClassicRow.Action("mine", stringResource(R.string.class_my_record_open), onClick = onMine))
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_teachers_attendance_heading, c.name)) }, rows = rows, focusId = returnTo)
}

/**
 * Bringing in the teachers' attendance kept elsewhere (owner, 2026-12-07: the class managers' Google Form), as the
 * students' is: the file is read; for a form of several classes, the ones that are this class are chosen (the closest
 * name chosen already); each name is matched to a teacher and each mark word given its meaning; then the days are
 * brought in. A day the class already has gets only the teachers' marks it is missing; where it differs, only when
 * chosen.
 */
@Composable
private fun TeacherImportPage(c: SchoolClass, sessions: List<ClassSession>, busy: Boolean, notice: Notice?,
                              onImport: (List<ClassSession>, List<ClassSession>) -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val im = ClassAttendanceImport
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var unreadable by remember { mutableStateOf(false) }
    var form by remember { mutableStateOf<TeacherAttendance.Form?>(null) }
    var register by remember { mutableStateOf<ClassAttendanceImport.Sheet?>(null) }
    var chosen by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Each name's teacher ("" left out) and each mark word's meaning, as chosen here; the clear ones are chosen already.
    var who by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var meaning by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var change by rememberSaveable { mutableStateOf(false) }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            fileTable = if (mv.mns.ngo.data.Xlsx.isXlsx(bytes)) mv.mns.ngo.data.Xlsx.read(bytes) else mv.mns.ngo.data.Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            form = null; register = null; unreadable = false
        }.onFailure { fileTable = null; fileName = null; unreadable = true }
    }
    BackHandler(enabled = !busy, onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    val said: @Composable (String) -> Unit = { t -> Text(t, style = MaterialTheme.typography.bodyLarge, modifier = paragraph) }
    Page(top = { ClassHeading(stringResource(R.string.teacher_import_heading, c.name)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        said(stringResource(R.string.teacher_import_intro))
        if (fileName == null) mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.teachers(c.teachers.map { it.name }), "Teachers",
            stringResource(R.string.teacher_import_heading, c.name))
        if (fileName == null) {
            Button(onClick = { chooseFile.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.import_choose_file))
            }
            TextInput(pasted, { pasted = it; form = null; register = null }, stringResource(R.string.import_paste), kind = InputKind.Lines,
                help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            said(stringResource(R.string.import_file_name, fileName.orEmpty()))
            OutlinedButton(onClick = { fileName = null; fileTable = null; form = null; register = null }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_remove_file)) }
        }
        if (unreadable) StatusText(stringResource(R.string.import_file_unreadable), isError = true, paragraph)
        Button(onClick = {
            val table = fileTable ?: mv.mns.ngo.data.Table.parse(pasted)
            val f = TeacherAttendance.form(table)
            form = f
            register = if (f == null) im.read(table) else null
            chosen = f?.let { TeacherAttendance.likelyLabel(it, c.name)?.let { l -> setOf(l) } ?: it.labels.singleOrNull()?.let { l -> setOf(l.first) } }.orEmpty()
            change = false
        }, enabled = !busy && (fileTable != null || pasted.isNotBlank()), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.import_check))
        }
        val f = form
        // A form for several classes: the ones that are this class.
        if (f != null && f.labels.size > 1) {
            SectionTitle(stringResource(R.string.teacher_import_which))
            said(stringResource(R.string.teacher_import_which_help))
            Section {
                Column(Modifier.padding(16.dp)) {
                    MultiDropDownChoice(stringResource(R.string.teacher_import_which), f.labels.map { (l, n) ->
                        l to androidx.compose.ui.res.pluralStringResource(R.plurals.teacher_import_label, n, l, n) }, chosen, !busy) { chosen = it }
                }
            }
        }
        val sh = if (f != null) remember(f, chosen) { TeacherAttendance.sheet(f, chosen) } else register
        if (sh == null) return@Page
        if (sh.notReadable) { StatusText(stringResource(R.string.class_import_not_readable), isError = true, paragraph); return@Page }
        if (f != null && f.labels.size > 1 && chosen.isEmpty()) return@Page
        if (sh.days.isNotEmpty()) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_read, sh.days.size, sh.days.size,
            Dates.shown(sh.days.first().date), Dates.shown(sh.days.last().date), sh.names.size))
        sh.problems.forEach { p ->
            Text(stringResource(R.string.import_row, p.line, stringResource(p.message, *p.args.toTypedArray())),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error, modifier = paragraph)
        }
        // Who each name is: the same name or a close spelling chosen already, the others here.
        val guessed = remember(sh.names) { im.guess(sh.names, c.teachers).mapNotNull { (n, k) -> k?.let { im.simple(n) to it } }.toMap() }
        val whoNow = guessed + who
        if (sh.names.isNotEmpty()) {
            SectionTitle(stringResource(R.string.class_import_who))
            said(stringResource(R.string.teacher_import_who_intro))
            Section {
                sh.names.forEachIndexed { i, n ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        DropDownChoice(stringResource(R.string.class_import_name_is, n),
                            im.closest(n, c.teachers).map { it.key to it.name } + ("" to stringResource(R.string.teacher_import_leave_out)),
                            whoNow[im.simple(n)], !busy) { k -> who = who + (im.simple(n) to k) }
                    }
                }
            }
        }
        // What each mark means: the usual ones chosen already, any other (in any language) here.
        val words = sh.marks.filter { (w, _) -> w != im.EMPTY }
        val meaningNow = words.mapNotNull { (w, _) -> TeacherAttendance.known(w)?.let { w to it } }.toMap() + meaning
        if (words.isNotEmpty()) {
            SectionTitle(stringResource(R.string.class_import_marks))
            said(stringResource(R.string.class_import_marks_intro))
            val meanings = teacherWords()
            Section {
                words.forEachIndexed { i, (w, times) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        DropDownChoice(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_mark_word, times, w, times),
                            meanings, meaningNow[w], !busy) { m -> meaning = meaning + (w to m) }
                    }
                }
            }
        }
        val namesLeft = sh.names.count { whoNow[im.simple(it)] == null }
        val marksLeft = words.count { meaningNow[it.first] == null }
        val twice = im.chosenTwice(whoNow, sh.names, c.teachers)
        when {
            namesLeft > 0 -> StatusText(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_names_left, namesLeft, namesLeft), isError = false, paragraph)
            marksLeft > 0 -> StatusText(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_marks_left, marksLeft, marksLeft), isError = false, paragraph)
            twice.isNotEmpty() -> twice.forEach { (teacher, names) ->
                StatusText(stringResource(R.string.class_import_twice, teacher, names.joinToString(", ")), isError = true, paragraph)
            }
            else -> {
                // The ids stay the same while the page is open, so working it out again does not change the days.
                val ids = remember { mutableListOf<String>() }
                var n = 0
                val ready = TeacherAttendance.build(sh, c.teachers, whoNow, meaningNow, sessions, change,
                    lastDay = if (c.joinedInto != null) c.endsOn else "") {
                    if (n >= ids.size) ids += ClassSession.newId(); ids[n++]
                }
                // Every day the file brings in is counted (owner, 2026-12-07: "24 days" in the file and "7 days" to bring in
                // read as 17 lost): days the class has already get the teachers' marks; the others are new days.
                val bringing = ready.fresh.size + ready.kept.size
                if (ready.kept.isNotEmpty()) said(stringResource(R.string.teacher_import_kept, ready.kept.size, ready.fresh.size))
                // Classes combined: the days after it belong to the class it joined (owner, 2026-12-22), as for students.
                if (ready.afterEnd > 0) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_after_end, ready.afterEnd, ready.afterEnd,
                    c.joinedInto?.name.orEmpty()))
                if (ready.differences.isNotEmpty()) {
                    val w4 = teacherWords().toMap()
                    SectionTitle(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_differences, ready.differences.size, ready.differences.size))
                    ready.differences.forEach { d ->
                        said(stringResource(R.string.class_import_difference, Dates.shown(d.date), c.teachers.firstOrNull { it.key == d.key }?.name ?: d.key,
                            w4[d.here].orEmpty(), w4[d.sheet].orEmpty()))
                    }
                    Section {
                        CheckRow(stringResource(R.string.class_import_change), stringResource(R.string.class_import_change_help), change, !busy) { change = it }
                    }
                }
                StatusText(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_ready, bringing, bringing), isError = false, paragraph)
                if (bringing > 0) Button(onClick = { onImport(ready.fresh, ready.kept) }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_button, bringing, bringing))
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_back)) }
    }
}

/** The sessions list's place for bringing in attendance from a file. */
private const val IMPORT = "import"

/**
 * Bringing in attendance kept elsewhere (owner, 2026-12-03), as smart as the other imports: the file is read, then each
 * name is matched to a student (the same name or a close spelling chosen at once, the rest chosen here from the class,
 * closest first) and each mark word given its meaning (the usual ones at once; any other, in any language, chosen
 * here), and only then are the days brought in. Turned on per class by those who look after it.
 */
@Composable
internal fun AttendanceImportPage(c: SchoolClass, sessions: List<ClassSession>, busy: Boolean, notice: Notice?,
                                  onImport: (List<ClassSession>, Map<String, String>) -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var fileTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var fileName by rememberSaveable { mutableStateOf<String?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var sheet by remember { mutableStateOf<mv.mns.ngo.data.ClassAttendanceImport.Sheet?>(null) }
    // Each name's student ("" left out) and each mark word's meaning, as chosen so far.
    var who by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var meaning by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var unreadable by remember { mutableStateOf(false) }
    // Numbers in the cells as participation marks (owner, 2026-12-03: the teacher's 3, 2, 1 and 0); set when the file is read.
    var numbers by rememberSaveable { mutableStateOf(false) }
    // Where the file differs from days already kept: changed only when chosen.
    var change by rememberSaveable { mutableStateOf(false) }
    val keepsParticipation = c.plan.parts.any { it.kind == mv.mns.ngo.data.AssessmentPart.PARTICIPATION }
    val chooseFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            fileTable = if (mv.mns.ngo.data.Xlsx.isXlsx(bytes)) mv.mns.ngo.data.Xlsx.read(bytes) else mv.mns.ngo.data.Table.parse(bytes.toString(Charsets.UTF_8))
            fileName = mv.mns.ngo.ui.chosenFileName(context, uri)
            sheet = null; unreadable = false
        }.onFailure { fileTable = null; fileName = null; unreadable = true }
    }
    BackHandler(enabled = !busy, onBack = onBack)
    val paragraph = Modifier.padding(horizontal = 4.dp)
    val im = mv.mns.ngo.data.ClassAttendanceImport
    Page(top = { ClassHeading(stringResource(R.string.class_import_heading, c.name)) }) {
        notice?.let { StatusText(it.spoken(), it.isError, paragraph) }
        Text(stringResource(R.string.class_import_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        // A register with the class's own students, which imports as it is (owner, 2026-12-27).
        if (fileName == null) mv.mns.ngo.ui.FileGuide(mv.mns.ngo.data.ImportSamples.attendance(c.students.map { it.name }), "Attendance",
            stringResource(R.string.class_import_heading, c.name))
        if (fileName == null) {
            Button(onClick = { chooseFile.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.import_choose_file))
            }
            TextInput(pasted, { pasted = it; sheet = null }, stringResource(R.string.import_paste), kind = InputKind.Lines,
                help = stringResource(R.string.import_paste_help), enabled = !busy)
        } else {
            Text(stringResource(R.string.import_file_name, fileName.orEmpty()), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            OutlinedButton(onClick = { fileName = null; fileTable = null; sheet = null }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.import_remove_file)) }
        }
        if (unreadable) StatusText(stringResource(R.string.import_file_unreadable), isError = true, paragraph)
        Button(onClick = {
            val read = im.read(fileTable ?: mv.mns.ngo.data.Table.parse(pasted))
            sheet = read
            // Choices already made stay; new names and words start from what is clear.
            who = im.guess(read.names, c.students).mapNotNull { (n, k) -> k?.let { im.simple(n) to it } }.toMap() + who.filterKeys { k -> read.names.any { im.simple(it) == k } }
            meaning = read.marks.mapNotNull { (w, _) -> im.known(w)?.let { w to it } }.toMap() + meaning.filterKeys { k -> read.marks.any { it.first == k } }
            numbers = read.markNumbers; change = false
        }, enabled = !busy && (fileTable != null || pasted.isNotBlank()), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.import_check))
        }
        sheet?.let { sh ->
            if (sh.notReadable) { StatusText(stringResource(R.string.class_import_not_readable), isError = true, paragraph); return@let }
            if (sh.days.isNotEmpty()) Text(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_read, sh.days.size, sh.days.size,
                Dates.shown(sh.days.first().date), Dates.shown(sh.days.last().date), sh.names.size), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
            sh.problems.forEach { p ->
                Text(stringResource(R.string.import_row, p.line, stringResource(p.message, *p.args.toTypedArray())),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error, modifier = paragraph)
            }
            // Who each name is.
            val leaveOut = stringResource(R.string.class_import_leave_out)
            if (sh.names.isNotEmpty()) {
                SectionTitle(stringResource(R.string.class_import_who))
                Text(stringResource(R.string.class_import_who_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                Section {
                    sh.names.forEachIndexed { i, n ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            DropDownChoice(stringResource(R.string.class_import_name_is, n),
                                im.closest(n, c.students).map { it.key to it.name } + ("" to leaveOut), who[im.simple(n)], !busy) { k ->
                                who = who + (im.simple(n) to k)
                            }
                        }
                    }
                }
            }
            // Numbers beyond 1 and 0: how well each took part, offered as participation marks.
            if (sh.markNumbers) {
                Section {
                    CheckRow(stringResource(R.string.class_import_numbers), stringResource(if (keepsParticipation) R.string.class_import_numbers_help
                        else R.string.class_import_numbers_no_part, c.plan.participationOutOf), numbers, !busy) { numbers = it }
                }
            }
            // What each mark means (a register's marks; a list names only those present); numbers taken as marks are not asked.
            val words = sh.marks.filter { (w, _) -> !(numbers && im.whole(w) != null) }
            if (words.isNotEmpty()) {
                SectionTitle(stringResource(R.string.class_import_marks))
                Text(stringResource(R.string.class_import_marks_intro), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
                val meanings = im.MEANINGS.map { m -> m to stringResource(when (m) {
                    im.PRESENT -> R.string.class_import_means_present
                    im.ABSENT -> R.string.class_import_means_absent
                    im.EXCUSED -> R.string.class_import_means_excused
                    else -> R.string.class_import_means_away
                }) }
                Section {
                    words.forEachIndexed { i, (w, times) ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            DropDownChoice(if (w == im.EMPTY) androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_mark_empty, times, times)
                                else androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_mark_word, times, w, times),
                                meanings, meaning[w], !busy) { m -> meaning = meaning + (w to m) }
                        }
                    }
                }
            }
            val namesLeft = sh.names.count { who[im.simple(it)] == null }
            val marksLeft = words.count { meaning[it.first] == null }
            val twice = im.chosenTwice(who, sh.names, c.students)
            when {
                namesLeft > 0 -> StatusText(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_names_left, namesLeft, namesLeft), isError = false, paragraph)
                marksLeft > 0 -> StatusText(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_marks_left, marksLeft, marksLeft), isError = false, paragraph)
                twice.isNotEmpty() -> twice.forEach { (student, names) ->
                    StatusText(stringResource(R.string.class_import_twice, student, names.joinToString(", ")), isError = true, paragraph)
                }
                else -> {
                    // The ids stay the same while the page is open, so working it out again does not change the sessions.
                    val ids = remember { mutableListOf<String>() }
                    var n = 0
                    val ready = im.build(sh, c.students, who, meaning, sessions, numbers = numbers,
                        outOf = if (keepsParticipation) c.plan.participationOutOf else 0, change = change,
                        lastDay = if (c.joinedInto != null) c.endsOn else "", cameFrom = c.joinedFrom.flatMap { it.keys.values }.toSet()) {
                        if (n >= ids.size) ids += ClassSession.newId(); ids[n++]
                    }
                    val said: @Composable (String) -> Unit = { t -> Text(t, style = MaterialTheme.typography.bodyLarge, modifier = paragraph) }
                    val nameOf = { k: String -> c.students.firstOrNull { it.key == k }?.name ?: k }
                    if (ready.existingDays.isNotEmpty()) said(stringResource(R.string.class_import_existing, ready.existingDays.joinToString(", ") { Dates.shown(it) }))
                    if (ready.marksFilled > 0) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_filled, ready.marksFilled, ready.marksFilled))
                    if (ready.participationAdded > 0) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_marks_added,
                        ready.participationAdded, ready.participationAdded))
                    if (ready.reasonsAdded > 0) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_reasons_added, ready.reasonsAdded, ready.reasonsAdded))
                    if (ready.notInSheet.isNotEmpty()) said(stringResource(R.string.class_import_not_in_sheet, ready.notInSheet.joinToString(", ")))
                    // Classes combined: the days of each class stay with it (owner, 2026-12-03).
                    if (ready.afterEnd > 0) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_after_end, ready.afterEnd, ready.afterEnd,
                        c.joinedInto?.name.orEmpty()))
                    if (ready.beforeJoined > 0) said(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_before_joined, ready.beforeJoined, ready.beforeJoined))
                    if (ready.tooHigh.isNotEmpty()) StatusText(stringResource(R.string.class_import_too_high, c.plan.participationOutOf,
                        ready.tooHigh.joinToString("; ") { context.getString(R.string.class_import_too_high_one, Dates.shown(it.date), it.name, it.mark) }), isError = true, paragraph)
                    // Where the file says otherwise about a day already kept, each said; changed only when chosen.
                    if (ready.differences.isNotEmpty()) {
                        val w4 = attendanceWords().toMap()
                        SectionTitle(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_differences, ready.differences.size, ready.differences.size))
                        ready.differences.forEach { d ->
                            said(if (d.here == d.sheet) stringResource(R.string.class_import_difference_mark, Dates.shown(d.date), nameOf(d.key),
                                d.markHere?.toString() ?: "-", d.markSheet?.toString() ?: "-")
                                else stringResource(R.string.class_import_difference, Dates.shown(d.date), nameOf(d.key), w4[d.here].orEmpty(), w4[d.sheet].orEmpty()))
                        }
                        Section {
                            CheckRow(stringResource(R.string.class_import_change), stringResource(R.string.class_import_change_help), change, !busy) { change = it }
                        }
                    }
                    StatusText(androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_ready, ready.ready.size, ready.ready.size), isError = false, paragraph)
                    if (ready.ready.isNotEmpty() || ready.filled.isNotEmpty()) Button(onClick = { onImport(ready.ready.map { it.session } + ready.filled, ready.joinedBack) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (ready.ready.isEmpty()) androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_update_button, ready.filled.size, ready.filled.size)
                            else androidx.compose.ui.res.pluralStringResource(R.plurals.class_import_button, ready.ready.size, ready.ready.size))
                    }
                }
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.class_back)) }
    }
}

/**
 * Participation given for many days at once (owner, 2026-12-05: Hifz teachers did not mark it every day): from and to,
 * one mark for every student present on those days, those already marked kept unless chosen otherwise. Each day can
 * still be changed for one student afterwards, on the day or on the student's own page.
 */
@Composable
internal fun GiveParticipationPage(c: SchoolClass, sessions: List<ClassSession>, busy: Boolean, notice: Notice?,
                                   onSave: (List<ClassSession>) -> Unit, onBack: () -> Unit) {
    // Chosen from the days recorded (owner, 2026-12-05): the last day offered only from the first one chosen on.
    val dates = sessions.map { it.date }.distinct().sorted()
    var from by rememberSaveable(c.id) { mutableStateOf(dates.firstOrNull().orEmpty()) }
    var to by rememberSaveable(c.id) { mutableStateOf(dates.lastOrNull().orEmpty()) }
    val outOf = c.plan.participationOutOf
    var mark by rememberSaveable(c.id) { mutableStateOf(outOf) }
    var keepGiven by rememberSaveable(c.id) { mutableStateOf(true) }
    // Each student their own mark (owner, 2026-12-06), starting from their average so far; any one day changed before saving.
    var eachOwn by rememberSaveable(c.id) { mutableStateOf(false) }
    var ownMarks by remember(c.id) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var dayMarks by remember(c.id) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var openStudent by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    BackHandler(enabled = !busy, onBack = onBack)
    val students = c.students.map { it.key }.toSet()
    val stillIn = c.students.filter { it.leftOn.isEmpty() || it.leftOn >= from }
    fun ownMark(key: String) = ownMarks[key] ?: ManyDaysParticipation.average(key, sessions) ?: outOf
    // What saving does, worked out as it is chosen and said before saving.
    val changed = ManyDaysParticipation.give(sessions, students, from, to, keepGiven,
        markOf = { k -> if (eachOwn) ownMark(k) else mark }, dayMarks = if (eachOwn) dayMarks else emptyMap())
    val marksGiven = changed.sumOf { s -> s.participation.count { (k, m) -> sessions.first { it.id == s.id }.participation[k] != m } }
    val marks = (0..outOf).map { it.toString() to stringResource(R.string.class_mark_out_of, it.toString(), outOf.toString()) }
    val paragraph = Modifier.padding(horizontal = 4.dp)
    Page(top = { ClassHeading(stringResource(R.string.class_give_open)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, paragraph)
            notice != null -> StatusText(notice.spoken(), notice.isError, paragraph)
        }
        Text(stringResource(R.string.class_give_help), style = MaterialTheme.typography.bodyLarge, modifier = paragraph)
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                DropDownChoice(stringResource(R.string.class_give_from), dates.map { it to dayName(it) }, from, !busy) { picked ->
                    from = picked; if (to < picked) to = picked
                }
                DropDownChoice(stringResource(R.string.class_give_to), dates.filter { it >= from }.map { it to dayName(it) }, to, !busy) { to = it }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.class_give_each_own), stringResource(R.string.class_give_each_own_help), eachOwn, !busy) { eachOwn = it }
            if (!eachOwn) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(16.dp)) {
                    DropDownChoice(stringResource(R.string.class_session_participation_mark), marks, mark.toString(), !busy) { v -> mark = v.toInt() }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.class_give_keep), stringResource(R.string.class_give_keep_help), keepGiven, !busy) { keepGiven = it }
        }
        if (eachOwn) {
            SectionTitle(stringResource(R.string.class_give_each_heading))
            stillIn.forEach { p -> androidx.compose.runtime.key(p.key) {
                // Their present days in the chosen days, each with their mark (their own, or the one set for that day).
                val theirDays = sessions.filter { it.date in from..to && p.key in it.present }.sortedBy { it.date }
                Section {
                    Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        DropDownChoice(stringResource(R.string.class_give_student_mark, p.name, theirDays.size), marks, ownMark(p.key).toString(), !busy) { v ->
                            ownMarks = ownMarks + (p.key to v.toInt())
                            // Days set on their own follow the new mark again.
                            dayMarks = dayMarks.filterKeys { !it.endsWith("|" + p.key) }
                        }
                        if (theirDays.isNotEmpty()) OutlinedButton(onClick = { openStudent = if (openStudent == p.key) null else p.key }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(if (openStudent == p.key) R.string.class_give_days_hide else R.string.class_give_days_show, p.name))
                        }
                        if (openStudent == p.key) theirDays.forEach { s ->
                            val dk = ManyDaysParticipation.dayKey(s.date, p.key)
                            val already = s.participation[p.key]
                            val shown = if (keepGiven && already != null) already else dayMarks[dk] ?: ownMark(p.key)
                            DropDownChoice(listOfNotNull(dayName(s.date), stringResource(R.string.class_give_kept).takeIf { keepGiven && already != null }).joinToString(", "),
                                marks, shown.toString(), !busy && !(keepGiven && already != null)) { v -> dayMarks = dayMarks + (dk to v.toInt()) }
                        }
                    }
                }
            } }
        }
        StatusText(pluralStringResource(R.plurals.class_give_will, marksGiven, marksGiven, changed.size), isError = false, paragraph)
        Button(onClick = { onSave(changed) }, enabled = !busy && changed.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.class_give_save))
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.cancel)) }
    }
}

/** A day's recitation in words: "Al-Mulk, verses 1 to 10", or "Al-Fatihah, verse 2 to Al-Baqarah, verse 10" across surahs. */
internal fun recitedWords(res: android.content.res.Resources, r: mv.mns.ngo.data.Quran.Recited): String {
    val name = mv.mns.ngo.data.Quran.SURAHS[r.surah - 1].name
    return if (r.toSurah == r.surah) res.getString(R.string.class_recited_note, name, r.from, r.to)
        else res.getString(R.string.class_recited_note_span, name, r.from, mv.mns.ngo.data.Quran.SURAHS[r.toSurah - 1].name, r.to)
}
