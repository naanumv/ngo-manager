package mv.mns.ngo.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.spoken
import kotlinx.coroutines.launch

/*
 * The four main places of an open organisation (redesign, approved 2026-12-20): Home, Tools, Inbox and Me, always one
 * tap away at the bottom of the screen (at the side on wide screens). Every organisation has all four; what is in them
 * follows the person's permissions and the organisation's features, as before. A tool opened from any of them fills
 * the screen, and Back returns to the place it was opened from.
 */

/** The four main places. */
enum class MainSection { HOME, TOOLS, INBOX, ME }

/**
 * [content] above the bar of the four places ([inboxCount]: what waits, shown on Inbox). From 600 dp wide (tablets,
 * phones held sideways) the bar is a rail at the side, so the page keeps its height.
 */
@Composable
fun MainFrame(section: MainSection, onSection: (MainSection) -> Unit, inboxCount: Int, content: @Composable () -> Unit) {
    val places = listOf(
        Triple(MainSection.HOME, R.string.nav_home, R.drawable.ic_nav_home),
        Triple(MainSection.TOOLS, R.string.nav_tools, R.drawable.ic_nav_tools),
        Triple(MainSection.INBOX, R.string.nav_inbox, R.drawable.ic_nav_inbox),
        Triple(MainSection.ME, R.string.nav_me, R.drawable.ic_nav_me))
    // "Inbox, 3 waiting": the count is said with the place's name; the badge itself is a picture only.
    val waitingWords = if (inboxCount > 0) pluralStringResource(R.plurals.nav_inbox_waiting, inboxCount, inboxCount) else null
    @Composable
    fun Picture(place: MainSection, icon: Int) {
        if (place == MainSection.INBOX && inboxCount > 0) {
            BadgedBox(badge = { Badge(Modifier.clearAndSetSemantics { }) { Text(if (inboxCount > 99) "99+" else "$inboxCount") } }) {
                Icon(painterResource(icon), contentDescription = null)
            }
        } else Icon(painterResource(icon), contentDescription = null)
    }
    @Composable
    fun Label(place: MainSection, name: Int) {
        val words = stringResource(name)
        Text(words, modifier = if (place == MainSection.INBOX && waitingWords != null)
            Modifier.androidxSemanticsLabel("$words, $waitingWords") else Modifier)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(Modifier.fillMaxHeight()) {
                    places.forEach { (place, name, icon) ->
                        NavigationRailItem(selected = section == place, onClick = { onSection(place) },
                            icon = { Picture(place, icon) }, label = { Label(place, name) })
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))) { content() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                // While typing, the keyboard covers the bottom bar: it is left out so its room is not lost above the
                // keyboard (reviewer, 2026-12-21: empty space there, and the search's results squeezed).
                val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
                Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))) { content() }
                if (!typing) NavigationBar {
                    places.forEach { (place, name, icon) ->
                        NavigationBarItem(selected = section == place, onClick = { onSection(place) },
                            icon = { Picture(place, icon) }, label = { Label(place, name) })
                    }
                }
            }
        }
    }
}

/** The label a screen reader says instead of the words shown ("Inbox, 3 waiting"). */
private fun Modifier.androidxSemanticsLabel(words: String): Modifier =
    this.clearAndSetSemantics { contentDescription = words }

/** A tool's picture (decoration only: its name says what it is), 0 for none. */
internal fun toolIcon(id: String): Int = when (id) {
    "notices" -> R.drawable.ic_tool_notices
    "notes" -> R.drawable.ic_tool_notes
    "groups" -> R.drawable.ic_tool_groups
    "activities" -> R.drawable.ic_tool_activities
    "members" -> R.drawable.ic_tool_members
    "people" -> R.drawable.ic_tool_people
    "classes" -> R.drawable.ic_tool_classes
    "finance" -> R.drawable.ic_tool_finance
    "fees" -> R.drawable.ic_tool_fees
    "inventory" -> R.drawable.ic_tool_inventory
    "quizzes" -> R.drawable.ic_tool_quizzes
    "messages" -> R.drawable.ic_tool_messages
    "tasks" -> R.drawable.ic_tool_tasks
    "reports" -> R.drawable.ic_tool_reports
    "policies" -> R.drawable.ic_tool_policies
    "access" -> R.drawable.ic_tool_access
    "history" -> R.drawable.ic_tool_history
    else -> R.drawable.ic_nav_tools
}

