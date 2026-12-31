package mv.mns.ngo.ui.tasks

import mv.mns.ngo.ui.forWords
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
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.data.OfficeHoldersSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.TaskMath
import mv.mns.ngo.data.TaskStep
import mv.mns.ngo.data.TasksSource
import mv.mns.ngo.data.WorkTask
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.MultiDropDownChoice
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/** Where Tasks is. */
private sealed interface Place {
    data object List : Place
    data object Finished : Place
    /** Giving a new task, or changing [id]. */
    data class Give(val id: String? = null) : Place
    data class Task(val id: String) : Place
    /** A receiver's answer of [status] needing words (or a date): declining, stuck, more time, submitting, a comment. */
    data class Answer(val id: String, val status: String) : Place
    /** The giver deciding on one part ([key]: a receiver's email, or "all"). */
    data class Decide(val id: String, val key: String) : Place
    data class Cancel(val id: String) : Place
    /** For those who supervise: what is late, due this week, stuck, to approve, asking for time, and each person's load. */
    data object Overview : Place
    /** One part of the overview: its tasks ([OVERVIEW_LATE] and the others), or the people ([OVERVIEW_PEOPLE]). */
    data class OverviewPart(val part: String) : Place
}

private const val OVERVIEW_LATE = "late"
private const val OVERVIEW_WEEK = "week"
private const val OVERVIEW_STUCK = "stuck"
private const val OVERVIEW_REVIEW = "review"
private const val OVERVIEW_TIME = "time"
private const val OVERVIEW_PEOPLE = "people"

/**
 * Tasks (owner, 2026-12-18), as work is given and followed in offices, ministries and schools: one's tasks (new ones to
 * accept or decline first, the late ones first), tasks one gave with how each person stands, one's committees' tasks for
 * those who lead them, and giving a task to oneself, in a committee, or to anyone for those allowed. [startTask] opens one.
 * [forGroup]: opened from a committee's page, only its tasks, given in it. [startDraft]: opened to give a task already
 * filled in (from a meeting's decision); giving it or not, Back returns where it came from.
 */
