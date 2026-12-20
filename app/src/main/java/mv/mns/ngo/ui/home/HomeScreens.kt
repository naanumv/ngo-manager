package mv.mns.ngo.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.Languages
import mv.mns.ngo.R
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.auth.AuthResult
import kotlinx.coroutines.launch
import mv.mns.ngo.data.Feature
import mv.mns.ngo.ui.LanguageChoice
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.Display
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.MyOrganisations
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.readAsOne

/**
 * The organisations that have registered this person's email. Openable ones are buttons; the
 * others explain in one sentence why they cannot be opened. [returnTo] is the organisation the
 * person just came back from, so focus goes back to it rather than to the top.
 */
@Composable
fun MyOrganisationsScreen(
    person: SignedInPerson,
    state: MyOrganisations,
    returnTo: String?,
    onOpen: (String) -> Unit,
    onPlatform: () -> Unit,
    onCheckAgain: () -> Unit,
    onMenu: () -> Unit,
    focusMenu: Boolean = false
) {
    // The heading and the menu stay at the top while the page scrolls, like the menu in Gmail or Telegram
    // (owner, 2026-11-12: "the menu button to be visible on the top ... not in the scrollable part").
    Page(top = {
        PageHeading(stringResource(R.string.orgs_heading))
        MenuButton(onMenu, focusMenu)
    }) {
        SignedInAs(person)
        if (state is MyOrganisations.Found && state.platformAdmin) {
            PlatformEntry(focusHere = returnTo == PLATFORM, onPlatform)
        }
        when (state) {
            MyOrganisations.Loading -> StatusText(stringResource(R.string.orgs_looking), isError = false)
            is MyOrganisations.Problem -> Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatusText(stringResource(state.message), isError = true)
                    CheckAgain(onCheckAgain)
                }
            }
            // An empty list is only seen by a platform admin: others are signed out (MyOrganisations.notRegistered).
            is MyOrganisations.Found -> if (state.list.isNotEmpty()) OrganisationList(state.list, returnTo, onOpen)
        }
    }
}

/** Used as [MyOrganisationsScreen]'s returnTo after leaving the Platform area. */
const val PLATFORM = "platform"

