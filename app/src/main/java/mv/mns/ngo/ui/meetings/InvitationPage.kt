package mv.mns.ngo.ui.meetings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingInvite
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Dates

/**
 * A meeting of another committee this person is invited to (owner, 2026-12-30), opened from Home: whose it is, when,
 * where (joined from here when online) and what it is about. Nothing of the committee's own record is shown.
 */
@Composable
fun InvitationPage(invite: MeetingInvite, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val uriHandler = LocalUriHandler.current
    val rows = buildList {
        add(ClassicRow.Line("from", stringResource(R.string.invitation_intro, invite.groupName)))
        if (invite.notHeld) add(ClassicRow.Line("off", stringResource(R.string.invitation_called_off), error = true))
        add(ClassicRow.Line("when", listOf(Dates.shown(invite.date), invite.time.ifBlank { null }?.let { t ->
            invite.endTime.ifBlank { null }?.let { stringResource(R.string.meeting_from_to, t, it) } ?: t }.orEmpty())
            .filter { it.isNotBlank() }.joinToString(", "), label = stringResource(R.string.invitation_when)))
        if (invite.place.isNotBlank()) add(ClassicRow.Line("where", invite.place, label = stringResource(R.string.invitation_where)))
        if (invite.link.isNotBlank() && !invite.held && !invite.notHeld) {
            add(ClassicRow.Action("join", stringResource(R.string.meeting_join_on, Minutes.serviceOf(invite.link)), ClassicRow.FILLED) {
                runCatching { uriHandler.openUri(invite.link) }
            })
        }
        if (invite.agenda.isNotEmpty()) {
            add(ClassicRow.Heading("h-agenda", stringResource(R.string.meeting_agenda)))
            invite.agenda.forEachIndexed { i, item -> add(ClassicRow.Line("a$i", Meeting.agendaLine(i, item))) }
        }
        add(ClassicRow.Line("note", stringResource(R.string.invitation_note)))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    ClassicPage(top = { Heading(invite.title.ifBlank { stringResource(R.string.invitation_heading, invite.groupName) }) }, rows = rows)
}