@Composable
fun TasksArea(
    membership: Membership,
    actor: Actor,
    myName: String,
    onBack: () -> Unit,
    startTask: String? = null,
    forGroup: Group? = null,
    startDraft: WorkTask? = null,
    source: TasksSource = TasksSource(),
    groupsSource: GroupsSource = GroupsSource(),
    holdersSource: OfficeHoldersSource = OfficeHoldersSource()
) {
    val orgId = membership.orgId
    val me = remember(membership) { AccessEntry(actor.email, true, membership.owner, emptyList(), position = membership.position) }
    val seesAll = membership.can(Permission.ManageTasks.id)
    val givesAnyone = membership.can(Permission.GiveTasks.id)
    var mine by remember { mutableStateOf<List<WorkTask>?>(null) }
    var given by remember { mutableStateOf<List<WorkTask>>(emptyList()) }
    var led by remember { mutableStateOf<Map<String, List<WorkTask>>>(emptyMap()) }
    var everyTask by remember { mutableStateOf<List<WorkTask>>(emptyList()) }
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var holders by remember { mutableStateOf<List<OfficeHolder>>(emptyList()) }
    var problem by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(orgId) { source.watchMine(orgId, actor.email).collect { a -> a.fold({ mine = it; problem = null }, { problem = mv.mns.ngo.data.messageForDatabaseError(it) }) } }
    LaunchedEffect(orgId) { source.watchGiven(orgId, actor.email).collect { a -> a.getOrNull()?.let { given = it } } }
    // A committee's own tasks, seen by its people (as a team's plan is at work).
    var groupTasks by remember { mutableStateOf<List<WorkTask>>(emptyList()) }
    LaunchedEffect(orgId, forGroup?.id) { if (forGroup != null) source.watchGroup(orgId, forGroup.id).collect { a -> a.getOrNull()?.let { groupTasks = it } } }
    LaunchedEffect(orgId, seesAll) { if (seesAll) source.watchAll(orgId).collect { a -> a.getOrNull()?.let { everyTask = it } } }
    LaunchedEffect(orgId) { groupsSource.watchList(orgId).collect { a -> a.getOrNull()?.let { groups = it } } }
    LaunchedEffect(orgId) { holdersSource.watchAll(orgId).collect { a -> a.getOrNull()?.let { holders = it.now } } }
    // The committees this person chairs: they follow every task given in them.
    val leads = groups.filter { !it.closed && it.holds(it.chairs, me) }
    LaunchedEffect(leads.map { it.id }) {
        led = emptyMap()
        leads.forEach { g -> launch { source.watchGroup(orgId, g.id).collect { a -> a.getOrNull()?.let { led = led + (g.id to it) } } } }
    }
    val everything = (mine.orEmpty() + given + groupTasks + led.values.flatten() + everyTask).distinctBy { it.id }
    val all = if (forGroup == null) everything else everything.filter { it.group == forGroup.id }
    val today = Conditions.today()

    var place by remember { mutableStateOf<Place>(when {
        startDraft != null -> Place.Give()
        startTask != null -> Place.Task(startTask)
        else -> Place.List
    }) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    fun go(to: Place) { notice = null; place = to }
    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit = {}) {
        busy = true
        notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(r.message)
            }
            busy = false
        }
    }
    val groupName = { id: String -> groups.firstOrNull { it.id == id }?.name.orEmpty() }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            TaskListPage(all, actor.email, today, mine == null, problem, notice, returnTo, groupName,
                ledIds = leads.map { it.id }.toSet() + listOfNotNull(forGroup?.id), seesAll = seesAll, inGroup = forGroup?.name,
                canGive = forGroup == null || TaskMath.givesIn(forGroup, me),
                onOpen = { returnTo = it; go(Place.Task(it)) },
                onGive = { returnTo = "give"; go(Place.Give()) },
                onFinished = { returnTo = "finished"; go(Place.Finished) },
                onBack = onBack,
                onOverview = if (leads.isNotEmpty() || seesAll || forGroup != null) ({ returnTo = "overview"; go(Place.Overview) }) else null)
        }
        Place.Overview -> {
            BackHandler { returnTo = "overview"; go(Place.List) }
            // What those who supervise follow: the committees they lead (or this one), or everyone's for tasks.all.
            val followed = all.filter { seesAll || it.group in leads.map { g -> g.id } || it.group == forGroup?.id }
            OverviewPage(TaskMath.overview(followed, today), returnTo, onOpen = { returnTo = it; go(Place.OverviewPart(it)) },
                onBack = { returnTo = "overview"; go(Place.List) })
        }
        is Place.OverviewPart -> {
            BackHandler { returnTo = shown.part; go(Place.Overview) }
            val followed = all.filter { seesAll || it.group in leads.map { g -> g.id } || it.group == forGroup?.id }
            val o = TaskMath.overview(followed, today)
            val open = stringResource(R.string.org_open)
            val (heading, list) = when (shown.part) {
                OVERVIEW_LATE -> R.string.tasks_overview_late to o.late
                OVERVIEW_WEEK -> R.string.tasks_overview_week to o.thisWeek
                OVERVIEW_STUCK -> R.string.tasks_overview_stuck to o.stuck
                OVERVIEW_REVIEW -> R.string.tasks_overview_review to o.toReview
                OVERVIEW_TIME -> R.string.tasks_overview_time to o.moreTime
                else -> R.string.tasks_overview_people to emptyList()
            }
            ClassicPage(top = { TasksHeading(stringResource(heading)) }, rows = buildList {
                if (shown.part == OVERVIEW_PEOPLE) {
                    if (o.people.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.tasks_finished_none), tone = ClassicRow.EMPTY))
                    o.people.forEach { p ->
                        add(ClassicRow.Line("p-${p.email}", p.name + ": " + listOfNotNull(
                            pluralStringResource(R.plurals.tasks_open_count, p.open, p.open),
                            if (p.late > 0) pluralStringResource(R.plurals.tasks_late, p.late, p.late) else null,
                            p.onTime?.let { (on, of) -> stringResource(R.string.tasks_on_time_of, on, of) }).joinToString(", ")))
                    }
                } else {
                    if (list.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.tasks_finished_none), tone = ClassicRow.EMPTY))
                    list.forEach { t -> add(ClassicRow.Item(t.id, t.title, taskSummary(t, actor.email, today, groupName), open) { returnTo = t.id; go(Place.Task(t.id)) }) }
                }
                add(ClassicRow.Action("back", stringResource(R.string.tasks_overview_back)) { returnTo = shown.part; go(Place.Overview) })
            }, focusId = returnTo)
        }
        Place.Finished -> {
            BackHandler { go(Place.List) }
            val finished = all.filter { t -> t.cancelled || t.keys.all { t.parts[it]?.status in setOf(WorkTask.DONE, WorkTask.DECLINED) } }
                .sortedByDescending { it.createdAt }
            ClassicPage(top = { TasksHeading(stringResource(R.string.tasks_finished)) }, rows = buildList {
                if (finished.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.tasks_finished_none), tone = ClassicRow.EMPTY))
                finished.forEach { t -> add(ClassicRow.Item(t.id, t.title, taskSummary(t, actor.email, today, groupName), stringResource(R.string.org_open)) {
                    returnTo = t.id; go(Place.Task(t.id)) }) }
                add(ClassicRow.Action("back", stringResource(R.string.tasks_back)) { returnTo = "finished"; go(Place.List) })
            }, focusId = returnTo)
        }
        is Place.Give -> {
            val changing = shown.id?.let { id -> all.firstOrNull { it.id == id } }
            val back = when {
                changing != null -> ({ go(Place.Task(changing.id)) })
                startDraft != null -> onBack
                else -> ({ returnTo = "give"; go(Place.List) })
            }
            BackHandler(enabled = !busy, onBack = back)
            // From a committee (or one of its meetings): given in it; elsewhere, wherever this person gives tasks.
            val places = if (forGroup != null) listOf(GivingPlace(forGroup.id, forGroup.name))
                else givingPlaces(groups.filter { TaskMath.givesIn(it, me) }, givesAnyone)
            // Beside each name, their role and how many tasks they have open (among those this person can see).
            val load = TaskMath.openCounts(everything)
            val roles = rolesOf((groups + listOfNotNull(forGroup)).distinctBy { it.id }, holders)
            GiveTaskPage(changing, places, peopleFor = { where -> peopleIn(where, (groups + listOfNotNull(forGroup)).distinctBy { it.id }, holders, actor.email, myName) },
                load = load, roles = roles,
                draft = if (changing == null) startDraft else null,
                busy = busy, notice = notice,
                onGive = { t ->
                    if (changing != null) run(R.string.tasks_changed, { source.change(orgId, t.copy(id = changing.id), actor, myName) }) { place = Place.Task(changing.id) }
                    else {
                        busy = true
                        notice = null
                        scope.launch {
                            val (r, id) = source.give(orgId, t, actor, myName)
                            busy = false
                            if (r is ActionResult.Problem) notice = Notice(r.message)
                            else if (startDraft != null) onBack()
                            else if (id != null) { notice = Notice(R.string.tasks_given, isError = false); place = Place.Task(id) }
                        }
                    }
                }, onCancel = back)
        }
        is Place.Task -> {
            val t = all.firstOrNull { it.id == shown.id }
            val back = { returnTo = shown.id; go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            if (t == null) {
                ClassicPage(top = { TasksHeading(stringResource(R.string.tasks_heading)) }, rows = listOf(
                    ClassicRow.Line("loading", stringResource(if (mine == null) R.string.working else R.string.tasks_gone), live = true),
                    ClassicRow.Action("back", stringResource(R.string.tasks_back), onClick = back)))
                return
            }
            // Seen here: its notifications leave the phone.
            mv.mns.ngo.ui.SeenHere(mv.mns.ngo.Notifications.taskTopic(orgId, t.id))
            var steps by remember(t.id) { mutableStateOf<List<TaskStep>>(emptyList()) }
            LaunchedEffect(t.id) { source.watchSteps(orgId, t.id).collect { a -> a.getOrNull()?.let { steps = it } } }
            TaskPage(t, steps, actor.email, today, busy, notice, groupName(t.group), managesIt = t.giver == actor.email || seesAll,
                onAnswer = { status ->
                    if (status in setOf(WorkTask.ACCEPTED, WorkTask.WORKING)) run(R.string.tasks_answered, { source.answer(orgId, t.id, status, "", "", actor, myName) })
                    else go(Place.Answer(t.id, status))
                },
                onDecide = { key -> go(Place.Decide(t.id, key)) },
                onDoneMine = { done -> run(R.string.tasks_answered, { source.decide(orgId, t.id, t.partKey(actor.email), if (done) WorkTask.DONE else WorkTask.WORKING, "", actor, myName) }) },
                onTick = { checked -> run(R.string.tasks_ticked, { source.tick(orgId, t.id, checked, actor) }) },
                onChange = { go(Place.Give(t.id)) },
                onCancel = { go(Place.Cancel(t.id)) },
                onComment = { go(Place.Answer(t.id, TaskStep.COMMENT)) },
                onBack = back)
        }
        is Place.Answer -> {
            val t = all.firstOrNull { it.id == shown.id }
            val back = { go(Place.Task(shown.id)) }
            BackHandler(enabled = !busy, onBack = back)
            if (t == null) { LaunchedEffect(Unit) { go(Place.List) }; return }
            AnswerPage(t, shown.status, actor.email, busy, notice, onSend = { note, date ->
                if (shown.status == TaskStep.COMMENT) run(R.string.tasks_comment_added, { source.comment(orgId, t.id, note, actor, myName) }) { place = Place.Task(t.id) }
                else run(R.string.tasks_answered, { source.answer(orgId, t.id, shown.status, note, date, actor, myName) }) { place = Place.Task(t.id) }
            }, onCancel = back)
        }
        is Place.Decide -> {
            val t = all.firstOrNull { it.id == shown.id }
            val back = { go(Place.Task(shown.id)) }
            BackHandler(enabled = !busy, onBack = back)
            if (t == null) { LaunchedEffect(Unit) { go(Place.List) }; return }
            DecidePage(t, shown.key, busy, notice,
                onDecide = { status, note, moreTime ->
                    run(R.string.tasks_decided, { source.decide(orgId, t.id, shown.key, status, note, actor, myName, moreTime) }) { place = Place.Task(t.id) }
                },
                onRemind = { run(R.string.tasks_reminded, { source.remind(orgId, t, shown.key, actor, myName) }) },
                onCancel = back)
        }
        is Place.Cancel -> {
            val t = all.firstOrNull { it.id == shown.id }
            val back = { go(Place.Task(shown.id)) }
            BackHandler(enabled = !busy, onBack = back)
            if (t == null) { LaunchedEffect(Unit) { go(Place.List) }; return }
            AnswerPage(t, TaskStep.CANCELLED, actor.email, busy, notice, onSend = { note, _ ->
                run(R.string.tasks_cancelled, { source.cancel(orgId, t.id, note, actor, myName) }) { place = Place.Task(t.id) }
            }, onCancel = back)
        }
    }
}

