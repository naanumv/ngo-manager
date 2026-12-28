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
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.ClassicRow

private const val AT_START = "start"
private const val BEFORE = "before"
private const val BOTH = "both"

/** Times to choose for quiet hours, every half hour ("00:00" to "23:30"). */
internal val HALF_HOURS: List<String> = (0 until 48).map { "%02d:%02d".format(java.util.Locale.ROOT, it / 2, it % 2 * 30) }

private fun partTitle(part: NotifyRules.Part): Pair<Int, Int> = when (part) {
    NotifyRules.Part.MONEY_WAITING -> R.string.notify_part_money_waiting to R.string.notify_part_money_waiting_about
    NotifyRules.Part.MONEY_ANSWERS -> R.string.notify_part_money_answers to R.string.notify_part_money_answers_about
    NotifyRules.Part.MEETINGS_TO_RECORD -> R.string.notify_part_meetings_to_record to R.string.notify_part_meetings_to_record_about
    NotifyRules.Part.MEMBER_CHANGES -> R.string.notify_part_member_changes to R.string.notify_part_member_changes_about
    NotifyRules.Part.CLASS_MINE -> R.string.notify_part_class_mine to R.string.notify_part_class_mine_about
    NotifyRules.Part.CLASS_EXCUSES -> R.string.notify_part_class_excuses to R.string.notify_part_class_excuses_about
    NotifyRules.Part.CLASS_ATTENDANCE -> R.string.notify_part_class_attendance to R.string.notify_part_class_attendance_about
    NotifyRules.Part.FEATURES -> R.string.notify_part_features to R.string.notify_part_features_about
    NotifyRules.Part.TASKS -> R.string.notify_part_tasks to R.string.notify_part_tasks_about
}

/** The tools notifications are grouped by (owner, 2026-12-03: "settings group-wise, smart and easy"), each with its parts. */
private val TOOLS: List<Pair<Int, List<NotifyRules.Part>>> = listOf(
    R.string.notify_group_finance to listOf(NotifyRules.Part.MONEY_WAITING, NotifyRules.Part.MONEY_ANSWERS),
    R.string.notify_group_meetings to listOf(NotifyRules.Part.MEETINGS_TO_RECORD),
    R.string.notify_group_members to listOf(NotifyRules.Part.MEMBER_CHANGES),
    R.string.notify_group_classes to listOf(NotifyRules.Part.CLASS_MINE, NotifyRules.Part.CLASS_EXCUSES, NotifyRules.Part.CLASS_ATTENDANCE),
    R.string.tasks_heading to listOf(NotifyRules.Part.TASKS),
    R.string.notify_group_platform to listOf(NotifyRules.Part.FEATURES))

/**
 * Settings, Notifications (owner, 2026-11-11): what always comes, then each tool with its parts to turn on or off
 * (Classes also with reminders of one's classes, set on this phone), and quiet hours. Saved on this phone at once.
 * Only what can reach this person ([roles]; owner, 2026-12-26: a choice for something that never comes only confuses);
 * every part when [roles] is not known (no organisation open).
 */
