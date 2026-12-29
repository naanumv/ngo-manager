package mv.mns.ngo.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AnnualReport
import mv.mns.ngo.data.AnnualReportSource
import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Feature
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow

/** Where something shared into the app goes. */
internal sealed interface SharePlace {
    /** A note: one's own ("") or a group's post (its id), with a notification ([loud]) or quietly. */
    data class Note(val where: String, val loud: Boolean = false) : SharePlace
    data object NoticeBoard : SharePlace
    /** A class's online link (its teachers and those who look after it). */
    data class ClassLink(val classId: String) : SharePlace
    /** A new policy, its text the shared document's (those who manage policies). */
    data object NewPolicy : SharePlace
    /** A new quiz, its questions read from the shared document (those who run quizzes, owner 2026-12-28). */
    data object NewQuiz : SharePlace
    /** The words of one section of a year's annual report (those who make the reports). */
    data class ReportSection(val year: String, val sectionId: String) : SharePlace
    /** A meeting planned in a group, the link as its online link (those who plan that group's meetings). */
    data class MeetingLink(val groupId: String) : SharePlace
}

/**
 * Asked when text, a document or a link is shared into the app (owner, 2026-12-05): the places this person may write,
 * each opening its form filled in, to check before saving; nothing is saved from here. Kept short (owner, 2026-12-16: a
 * button for every group was confusing): the kinds of place first, then which group, class, report or section, then
 * (in a group) with a notification or quietly. Only what this person may do is offered.
 */