/** Where a task can be given: oneself, each committee this person gives tasks in, and anyone (for those allowed). */
internal data class GivingPlace(val id: String, val name: String)

internal const val FOR_ME = "@me"
internal const val FOR_ANYONE = "@anyone"

@Composable
private fun givingPlaces(groups: List<Group>, anyone: Boolean): List<GivingPlace> =
    listOf(GivingPlace(FOR_ME, stringResource(R.string.tasks_for_me))) + groups.map { GivingPlace(it.id, it.name) } +
        listOfNotNull(if (anyone) GivingPlace(FOR_ANYONE, stringResource(R.string.tasks_for_anyone)) else null)

/**
 * Who a task given in [where] can be for, by email with their name: the committee's people who use the app and the holders
 * of its organisation positions; for anyone (or a group of all members), everyone known that way in every committee.
 */
internal fun peopleIn(where: String, groups: List<Group>, holders: List<OfficeHolder>, myEmail: String, myName: String): List<Pair<String, String>> {
    fun of(g: Group): List<Pair<String, String>> = g.people.mapNotNull { p -> p.email?.let { it to p.name } } +
        holders.filter { it.positionId in g.orgPositions }.map { it.email to it.name }
    val g = groups.firstOrNull { it.id == where }
    val list = when {
        where == FOR_ME -> listOf(myEmail to myName)
        g != null && !g.allMembers -> of(g)
        else -> groups.filter { !it.closed }.flatMap { of(it) } + holders.map { it.email to it.name }
    }
    return list.filter { it.first.isNotBlank() }.distinctBy { it.first.lowercase() }.sortedBy { it.second.lowercase() }
}

@Composable
internal fun TasksHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** "Due 10 Jan 2027", "Due 10 Jan 2027, late", or nothing without a date. */
@Composable
internal fun dueWords(due: String, late: Boolean): String? = due.ifEmpty { null }?.let {
    stringResource(if (late) R.string.tasks_due_late else R.string.tasks_due, Dates.shown(it))
}

@Composable
internal fun statusWords(status: String): String = stringResource(when (status) {
    WorkTask.ACCEPTED -> R.string.tasks_status_accepted
    WorkTask.DECLINED -> R.string.tasks_status_declined
    WorkTask.WORKING -> R.string.tasks_status_working
    WorkTask.STUCK -> R.string.tasks_status_stuck
    WorkTask.MORE_TIME -> R.string.tasks_status_more_time
    WorkTask.SUBMITTED -> R.string.tasks_status_submitted
    WorkTask.DONE -> R.string.tasks_status_done
    WorkTask.RETURNED -> R.string.tasks_status_returned
    else -> R.string.tasks_status_assigned
})

