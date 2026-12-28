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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.size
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
    // While the organisations are being looked up (right after signing in), only that is said: no heading and Menu
    // that the organisation's Home replaces a moment later (owner, 2026-12-20: "Menu" flashed while the app opened).
    if (state is MyOrganisations.Loading) {
        Page { StatusText(stringResource(R.string.orgs_looking), isError = false) }
        return
    }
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
            MyOrganisations.Loading -> Unit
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
    tools: List<HomeTool> = emptyList(),
    /** Tools this person got since arranging Home: offered, with Add to Home and Not now (owner, 2026-12-28). */
    freshTools: List<HomeTool> = emptyList(),
    onAddFresh: (String) -> Unit = {},
    onDismissFresh: (String) -> Unit = {},
    /** How many of their tools are not on Home; [onAllTools] opens Tools, where every one is. */
    moreTools: Int = 0,
    onAllTools: (() -> Unit)? = null,
    focusTool: String? = null,
    /** What needs this person now; null while it is being worked out. */
    waiting: List<HomeWaiting>? = emptyList(),
    /** This person's position and groups by name, said under their name. */
    myPosition: String? = null,
    myGroups: List<String> = emptyList(),
    /** Meetings being held now. */
    liveNow: List<HomeLink> = emptyList(),
    /** Meetings later today, not started: (group, time). */
    meetsToday: List<Pair<String, String>> = emptyList(),
    /** How many notices are new; [onInbox] opens Inbox, where they are. */
    newNotices: Int = 0,
    onInbox: (() -> Unit)? = null,
    /** Opens My profile, for one whose record is linked to them: their name at the top opens it, as in most apps. */
    onProfile: (() -> Unit)? = null,
    /** One's classes on now, with the meetings live now under "On now" (Classes works them out; none when nothing is on). */
    classesNow: @Composable () -> List<ClassicRow> = { emptyList() },
    /** Classes' things waiting for this person (excuses to answer, terms to start), with the rest that needs them. */
    classesWaiting: @Composable () -> List<ClassicRow> = { emptyList() },
    /** The organisation's logo when already in hand (pictures of the screens); otherwise it is read from its look. */
    logoGiven: android.graphics.Bitmap? = null,
    /** The organisation's profile as given (pictures and tests); otherwise read here, for the name Home shows. */
    profileGiven: mv.mns.ngo.data.OrgProfile? = null
) {
    val open = stringResource(R.string.org_open)
    // Home as a dashboard (redesign, approved 2026-12-20): who you are, what needs you today (only yours, said once), and
    // your tools as tiles. Everything else waiting, the notices and the meetings are in Inbox; settings in Me.
    val onNowClasses = classesNow()
    val classesToDo = classesWaiting()
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val rows = buildList {
        val name = person.name?.takeIf { it.isNotBlank() } ?: person.email
        val about = listOfNotNull(myPosition, myGroups.takeIf { it.isNotEmpty() }?.joinToString(", ")).joinToString(" · ")
            .ifBlank { roleText(membership.owner) }
        if (onProfile != null) add(ClassicRow.Item("signed-in", name, about, open, R.drawable.ic_nav_me, SettingColour.PERSON, onProfile))
        else add(ClassicRow.Line("signed-in", "$name. $about"))
        addAll(notificationsOfferRows())
        // A newer version waiting (AppUpdates): said on Home, with Update now, until it is installed.
        addAll(appUpdateRows(full = false))
        // What is happening now, together and first (owner, 2026-12-28: classes were above one's name and live meetings
        // among what waits): each meeting live and class on, with its Join button when it is online. Several at once
        // are each listed, the heading saying how many.
        if (liveNow.isNotEmpty() || onNowClasses.isNotEmpty()) {
            val count = liveNow.size + onNowClasses.count { it is ClassicRow.Item }
            add(ClassicRow.Heading("h-now", if (count > 1) stringResource(R.string.home_on_now_count, count) else stringResource(R.string.class_on_now_heading)))
            liveNow.forEach { link ->
                add(ClassicRow.Item(link.id, link.title, link.detail, stringResource(R.string.live_join), R.drawable.ic_tool_groups, mv.mns.ngo.ui.meetings.STATE_LIVE, onClick = link.onOpen))
                link.join?.let { url -> add(ClassicRow.Action("join-${link.id}", stringResource(R.string.meeting_join_on, mv.mns.ngo.data.Minutes.serviceOf(url)),
                    ClassicRow.FILLED) { runCatching { uriHandler.openUri(url) } }) }
            }
            addAll(onNowClasses)
        }
        val today = meetsToday.isNotEmpty() || !waiting.isNullOrEmpty() || newNotices > 0 || classesToDo.isNotEmpty()
        if (today) {
            add(ClassicRow.Heading("h-today", stringResource(R.string.home_needs_you)))
            addAll(classesToDo)
            meetsToday.forEachIndexed { i, (group, time) -> add(ClassicRow.Line("today-meets-$i",
                if (time.isBlank()) stringResource(R.string.today_meets, group) else stringResource(R.string.today_meets_at, group, time))) }
            waiting.orEmpty().forEach { add(ClassicRow.Item(it.id, it.title, it.detail, open, R.drawable.ic_nav_inbox, onClick = it.onOpen)) }
            if (newNotices > 0 && onInbox != null) add(ClassicRow.Item("home-notices", pluralStringResource(R.plurals.today_notices, newNotices, newNotices),
                stringResource(R.string.home_notices_in_inbox), open, R.drawable.ic_tool_notices, onClick = onInbox))
        }
        // A tool given since this person arranged Home: offered once, never pushed onto Home.
        freshTools.forEach { t ->
            val name = stringResource(t.title)
            add(ClassicRow.Item("fresh-${t.id}", stringResource(R.string.home_new_for_you, name), stringResource(t.detail), null, toolIcon(t.id), toolAccent(t.id)))
            add(ClassicRow.Action("fresh-add-${t.id}", stringResource(R.string.home_add_to_home, name), ClassicRow.FILLED) { onAddFresh(t.id) })
            add(ClassicRow.Action("fresh-not-${t.id}", stringResource(R.string.home_not_now, name), ClassicRow.QUIET) { onDismissFresh(t.id) })
        }
        if (tools.isNotEmpty()) {
            add(ClassicRow.Heading("h-tools", stringResource(R.string.home_your_tools)))
            // Columns by the width Home has (less the side rail on wide screens) and the text size in use.
            val screen = androidx.compose.ui.platform.LocalConfiguration.current
            val width = screen.screenWidthDp.toFloat().let { if (it >= 600f) it - 80f else it }
            addAll(mv.mns.ngo.ui.tileRows("tiles", tools.map { t ->
                ClassicRow.Tile(t.id, stringResource(t.title), toolIcon(t.id), toolAccent(t.id), stringResource(t.detail).takeIf { mv.mns.ngo.ui.Display.toolDetails }, t.onOpen) },
                mv.mns.ngo.ui.tileColumns(width, Display.textScale * screen.fontScale)))
        }
        if (moreTools > 0 && onAllTools != null)
            add(ClassicRow.Action(ALL_TOOLS, pluralStringResource(R.plurals.home_all_tools, tools.size + moreTools, tools.size + moreTools), ClassicRow.OUTLINED, onClick = onAllTools))
    }
    // The organisation's own logo beside its name (review, 2026-12-20), a picture only: the name says who it is.
    val logo by androidx.compose.runtime.produceState(logoGiven, membership.orgId) {
        if (logoGiven == null && membership.orgId.isNotBlank()) runCatching {
            mv.mns.ngo.data.LookSource().watch(membership.orgId).collect { r ->
                value = r.getOrNull()?.logo?.let { b -> android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size) }
            }
        }
    }
    // The short name, or the name in the app's language (reviewer and owner, 2026-12-21: the full name took three lines).
    val profile by androidx.compose.runtime.produceState(profileGiven, membership.orgId) {
        if (profileGiven == null && membership.orgId.isNotBlank()) runCatching {
            mv.mns.ngo.data.OrgProfileSource().watch(membership.orgId).collect { r -> r.getOrNull()?.let { value = it } }
        }
    }
    // This organisation's own arrangement of Home.
    val layoutContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember(membership.orgId, person.email) { HomeLayout.useFor(layoutContext, membership.orgId) }
    val signInName = membership.name ?: stringResource(R.string.org_unnamed)
    val homeName = profile?.homeName(mv.mns.ngo.Languages.current(), signInName) ?: signInName
    ClassicPage(top = {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            logo?.let { androidx.compose.foundation.Image(it.asImageBitmap(), contentDescription = null,
                modifier = Modifier.size(44.dp)) }
            // A long name with no short name: a smaller size, so it takes two lines at most at the usual text size
            // (reviewer, 2026-12-21: three lines was too much); it is never cut, so large text still shows it whole.
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                if (homeName.length > LONG_HOME_NAME) Text(homeName, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
                else PageHeading(homeName)
            }
        }
    }, rows = rows,
        // Finding a word: a tool, a waiting item (the approved design's search on Home).
        findable = true, filter = true,
        // Back from something done that has left Home: focus stays on the page instead of a gone row.
        focusId = focusTool?.takeIf { f -> rows.any { it.id == f || (it is ClassicRow.Tiles && it.tiles.any { t -> t.id == f }) } })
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
            // Compact (reviewer, 2026-12-21: the offer took half of Home at large text): one entry that turns them on,
            // and a quiet Not now beneath it.
            add(ClassicRow.Item("notify-on", stringResource(R.string.notify_offer_turn_on), stringResource(R.string.notify_offer_text),
                stringResource(R.string.notify_offer_turn_on), R.drawable.ic_tool_notices, SettingColour.NOTIFICATIONS) {
                ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            })
            add(ClassicRow.Action("notify-later", stringResource(R.string.notify_offer_not_now), ClassicRow.QUIET) {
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
/** [join]: the online meeting's address, when it has one, joined from Home in one tap (owner, 2026-12-28). */
class HomeLink(val id: String, val title: String, val detail: String, val join: String? = null, val onOpen: () -> Unit)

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
/**
 * The Menu of the organisations list (before an organisation is open): settings, the account and signing out. Once an
 * organisation is open, Me holds all of this and the person's own things (redesign, 2026-12-20).
 */
@Composable
fun MenuScreen(
    person: SignedInPerson,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    onSettings: (() -> Unit)? = null,
    /** Emails a link to set a password (Google only) or change it (owner, 2026-11-10); null: not offered. */
    onPasswordLink: (suspend () -> AuthResult)? = null
) {
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var passwordNotice by remember { mutableStateOf<Notice?>(null) }
    Page {
        PageHeading(stringResource(R.string.menu_heading))
        SignedInAs(person)
        if (onSettings != null) {
            OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.settings_heading))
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

/** Longer than this, the organisation's name at the top of Home is shown smaller. */
private const val LONG_HOME_NAME = 24

@Composable
internal fun PageHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
    )
}

/**
 * The person's own settings (owner, 2026-12-28: Me had grown too long): one page of sections, as in Telegram or
 * WhatsApp, the language chosen right there, each other section opening on its own: Appearance, Accessibility (text
 * size on top of the phone's, high contrast, long sections open or closed), Notifications, Home (its tools' order and
 * which to show: [homeTools], those this person may use; null with no organisation open), Privacy and security (who
 * may write to them, their password) and App updates. Each change applies at once.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, homeTools: List<HomeTool>? = null, orgHome: mv.mns.ngo.data.OrgHome = mv.mns.ngo.data.OrgHome(),
                   /** What may reach this person, for the notification choices; null with no organisation open. */
                   notifyRoles: mv.mns.ngo.data.NotifyRules.Roles? = null,
                   /** One part only (a SETTINGS_* name), opened on its own; null: the page of sections. */
                   part: String? = null,
                   /** Who is signed in and how to set their password, for Privacy and security; null: not offered. */
                   person: mv.mns.ngo.auth.SignedInPerson? = null,
                   onPasswordLink: (suspend () -> mv.mns.ngo.auth.AuthResult)? = null,
                   /** The open organisation where it has Messages, for who may write to this person. */
                   messagesIn: Pair<String, mv.mns.ngo.data.Actor>? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Opened from the update notification: App updates at once.
    var inside by rememberSaveable { mutableStateOf(if (mv.mns.ngo.AppUpdates.openRequested.value) SETTINGS_UPDATES else part?.takeIf { it in PAGES }) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { mv.mns.ngo.AppUpdates.openRequested.value = false }
    // A part opened on its own goes straight back to where it was opened from; one opened here, back to its row.
    val leave = { if (part != null) onBack() else { returnTo = inside; inside = null } }
    androidx.activity.compose.BackHandler(enabled = inside != null && part == null) { leave() }
    when (inside) {
        SETTINGS_NOTIFICATIONS -> { NotificationChoicesPage(notifyRoles, onBack = leave); return }
        SETTINGS_UPDATES -> { AppUpdatesPage(onBack = leave); return }
        SETTINGS_HOME -> if (homeTools != null) { HomeArrangePage(homeTools, onBack = leave, org = orgHome); return }
        SETTINGS_PRIVACY -> { PrivacyPage(person, onPasswordLink, messagesIn, onBack = leave); return }
        null -> { SettingsSectionsPage(homeTools != null, person != null, returnTo, onOpen = { inside = it }, onBack = onBack); return }
    }
    val shown = inside
    fun shows(p: String) = shown == p
    Page {
        PageHeading(stringResource(when (shown) {
            SETTINGS_APPEARANCE -> R.string.settings_appearance
            SETTINGS_ACCESSIBILITY -> R.string.settings_accessibility
            SETTINGS_LANGUAGE -> R.string.language_heading
            else -> R.string.settings_heading
        }))
        if (shows(SETTINGS_APPEARANCE)) {
            if (part == null) SectionTitle(stringResource(R.string.settings_appearance))
            Section {
                // Light or dark: as the phone by default, or chosen here for this app only.
                DropDownChoice(stringResource(R.string.settings_theme), listOf(
                    Display.AS_PHONE to stringResource(R.string.settings_theme_phone),
                    Display.LIGHT to stringResource(R.string.settings_theme_light),
                    Display.DARK to stringResource(R.string.settings_theme_dark)), Display.theme) { Display.setTheme(context, it) }
            }
        }
        if (shows(SETTINGS_ACCESSIBILITY)) {
            if (part == null) SectionTitle(stringResource(R.string.settings_accessibility))
            Section {
                DropDownChoice(
                    stringResource(R.string.settings_text_size),
                    Display.TEXT_SCALES.zip(listOf(R.string.text_size_normal, R.string.text_size_large, R.string.text_size_larger, R.string.text_size_largest))
                        .map { (scale, name) -> scale.toString() to stringResource(name) },
                    Display.textScale.toString()
                ) { Display.setTextScale(context, it.toFloat()) }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.settings_high_contrast), stringResource(R.string.settings_high_contrast_description),
                    Display.highContrast) { Display.setHighContrast(context, it) }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.settings_sections_open), stringResource(R.string.settings_sections_open_description),
                    Display.sectionsOpen) { Display.setSectionsOpen(context, it) }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CheckRow(stringResource(R.string.settings_tool_details), stringResource(R.string.settings_tool_details_description),
                    Display.toolDetails) { Display.setToolDetails(context, it) }
            }
        }
        if (shows(SETTINGS_LANGUAGE)) LanguageChoice(Languages.current(), Languages::select)
        Button(onClick = leave, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (part == null) R.string.settings_back else R.string.settings_close))
        }
    }
}