/** Only for platform admins: the way into the Platform area, above their own organisations. */
@Composable
private fun PlatformEntry(focusHere: Boolean, onClick: () -> Unit) {
    val focus = remember { FocusRequester() }
    Section {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .focusRequester(focus)
                .clickable(onClickLabel = stringResource(R.string.org_open), role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(stringResource(R.string.platform_heading), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.platform_entry_detail),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    LaunchedEffect(focusHere) { if (focusHere) runCatching { focus.requestFocus() } }
}

@Composable
private fun OrganisationList(list: List<Membership>, returnTo: String?, onOpen: (String) -> Unit) {
    val returnFocus = remember { FocusRequester() }
    Section {
        list.forEachIndexed { index, membership -> key(membership.orgId) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val name = membership.name ?: stringResource(R.string.org_unnamed)
            val detail = when (membership.status) {
                Membership.Status.Open -> stringResource(R.string.org_role, roleText(membership.owner))
                Membership.Status.AccessOff -> stringResource(R.string.org_access_off)
                Membership.Status.Paused -> stringResource(R.string.org_paused)
            }
            val openLabel = stringResource(R.string.org_open)
            // One item for TalkBack: "BVISM, Your role: Owner, double tap to open".
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (membership.orgId == returnTo) Modifier.focusRequester(returnFocus) else Modifier)
                    .then(
                        if (membership.status == Membership.Status.Open) {
                            Modifier.clickable(onClickLabel = openLabel, role = Role.Button) { onOpen(membership.orgId) }
                        } else {
                            Modifier.readAsOne(name, detail)
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
    }
    LaunchedEffect(returnTo) {
        if (returnTo != null && list.any { it.orgId == returnTo }) runCatching { returnFocus.requestFocus() }
    }
}

/**
 * Inside one organisation. Members, meetings, finance and the rest are added here step by step.
 * [onSwitch] is null when the person belongs to only one organisation.
 */
@Composable
fun OrganisationHomeScreen(
    person: SignedInPerson,
    membership: Membership,
    onSwitch: (() -> Unit)?,
    onMenu: () -> Unit,
    focusMenu: Boolean = false,
    tools: List<HomeTool> = emptyList(),
    focusTool: String? = null,
    /**
     * "Waiting for you": what needs this person now; the section is left out when nothing waits.
     * Null while it is being worked out.
     */
    waiting: List<HomeWaiting>? = emptyList(),
    /** This person's position and groups by name, said under their role. */
    myPosition: String? = null,
    myGroups: List<String> = emptyList(),
    /** Meetings coming up in this person's groups: group, "2 Nov 2026, 20:00, Monthly meeting". */
    comingUp: List<HomeLink> = emptyList(),
    /** Meetings being held now, under their own heading (owner, 2026-10-31: not "Coming up"). */
    liveNow: List<HomeLink> = emptyList(),
    /** The latest meetings held: of this person's groups, and those shared with everyone. */
    latest: List<HomeLink> = emptyList(),
    /** New notices on the notice board, not read yet. */
    notices: List<HomeLink> = emptyList(),
    /** Meetings later today, not started: (group, time), for the "Today" summary. */
    meetsToday: List<Pair<String, String>> = emptyList(),
    /** Opens My profile, for one whose record is linked to them: their name at the top opens it, as in most apps. */
    onProfile: (() -> Unit)? = null,
    /** Opens the organisation's profile (owner, 2026-12-20): its mission, members and achievements. */
    onOrgProfile: (() -> Unit)? = null,
    /** One's classes on now and excuses waiting, at the top (Classes works them out; none when nothing is on). */
    classesNow: @Composable () -> List<ClassicRow> = { emptyList() }
) {
    // Back from something opened here that is now done (the item has gone): focus goes to the
    // Menu just above, instead of being lost.
    val itemGone = HomeWaiting.wasDone(focusTool, waiting) ||
        // A new notice read is no longer new, so it has left Home too.
        (focusTool?.startsWith("notice_") == true && notices.none { it.id == focusTool })
    val open = stringResource(R.string.org_open)
    fun links(list: List<HomeLink>) = list.map { ClassicRow.Item(it.id, it.title, it.detail, open, onClick = it.onOpen) }
    // Android's own list, as every long screen (owner, 2026-12-05: scrolling back with TalkBack landed on a button):
    // Home has grown long (classes on now, waiting, notices, meetings, a dozen tools).
    val today = todaySummary(liveNow.map { it.title }, meetsToday, waiting, notices.size)
    val rows = buildList {
        addAll(classesNow())
        // What needs this person now, in one paragraph read in one go (owner, 2026-12-18: no hunting through screens);
        // the details follow under their own headings.
        if (today != null) {
            add(ClassicRow.Heading("h-today", stringResource(R.string.today_heading)))
            add(ClassicRow.Line("today", today))
        }
        val signedIn = stringResource(R.string.signed_in_as, person.name?.takeIf { it.isNotBlank() } ?: person.email)
        if (onProfile != null) add(ClassicRow.Item("signed-in", signedIn, stringResource(R.string.my_details_heading), stringResource(R.string.org_open), onClick = onProfile))
        else add(ClassicRow.Line("signed-in", signedIn))
        if (onOrgProfile != null) add(ClassicRow.Item("org-profile", stringResource(R.string.org_profile_row, membership.name ?: stringResource(R.string.org_unnamed)),
            stringResource(R.string.org_profile_detail), open, onClick = onOrgProfile))
        addAll(notificationsOfferRows())
        // A newer version waiting (AppUpdates): said on Home, with Update now, until it is installed.
        addAll(appUpdateRows(full = false))
        if (!waiting.isNullOrEmpty()) {
            add(ClassicRow.Heading("h-waiting", stringResource(R.string.inbox_heading)))
            waiting.forEach { add(ClassicRow.Item(it.id, it.title, it.detail, open, onClick = it.onOpen)) }
        }
        if (notices.isNotEmpty()) { add(ClassicRow.Heading("h-notices", stringResource(R.string.home_notices))); addAll(links(notices)) }
        if (liveNow.isNotEmpty()) { add(ClassicRow.Heading("h-live", stringResource(R.string.live_now))); addAll(links(liveNow)) }
        if (comingUp.isNotEmpty()) { add(ClassicRow.Heading("h-coming", stringResource(R.string.home_coming_up))); addAll(links(comingUp)) }
        if (latest.isNotEmpty()) { add(ClassicRow.Heading("h-latest", stringResource(R.string.home_latest))); addAll(links(latest)) }
        add(ClassicRow.Line("role", stringResource(R.string.org_role, roleText(membership.owner))))
        if (myPosition != null) add(ClassicRow.Line("position", stringResource(R.string.org_my_position, myPosition)))
        if (myGroups.isNotEmpty()) add(ClassicRow.Line("my-groups", stringResource(R.string.org_my_groups, myGroups.joinToString(", "))))
        if (tools.isNotEmpty()) {
            add(ClassicRow.Heading("h-tools", stringResource(R.string.admin_heading)))
            tools.forEach { t -> add(ClassicRow.Item(t.id, stringResource(t.title), stringResource(t.detail), open, toolIcon(t.id), t.onOpen)) }
        }
        if (onSwitch != null) add(ClassicRow.Action("switch", stringResource(R.string.org_switch), onClick = onSwitch))
    }
    // The heading and the menu stay at the top while the page scrolls (owner, 2026-11-12), reachable at once from
    // anywhere on Home; the rest scrolls under them.
    ClassicPage(top = {
        PageHeading(membership.name ?: stringResource(R.string.org_unnamed))
        MenuButton(onMenu, focusMenu || itemGone)
    }, rows = rows, focusId = focusTool?.takeIf { !itemGone && !focusMenu })
}

/**
 * Home's "Today": "The Executive committee is meeting now. The Education committee meets at 20:00. 2 money entries to
 * approve. 3 new notices." Null while what waits is still being worked out, and when nothing does: the section is left
 * out then (owner, 2026-12-20: "Nothing needs you now" only filled the screen).
 */
@Composable
private fun todaySummary(meetingNow: List<String>, meetsToday: List<Pair<String, String>>, waiting: List<HomeWaiting>?, newNotices: Int): String? {
    if (waiting == null) return null
    val parts = meetingNow.map { stringResource(R.string.today_live, it) } +
        meetsToday.map { (group, time) -> if (time.isBlank()) stringResource(R.string.today_meets, group) else stringResource(R.string.today_meets_at, group, time) } +
        waiting.map { it.title.trimEnd('.') + "." } +
        listOfNotNull(newNotices.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.today_notices, it, it) })
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
}

/**
 * Asks once, on Home, whether this phone may show notifications (Android 13 and newer): asked
 * when it is useful and explained first, never as a surprise when the app opens. "Not now" is
 * remembered on the phone; Settings -> Notifications opens the phone's settings later.
 */
@Composable
private fun notificationsOfferRows(): List<ClassicRow> {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("notifications", android.content.Context.MODE_PRIVATE) }
    var hidden by remember { mutableStateOf(mv.mns.ngo.Notifications.allowed(context) || prefs.getBoolean("offer_done", false)) }
    var denied by remember { mutableStateOf(false) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        prefs.edit().putBoolean("offer_done", true).apply()
        hidden = true
        denied = !granted
    }
    return buildList {
        if (denied) add(ClassicRow.Line("notify-denied", stringResource(R.string.notify_offer_denied), live = true))
        if (!hidden && android.os.Build.VERSION.SDK_INT >= 33) {
            add(ClassicRow.Heading("h-notify", stringResource(R.string.notify_offer_heading)))
            add(ClassicRow.Line("notify-text", stringResource(R.string.notify_offer_text)))
            add(ClassicRow.Action("notify-on", stringResource(R.string.notify_offer_turn_on), ClassicRow.FILLED) {
                ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            })
            add(ClassicRow.Action("notify-later", stringResource(R.string.notify_offer_not_now)) {
                prefs.edit().putBoolean("offer_done", true).apply(); hidden = true
            })
        }
    }
}

/**
 * A tool on the organisation's Home, shown only to people allowed to use it. [id] lets focus
 * return to it after leaving the tool.
 */
class HomeTool(val id: String, val title: Int, val detail: Int, val onOpen: () -> Unit)

/** One thing waiting for the person on Home, already in words, and where it leads. */
class HomeWaiting(val id: String, val title: String, val detail: String, val onOpen: () -> Unit) {
    companion object {
        /** Ids of waiting items start with this, so they never clash with tool ids. */
        const val PREFIX = "waiting_"

        /** True when the person came back from a waiting item that has now gone (all done). */
        fun wasDone(backFrom: String?, waiting: List<HomeWaiting>?): Boolean =
            waiting != null && backFrom?.startsWith(PREFIX) == true && waiting.none { it.id == backFrom }
    }
}

/** Something on Home that opens where it is (a meeting coming up, one held lately). */
class HomeLink(val id: String, val title: String, val detail: String, val onOpen: () -> Unit)

/**
 * A tool's picture on Home (2026-11-17 review: text-only cards looked plain), 0 for none. Decoration only: the tool's
 * name says what it is, so screen readers skip the picture.
 */
private fun toolIcon(id: String): Int = when (id) {
    "notices" -> R.drawable.ic_tool_notices
    "notes" -> R.drawable.ic_tool_notes
    "groups" -> R.drawable.ic_tool_groups
    "activities" -> R.drawable.ic_tool_activities
    "members" -> R.drawable.ic_tool_members
    "people" -> R.drawable.ic_tool_people
    "classes" -> R.drawable.ic_tool_classes
    "finance" -> R.drawable.ic_tool_finance
    "reports" -> R.drawable.ic_tool_reports
    "policies" -> R.drawable.ic_tool_policies
    "access" -> R.drawable.ic_tool_access
    "history" -> R.drawable.ic_tool_history
    else -> 0
}

@Composable
private fun roleText(owner: Boolean) = stringResource(if (owner) R.string.role_owner else R.string.role_member)

@Composable
private fun SignedInAs(person: SignedInPerson) {
    Text(
        stringResource(R.string.signed_in_as, person.name?.takeIf { it.isNotBlank() } ?: person.email),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun CheckAgain(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.check_again))
    }
}