@Composable
internal fun priorityWords(p: String): String = stringResource(when (p) {
    WorkTask.URGENT -> R.string.tasks_priority_urgent
    WorkTask.HIGH -> R.string.tasks_priority_high
    else -> R.string.tasks_priority_normal
})

/**
 * A task in one line after its title, as [me] needs it: urgent or high first, the date (late or not), who gave it or who
 * it is for, the committee, and where it stands (theirs, or done of how many for the giver).
 */
@Composable
internal fun taskSummary(t: WorkTask, me: String, today: String, groupName: (String) -> String): String = listOfNotNull(
    if (t.cancelled) stringResource(R.string.tasks_status_cancelled) else null,
    if (t.priority != WorkTask.NORMAL) priorityWords(t.priority) else null,
    if (me in t.to) dueWords(t.dueOf(me), TaskMath.late(t, me, today)) else dueWords(t.due, false),
    when {
        t.personal -> stringResource(R.string.tasks_own)
        me in t.to -> stringResource(R.string.tasks_from, t.giverName.ifBlank { t.giver })
        else -> stringResource(R.string.tasks_for, t.toNames.joinToString(", "))
    },
    groupName(t.group).ifEmpty { null },
    if (me in t.to && !t.personal) statusWords(t.partOf(me).status)
    else TaskMath.progress(t, today).let { (done, of, late) ->
        listOfNotNull(stringResource(R.string.tasks_done_of, done, of), if (late > 0) pluralStringResource(R.plurals.tasks_late, late, late) else null).joinToString(", ")
    }
).joinToString(". ")

/** The tasks list: to answer, mine (late first), waiting for me as giver, given by me, my committees', and my record. */
@Composable
internal fun TaskListPage(
    all: List<WorkTask>, me: String, today: String, loading: Boolean, problem: Int?, notice: Notice?, returnTo: String?,
    groupName: (String) -> String, ledIds: Set<String>, seesAll: Boolean,
    onOpen: (String) -> Unit, onGive: () -> Unit, onFinished: () -> Unit, onBack: () -> Unit,
    /** Opened from a committee's page: its name, said in the heading, and Back returns to it. */
    inGroup: String? = null,
    canGive: Boolean = true,
    /** The supervisor's overview, for those who lead a committee or see every task. */
    onOverview: (() -> Unit)? = null
) {
    val open = stringResource(R.string.org_open)
    fun item(t: WorkTask, detail: String) = ClassicRow.Item(t.id, t.title, detail, open) { onOpen(t.id) }
    ClassicPage(top = { TasksHeading(inGroup?.let { stringResource(R.string.tasks_of_group, it) } ?: stringResource(R.string.tasks_heading)) }, rows = buildList {
        when {
            problem != null -> add(ClassicRow.Line("problem", stringResource(problem), error = true, live = true))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
            loading -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        }
        if (canGive) add(ClassicRow.Action("give", stringResource(R.string.tasks_give), ClassicRow.FILLED, onClick = onGive))
        onOverview?.let { add(ClassicRow.Action("overview", stringResource(R.string.tasks_overview), onClick = it)) }
        val toAnswer = TaskMath.toAnswer(all, me)
        if (toAnswer.isNotEmpty()) {
            add(ClassicRow.Heading("h-answer", pluralStringResource(R.plurals.tasks_to_answer, toAnswer.size, toAnswer.size)))
            toAnswer.forEach { add(item(it, taskSummary(it, me, today, groupName))) }
        }
        val myOpen = TaskMath.myOpen(all, me, today).filter { it !in toAnswer }
        add(ClassicRow.Heading("h-mine", pluralStringResource(R.plurals.tasks_mine, myOpen.size, myOpen.size)))
        if (myOpen.isEmpty() && !loading) add(ClassicRow.Line("mine-none", stringResource(R.string.tasks_mine_none), tone = ClassicRow.EMPTY))
        myOpen.forEach { add(ClassicRow.Item("m-${it.id}", it.title, taskSummary(it, me, today, groupName), open) { onOpen(it.id) }) }
        val forMe = TaskMath.forGiver(all, me)
        if (forMe.isNotEmpty()) {
            add(ClassicRow.Heading("h-check", pluralStringResource(R.plurals.tasks_to_check, forMe.size, forMe.size)))
            forMe.forEach { (t, key) ->
                val who = if (key == WorkTask.ALL) t.toNames.joinToString(", ") else t.nameOf(key)
                add(ClassicRow.Item("c-${t.id}-$key", t.title, stringResource(R.string.tasks_person_status, who, statusWords(t.parts[key]?.status.orEmpty())),
                    open) { onOpen(t.id) })
            }
        }
        fun stillOpen(t: WorkTask) = !t.cancelled && t.keys.any { t.parts[it]?.status !in setOf(WorkTask.DONE, WorkTask.DECLINED) }
        val gave = all.filter { it.giver == me && !it.personal && stillOpen(it) }.sortedBy { it.due.ifEmpty { "9999" } }
        if (gave.isNotEmpty()) {
            add(ClassicRow.Heading("h-gave", pluralStringResource(R.plurals.tasks_gave, gave.size, gave.size)))
            gave.forEach { add(ClassicRow.Item("g-${it.id}", it.title, taskSummary(it, me, today, groupName), open) { onOpen(it.id) }) }
        }
        // Those who lead a committee follow its tasks; those given "See and manage all tasks", everyone's.
        val followed = all.filter { (it.group in ledIds || seesAll) && it.giver != me && me !in it.to && stillOpen(it) }
            .sortedWith(compareByDescending<WorkTask> { t -> t.to.any { TaskMath.late(t, it, today) } }.thenBy { it.due.ifEmpty { "9999" } })
        if (followed.isNotEmpty()) {
            add(ClassicRow.Heading("h-followed", stringResource(if (seesAll) R.string.tasks_everyones else R.string.tasks_committees)))
            followed.forEach { add(ClassicRow.Item("f-${it.id}", it.title, taskSummary(it, me, today, groupName), open) { onOpen(it.id) }) }
        }
        TaskMath.onTime(all, me)?.let { (onTime, of) -> add(ClassicRow.Line("record", stringResource(R.string.tasks_my_record, onTime, of))) }
        add(ClassicRow.Action("finished", stringResource(R.string.tasks_finished), onClick = onFinished))
        add(ClassicRow.Action("back", stringResource(if (inGroup != null) R.string.group_back_to_group else R.string.back_to_home), onClick = onBack))
    }, focusId = returnTo)
}

