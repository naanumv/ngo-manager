package mv.mns.ngo.ui.messages

import mv.mns.ngo.ui.forWords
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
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
import mv.mns.ngo.data.ChatNamesSource
import mv.mns.ngo.data.MessageRules
import mv.mns.ngo.data.MessageSettings
import mv.mns.ngo.data.MessageStatus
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
 * Messages (owner, 2026-12-28, "like Telegram"): one list of one's private chats and committee chats, newest first,
 * each with online or last seen, how many new and the last message; a new chat with a person or a committee; replies,
 * and sent, delivered and seen. Those who manage the organisation choose whether anyone may write to
 * anyone. Notifications come through the helper as for everything else.
 */
@Composable
fun MessagesArea(membership: Membership, actor: Actor, myName: String, myGroups: List<Group>, onBack: () -> Unit,
                 startWith: String? = null, source: MessagesSource = MessagesSource(),
                 /** Opened from someone's page in People (email to name): their chat; Back returns to their page. */
                 startChat: Pair<String, String>? = null) {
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
    // Everyone with access, by name: only read when the organisation lets this person write beyond their committees.
    val writable = rememberWritable(membership, me, myGroups, settings, privacy)
    // Each committee chat's newest message, live, for the list.
    val chatGroups = myGroups.filter { it.chatOn }
    var groupLast by remember { mutableStateOf<Map<String, ChatMessage>>(emptyMap()) }
    LaunchedEffect(orgId, chatGroups.map { it.id }) {
        groupLast = emptyMap()
        chatGroups.forEach { g -> launch { source.watchChatLast(orgId, g.id).collect { r -> r.getOrNull()?.let { m -> groupLast = groupLast + (g.id to m) } } } }
    }
    var place by remember { mutableStateOf<Place>(startChat?.let { (email, name) -> Place.Chat(email.lowercase(), name, "") }
        ?: startWith?.let { id -> Place.GroupChat(id) } ?: Place.List) }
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
    // Delivered is marked wherever the app is open (SignedInArea, on every page) and when a notification arrives.
    // Online or last seen of the people one chats with (the newest chats), and how many new in each chat.
    val presence = remember { mutableStateMapOf<String, mv.mns.ngo.data.Presence>() }
    // Also the person of a chat open before its first message, and, while choosing whom to write to, the people one may
    // write to (owner, 2027-01-01: online status before the first message, as other messaging apps show it).
    val others = chats.orEmpty().take(40).map { it.other(me) }
    val watched = (others + listOfNotNull((place as? Place.Chat)?.email) +
        (if (place == Place.Write) writable.take(NEW_CHAT_PRESENCE).map { it.first } else emptyList())).distinct()
    LaunchedEffect(orgId, watched) {
        watched.forEach { email -> launch { mv.mns.ngo.data.PresenceSource().watchOne(orgId, email).collect { r -> r.getOrNull()?.let { presence[email] = it } } } }
    }
    val newCounts = remember { mutableStateMapOf<String, Int>() }
    chats.orEmpty().forEach { c ->
        androidx.compose.runtime.key(c.id) {
            LaunchedEffect(c.id, c.lastAt, c.reads[me]) {
                newCounts[c.id] = if (c.unread(me)) source.countNew(orgId, c.id, null, c.reads[me]).coerceAtLeast(1) else 0
            }
        }
    }
    val myReads = remember { mutableStateMapOf<String, Date>() }
    LaunchedEffect(orgId, chatGroups.map { it.id }) {
        chatGroups.forEach { g -> launch { source.watchMyChatRead(orgId, g.id, me).collect { r -> r.getOrNull()?.let { myReads[g.id] = it } } } }
    }
    chatGroups.forEach { g ->
        val last = groupLast[g.id]
        androidx.compose.runtime.key(g.id) {
            LaunchedEffect(g.id, last?.id, myReads[g.id]) {
                newCounts["g-${g.id}"] = if (last == null || last.by == me) 0 else source.countNew(orgId, null, g.id, myReads[g.id])
            }
        }
    }
    val now = Date()
    val entries: List<ChatEntry>? = chats?.let { list ->
        (list.map { c ->
            val other = c.other(me)
            val p = presence[other]
            ChatEntry(c.id, c.nameOf(other), group = false, c.lastAt, c.lastBy, c.nameOf(c.lastBy), c.last, newCounts[c.id] ?: if (c.unread(me)) 1 else 0,
                online = p?.onlineAt(now.time) == true, lastSeen = p?.takeIf { it.at > 0 }?.let { Date(it.at) },
                state = if (c.lastBy == me) MessageStatus.of(ChatMessage("", me, "", c.last, c.lastAt), c, other) else null)
        } + chatGroups.map { g ->
            val last = groupLast[g.id]
            ChatEntry("g-${g.id}", g.name, group = true, last?.at, last?.by.orEmpty(), last?.byName.orEmpty(), last?.text.orEmpty(), newCounts["g-${g.id}"] ?: 0)
        }).sortedByDescending { it.lastAt?.time ?: 0L }
    }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            MessagesListPage(entries, me, writable.isNotEmpty() || chatGroups.isNotEmpty(), membership.can(Permission.ManageOrganisation.id), notice, returnTo,
                onOpen = { e ->
                    returnTo = e.id
                    if (e.group) go(Place.GroupChat(e.id.removePrefix("g-")))
                    else chats?.firstOrNull { it.id == e.id }?.let { c -> go(Place.Chat(c.other(me), c.nameOf(c.other(me)), c.via)) }
                },
                onNew = { returnTo = WRITE; go(Place.Write) },
                onSettings = { returnTo = SETTINGS; go(Place.Settings) },
                onBack = onBack)
        }
        Place.Write -> {
            BackHandler { go(Place.List) }
            NewChatPage(chatGroups.map { it.id to it.name }, writable,
                statusOf = { email -> presence[email]?.let { p -> presenceWords(p, now) } },
                onGroup = { id -> returnTo = "g-$id"; go(Place.GroupChat(id)) },
                onPerson = { (email, name) ->
                    val via = MessageRules.mayWrite(me, email, settings, canSend, myGroups, membership.position, privacy) ?: ""
                    returnTo = MessageRules.conversationId(me, email)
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
            // Opened from their page in People: Back returns there.
            val back = { if (startChat?.first?.lowercase() == shown.email) onBack() else go(Place.List) }
            BackHandler { back() }
            val id = MessageRules.conversationId(me, shown.email)
            var messages by remember(id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
            // Watched once the chat exists (owner, 31 Dec, build 305: a first message to someone was saved but not
            // shown). The rules let only its two people read its messages, so watching a chat not yet made is refused,
            // and a refused watch stops for good: it starts when the chat appears in this person's own list, which
            // happens as their first message makes it, or as the other person's first message does while it is open.
            val exists = chats?.any { it.id == id } == true
            LaunchedEffect(id, exists) {
                if (exists) source.watchMessages(orgId, id).collect { r -> r.getOrNull()?.let { messages = it } }
            }
            // Read as soon as it is opened and each time something new comes while it is open; its notifications go.
            val context = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(id, messages.size) {
                mv.mns.ngo.Notifications.seen(context, mv.mns.ngo.Notifications.chatTopic(orgId, id))
                if (messages.isNotEmpty()) source.markRead(orgId, id, me, actor)
            }
            val c = chats?.firstOrNull { it.id == id }
            // When it was last read before opening it, kept while it is open: the messages after it are marked new.
            val readBefore = remember(id) { c?.reads?.get(me) }
            val subtitle = presence[shown.email]?.let { presenceWords(it, now) }
            ChatPage(shown.name, subtitle, messages, me, group = false, busy, notice,
                stateOf = { m -> MessageStatus.of(m, c, shown.email) }, seenBy = { null },
                onSend = { text, reply, done ->
                    // Through which committee, decided now: opened from someone's page, it was not known when it opened.
                    val via = shown.via.ifEmpty { MessageRules.mayWrite(me, shown.email, settings, canSend, myGroups, membership.position, privacy).orEmpty() }
                    run({ source.send(orgId, me, myName, shown.email, shown.name, via, text, actor, reply) }) { done() }
                },
                onBack = back, readBefore = readBefore)
        }
        is Place.GroupChat -> {
            // Opened from its committee: Back returns there, not to the list of chats.
            val back = { if (startWith == shown.id) onBack() else go(Place.List) }
            BackHandler { back() }
            val group = myGroups.firstOrNull { it.id == shown.id && it.chatOn }
            if (group == null) { LaunchedEffect(Unit) { back() }; return }
            var messages by remember(group.id) { mutableStateOf<List<ChatMessage>>(emptyList()) }
            LaunchedEffect(group.id) { source.watchChat(orgId, group.id).collect { r -> r.getOrNull()?.let { messages = it } } }
            val readBefore = remember(group.id) { myReads[group.id] }
            var reads by remember(group.id) { mutableStateOf<Map<String, mv.mns.ngo.data.ChatRead>>(emptyMap()) }
            LaunchedEffect(group.id) { source.watchChatReads(orgId, group.id).collect { r -> r.getOrNull()?.let { reads = it } } }
            val context = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(group.id, messages.size) {
                mv.mns.ngo.Notifications.seen(context, mv.mns.ngo.Notifications.chatTopic(orgId, group.id))
                if (messages.isNotEmpty()) source.markChatRead(orgId, group.id, me, myName)
            }
            ChatPage(group.name, pluralStringResource(R.plurals.messages_people, group.emails.size, group.emails.size), messages, me, group = true, busy, notice,
                stateOf = { null }, seenBy = { m -> MessageStatus.seenBy(m, reads) },
                onSend = { text, reply, done -> run({ source.sendChat(orgId, group.id, me, myName, text, actor, reply) }) { done() } },
                onBack = back, readBefore = readBefore)
        }
    }
}

private const val WRITE = "write"
private const val SETTINGS = "settings"

@Composable
internal fun MessagesHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

internal fun dayOf(at: Date?): String = at?.let { SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(it) }.orEmpty()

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
/** A message's clock time ("09:25"), shown in its bubble under the day's mark. */
internal fun clockOf(at: Date?): String = at?.let { SimpleDateFormat("HH:mm", Locale.ROOT).format(it) }.orEmpty()

/** When a message was sent, in full for one not of today ("15 Jan, 09:25"), as a screen reader says each bubble alone. */
internal fun whenSaidFully(at: Date?, now: Date = Date()): String = whenSaid(at, now).let { w -> if (w == clockOf(at)) w else "$w, ${clockOf(at)}" }

internal fun whenSaid(at: Date?, now: Date = Date()): String {
    if (at == null) return ""
    val day = SimpleDateFormat("yyyyMMdd", Locale.ROOT)
    return if (day.format(at) == day.format(now)) SimpleDateFormat("HH:mm", Locale.ROOT).format(at) else SimpleDateFormat("d MMM", Locale.getDefault()).format(at)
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

internal const val MESSAGES_COLOUR = 0xFF0B61A4.toInt()

/**
 * Everyone this person may start a chat with (email to name): the committees' people, and everyone with access when
 * the organisation lets them write beyond their committees (only then is the names list read).
 */
@Composable
internal fun rememberWritable(membership: Membership, me: String, myGroups: List<Group>, settings: MessageSettings,
                              privacy: Map<String, String>): List<Pair<String, String>> {
    val canSend = membership.can(Permission.SendMessages.id)
    val directory = rememberDirectory(membership.orgId, settings.anyone || canSend)
    return remember(myGroups, settings, canSend, privacy, directory) {
        MessageRules.writableTo(me, settings, canSend, myGroups, membership.position, privacy, directory.mapValues { it.value.name })
    }
}

@Composable
private fun rememberDirectory(orgId: String, widely: Boolean): Map<String, mv.mns.ngo.data.ChatName> {
    var directory by remember { mutableStateOf<Map<String, mv.mns.ngo.data.ChatName>>(emptyMap()) }
    LaunchedEffect(orgId, widely) { if (widely) ChatNamesSource().watch(orgId).collect { r -> r.getOrNull()?.let { directory = it } } else directory = emptyMap() }
    return directory
}

/**
 * What a person's page says about writing to them (owner, 2026-12-28): "Send a message" when this person may start a
 * chat with them, or why not: they do not use the app, or the organisation's settings do not let this person write to
 * them. Read only where those pages are shown, and only when the organisation lets this person write beyond their
 * committees (null otherwise: the page then says nothing about messages).
 */
class ChatReach(private val reachable: Map<String, Pair<String, String>>, private val withAccess: Set<String>,
                /** The records in People of the person looking: their own page offers no chat and says nothing about it. */
                private val mine: Set<String> = emptySet()) {
    sealed interface Offer {
        data class Write(val email: String, val name: String) : Offer
        data object NoApp : Offer
        data object NotAllowed : Offer
        /** One's own page (reviewer, build 306: it said one could not be written to). */
        data object Self : Offer
    }

    /** For someone whose records in People are [ids] (a member record, a record in another group). */
    fun offer(ids: List<String>): Offer = if (ids.any { it in mine }) Offer.Self
        else ids.firstNotNullOfOrNull { reachable[it] }?.let { (e, n) -> Offer.Write(e, n) }
        ?: if (ids.any { it in withAccess }) Offer.NotAllowed else Offer.NoApp
}

@Composable
fun rememberChatReach(membership: Membership, me: String, myGroups: List<Group>): ChatReach? {
    if (!membership.has(mv.mns.ngo.data.Feature.Messages)) return null
    val orgId = membership.orgId
    val source = remember { MessagesSource() }
    var settings by remember { mutableStateOf<MessageSettings?>(null) }
    var privacy by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(orgId) { source.watchSettings(orgId).collect { r -> r.getOrNull()?.let { settings = it } } }
    LaunchedEffect(orgId) { source.watchPrivacy(orgId).collect { r -> r.getOrNull()?.let { privacy = it } } }
    val known = settings ?: return null
    val widely = known.anyone || membership.can(Permission.SendMessages.id)
    val writable = rememberWritable(membership, me.lowercase(), myGroups, known, privacy)
    val directory = rememberDirectory(orgId, widely)
    if (!widely || directory.isEmpty()) return null
    return remember(directory, writable) { ChatReach(mv.mns.ngo.data.ChatNames.reachable(directory, writable), mv.mns.ngo.data.ChatNames.withAccess(directory),
        directory[me.trim().lowercase()]?.ids.orEmpty().toSet()) }
}

/** The line a person's page shows when they cannot be written to from it; null when they can, or nothing is known. */
@Composable
fun offerNote(offer: ChatReach.Offer?, name: String): String? = when (offer) {
    ChatReach.Offer.NoApp -> stringResource(R.string.person_no_app, name)
    ChatReach.Offer.NotAllowed -> stringResource(R.string.person_cannot_write, name)
    else -> null
}

/**
 * Messaging someone from their page, wherever that page is shown (owner, 2026-12-29: People shows its members list
 * inside, Access opens member pages, Members has its own: one person everywhere, so one source for all of them).
 * Provided once where the signed-in app is laid out ([LocalPersonChat]); a page reads it, nothing is passed along.
 */
class PersonChat(val reach: ChatReach, val open: @Composable (email: String, name: String, back: () -> Unit) -> Unit) {
    fun offer(ids: List<String>): ChatReach.Offer = reach.offer(ids)
}

val LocalPersonChat = androidx.compose.runtime.staticCompositionLocalOf<PersonChat?> { null }

/** "Online now" or "Last seen …", as a chat's heading and the new chat list say it; null when never seen. */
@Composable
private fun presenceWords(p: mv.mns.ngo.data.Presence, now: Date): String? = when {
    p.onlineAt(now.time) -> stringResource(R.string.access_online)
    p.at > 0 -> stringResource(R.string.access_last_seen, whenSaid(Date(p.at)))
    else -> null
}

/** How many of the people one may write to have their online status watched while choosing whom to write to. */
private const val NEW_CHAT_PRESENCE = 80
