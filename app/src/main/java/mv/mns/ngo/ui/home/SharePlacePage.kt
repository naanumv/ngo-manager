package mv.mns.ngo.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.Actor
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
    /** A note: one's own ("") or a group's quiet post (its id). */
    data class Note(val where: String) : SharePlace
    data object NoticeBoard : SharePlace
    /** A class's online link (its teachers and those who look after it). */
    data class ClassLink(val classId: String) : SharePlace
}

/**
 * Asked when text, a document or a link is shared into the app (owner, 2026-12-05): the places this person may write,
 * each opening its form filled in, to check before saving; nothing is saved from here. A link is offered to the classes
 * they teach or look after, as that class's online link.
 */
@Composable
internal fun SharePlacePage(m: Membership, actor: Actor, shared: SharedContent.Shared, groups: List<Group>,
                            onPlace: (SharePlace) -> Unit, onCancel: () -> Unit) {
    var classes by remember(m.orgId) { mutableStateOf<List<SchoolClass>>(emptyList()) }
    LaunchedEffect(m.orgId, shared.link) {
        if (shared.link == null || !m.has(Feature.Classes)) return@LaunchedEffect
        val source = ClassesSource()
        (if (m.can(Permission.ManageClasses.id)) source.watchAll(m.orgId) else source.watchTeachOrLearn(m.orgId, actor.email))
            .collect { a -> a.getOrNull()?.let { all -> classes = all.filter { c -> !c.finished && c.joinedInto == null &&
                (m.can(Permission.ManageClasses.id) || actor.email in c.teacherEmails) } } }
    }
    BackHandler(onBack = onCancel)
    val rows = buildList {
        add(ClassicRow.Line("what", listOf(shared.title, shared.link ?: shared.text.lineSequence().first().take(120)).filter { it.isNotBlank() }
            .distinct().joinToString(": ")))
        if (shared.link != null && classes.isNotEmpty()) {
            add(ClassicRow.Heading("h-link", stringResource(R.string.share_as_class_link)))
            classes.forEach { c -> add(ClassicRow.Action("c-${c.id}", c.name) { onPlace(SharePlace.ClassLink(c.id)) }) }
        }
        if (m.has(Feature.Notes)) {
            add(ClassicRow.Heading("h-notes", stringResource(R.string.share_as_note)))
            add(ClassicRow.Action("mine", stringResource(R.string.notes_mine)) { onPlace(SharePlace.Note("")) })
            groups.forEach { g -> add(ClassicRow.Action("g-${g.id}", stringResource(R.string.share_quiet_in, g.name)) { onPlace(SharePlace.Note(g.id)) }) }
        }
        if (m.has(Feature.Notices) && m.can(Permission.PostNotices.id))
            add(ClassicRow.Action("board", stringResource(R.string.share_on_board)) { onPlace(SharePlace.NoticeBoard) })
        add(ClassicRow.Line("help", stringResource(R.string.share_help)))
        add(ClassicRow.Action("cancel", stringResource(R.string.cancel), onClick = onCancel))
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.share_heading)) }, rows = rows)
}