/**
 * One task: what it is, from whom, for whom, its date and priority; the reader's own part with what they can answer; for
 * the giver each person's part to decide on, changing and cancelling; adding a comment; and the timeline.
 */
@Composable
internal fun TaskPage(
    t: WorkTask, steps: List<TaskStep>, me: String, today: String, busy: Boolean, notice: Notice?, groupName: String, managesIt: Boolean,
    onAnswer: (String) -> Unit, onDecide: (String) -> Unit, onDoneMine: (Boolean) -> Unit, onChange: () -> Unit, onCancel: () -> Unit,
    onComment: () -> Unit, onBack: () -> Unit,
    /** Ticking the checklist's steps in one's own part. */
    onTick: (List<Int>) -> Unit = {}
) {
    val open = stringResource(R.string.org_open)
    ClassicPage(top = { TasksHeading(t.title) }, rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        if (t.cancelled) add(ClassicRow.Line("cancelled", stringResource(R.string.tasks_status_cancelled), error = true))
        if (t.details.isNotBlank()) add(ClassicRow.Line("details", t.details))
        add(ClassicRow.Line("about", listOfNotNull(
            if (t.personal) stringResource(R.string.tasks_own) else stringResource(R.string.tasks_from, t.giverName.ifBlank { t.giver }),
            t.createdAt?.let { stringResource(R.string.tasks_given_on, Dates.shown(day(it))) },
            groupName.ifEmpty { null }?.let { stringResource(R.string.tasks_in_committee, it) },
            if (!t.personal) stringResource(if (t.mode == WorkTask.TOGETHER) R.string.tasks_for_together else R.string.tasks_for_each, t.toNames.joinToString(", ")) else null,
            dueWords(if (me in t.to) t.dueOf(me) else t.due, me in t.to && TaskMath.late(t, me, today)),
            priorityWords(t.priority),
            repeatWords(t.repeat)
        ).joinToString(". ") + "."))

        // Its steps: one's own ticked here while working; how far each person is, for the giver and followers.
        if (t.checklist.isNotEmpty()) {
            val mine = t.partOf(me)
            val ticks = me in t.to && !t.cancelled && mine.status in WorkTask.OPEN - WorkTask.ASSIGNED
            add(ClassicRow.Heading("h-steps", stringResource(R.string.tasks_steps_heading, t.checklist.size)))
            t.checklist.forEachIndexed { i, step ->
                if (ticks) add(ClassicRow.Toggle("step-$i", "${i + 1}. $step", null, i in mine.checked, enabled = !busy) { on ->
                    onTick(if (on) mine.checked + i else mine.checked - i)
                })
                else add(ClassicRow.Line("step-$i", "${i + 1}. $step" + if (me in t.to && i in mine.checked) ", " + stringResource(R.string.tasks_step_ticked) else ""))
            }
        }

        val mineToDo = me in t.to && !t.cancelled
        if (t.personal && mineToDo) {
            val done = t.partOf(me).status == WorkTask.DONE
            add(ClassicRow.Action("done-mine", stringResource(if (done) R.string.tasks_not_done_yet else R.string.tasks_mark_done),
                if (done) ClassicRow.OUTLINED else ClassicRow.FILLED, enabled = !busy) { onDoneMine(!done) })
        } else if (mineToDo) {
            val part = t.partOf(me)
            add(ClassicRow.Heading("h-part", stringResource(R.string.tasks_your_part)))
            add(ClassicRow.Line("part", listOfNotNull(statusWords(part.status),
                part.asked.ifEmpty { null }?.let { stringResource(R.string.tasks_asked_until, Dates.shown(it)) },
                part.note.ifBlank { null }).joinToString(". ")))
            when (part.status) {
                WorkTask.ASSIGNED -> {
                    add(ClassicRow.Action("accept", stringResource(R.string.tasks_accept), ClassicRow.FILLED, enabled = !busy) { onAnswer(WorkTask.ACCEPTED) })
                    add(ClassicRow.Action("decline", stringResource(R.string.tasks_decline), enabled = !busy) { onAnswer(WorkTask.DECLINED) })
                }
                WorkTask.DECLINED -> add(ClassicRow.Action("accept", stringResource(R.string.tasks_accept_after_all), enabled = !busy) { onAnswer(WorkTask.ACCEPTED) })
                WorkTask.SUBMITTED, WorkTask.DONE -> {}
                else -> {
                    add(ClassicRow.Action("submit", stringResource(R.string.tasks_submit), ClassicRow.FILLED, enabled = !busy) { onAnswer(WorkTask.SUBMITTED) })
                    if (part.status != WorkTask.WORKING) add(ClassicRow.Action("working", stringResource(R.string.tasks_working), enabled = !busy) { onAnswer(WorkTask.WORKING) })
                    if (part.status != WorkTask.STUCK) add(ClassicRow.Action("stuck", stringResource(R.string.tasks_stuck), enabled = !busy) { onAnswer(WorkTask.STUCK) })
                    if (part.status != WorkTask.MORE_TIME) add(ClassicRow.Action("more-time", stringResource(R.string.tasks_more_time), enabled = !busy) { onAnswer(WorkTask.MORE_TIME) })
                }
            }
        }

        // The giver (and those who manage every task) decide each part; a committee's chairs follow them.
        if (!t.personal && (managesIt || me !in t.to)) {
            add(ClassicRow.Heading("h-people", stringResource(R.string.tasks_each_person)))
            t.keys.forEach { key ->
                val part = t.parts[key]
                val who = if (key == WorkTask.ALL) t.toNames.joinToString(", ") else t.nameOf(key)
                val late = if (key == WorkTask.ALL) t.to.any { TaskMath.late(t, it, today) } else TaskMath.late(t, key, today)
                val words = listOfNotNull(statusWords(part?.status ?: WorkTask.ASSIGNED),
                    if (t.checklist.isNotEmpty()) stringResource(R.string.tasks_steps_done, part?.checked?.size ?: 0, t.checklist.size) else null,
                    dueWords(part?.due?.ifEmpty { null } ?: t.due, late),
                    part?.asked?.ifEmpty { null }?.let { stringResource(R.string.tasks_asked_until, Dates.shown(it)) },
                    part?.note?.ifBlank { null }).joinToString(". ")
                if (managesIt && !t.cancelled) add(ClassicRow.Item("p-$key", who, words, open) { onDecide(key) })
                else add(ClassicRow.Line("p-$key", "$who: $words"))
            }
        }
        if (!t.cancelled) add(ClassicRow.Action("comment", stringResource(R.string.tasks_comment), enabled = !busy, onClick = onComment))
        if (managesIt && !t.cancelled) {
            add(ClassicRow.Action("change", stringResource(R.string.tasks_change), enabled = !busy, onClick = onChange))
            add(ClassicRow.Action("cancel", stringResource(R.string.tasks_cancel), ClassicRow.DANGER, enabled = !busy, onClick = onCancel))
        }
        if (steps.isNotEmpty()) {
            add(ClassicRow.Heading("h-timeline", stringResource(R.string.tasks_timeline)))
            steps.forEach { s -> add(ClassicRow.Line("s-${s.id}", stepWords(s))) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.tasks_back), enabled = !busy, onClick = onBack))
    })
}