@Composable
private fun MenuButton(onClick: () -> Unit, focusHere: Boolean) {
    val focus = remember { FocusRequester() }
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(focus)) {
        Text(stringResource(R.string.menu_button))
    }
    // Back from the menu: focus returns to this button, not the top of the page.
    LaunchedEffect(focusHere) { if (focusHere) runCatching { focus.requestFocus() } }
}

/**
 * The menu: the person's own settings (language) and signing out, in one place instead of at the
 * bottom of every screen. Later settings go here too.
 */
@Composable
fun MenuScreen(
    person: SignedInPerson,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    membership: Membership? = null,
    /** Opens the person's own member record, when one is linked to their email. */
    onMyDetails: (() -> Unit)? = null,
    /** This person's attendance at their groups' meetings (owner, 2026-11-11), while the organisation has Meetings. */
    onMyAttendance: (() -> Unit)? = null,
    /** Finding people by skill, where the organisation lets every member search (those who see members use Members). */
    onSkills: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    /** The organisation's features and asking for more, for people who manage the organisation. */
    onFeatures: (() -> Unit)? = null,
    /** The organisation's look (logo, colours, letterhead) for its documents, for those who run it (owner, 2026-12-18). */
    onLook: (() -> Unit)? = null,
    /** One's own certificates, and checking a certificate by its number. */
    onCertificates: (() -> Unit)? = null,
    /** Approving signatures, for those who manage access or run the organisation (owner, 2026-12-20). */
    onSignatures: (() -> Unit)? = null,
    /** Clearing what was entered while trying the app: for the owner, until real use has started. */
    onClearTests: (() -> Unit)? = null,
    /** After real use: the owner's "Delete records" (optional, see DeleteRecordsScreen). */
    onDeleteRecords: (() -> Unit)? = null,
    /** Emails a link to set a password (Google only) or change it (owner, 2026-11-10); null: not offered. */
    onPasswordLink: (suspend () -> AuthResult)? = null,
    /**
     * The tools this person took off Home (Settings, Arrange Home): always reachable here, as a phone's apps stay in its
     * app list when taken off its home screen (owner, 2026-12-18: "if it is removed, where do I see it?").
     */
    notOnHome: List<HomeTool> = emptyList()
) {
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var passwordNotice by remember { mutableStateOf<Notice?>(null) }
    Page {
        PageHeading(stringResource(R.string.menu_heading))
        SignedInAs(person)
        // What this person may do in the open organisation, so nobody has to ask.
        if (membership != null) {
            SectionTitle(stringResource(R.string.menu_your_access, membership.name ?: stringResource(R.string.org_unnamed)))
            val names = membership.permissions.mapNotNull { Permission.byId(it) }.map { stringResource(it.title) }
            Text(
                when {
                    membership.owner -> stringResource(R.string.menu_access_owner)
                    names.isEmpty() -> stringResource(R.string.menu_access_none)
                    else -> stringResource(R.string.access_can, names.joinToString(", "))
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        if (notOnHome.isNotEmpty()) {
            SectionTitle(stringResource(R.string.menu_not_on_home))
            notOnHome.forEach { t ->
                OutlinedButton(onClick = t.onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(t.title))
                }
            }
            SectionTitle(stringResource(R.string.menu_more_heading))
        }
        if (onSettings != null) {
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.settings_heading))
            }
        }
        if (onMyDetails != null) {
            OutlinedButton(onClick = onMyDetails, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.my_details_heading))
            }
        }
        if (onMyAttendance != null) {
            OutlinedButton(onClick = onMyAttendance, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.attendance_mine_heading))
            }
        }
        if (onCertificates != null) {
            OutlinedButton(onClick = onCertificates, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.certificates_heading))
            }
        }
        if (onSignatures != null) {
            OutlinedButton(onClick = onSignatures, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.signatures_heading))
            }
        }
        if (onSkills != null) {
            OutlinedButton(onClick = onSkills, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.skills_find))
            }
        }
        if (onFeatures != null) {
            OutlinedButton(onClick = onFeatures, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.features_heading))
            }
        }
        if (onLook != null) {
            OutlinedButton(onClick = onLook, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.design_look_heading))
            }
        }
        if (onClearTests != null) {
            OutlinedButton(onClick = onClearTests, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.tests_heading))
            }
        }
        if (onDeleteRecords != null) {
            OutlinedButton(onClick = onDeleteRecords, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.delete_records_heading))
            }
        }
        SectionTitle(stringResource(R.string.menu_account_heading))
        // How this account signs in; Google and the password are the same account (one per email).
        Text(
            stringResource(when {
                person.withGoogle && person.withPassword -> R.string.account_ways_both
                person.withGoogle -> R.string.account_ways_google
                else -> R.string.account_ways_password
            }),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        if (onPasswordLink != null) {
            OutlinedButton(
                onClick = {
                    sending = true
                    passwordNotice = null
                    scope.launch {
                        passwordNotice = when (val result = onPasswordLink()) {
                            is AuthResult.Problem -> Notice(result.message, args = result.args)
                            else -> Notice(R.string.password_link_sent, isError = false, args = listOf(person.email))
                        }
                        sending = false
                    }
                },
                enabled = !sending,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(if (person.withPassword) R.string.account_change_password else R.string.account_set_password)) }
            when {
                sending -> StatusText(stringResource(R.string.working), isError = false)
                passwordNotice != null -> passwordNotice?.let { StatusText(it.spoken(), it.isError) }
            }
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.sign_out))
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.menu_close))
        }
    }
}