/**
 * Settings' page of sections: the language chosen right here (owner, 2026-12-28: not a page of its own), then each
 * section with what it holds, one tap away.
 */
@Composable
internal fun SettingsSectionsPage(withHome: Boolean, withPrivacy: Boolean, returnTo: String?, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val open = stringResource(R.string.org_open)
    fun item(id: String, title: String, detail: String, icon: Int, accent: Int) = ClassicRow.Item(id, title, detail, open, icon, accent) { onOpen(id) }
    ClassicPage(top = {
        PageHeading(stringResource(R.string.settings_heading))
        LanguageChoice(Languages.current(), Languages::select)
    }, rows = buildList {
        add(item(SETTINGS_APPEARANCE, stringResource(R.string.settings_appearance), stringResource(R.string.settings_appearance_detail), R.drawable.ic_set_appearance, SettingColour.APPEARANCE))
        add(item(SETTINGS_ACCESSIBILITY, stringResource(R.string.settings_accessibility), stringResource(R.string.settings_accessibility_detail), R.drawable.ic_set_accessibility, SettingColour.ACCESSIBILITY))
        add(item(SETTINGS_NOTIFICATIONS, stringResource(R.string.settings_notifications), stringResource(R.string.settings_notifications_detail), R.drawable.ic_tool_notices, SettingColour.NOTIFICATIONS))
        if (withHome) add(item(SETTINGS_HOME, stringResource(R.string.settings_home_navigation), stringResource(R.string.settings_home_navigation_detail), R.drawable.ic_nav_home, SettingColour.HOME))
        if (withPrivacy) add(item(SETTINGS_PRIVACY, stringResource(R.string.settings_privacy), stringResource(R.string.settings_privacy_detail), R.drawable.ic_set_privacy, SettingColour.PRIVACY))
        add(item(SETTINGS_UPDATES, stringResource(R.string.update_heading), stringResource(R.string.update_open, mv.mns.ngo.AppUpdates.installedName(context)), R.drawable.ic_set_updates, SettingColour.UPDATES))
        add(ClassicRow.Action("back", stringResource(R.string.settings_close), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/**
 * Privacy and security (owner, 2026-12-28): how this person signs in and their password, and, where the organisation
 * has Messages, who may start a chat with them.
 */
@Composable
internal fun PrivacyPage(person: mv.mns.ngo.auth.SignedInPerson?, onPasswordLink: (suspend () -> mv.mns.ngo.auth.AuthResult)?,
                         messagesIn: Pair<String, mv.mns.ngo.data.Actor>?, onBack: () -> Unit,
                         source: mv.mns.ngo.data.MessagesSource? = null) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var choice by remember { mutableStateOf<String?>(null) }
    val messages = remember(messagesIn) { messagesIn?.let { source ?: mv.mns.ngo.data.MessagesSource() } }
    if (messagesIn != null && messages != null) androidx.compose.runtime.LaunchedEffect(messagesIn.first) {
        messages.watchPrivacy(messagesIn.first).collect { r -> r.getOrNull()?.let { choice = it[messagesIn.second.email.lowercase()] ?: mv.mns.ngo.data.MessagePrivacy.ANYONE } }
    }
    ClassicPage(top = { PageHeading(stringResource(R.string.settings_privacy)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (messagesIn != null && messages != null) {
            add(ClassicRow.Heading("h-messages", stringResource(R.string.privacy_messages)))
            add(ClassicRow.Choice("who-writes", stringResource(R.string.privacy_who_writes), listOf(
                mv.mns.ngo.data.MessagePrivacy.ANYONE to stringResource(R.string.privacy_writes_anyone),
                mv.mns.ngo.data.MessagePrivacy.POSITIONS to stringResource(R.string.privacy_writes_positions),
                mv.mns.ngo.data.MessagePrivacy.COMMITTEES to stringResource(R.string.privacy_writes_committees),
                mv.mns.ngo.data.MessagePrivacy.BOTH to stringResource(R.string.privacy_writes_both)), choice) { picked ->
                if (picked == choice) return@Choice
                scope.launch {
                    notice = when (val r = messages.savePrivacy(messagesIn.first, picked, messagesIn.second)) {
                        mv.mns.ngo.data.ActionResult.Done -> Notice(R.string.privacy_saved, isError = false)
                        is mv.mns.ngo.data.ActionResult.Problem -> Notice(r.message)
                    }
                }
            })
            add(ClassicRow.Line("who-writes-help", stringResource(R.string.privacy_who_writes_help)))
        }
        if (person != null) {
            add(ClassicRow.Heading("h-account", stringResource(R.string.privacy_signing_in)))
            add(ClassicRow.Line("ways", stringResource(when {
                person.withGoogle && person.withPassword -> R.string.account_ways_both
                person.withGoogle -> R.string.account_ways_google
                else -> R.string.account_ways_password
            })))
            if (sending) add(ClassicRow.Line("password-status", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            onPasswordLink?.let { link ->
                add(ClassicRow.Action("password", stringResource(if (person.withPassword) R.string.account_change_password else R.string.account_set_password), enabled = !sending) {
                    sending = true; notice = null
                    scope.launch {
                        notice = when (val result = link()) {
                            is mv.mns.ngo.auth.AuthResult.Problem -> Notice(result.message, args = result.args)
                            else -> Notice(R.string.password_link_sent, isError = false, args = listOf(person.email))
                        }
                        sending = false
                    }
                })
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.settings_back), ClassicRow.QUIET, onClick = onBack))
    })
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

/** The parts of Settings that Me opens one by one (redesign, 2026-12-20). */
internal const val SETTINGS_APPEARANCE = "appearance"
internal const val SETTINGS_ACCESSIBILITY = "accessibility"
internal const val SETTINGS_LANGUAGE = "language"
internal const val SETTINGS_NOTIFICATIONS = "notifications"
internal const val SETTINGS_HOME = "home"
internal const val SETTINGS_UPDATES = "updates"
internal const val SETTINGS_PRIVACY = "privacy"
/** The parts that are pages of their own. */
private val PAGES = setOf(SETTINGS_APPEARANCE, SETTINGS_ACCESSIBILITY, SETTINGS_LANGUAGE, SETTINGS_NOTIFICATIONS, SETTINGS_HOME, SETTINGS_UPDATES, SETTINGS_PRIVACY)

/** Home's row that opens Tools, where every tool one may use is. */
const val ALL_TOOLS = "all-tools"