/** "14 Dec 2026, Aishath: asked for more time, until 20 Jan 2027. Waiting for the receipts." */
@Composable
internal fun stepWords(s: TaskStep): String {
    val what = stringResource(when (s.kind) {
        TaskStep.GIVEN -> R.string.tasks_step_given
        TaskStep.CHANGED -> R.string.tasks_step_changed
        TaskStep.CANCELLED -> R.string.tasks_step_cancelled
        TaskStep.COMMENT -> R.string.tasks_step_comment
        TaskStep.MORE_TIME_GIVEN -> R.string.tasks_step_more_time_given
        TaskStep.MORE_TIME_REFUSED -> R.string.tasks_step_more_time_refused
        TaskStep.REMINDED -> R.string.tasks_step_reminded
        WorkTask.ACCEPTED -> R.string.tasks_step_accepted
        WorkTask.DECLINED -> R.string.tasks_step_declined
        WorkTask.WORKING -> R.string.tasks_step_working
        WorkTask.STUCK -> R.string.tasks_step_stuck
        WorkTask.MORE_TIME -> R.string.tasks_step_more_time
        WorkTask.SUBMITTED -> R.string.tasks_step_submitted
        WorkTask.DONE -> R.string.tasks_step_done
        WorkTask.RETURNED -> R.string.tasks_step_returned
        else -> R.string.tasks_step_changed
    })
    val date = s.date.ifEmpty { null }?.let { stringResource(R.string.tasks_step_until, Dates.shown(it)) }
    return listOfNotNull(listOfNotNull(s.at?.let { Dates.shown(day(it)) }, s.name.ifBlank { null }).joinToString(", ") + ": " + what + (date?.let { ", $it" } ?: ""),
        s.note.ifBlank { null }).joinToString(". ")
}

/**
 * A receiver's answer that needs words: declining or being stuck (a reason), asking for more time (a date and a reason),
 * submitting as done (what was done, a link to the work), a comment; or the giver cancelling (a reason).
 */
@Composable
internal fun AnswerPage(t: WorkTask, status: String, me: String, busy: Boolean, notice: Notice?, onSend: (note: String, date: String) -> Unit, onCancel: () -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    val needsWords = status in setOf(WorkTask.DECLINED, WorkTask.STUCK, WorkTask.MORE_TIME, TaskStep.COMMENT, TaskStep.CANCELLED)
    val (heading, label, send) = when (status) {
        WorkTask.DECLINED -> Triple(R.string.tasks_decline, R.string.tasks_decline_why, R.string.tasks_decline_send)
        WorkTask.STUCK -> Triple(R.string.tasks_stuck, R.string.tasks_stuck_why, R.string.tasks_stuck_send)
        WorkTask.MORE_TIME -> Triple(R.string.tasks_more_time, R.string.tasks_more_time_why, R.string.tasks_more_time_send)
        WorkTask.SUBMITTED -> Triple(R.string.tasks_submit, R.string.tasks_submit_what, R.string.tasks_submit_send)
        TaskStep.CANCELLED -> Triple(R.string.tasks_cancel, R.string.tasks_cancel_why, R.string.tasks_cancel_send)
        else -> Triple(R.string.tasks_comment, R.string.tasks_comment_words, R.string.tasks_comment_send)
    }
    Page(top = { TasksHeading(stringResource(heading)) }) {
        StatusText(t.title, isError = false, Modifier.padding(horizontal = 4.dp), live = false)
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
            problem != null -> StatusText(stringResource(problem!!), isError = true, Modifier.padding(horizontal = 4.dp))
        }
        if (status == WorkTask.MORE_TIME) {
            val now = t.dueOf(me)
            if (now.isNotEmpty()) Text(stringResource(R.string.tasks_due, Dates.shown(now)), style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 4.dp))
            Section { DateChoice(stringResource(R.string.tasks_more_time_until), date, enabled = !busy) { date = it; problem = null } }
        }
        TextInput(note, { note = it; problem = null }, stringResource(label), kind = InputKind.Lines, enabled = !busy)
        Button(onClick = {
            val d = date.orEmpty()
            problem = when {
                needsWords && note.isBlank() -> R.string.tasks_words_needed
                status == WorkTask.MORE_TIME && (d.isEmpty() || d <= t.dueOf(me)) -> R.string.tasks_date_later
                else -> null
            }
            if (problem == null) onSend(note.trim(), d)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(send)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.tasks_back_to_task))
        }
    }
}