@Composable
internal fun PageHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
    )
}

/**
 * The person's own settings on this phone, in sections that grow with the app: Accessibility
 * (text size on top of the phone's, light or dark, high contrast, long sections open or closed), Home (its tools'
 * order, and which to show: [homeTools], those this person may use; null with no organisation open), Notifications
 * and Language. Each change applies at once.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, homeTools: List<HomeTool>? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Opened from the update notification: App updates at once.
    var inside by rememberSaveable { mutableStateOf(if (mv.mns.ngo.AppUpdates.openRequested.value) INSIDE_UPDATES else null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { mv.mns.ngo.AppUpdates.openRequested.value = false }
    when (inside) {
        INSIDE_NOTIFICATIONS -> { NotificationChoicesPage(onBack = { inside = null }); return }
        INSIDE_UPDATES -> { AppUpdatesPage(onBack = { inside = null }); return }
        INSIDE_HOME -> if (homeTools != null) { HomeArrangePage(homeTools, onBack = { inside = null }); return }
    }
    Page {
        PageHeading(stringResource(R.string.settings_heading))
        SectionTitle(stringResource(R.string.settings_accessibility))
        Section {
            DropDownChoice(
                stringResource(R.string.settings_text_size),
                Display.TEXT_SCALES.zip(listOf(R.string.text_size_normal, R.string.text_size_large, R.string.text_size_larger, R.string.text_size_largest))
                    .map { (scale, name) -> scale.toString() to stringResource(name) },
                Display.textScale.toString()
            ) { Display.setTextScale(context, it.toFloat()) }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Light or dark: as the phone by default, or chosen here for this app only.
            DropDownChoice(stringResource(R.string.settings_theme), listOf(
                Display.AS_PHONE to stringResource(R.string.settings_theme_phone),
                Display.LIGHT to stringResource(R.string.settings_theme_light),
                Display.DARK to stringResource(R.string.settings_theme_dark)), Display.theme) { Display.setTheme(context, it) }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.settings_high_contrast), stringResource(R.string.settings_high_contrast_description),
                Display.highContrast) { Display.setHighContrast(context, it) }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.settings_sections_open), stringResource(R.string.settings_sections_open_description),
                Display.sectionsOpen) { Display.setSectionsOpen(context, it) }
        }
        if (homeTools != null) {
            SectionTitle(stringResource(R.string.settings_home))
            OutlinedButton(onClick = { inside = INSIDE_HOME }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.home_arrange))
            }
        }
        SectionTitle(stringResource(R.string.settings_notifications))
        OutlinedButton(onClick = { inside = INSIDE_NOTIFICATIONS }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.notify_choose))
        }
        SectionTitle(stringResource(R.string.language_heading))
        LanguageChoice(Languages.current(), Languages::select)
        SectionTitle(stringResource(R.string.update_heading))
        OutlinedButton(onClick = { inside = INSIDE_UPDATES }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.update_open, mv.mns.ngo.AppUpdates.installedName(context)))
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.settings_close))
        }
    }
}

/**
 * The organisation's features (Menu -> Features, for people who manage the organisation): the
 * ones it has, and each other one with "Ask for it", which the platform admin sees on the
 * organisation. [asked]: asked for already, said instead of the button.
 */