@Composable
internal fun NotificationChoicesPage(roles: NotifyRules.Roles?, onBack: () -> Unit) {
    val offered = roles?.let { NotifyRules.receivable(it) } ?: NotifyRules.Part.entries.toSet()
    val hasClass = roles == null || roles.studies || roles.teachesOrKeeps
    val context = LocalContext.current
    var choices by remember { mutableStateOf(NotifyChoices.load(context)) }
    fun change(c: NotifyRules.Choices) { choices = c; NotifyChoices.save(context, c) }
    var remind by remember { mutableStateOf(mv.mns.ngo.ClassReminders.choices(context)) }
    fun changeRemind(r: mv.mns.ngo.data.ReminderPlan.Choices) { remind = r; mv.mns.ngo.ClassReminders.saveChoices(context, r) }
    // Whether reminders come on the minute; read again when coming back from the phone's setting.
    var exact by remember { mutableStateOf(mv.mns.ngo.ClassReminders.exact(context)) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(2_000L); exact = mv.mns.ngo.ClassReminders.exact(context) }
    }
    BackHandler(onBack = onBack)
    val rows = buildList {
        // What always comes, as it can come to this person.
        add(ClassicRow.Heading("h-always", stringResource(R.string.notify_always_intro)))
        if (roles == null || roles.inGroups) add(ClassicRow.Line("always-meetings", stringResource(R.string.notify_always_meetings)))
        add(ClassicRow.Line("always-notices", stringResource(R.string.notify_always_notices)))
        if (hasClass) add(ClassicRow.Line("always-classes", stringResource(R.string.notify_always_classes)))
        if (offered.isEmpty()) add(ClassicRow.Line("nothing-else", stringResource(R.string.notify_nothing_else)))
        TOOLS.forEach { (tool, all) ->
            val parts = all.filter { it in offered }
            val reminders = hasClass && NotifyRules.Part.CLASS_MINE in all
            if (parts.isEmpty() && !reminders) return@forEach
            add(ClassicRow.Heading("h-$tool", stringResource(tool)))
            parts.forEach { part ->
                val (title, about) = partTitle(part)
                add(ClassicRow.Toggle("part-${part.name}", stringResource(title), stringResource(about), part !in choices.off) { on ->
                    change(choices.copy(off = if (on) choices.off - part else choices.off + part))
                })
            }
            // Reminders of one's own classes, from this phone's alarms (owner, 2026-12-03).
            if (reminders) {
                add(ClassicRow.Toggle("remind", stringResource(R.string.notify_remind_classes), stringResource(R.string.notify_remind_classes_about), remind.on) {
                    changeRemind(remind.copy(on = it))
                })
                if (remind.on) {
                    val whenNow = when { remind.atStart && remind.before > 0 -> BOTH; remind.before > 0 -> BEFORE; else -> AT_START }
                    add(ClassicRow.Choice("remind-when", stringResource(R.string.notify_remind_when), listOf(AT_START to stringResource(R.string.notify_remind_at_start),
                        BEFORE to stringResource(R.string.notify_remind_before_only), BOTH to stringResource(R.string.notify_remind_both)), whenNow) { w ->
                        changeRemind(remind.copy(atStart = w != BEFORE, before = if (w == AT_START) 0 else remind.before.takeIf { it > 0 } ?: 10))
                    })
                    if (remind.before > 0) add(ClassicRow.Choice("remind-before", stringResource(R.string.notify_remind_minutes),
                        mv.mns.ngo.data.ReminderPlan.BEFORE.map { it.toString() to context.resources.getQuantityString(R.plurals.notify_remind_minutes_option, it, it) },
                        remind.before.toString()) { changeRemind(remind.copy(before = it.toInt())) })
                    if (!exact) {
                        add(ClassicRow.Line("remind-exact", stringResource(R.string.notify_remind_exact_off)))
                        add(ClassicRow.Action("remind-exact-open", stringResource(R.string.notify_remind_exact_open)) { mv.mns.ngo.ClassReminders.openExactSetting(context) })
                    }
                }
            }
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
internal fun HomeArrangePage(tools: List<HomeTool>, onBack: () -> Unit, org: mv.mns.ngo.data.OrgHome = mv.mns.ngo.data.OrgHome()) {
    val context = LocalContext.current
    var focus by remember { mutableStateOf<String?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    val byId = tools.associateBy { it.id }
    // Until this person arranges Home, it is the organisation's: shown as Home shows it now, and kept as theirs at the first change.
    val arranged = HomeLayout.arrangedByPerson
    val ids = if (arranged) HomeLayout.arranged(tools.map { it.id }) else HomeLayout.defaultOrder(tools.map { it.id }, org)
    val onHome = { id: String -> if (arranged) id !in HomeLayout.hidden else HomeLayout.view(tools, org).shown.any { it.id == id } }
    val start = { HomeLayout.startArranging(context, tools, org) }
    val rows = buildList {
        add(ClassicRow.Line("about", stringResource(R.string.home_arrange_about)))
        ids.forEachIndexed { i, id ->
            val name = stringResource(byId.getValue(id).title)
            add(ClassicRow.Heading("h-$id", name))
            add(ClassicRow.Toggle("show-$id", stringResource(R.string.home_arrange_show, name), null, onHome(id)) {
                start()
                HomeLayout.setShown(context, id, it)
            })
            if (i > 0) add(ClassicRow.Action("up-$id", stringResource(R.string.home_arrange_up, name)) {
                start()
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

/**
 * Organisation settings, Home for everyone (owner, 2026-12-28): every tool the organisation has on, in the order Home
 * shows them, and how many it shows. Each person sees only the tools they may use, in this order; anyone can still
 * arrange their own. Each change is saved at once, as Arrange Home; moving keeps the focus on the tool moved.
 */
@Composable
internal fun OrgHomePage(tools: List<HomeTool>, home: mv.mns.ngo.data.OrgHome, onSave: (mv.mns.ngo.data.OrgHome) -> Unit,
                         notice: mv.mns.ngo.ui.Notice?, onBack: () -> Unit) {
    var focus by remember { mutableStateOf<String?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    val byId = tools.associateBy { it.id }
    val ids = HomeLayout.defaultOrder(tools.map { it.id }, home)
    val all = stringResource(R.string.org_home_all)
    val rows = buildList {
        add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.settings_back), onClick = onBack))
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        add(ClassicRow.Line("about", stringResource(R.string.org_home_about)))
        add(ClassicRow.Choice("shown", stringResource(R.string.org_home_shown),
            mv.mns.ngo.data.OrgHome.CHOICES.map { it.toString() to it.toString() } + (mv.mns.ngo.data.OrgHome.ALL.toString() to all),
            home.shown.toString()) { onSave(home.copy(order = ids, shown = it.toInt())) })
        add(ClassicRow.Heading("h-order", stringResource(R.string.org_home_order)))
        ids.forEachIndexed { i, id ->
            val name = stringResource(byId.getValue(id).title)
            // Where Home stops: those it shows say so first.
            val onHome = home.shown == mv.mns.ngo.data.OrgHome.ALL || i < home.shown
            val detail = stringResource(byId.getValue(id).detail).let { if (onHome) stringResource(R.string.org_home_on, it) else it }
            add(ClassicRow.Item("tool-$id", stringResource(R.string.org_home_place, i + 1, name), detail, null, toolIcon(id), toolAccent(id)))
            if (i > 0) add(ClassicRow.Action("up-$id", stringResource(R.string.home_arrange_up, name)) {
                onSave(home.copy(order = HomeLayout.movedUp(ids, id)))
                focus = if (i - 1 > 0) "up-$id" else "tool-$id"
                turn++
            })
        }
        add(ClassicRow.Action("back-end", stringResource(R.string.settings_back), ClassicRow.QUIET, onClick = onBack))
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.org_home_heading)) }, rows = rows, focusId = focus, focusTurn = turn)
}
