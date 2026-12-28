package mv.mns.ngo.ui.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ChatMessage
import mv.mns.ngo.data.Conversation
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.MessageRules
import mv.mns.ngo.data.MessageSettings
import mv.mns.ngo.data.MessagesSource
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Place {
    data object List : Place
    data object Write : Place
    data object Settings : Place
    /** A private chat with [email] (named [name]); [via]: the committee that lets it start, when new. */
    data class Chat(val email: String, val name: String, val via: String) : Place
    data class GroupChat(val id: String) : Place
}

/**
 * Messages (owner, 2026-12-28): one's private chats, newest first, the new ones said so; one's committees' chats where
 * they are on; and writing to anyone one may. Those who manage the organisation choose whether anyone may write to
 * anyone. Notifications come through the helper as for everything else.
 */
@Composable
fun MessagesArea(membership: Membership, actor: Actor, myName: String, myGroups: List<Group>, onBack: () -> Unit,
                 startWith: String? = null, source: MessagesSource = MessagesSource()) {
    val orgId = membership.orgId
    val me = actor.email.lowercase()
    var chats by remember { mutableStateOf<List<Conversation>?>(null) }
    var settings by remember { mutableStateOf(MessageSettings()) }
    LaunchedEffect(orgId) { source.watchMine(orgId, me).collect { r -> chats = r.getOrNull() ?: chats.orEmpty() } }
    LaunchedEffect(orgId) { source.watchSettings(orgId).collect { r -> r.getOrNull()?.let { settings = it } } }
    // Each person's own choice of who may write to them, live.
    var privacy by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(orgId) { source.watchPrivacy(orgId).collect { r -> r.getOrNull()?.let { privacy = it } } }
    val canSend = membership.can(Permission.SendMessages.id)
    val writable = remember(myGroups, settings, canSend, privacy) { MessageRules.writableTo(me, settings, canSend, myGroups, membership.position, privacy) }
    // Each committee chat's newest message, live, for the list.
    val chatGroups = myGroups.filter { it.chatOn }
    var groupLast by remember { mutableStateOf<Map<String, ChatMessage>>(emptyMap()) }
    LaunchedEffect(orgId, chatGroups.map { it.id }) {
        groupLast = emptyMap()
        chatGroups.forEach { g -> launch { source.watchChatLast(orgId, g.id).collect { r -> r.getOrNull()?.let { m -> groupLast = groupLast + (g.id to m) } } } }
    }
    var place by remember { mutableStateOf<Place>(startWith?.let { id -> Place.GroupChat(id) } ?: Place.List) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    val scope = rememberCoroutineScope()
    fun go(to: Place) { notice = null; place = to }
    fun run(action: suspend () -> ActionResult, then: () -> Unit = {}) {
        busy = true; notice = null
        scope.launch {
            when (val r = action()) {
                ActionResult.Done -> then()
                is ActionResult.Problem -> notice = Notice(r.message)
            }
            busy = false
        }
    }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            MessagesListPage(chats, chatGroups, me, writable.isNotEmpty(), membership.can(Permission.ManageOrganisation.id), notice, returnTo,
                onChat = { c -> returnTo = c.id; go(Place.Chat(c.other(me), c.nameOf(c.other(me)), c.via)) },
                onGroup = { g -> returnTo = "g-${g.id}"; go(Place.GroupChat(g.id)) },
                onWrite = { returnTo = WRITE; go(Place.Write) },
                onSettings = { returnTo = SETTINGS; go(Place.Settings) },
                onBack = onBack, groupLast = groupLast)
        }
        Place.Write -> {
            BackHandler { go(Place.List) }
            WriteToPage(writable, onPick = { (email, name) ->
                val via = MessageRules.mayWrite(me, email, settings, canSend, myGroups, membership.position, privacy) ?: ""
                go(Place.Chat(email, name, via))
            }, onBack = { go(Place.List) })
        }
        Place.Settings -> {
            BackHandler { go(Place.List) }
            MessageSettingsPage(settings, busy, notice, onSave = { s ->
                run({ source.saveSettings(orgId, s, actor) }) { notice = Notice(R.string.messages_settings_saved, isError = false) }
            }, onBack = { go(Place.List) })
        }
        is Place.Chat -> {
            BackHandler { go(Place.List) }
            val id = MessageRules.conversationId(me, shown.email)
            var messages by remember(id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
            LaunchedEffect(id) { source.watchMessages(orgId, id).collect { r -> r.getOrNull()?.let { messages = it } } }
            // Read as soon as it is opened and each time something new comes while it is open; its notifications go.
            val context = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(id, messages.size) {
                mv.mns.ngo.Notifications.seen(context, mv.mns.ngo.Notifications.chatTopic(orgId, id))
                if (messages.isNotEmpty()) source.markRead(orgId, id, me, actor)
            }
            ChatPage(shown.name, messages, me, busy, notice,
                onSend = { text, done -> run({ source.send(orgId, me, myName, shown.email, shown.name, shown.via, text, actor) }) { done() } },
                onBack = { go(Place.List) })
        }
        is Place.GroupChat -> {
            // Opened from its committee: Back returns there, not to the list of chats.
            val back = { if (startWith == shown.id) onBack() else go(Place.List) }
            BackHandler { back() }
            val group = myGroups.firstOrNull { it.id == shown.id && it.chatOn }
            if (group == null) { LaunchedEffect(Unit) { back() }; return }
            var messages by remember(group.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
            LaunchedEffect(group.id) { source.watchChat(orgId, group.id).collect { r -> r.getOrNull()?.let { messages = it } } }
            val context = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(group.id, messages.size) { mv.mns.ngo.Notifications.seen(context, mv.mns.ngo.Notifications.chatTopic(orgId, group.id)) }
            ChatPage(group.name, messages, me, busy, notice,
                onSend = { text, done -> run({ source.sendChat(orgId, group.id, me, myName, text, actor) }) { done() } },
                onBack = back)
        }
    }
}

private const val WRITE = "write"
private const val SETTINGS = "settings"

@Composable
private fun MessagesHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

private fun dayOf(at: Date?): String = at?.let { SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(it) }.orEmpty()

/** "Today", "Yesterday" or the date. */
internal fun daySaid(at: Date?, today: String, yesterday: String, now: Date = Date()): String {
    if (at == null) return ""
    val d = dayOf(at)
    val y = java.util.Calendar.getInstance().apply { time = now; add(java.util.Calendar.DAY_OF_YEAR, -1) }.time
    return when (d) {
        dayOf(now) -> today
        dayOf(y) -> yesterday
        else -> mv.mns.ngo.ui.Dates.shown(SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(at))
    }
}

/** "14:05" today, "27 Dec" before. */
internal fun whenSaid(at: Date?, now: Date = Date()): String {
    if (at == null) return ""
    val day = SimpleDateFormat("yyyyMMdd", Locale.ROOT)
    return if (day.format(at) == day.format(now)) SimpleDateFormat("HH:mm", Locale.ROOT).format(at) else SimpleDateFormat("d MMM", Locale.getDefault()).format(at)
}

@Composable
internal fun MessagesListPage(chats: List<Conversation>?, groupChats: List<Group>, me: String, canWrite: Boolean, managesOrg: Boolean, notice: Notice?,
                              returnTo: String?, onChat: (Conversation) -> Unit, onGroup: (Group) -> Unit, onWrite: () -> Unit,
                              onSettings: () -> Unit, onBack: () -> Unit, groupLast: Map<String, ChatMessage> = emptyMap()) {
    val open = stringResource(R.string.messages_open)
    ClassicPage(top = { MessagesHeading(stringResource(R.string.messages_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (canWrite) add(ClassicRow.Action(WRITE, stringResource(R.string.messages_write), ClassicRow.FILLED, onClick = onWrite))
        if (groupChats.isNotEmpty()) {
            add(ClassicRow.Heading("h-groups", stringResource(R.string.messages_group_chats)))
            // As a chat: who said the last thing, what, and when (owner, 2026-12-28); before anything is said, what it is.
            groupChats.forEach { g ->
                val last = groupLast[g.id]
                val detail = last?.let { m -> stringResource(R.string.messages_said, if (m.by == me) stringResource(R.string.messages_you) else m.byName.ifBlank { m.by },
                    m.text, whenSaid(m.at)) } ?: stringResource(R.string.messages_group_chat_detail)
                add(ClassicRow.Item("g-${g.id}", g.name, detail, open, R.drawable.ic_tool_groups, MESSAGES_COLOUR) { onGroup(g) })
            }
        }
        add(ClassicRow.Heading("h-chats", stringResource(R.string.messages_chats)))
        when {
            chats == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            chats.isEmpty() -> add(ClassicRow.Line("none", stringResource(if (canWrite) R.string.messages_none_write else R.string.messages_none), tone = ClassicRow.EMPTY))
            else -> chats.forEach { c ->
                val name = c.nameOf(c.other(me))
                // New ones said first, so a screen reader hears it before the rest.
                val line = if (c.unread(me)) stringResource(R.string.messages_new_from, name) else name
                val last = (if (c.lastBy == me) stringResource(R.string.messages_you_said, c.last) else c.last) + ". " + whenSaid(c.lastAt)
                add(ClassicRow.Item(c.id, line, last, open, R.drawable.ic_tool_messages, if (c.unread(me)) MESSAGES_COLOUR else 0) { onChat(c) })
            }
        }
        if (managesOrg) add(ClassicRow.Action(SETTINGS, stringResource(R.string.messages_settings), ClassicRow.QUIET, onClick = onSettings))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/** Everyone one may write to, by name. */
@Composable
internal fun WriteToPage(people: List<Pair<String, String>>, onPick: (Pair<String, String>) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = people.filter { query.isBlank() || it.second.contains(query.trim(), ignoreCase = true) }
    ClassicPage(top = {
        MessagesHeading(stringResource(R.string.messages_write))
        TextInput(query, { query = it }, stringResource(R.string.messages_find_person))
    }, rows = buildList {
        if (shown.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.members_no_match), tone = ClassicRow.EMPTY, live = true))
        shown.forEach { p -> add(ClassicRow.Item("p-${p.first}", p.second, null, stringResource(R.string.messages_write_to), R.drawable.ic_nav_me) { onPick(p) }) }
        add(ClassicRow.Action("back", stringResource(R.string.cancel), ClassicRow.QUIET, onClick = onBack))
    })
}

/**
 * A chat: its messages oldest first, each said with who wrote it and when, then the box to write and Send. After
 * sending, the box empties and stays where it is, so one writes on.
 */
@Composable
internal fun ChatPage(title: String, messages: List<ChatMessage>, me: String, busy: Boolean, notice: Notice?,
                      onSend: (String, () -> Unit) -> Unit, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val youWord = stringResource(R.string.messages_you)
    // A message arriving while the chat is open is said at once, as in any messaging app; one's own is not.
    val view = androidx.compose.ui.platform.LocalView.current
    var seen by remember { mutableStateOf<Int?>(null) }
    val arrived = stringResource(R.string.messages_arrived)
    LaunchedEffect(messages.size) {
        val before = seen
        if (before != null && messages.size > before) messages.drop(before).filter { it.by != me }.forEach { m ->
            view.announceForAccessibility(arrived.format(m.byName.ifBlank { m.by }, m.text))
        }
        seen = messages.size
    }
    val today = stringResource(R.string.messages_today)
    val yesterday = stringResource(R.string.messages_yesterday)
    Page(top = { MessagesHeading(title) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        if (messages.isEmpty()) Text(stringResource(R.string.messages_chat_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        var lastDay = ""
        messages.forEach { m ->
            // Each day marked once, as chats do: Today, Yesterday, or its date.
            val day = dayOf(m.at)
            if (day.isNotEmpty() && day != lastDay) {
                lastDay = day
                Text(daySaid(m.at, today, yesterday), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            val mine = m.by == me
            val who = if (mine) youWord else m.byName.ifBlank { m.by }
            // Each message one stop for a screen reader: who, what, when; one's own set apart by colour and side.
            // Said as one sentence, so it is one swipe (owner, 2026-12-28: "You", the message and the time were three).
            val said = stringResource(R.string.messages_said, who, m.text, whenSaid(m.at))
            mv.mns.ngo.ui.Section(Modifier.fillMaxWidth().padding(start = if (mine) 48.dp else 0.dp, end = if (mine) 0.dp else 48.dp)
                .clearAndSetSemantics { contentDescription = said }) {
                Text(who, style = MaterialTheme.typography.labelLarge, color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp))
                Text(m.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp))
                Text(whenSaid(m.at), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
            }
        }
        TextInput(text, { text = it.take(MessageRules.MOST_TEXT) }, stringResource(R.string.messages_box), kind = InputKind.Lines)
        Button(onClick = { val t = text.trim(); if (t.isNotEmpty()) onSend(t) { text = "" } }, enabled = !busy && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.messages_send)) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.messages_back)) }
    }
}

@Composable
internal fun MessageSettingsPage(settings: MessageSettings, busy: Boolean, notice: Notice?, onSave: (MessageSettings) -> Unit, onBack: () -> Unit) {
    var anyone by rememberSaveable { mutableStateOf(settings.anyone) }
    Page(top = { MessagesHeading(stringResource(R.string.messages_settings)) }) {
        notice?.let { StatusText(it.spoken(), it.isError) }
        CheckRow(stringResource(R.string.messages_anyone), stringResource(R.string.messages_anyone_help), anyone) { anyone = it }
        Text(stringResource(R.string.messages_settings_about), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Button(onClick = { onSave(MessageSettings(anyone)) }, enabled = !busy && anyone != settings.anyone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.access_save_button))
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.messages_back)) }
    }
}

private const val MESSAGES_COLOUR = 0xFF0B61A4.toInt()