@Composable
fun FeaturesScreen(membership: Membership, asked: List<String>, busy: Boolean, notice: Notice?, onAsk: (Feature) -> Unit, onBack: () -> Unit) {
    val have = Feature.entries.filter { membership.has(it) }
    val other = Feature.entries.filter { !membership.has(it) }
    Page {
        PageHeading(stringResource(R.string.features_heading))
        Text(stringResource(R.string.features_intro, membership.name ?: stringResource(R.string.org_unnamed)),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        if (have.isNotEmpty()) {
            SectionTitle(stringResource(R.string.features_have))
            Section {
                have.forEachIndexed { index, feature ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .readAsOne(stringResource(feature.title), stringResource(feature.description)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(stringResource(feature.title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(feature.description), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (other.isNotEmpty()) {
            SectionTitle(stringResource(R.string.features_can_ask))
            other.forEach { feature ->
                Text(stringResource(feature.description), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                if (feature.id in asked) {
                    Text(stringResource(R.string.features_asked, stringResource(feature.title)), style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 4.dp))
                } else {
                    OutlinedButton(onClick = { onAsk(feature) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.features_ask, stringResource(feature.title)))
                    }
                }
            }
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.menu_close))
        }
    }
}

private const val INSIDE_NOTIFICATIONS = "notifications"
private const val INSIDE_HOME = "home"
private const val INSIDE_UPDATES = "updates"
