package mv.mns.ngo.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.NotifyChoices
import mv.mns.ngo.R
import mv.mns.ngo.data.NotifyRules
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow

/** Times to choose for quiet hours, every half hour ("00:00" to "23:30"). */
internal val HALF_HOURS: List<String> = (0 until 48).map { "%02d:%02d".format(java.util.Locale.ROOT, it / 2, it % 2 * 30) }

private fun partTitle(part: NotifyRules.Part): Pair<Int, Int> = when (part) {
    NotifyRules.Part.MONEY_WAITING -> R.string.notify_part_money_waiting to R.string.notify_part_money_waiting_about
    NotifyRules.Part.MONEY_ANSWERS -> R.string.notify_part_money_answers to R.string.notify_part_money_answers_about
    NotifyRules.Part.MEETINGS_TO_RECORD -> R.string.notify_part_meetings_to_record to R.string.notify_part_meetings_to_record_about
    NotifyRules.Part.MEMBER_CHANGES -> R.string.notify_part_member_changes to R.string.notify_part_member_changes_about
    NotifyRules.Part.CLASSES -> R.string.notify_part_classes to R.string.notify_part_classes_about
    NotifyRules.Part.FEATURES -> R.string.notify_part_features to R.string.notify_part_features_about
}

/**
 * Settings, Notifications (owner, 2026-11-11): what always comes, each part to turn on or off, and quiet hours.
 * Saved on this phone at once.
 */
@Composable
internal fun NotificationChoicesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var choices by remember { mutableStateOf(NotifyChoices.load(context)) }
    fun change(c: NotifyRules.Choices) { choices = c; NotifyChoices.save(context, c) }
    BackHandler(onBack = onBack)
    val rows = buildList {
        add(ClassicRow.Line("always", stringResource(R.string.notify_always)))
        add(ClassicRow.Heading("h-parts", stringResource(R.string.notify_your_choice)))
        NotifyRules.Part.entries.forEach { part ->
            val (title, about) = partTitle(part)
            add(ClassicRow.Toggle("part-${part.name}", stringResource(title), stringResource(about), part !in choices.off) { on ->
                change(choices.copy(off = if (on) choices.off - part else choices.off + part))
            })
        }
        add(ClassicRow.Heading("h-quiet", stringResource(R.string.notify_quiet_heading)))
        add(ClassicRow.Toggle("quiet", stringResource(R.string.notify_quiet), stringResource(R.string.notify_quiet_about), choices.quietOn) {
            change(choices.copy(quietOn = it))
        })
        if (choices.quietOn) {
            add(ClassicRow.Choice("quiet-from", stringResource(R.string.notify_quiet_from), HALF_HOURS.map { it to it }, choices.quietFrom) {
                change(choices.copy(quietFrom = it))
            })
            add(ClassicRow.Choice("quiet-to", stringResource(R.string.notify_quiet_to), HALF_HOURS.map { it to it }, choices.quietTo) {
                change(choices.copy(quietTo = it))
            })
        }
        add(ClassicRow.Line("phone", stringResource(R.string.settings_notifications_help)))
        add(ClassicRow.Action("phone-open", stringResource(R.string.settings_notifications_open)) { mv.mns.ngo.Notifications.openSettings(context) })
        add(ClassicRow.Action("back", stringResource(R.string.settings_back), onClick = onBack))
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.settings_notifications)) }, rows = rows)
}

/**
 * Settings, Arrange Home: each tool this person may use, to show or hide on Home and move up. Moving keeps the focus on
 * the tool moved, so it can be moved again at once.
 */
@Composable
internal fun HomeArrangePage(tools: List<HomeTool>, onBack: () -> Unit) {
    val context = LocalContext.current
    var focus by remember { mutableStateOf<String?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    val byId = tools.associateBy { it.id }
    val ids = HomeLayout.arranged(tools.map { it.id })
    val rows = buildList {
        add(ClassicRow.Line("about", stringResource(R.string.home_arrange_about)))
        ids.forEachIndexed { i, id ->
            val name = stringResource(byId.getValue(id).title)
            add(ClassicRow.Heading("h-$id", name))
            add(ClassicRow.Toggle("show-$id", stringResource(R.string.home_arrange_show, name), null, id !in HomeLayout.hidden) {
                HomeLayout.setShown(context, id, it)
            })
            if (i > 0) add(ClassicRow.Action("up-$id", stringResource(R.string.home_arrange_up, name)) {
                HomeLayout.setOrder(context, HomeLayout.movedUp(ids, id))
                // At the top it has no "Move up": the focus stays on it by its switch.
                focus = if (i - 1 > 0) "up-$id" else "show-$id"
                turn++
            })
        }
        add(ClassicRow.Action("back", stringResource(R.string.settings_back), onClick = onBack))
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.home_arrange)) }, rows = rows, focusId = focus, focusTurn = turn)
}