/** Each tool's own colour, the same wherever it shows (a picture's colour only; dark and high contrast adjust it). */
internal fun toolAccent(id: String): Int = when (id) {
    "notices" -> 0xFFA0154A
    "notes" -> 0xFF7A5A00
    "groups" -> 0xFF9A4A00
    "activities", "classes" -> 0xFF006A60
    "members", "people" -> 0xFF2F4AA8
    "finance", "fees" -> 0xFF1B6B35
    "inventory" -> 0xFF8A5A00
    "quizzes" -> 0xFF7B3FA0
    "messages" -> 0xFF0B61A4
    "tasks" -> 0xFF2C5378
    "reports", "policies" -> 0xFF5B3B9A
    "access" -> 0xFF8C3A2E
    "history" -> 0xFF3D5A6B
    else -> 0xFF454856
}.toInt()

/** The colours of settings' pictures, each its own, as the approved designs have them (reviewer, 2026-12-21). */
internal object SettingColour {
    const val PERSON = 0xFF2F4AA8.toInt()
    const val CERTIFICATES = 0xFF8A5A00.toInt()
    const val APPEARANCE = 0xFF7B3FA0.toInt()
    const val ACCESSIBILITY = 0xFF0B61A4.toInt()
    const val NOTIFICATIONS = 0xFFA0154A.toInt()
    const val HOME = 0xFF006A60.toInt()
    const val LANGUAGE = 0xFF1B6B35.toInt()
    const val ORGANISATION = 0xFF9A4A00.toInt()
    const val UPDATES = 0xFF2C5378.toInt()
    const val SIGNATURES = 0xFF5B3B9A.toInt()
}

/** Tools, grouped by what they are for (redesign, 2026-12-20): people, work, information, and running the organisation. */
private fun toolGroup(id: String): Int = when (id) {
    "people", "members", "groups", "classes", "quizzes" -> R.string.tools_group_people
    "activities", "tasks", "finance", "fees", "inventory" -> R.string.tools_group_work
    "notices", "notes", "policies", "reports", "messages" -> R.string.tools_group_information
    else -> R.string.tools_group_running
}

/**
 * Tools: every tool this person may use, Home's and those taken off Home, grouped by purpose, each with its picture and
 * what it holds; with the organisation's own profile among the information.
 */
@Composable
fun ToolsPage(tools: List<HomeTool>, orgName: String, onOrgProfile: (() -> Unit)?, focusTool: String? = null) {
    val open = stringResource(R.string.org_open)
    val groups = listOf(R.string.tools_group_people, R.string.tools_group_work, R.string.tools_group_information, R.string.tools_group_running)
    val rows = buildList {
        groups.forEach { group ->
            val inGroup = tools.filter { toolGroup(it.id) == group }
            val profileHere = group == R.string.tools_group_information && onOrgProfile != null
            if (inGroup.isEmpty() && !profileHere) return@forEach
            add(ClassicRow.Heading("h-$group", stringResource(group)))
            inGroup.forEach { t -> add(ClassicRow.Item(t.id, stringResource(t.title), stringResource(t.detail), open, toolIcon(t.id), toolAccent(t.id), t.onOpen)) }
            if (profileHere) add(ClassicRow.Item("org-profile", stringResource(R.string.org_profile_row, orgName),
                stringResource(R.string.org_profile_detail), open, R.drawable.ic_set_organisation, onClick = onOrgProfile, accent = SettingColour.ORGANISATION))
        }
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.nav_tools)) }, rows = rows, focusId = focusTool)
}

/**
 * Inbox: everything waiting for this person, the new notices, and the meetings now, coming up and held lately. Says so
 * when nothing waits; [waiting] null while it is still being worked out.
 */
@Composable
fun InboxPage(waiting: List<HomeWaiting>?, notices: List<HomeLink>, liveNow: List<HomeLink>, comingUp: List<HomeLink>,
              latest: List<HomeLink>, focusId: String? = null) {
    val open = stringResource(R.string.org_open)
    fun links(list: List<HomeLink>) = list.map { ClassicRow.Item(it.id, it.title, it.detail, open, onClick = it.onOpen) }
    val rows = buildList {
        when {
            waiting == null -> add(ClassicRow.Line("inbox-working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            waiting.isEmpty() && notices.isEmpty() -> add(ClassicRow.Line("inbox-empty", stringResource(R.string.inbox_empty), tone = ClassicRow.EMPTY))
        }
        if (!waiting.isNullOrEmpty()) {
            add(ClassicRow.Heading("h-waiting", stringResource(R.string.inbox_heading)))
            waiting.forEach { add(ClassicRow.Item(it.id, it.title, it.detail, open, onClick = it.onOpen)) }
        }
        if (notices.isNotEmpty()) { add(ClassicRow.Heading("h-notices", stringResource(R.string.home_notices))); addAll(links(notices)) }
        if (liveNow.isNotEmpty()) { add(ClassicRow.Heading("h-live", stringResource(R.string.live_now))); addAll(links(liveNow)) }
        if (comingUp.isNotEmpty()) { add(ClassicRow.Heading("h-coming", stringResource(R.string.home_coming_up))); addAll(links(comingUp)) }
        if (latest.isNotEmpty()) { add(ClassicRow.Heading("h-latest", stringResource(R.string.home_latest))); addAll(links(latest)) }
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.nav_inbox)) }, rows = rows, focusId = focusId)
}