/**
 * The giver deciding one person's part: approve it as done or send it back (with words), give the more time asked or keep
 * the date. A part not submitted can still be approved (the work was seen done) or sent back.
 */
@Composable
internal fun DecidePage(t: WorkTask, key: String, busy: Boolean, notice: Notice?,
                        onDecide: (status: String, note: String, moreTime: Boolean?) -> Unit, onCancel: () -> Unit,
                        /** A reminder to them, while their part is still open (one a day reaches them at most). */
                        onRemind: () -> Unit = {}) {
    var note by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    val part = t.parts[key]
    val who = if (key == WorkTask.ALL) t.toNames.joinToString(", ") else t.nameOf(key)
    Page(top = { TasksHeading(who) }) {
        StatusText(t.title, isError = false, Modifier.padding(horizontal = 4.dp), live = false)
        StatusText(listOfNotNull(statusWords(part?.status ?: WorkTask.ASSIGNED), part?.note?.ifBlank { null }).joinToString(". "),
            isError = false, Modifier.padding(horizontal = 4.dp), live = false)
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
            problem != null -> StatusText(stringResource(problem!!), isError = true, Modifier.padding(horizontal = 4.dp))
        }
        TextInput(note, { note = it; problem = null }, stringResource(R.string.tasks_decide_words), kind = InputKind.Lines, enabled = !busy)
        if (part?.status == WorkTask.MORE_TIME && part.asked.isNotEmpty()) {
            Button(onClick = { onDecide(WorkTask.WORKING, note, true) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.tasks_give_more_time, Dates.shown(part.asked)))
            }
            OutlinedButton(onClick = { onDecide(WorkTask.WORKING, note, false) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.tasks_keep_date))
            }
        }
        if ((part?.status ?: WorkTask.ASSIGNED) in WorkTask.OPEN) {
            OutlinedButton(onClick = onRemind, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.tasks_remind))
            }
        }
        if (part?.status != WorkTask.DONE) {
            Button(onClick = { onDecide(WorkTask.DONE, note, null) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.tasks_approve))
            }
        }
        if (part != null && part.status != WorkTask.ASSIGNED) {
            OutlinedButton(onClick = {
                if (note.isBlank()) problem = R.string.tasks_words_needed else onDecide(WorkTask.RETURNED, note, null)
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.tasks_send_back)) }
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.tasks_back_to_task))
        }
    }
}

/**
 * Giving a task (or changing [changing]): where (oneself, a committee, anyone), for whom, together or each one, what it is,
 * its date and priority. Who it is for comes only from where it is given, so the choice is never a long list of everyone.
 */
@Composable
internal fun GiveTaskPage(changing: WorkTask?, places: List<GivingPlace>, peopleFor: (String) -> List<Pair<String, String>>,
                          busy: Boolean, notice: Notice?, onGive: (WorkTask) -> Unit, onCancel: () -> Unit,
                          /** A task already filled in (from a meeting's decision): what it is, and where it came from. */
                          draft: WorkTask? = null,
                          /** How many tasks each person has open, said beside their name. */
                          load: Map<String, Int> = emptyMap(),
                          /** Each person's positions (in committees and the organisation), said beside their name. */
                          roles: Map<String, String> = emptyMap()) {
    val start = changing ?: draft
    var where by rememberSaveable { mutableStateOf(changing?.let { c -> if (c.personal) FOR_ME else c.group.ifEmpty { FOR_ANYONE } }
        ?: draft?.group?.takeIf { g -> places.any { it.id == g } } ?: places.first().id) }
    var to by rememberSaveable { mutableStateOf(changing?.to.orEmpty()) }
    var mode by rememberSaveable { mutableStateOf(changing?.mode ?: WorkTask.EACH) }
    var title by rememberSaveable { mutableStateOf(start?.title.orEmpty()) }
    var details by rememberSaveable { mutableStateOf(start?.details.orEmpty()) }
    var due by rememberSaveable { mutableStateOf(start?.due?.ifEmpty { null }) }
    var priority by rememberSaveable { mutableStateOf(start?.priority ?: WorkTask.NORMAL) }
    var steps by rememberSaveable { mutableStateOf(start?.checklist.orEmpty().joinToString("\n")) }
    var repeat by rememberSaveable { mutableStateOf(start?.repeat.orEmpty()) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var more by rememberSaveable { mutableStateOf(steps.isNotBlank() || repeat.isNotEmpty() || priority != WorkTask.NORMAL) }
    val people = peopleFor(where)
    val chosen = if (where == FOR_ME) people.map { it.first } else to.filter { e -> people.any { it.first == e } || changing?.to?.contains(e) == true }
    Page(top = { TasksHeading(stringResource(if (changing != null) R.string.tasks_change else R.string.tasks_give)) }) {
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
            problem != null -> StatusText(stringResource(problem!!), isError = true, Modifier.padding(horizontal = 4.dp))
        }
        Section {
            // Where it is given cannot change afterwards: who may follow it depends on it.
            if (changing == null && places.size > 1) DropDownChoice(stringResource(R.string.tasks_where), places.map { it.id to it.name }, where, !busy) { where = it; to = emptyList() }
            if (where != FOR_ME) {
                val openWords = load.mapValues { (_, n) -> pluralStringResource(R.plurals.tasks_open_count, n, n) }
                MultiDropDownChoice(stringResource(R.string.tasks_who), people.map { (email, name) ->
                    email to listOfNotNull(name, roles[email], openWords[email]).joinToString(", ") } +
                    changing?.to.orEmpty().filter { e -> people.none { it.first == e } }.map { e -> e to changing!!.nameOf(e) },
                    chosen.toSet(), enabled = !busy) { to = it.toList(); problem = null }
                if (chosen.size > 1 && changing == null) {
                    DropDownChoice(stringResource(R.string.tasks_how), listOf(
                        WorkTask.EACH to stringResource(R.string.tasks_how_each),
                        WorkTask.TOGETHER to stringResource(R.string.tasks_how_together)), mode, !busy) { mode = it }
                }
            }
        }
        SectionTitle(stringResource(R.string.tasks_part_what))
        TextInput(title, { title = it; problem = null }, stringResource(R.string.tasks_title), kind = InputKind.Words, enabled = !busy)
        TextInput(details, { details = it }, stringResource(R.string.tasks_details), kind = InputKind.Lines,
            help = stringResource(R.string.tasks_details_help), enabled = !busy)
        SectionTitle(stringResource(R.string.tasks_part_when))
        Section {
            DateChoice(stringResource(R.string.tasks_due_label), due, enabled = !busy) { due = it }
            // The dates most often given, in one choice: quicker than a calendar with a screen reader.
            val today = Conditions.today()
            val day = java.time.LocalDate.parse(today)
            DropDownChoice(stringResource(R.string.tasks_quick_date), listOf(
                day.plusDays(1).toString() to stringResource(R.string.tasks_quick_tomorrow),
                day.plusWeeks(1).toString() to stringResource(R.string.tasks_quick_week),
                day.plusWeeks(2).toString() to stringResource(R.string.tasks_quick_two_weeks),
                day.withDayOfMonth(day.lengthOfMonth()).toString() to stringResource(R.string.tasks_quick_month_end)), due ?: "", !busy) { due = it }
        }
        // Choices most tasks do not need stay folded until opened (reviewer, 2026-12-28: long forms); open from the
        // start when a task already uses one, so nothing set is hidden.
        if (more) {
            SectionTitle(stringResource(R.string.tasks_part_more))
            TextInput(steps, { steps = it }, stringResource(R.string.tasks_steps), kind = InputKind.Lines,
                help = stringResource(R.string.tasks_steps_help), enabled = !busy)
            Section {
            DropDownChoice(stringResource(R.string.tasks_repeat), listOf(
                "" to stringResource(R.string.tasks_repeat_once),
                WorkTask.WEEKLY to stringResource(R.string.tasks_repeat_weekly),
                WorkTask.MONTHLY to stringResource(R.string.tasks_repeat_monthly),
                WorkTask.YEARLY to stringResource(R.string.tasks_repeat_yearly)), repeat, !busy) { repeat = it }
            DropDownChoice(stringResource(R.string.tasks_priority), listOf(
                WorkTask.NORMAL to stringResource(R.string.tasks_priority_normal),
                WorkTask.HIGH to stringResource(R.string.tasks_priority_high),
                WorkTask.URGENT to stringResource(R.string.tasks_priority_urgent)), priority, !busy) { priority = it }
            }
        } else TextButton(onClick = { more = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.tasks_more_choices))
        }
        Button(onClick = {
            problem = when {
                title.isBlank() -> R.string.tasks_title_needed
                chosen.isEmpty() -> R.string.tasks_who_needed
                else -> null
            }
            if (problem == null) {
                val names = chosen.map { e -> people.firstOrNull { it.first == e }?.second ?: changing?.nameOf(e) ?: e }
                onGive(WorkTask("", title.trim(), details.trim(), priority, due.orEmpty(),
                    group = changing?.group ?: if (where == FOR_ME || where == FOR_ANYONE) "" else where,
                    to = chosen, toNames = names, mode = if (chosen.size > 1) mode else WorkTask.EACH, source = draft?.source,
                    checklist = steps.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(30), repeat = repeat))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (changing != null) R.string.tasks_save else R.string.tasks_give_send))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.tasks_dont_give))
        }
    }
}