@Composable
internal fun SharePlacePage(m: Membership, actor: Actor, shared: SharedContent.Shared,
                            /** The groups this person posts in ("Who posts the group's notices"). */
                            postsIn: List<Group>,
                            /** Every group this person is in: those whose meetings they plan are offered for a link. */
                            mine: List<Group>,
                            onPlace: (SharePlace) -> Unit, onCancel: () -> Unit) {
    // Which step: the kinds of place (null), or choosing within one.
    var step by rememberSaveable { mutableStateOf<String?>(null) }
    var classes by remember(m.orgId) { mutableStateOf<List<SchoolClass>>(emptyList()) }
    LaunchedEffect(m.orgId, shared.link) {
        if (shared.link == null || !m.has(Feature.Classes)) return@LaunchedEffect
        val source = ClassesSource()
        (if (m.can(Permission.ManageClasses.id)) source.watchAll(m.orgId) else source.watchTeachOrLearn(m.orgId, actor.email))
            .collect { a -> a.getOrNull()?.let { all -> classes = all.filter { c -> !c.finished && c.joinedInto == null &&
                (m.can(Permission.ManageClasses.id) || actor.email in c.teacherEmails) } } }
    }
    val writesReports = m.has(Feature.Reports) && m.can(Permission.EditReports.id)
    var reports by remember(m.orgId) { mutableStateOf<List<AnnualReport>>(emptyList()) }
    LaunchedEffect(m.orgId, writesReports) {
        if (writesReports) AnnualReportSource().watchReports(m.orgId).collect { a -> a.getOrNull()?.let { reports = it.sortedByDescending { r -> r.year } } }
    }
    val me = AccessEntry(actor.email, true, m.owner, m.permissions, position = m.position)
    // Its planners plan a group's meetings (as the group's own page counts them).
    val plansIn = if (shared.link == null || !m.has(Feature.Meetings)) emptyList()
        else mine.filter { g -> !g.closed && mv.mns.ngo.ui.access.meetingRights(g, emptyList(), m, actor.email, me).canPlan }
    val notes = m.has(Feature.Notes)
    val notices = m.has(Feature.Notices)
    // A group's post: quietly needs notes, with a notification needs notices; the group's page holds both.
    val groups = if (notes) postsIn.filter { !it.closed } else emptyList()
    val what = listOf(shared.title, shared.link ?: shared.text.lineSequence().first().take(120)).filter { it.isNotBlank() }.distinct().joinToString(": ")
    val open = stringResource(R.string.org_open)
    // One step back: a section to its year's report list, how to post to the list of groups (when there are several).
    fun back() { step = when (step?.substringBefore(':')) { STEP_SECTION -> STEP_REPORT; STEP_HOW -> STEP_GROUP.takeIf { groups.size > 1 }; else -> null } }
    BackHandler { if (step == null) onCancel() else back() }

    val rows = buildList {
        add(ClassicRow.Line("what", what))
        when {
            step == STEP_GROUP -> {
                add(ClassicRow.Heading("h-group", stringResource(R.string.share_which_group)))
                groups.forEach { g -> add(ClassicRow.Item("g-${g.id}", g.shownName, null, open) {
                    if (notices) step = "$STEP_HOW:${g.id}" else onPlace(SharePlace.Note(g.id))
                }) }
            }
            step?.startsWith("$STEP_HOW:") == true -> {
                val id = step!!.substringAfter(':')
                add(ClassicRow.Heading("h-how", groups.firstOrNull { it.id == id }?.name.orEmpty()))
                add(ClassicRow.Action("loud", stringResource(R.string.post_with_notification), ClassicRow.FILLED) { onPlace(SharePlace.Note(id, loud = true)) })
                add(ClassicRow.Action("quiet", stringResource(R.string.post_quietly)) { onPlace(SharePlace.Note(id)) })
            }
            step == STEP_MEETING -> {
                add(ClassicRow.Heading("h-meeting", stringResource(R.string.share_which_group)))
                plansIn.forEach { g -> add(ClassicRow.Item("m-${g.id}", g.shownName, null, open) { onPlace(SharePlace.MeetingLink(g.id)) }) }
            }
            step == STEP_CLASS -> {
                add(ClassicRow.Heading("h-class", stringResource(R.string.share_as_class_link)))
                classes.forEach { c -> add(ClassicRow.Item("c-${c.id}", c.name, null, open) { onPlace(SharePlace.ClassLink(c.id)) }) }
            }
            step == STEP_REPORT -> {
                add(ClassicRow.Heading("h-report", stringResource(R.string.share_which_report)))
                reports.forEach { r -> add(ClassicRow.Item("r-${r.year}", r.year, null, open) { step = "$STEP_SECTION:${r.year}" }) }
            }
            step?.startsWith("$STEP_SECTION:") == true -> {
                val year = step!!.substringAfter(':')
                add(ClassicRow.Heading("h-section", stringResource(R.string.share_which_section, year)))
                reports.firstOrNull { it.year == year }?.sections.orEmpty().forEach { s ->
                    add(ClassicRow.Item("s-${s.id}", s.title, null, open) { onPlace(SharePlace.ReportSection(year, s.id)) })
                }
            }
            else -> {
                if (notes || (notices && groups.isNotEmpty())) {
                    add(ClassicRow.Heading("h-notes", stringResource(R.string.share_as_note)))
                    if (notes) add(ClassicRow.Action("mine", stringResource(R.string.notes_mine)) { onPlace(SharePlace.Note("")) })
                    if (groups.isNotEmpty()) add(ClassicRow.Action("group", stringResource(R.string.share_to_group)) {
                        // One group: straight to how it is posted.
                        val only = groups.singleOrNull()
                        step = when { only == null -> STEP_GROUP; notices -> "$STEP_HOW:${only.id}"; else -> null }
                        if (only != null && !notices) onPlace(SharePlace.Note(only.id))
                    })
                }
                if (notices && mv.mns.ngo.data.NoticeKinds.onBoard(m).isNotEmpty())
                    add(ClassicRow.Action("board", stringResource(R.string.share_on_board)) { onPlace(SharePlace.NoticeBoard) })
                if (shared.link != null && (plansIn.isNotEmpty() || classes.isNotEmpty())) {
                    add(ClassicRow.Heading("h-link", stringResource(R.string.share_the_link)))
                    if (plansIn.isNotEmpty()) add(ClassicRow.Action("meeting", stringResource(R.string.share_plan_meeting)) {
                        plansIn.singleOrNull()?.let { onPlace(SharePlace.MeetingLink(it.id)) } ?: run { step = STEP_MEETING }
                    })
                    if (classes.isNotEmpty()) add(ClassicRow.Action("class", stringResource(R.string.share_as_class_link)) {
                        classes.singleOrNull()?.let { onPlace(SharePlace.ClassLink(it.id)) } ?: run { step = STEP_CLASS }
                    })
                }
                // A document, not a link alone: it can become a policy, or a section of the annual report.
                val document = shared.link == null || shared.text.trim() != shared.link
                val policies = document && m.has(Feature.Policies) && m.can(Permission.ManagePolicies.id)
                val report = document && writesReports && reports.isNotEmpty()
                val quiz = document && m.has(Feature.Quizzes) && m.can(Permission.ManageQuizzes.id)
                if (policies || report || quiz) {
                    add(ClassicRow.Heading("h-doc", stringResource(R.string.share_as_document)))
                    if (policies) add(ClassicRow.Action("policy", stringResource(R.string.share_as_policy)) { onPlace(SharePlace.NewPolicy) })
                    if (report) add(ClassicRow.Action("report", stringResource(R.string.share_to_report)) { step = STEP_REPORT })
                    if (quiz) add(ClassicRow.Action("quiz", stringResource(R.string.share_as_quiz)) { onPlace(SharePlace.NewQuiz) })
                }
            }
        }
        add(ClassicRow.Line("help", stringResource(R.string.share_help)))
        if (step != null) add(ClassicRow.Action("back", stringResource(R.string.share_back), onClick = { back() }))
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.share_heading)) }, rows = rows, focusId = step?.let { "h-" + it.substringBefore(':') })
}

private const val STEP_GROUP = "group"
private const val STEP_HOW = "how"
private const val STEP_MEETING = "meeting"
private const val STEP_CLASS = "class"
private const val STEP_REPORT = "report"
private const val STEP_SECTION = "section"