/** What Me opens; each is null when it is not offered to this person. */
class MeActions(
    val onMyDetails: (() -> Unit)? = null,
    val onMyAttendance: (() -> Unit)? = null,
    val onCertificates: (() -> Unit)? = null,
    val onSkills: (() -> Unit)? = null,
    /** A part of Settings (SETTINGS_*). */
    val onSettings: (String) -> Unit = {},
    val arrangeHome: Boolean = true,
    /** The organisation's settings, for those who may change any of them ([OrgSettingsPage]). */
    val onOrgSettings: (() -> Unit)? = null,
    val onSwitch: (() -> Unit)? = null,
    val onPasswordLink: (suspend () -> mv.mns.ngo.auth.AuthResult)? = null,
    val onSignOut: () -> Unit = {}
)

/**
 * Me (redesign, 2026-12-20, settings grouped as Telegram's, as the owner asked): the person's own things, their settings
 * one group each (Appearance apart from Accessibility), their account, the organisation's settings for those who run it,
 * a Danger zone apart from everything else, and About and support. Replaces the Menu of an open organisation.
 */
@Composable
fun MePage(person: SignedInPerson, membership: Membership, actions: MeActions, focusId: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var passwordNotice by remember { mutableStateOf<mv.mns.ngo.ui.Notice?>(null) }
    var accessShown by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val open = stringResource(R.string.org_open)
    fun item(id: String, title: String, detail: String?, icon: Int, accent: Int, onClick: () -> Unit) = ClassicRow.Item(id, title, detail, open, icon, accent, onClick)
    val name = person.name?.takeIf { it.isNotBlank() } ?: person.email
    val rows = buildList {
        add(ClassicRow.Heading("h-mine", stringResource(R.string.me_yours)))
        actions.onMyDetails?.let { add(item("me-details", stringResource(R.string.my_details_heading), stringResource(R.string.me_details_detail), R.drawable.ic_nav_me, SettingColour.PERSON, it)) }
        actions.onMyAttendance?.let { add(item("me-attendance", stringResource(R.string.attendance_mine_heading), null, R.drawable.ic_tool_activities, toolAccent("activities"), it)) }
        actions.onCertificates?.let { add(item("me-certificates", stringResource(R.string.certificates_heading), null, R.drawable.ic_set_certificate, SettingColour.CERTIFICATES, it)) }
        actions.onSkills?.let { add(item("me-skills", stringResource(R.string.skills_find), null, R.drawable.ic_tool_people, toolAccent("people"), it)) }
        // What this person may do here, so nobody has to ask: short (how many), and every permission on asking
        // (reviewer, 2026-12-21: "a compact summary of effective permissions in Me as well").
        val names = membership.permissions.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
        val yourAccess = stringResource(R.string.menu_your_access, membership.name ?: stringResource(R.string.org_unnamed))
        when {
            membership.owner -> add(ClassicRow.Line("me-access", "$yourAccess: " + stringResource(R.string.menu_access_owner)))
            names.isEmpty() -> add(ClassicRow.Line("me-access", "$yourAccess: " + stringResource(R.string.menu_access_none)))
            else -> {
                add(ClassicRow.Item("me-access", yourAccess, pluralStringResource(R.plurals.access_effective_total, names.size, names.size),
                    stringResource(if (accessShown) R.string.me_access_hide else R.string.me_access_show), R.drawable.ic_tool_access,
                    toolAccent("access")) { accessShown = !accessShown })
                // By area, one labelled line each ("Members: ..."), not one long block (reviewer, 2026-12-21).
                if (accessShown) membership.permissions.mapNotNull { Permission.byId(it) }.groupBy { it.area }.toSortedMap(compareBy { it.ordinal })
                    .forEach { (area, inArea) ->
                        add(ClassicRow.Line("me-access-${area.name}", inArea.map { stringResource(it.title) }.joinToString(", "), label = stringResource(area.title)))
                    }
            }
        }

        add(ClassicRow.Heading("h-settings", stringResource(R.string.settings_heading)))
        add(item("me-appearance", stringResource(R.string.settings_appearance), stringResource(R.string.settings_appearance_detail), R.drawable.ic_set_appearance, SettingColour.APPEARANCE) { actions.onSettings(SETTINGS_APPEARANCE) })
        add(item("me-accessibility", stringResource(R.string.settings_accessibility), stringResource(R.string.settings_accessibility_detail), R.drawable.ic_set_accessibility, SettingColour.ACCESSIBILITY) { actions.onSettings(SETTINGS_ACCESSIBILITY) })
        add(item("me-notifications", stringResource(R.string.settings_notifications), stringResource(R.string.settings_notifications_detail), R.drawable.ic_tool_notices, SettingColour.NOTIFICATIONS) { actions.onSettings(SETTINGS_NOTIFICATIONS) })
        if (actions.arrangeHome) add(item("me-home", stringResource(R.string.settings_home_navigation), stringResource(R.string.settings_home_navigation_detail), R.drawable.ic_nav_home, SettingColour.HOME) { actions.onSettings(SETTINGS_HOME) })
        add(item("me-language", stringResource(R.string.language_heading), mv.mns.ngo.Languages.supported.firstOrNull { it.tag == mv.mns.ngo.Languages.current() }?.nativeName, R.drawable.ic_set_language, SettingColour.LANGUAGE) { actions.onSettings(SETTINGS_LANGUAGE) })

        add(ClassicRow.Heading("h-account", stringResource(R.string.me_account)))
        add(ClassicRow.Line("me-ways", stringResource(when {
            person.withGoogle && person.withPassword -> R.string.account_ways_both
            person.withGoogle -> R.string.account_ways_google
            else -> R.string.account_ways_password
        })))
        if (sending) add(ClassicRow.Line("me-password-status", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
        else passwordNotice?.let { add(ClassicRow.Line("me-password-status", it.spoken(), error = it.isError, live = true)) }
        actions.onPasswordLink?.let { link ->
            add(ClassicRow.Action("me-password", stringResource(if (person.withPassword) R.string.account_change_password else R.string.account_set_password),
                enabled = !sending) {
                sending = true; passwordNotice = null
                scope.launch {
                    passwordNotice = when (val result = link()) {
                        is mv.mns.ngo.auth.AuthResult.Problem -> mv.mns.ngo.ui.Notice(result.message, args = result.args)
                        else -> mv.mns.ngo.ui.Notice(R.string.password_link_sent, isError = false, args = listOf(person.email))
                    }
                    sending = false
                }
            })
        }
        add(ClassicRow.Action("me-sign-out", stringResource(R.string.sign_out), onClick = actions.onSignOut))

        // The organisation's settings and switching organisation together (approved design 14).
        if (actions.onOrgSettings != null || actions.onSwitch != null) {
            add(ClassicRow.Heading("h-org", stringResource(R.string.org_settings_organisation)))
            actions.onOrgSettings?.let { add(item(ME_ORG_SETTINGS, stringResource(R.string.me_org_settings), stringResource(R.string.org_settings_detail), R.drawable.ic_set_organisation, SettingColour.ORGANISATION, it)) }
            actions.onSwitch?.let { add(ClassicRow.Action("switch", stringResource(R.string.org_switch), onClick = it)) }
        }

        add(ClassicRow.Heading("h-about", stringResource(R.string.me_about)))
        add(item("me-updates", stringResource(R.string.update_heading), stringResource(R.string.update_open, mv.mns.ngo.AppUpdates.installedName(context)),
            R.drawable.ic_set_updates, SettingColour.UPDATES) { actions.onSettings(SETTINGS_UPDATES) })
    }
    // Finding a word here searches this person's settings: only what they may change is listed (redesign stage 2).
    ClassicPage(top = { PageHeading(name) }, rows = rows, focusId = focusId, findable = true, filter = true)
}

/** Me's row opening the organisation's settings; focus returns to it. */
const val ME_ORG_SETTINGS = "me-org-settings"

/** What the organisation's settings page offers this person; each null when they may not. */
class OrgSettingsActions(
    val onProfile: (() -> Unit)? = null,
    val onFeatures: (() -> Unit)? = null,
    val onLook: (() -> Unit)? = null,
    val onAccess: (() -> Unit)? = null,
    val onSignatures: (() -> Unit)? = null,
    val onHistory: (() -> Unit)? = null,
    val onClearTests: (() -> Unit)? = null,
    val onDeleteRecords: (() -> Unit)? = null
) {
    /** Whether there is anything for this person here; without it, Me does not offer the page. */
    val any get() = listOf(onProfile, onFeatures, onLook, onAccess, onSignatures, onHistory, onClearTests, onDeleteRecords).any { it != null }
}

/** Row ids of [OrgSettingsPage], so focus returns to the row a page was opened from. */
object OrgSettingsRow {
    const val PROFILE = "org-profile"
    const val FEATURES = "os-features"
    const val LOOK = "os-look"
    const val ACCESS = "access"
    const val SIGNATURES = "os-signatures"
    const val HISTORY = "history"
    const val CLEAR_TESTS = "os-clear-tests"
    const val DELETE_RECORDS = "os-delete-records"
}

/**
 * The organisation's settings (redesign stage 2, approved design 15), only what this person may change, grouped:
 * Organisation, People and access, Records and history, and the Danger zone apart from everything else. Each opens the
 * same page as before; People with access and Activity history also stay in Tools.
 */
@Composable
fun OrgSettingsPage(orgName: String, actions: OrgSettingsActions, onBack: () -> Unit, focusId: String? = null) {
    val open = stringResource(R.string.org_open)
    fun item(id: String, title: String, detail: String?, icon: Int, accent: Int, onClick: () -> Unit) = ClassicRow.Item(id, title, detail, open, icon, accent, onClick)
    val rows = buildList {
        add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.back_to_me), onClick = onBack))
        if (actions.onProfile != null || actions.onFeatures != null || actions.onLook != null) {
            add(ClassicRow.Heading("h-os-org", stringResource(R.string.org_settings_organisation)))
            actions.onProfile?.let { add(item(OrgSettingsRow.PROFILE, stringResource(R.string.org_profile_row, orgName), stringResource(R.string.org_profile_detail), R.drawable.ic_set_organisation, SettingColour.ORGANISATION, it)) }
            actions.onFeatures?.let { add(item(OrgSettingsRow.FEATURES, stringResource(R.string.features_heading), stringResource(R.string.org_settings_features_detail), R.drawable.ic_nav_tools, SettingColour.HOME, it)) }
            actions.onLook?.let { add(item(OrgSettingsRow.LOOK, stringResource(R.string.design_look_heading), stringResource(R.string.org_settings_look_detail), R.drawable.ic_set_appearance, SettingColour.APPEARANCE, it)) }
        }
        if (actions.onAccess != null || actions.onSignatures != null) {
            add(ClassicRow.Heading("h-os-people", stringResource(R.string.org_settings_people)))
            actions.onAccess?.let { add(item(OrgSettingsRow.ACCESS, stringResource(R.string.access_heading), stringResource(R.string.access_entry_detail), R.drawable.ic_tool_access, toolAccent("access"), it)) }
            actions.onSignatures?.let { add(item(OrgSettingsRow.SIGNATURES, stringResource(R.string.signatures_heading), stringResource(R.string.org_settings_signatures_detail), R.drawable.ic_set_signature, SettingColour.SIGNATURES, it)) }
        }
        actions.onHistory?.let {
            add(ClassicRow.Heading("h-os-records", stringResource(R.string.org_settings_records)))
            add(item(OrgSettingsRow.HISTORY, stringResource(R.string.history_heading), stringResource(R.string.history_entry_detail), R.drawable.ic_tool_history, toolAccent("history"), it))
        }
        if (actions.onClearTests != null || actions.onDeleteRecords != null) {
            add(ClassicRow.Heading("h-danger", stringResource(R.string.me_danger)))
            add(ClassicRow.Line("os-danger-about", stringResource(R.string.me_danger_about)))
            actions.onClearTests?.let { add(ClassicRow.Action(OrgSettingsRow.CLEAR_TESTS, stringResource(R.string.tests_heading), ClassicRow.DANGER, onClick = it)) }
            actions.onDeleteRecords?.let { add(ClassicRow.Action(OrgSettingsRow.DELETE_RECORDS, stringResource(R.string.delete_records_heading), ClassicRow.DANGER, onClick = it)) }
        }
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.me_org_settings)) }, rows = rows, focusId = focusId, findable = true, filter = true)
}