/** A day as Dates.shown reads it. */
private fun day(at: java.util.Date): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(at)

/** "Repeats every month", or nothing for a task given once. */
@Composable
internal fun repeatWords(repeat: String): String? = when (repeat) {
    WorkTask.WEEKLY -> stringResource(R.string.tasks_repeats_weekly)
    WorkTask.MONTHLY -> stringResource(R.string.tasks_repeats_monthly)
    WorkTask.YEARLY -> stringResource(R.string.tasks_repeats_yearly)
    else -> null
}

/**
 * The supervisor's overview: each part a line with its count, opened for its list, so nothing is one long page; the
 * parts with nothing say so and stay closed.
 */
@Composable
internal fun OverviewPage(o: TaskMath.Overview, returnTo: String?, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val open = stringResource(R.string.org_open)
    ClassicPage(top = { TasksHeading(stringResource(R.string.tasks_overview)) }, rows = buildList {
        listOf(OVERVIEW_LATE to (R.string.tasks_overview_late to o.late.size),
            OVERVIEW_WEEK to (R.string.tasks_overview_week to o.thisWeek.size),
            OVERVIEW_STUCK to (R.string.tasks_overview_stuck to o.stuck.size),
            OVERVIEW_REVIEW to (R.string.tasks_overview_review to o.toReview.size),
            OVERVIEW_TIME to (R.string.tasks_overview_time to o.moreTime.size),
            OVERVIEW_PEOPLE to (R.string.tasks_overview_people to o.people.size)).forEach { (id, part) ->
            val (title, n) = part
            if (n == 0) add(ClassicRow.Line(id, stringResource(title) + ": " + stringResource(R.string.tasks_none_short)))
            else add(ClassicRow.Item(id, stringResource(title), n.toString(), open) { onOpen(id) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.tasks_back), onClick = onBack))
    }, focusId = returnTo)
}

/** Each person's positions by email: their place in each committee and their organisation position, without repeats. */
internal fun rolesOf(groups: List<Group>, holders: List<OfficeHolder>): Map<String, String> {
    val found = mutableMapOf<String, MutableList<String>>()
    holders.forEach { h -> found.getOrPut(h.email.lowercase()) { mutableListOf() } += h.position }
    groups.filter { !it.closed }.forEach { g ->
        g.people.forEach { p ->
            val email = p.email?.lowercase() ?: return@forEach
            g.positions.firstOrNull { it.id == p.position }?.name?.let { found.getOrPut(email) { mutableListOf() } += it }
        }
    }
    return found.mapValues { (_, names) -> names.filter { it.isNotBlank() }.distinct().joinToString(", ") }.filterValues { it.isNotEmpty() }
}
