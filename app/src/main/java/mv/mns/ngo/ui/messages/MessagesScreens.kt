package mv.mns.ngo.ui.messages

import mv.mns.ngo.ui.forWords
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import mv.mns.ngo.ui.inOwnDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.ChatMessage
import mv.mns.ngo.data.ChatRead
import mv.mns.ngo.data.MessageParts
import mv.mns.ngo.data.MessageRules
import mv.mns.ngo.data.MessageState
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken
import java.util.Date

/**
 * One chat in the list (owner, 2026-12-28: "like Telegram"): a private chat or a committee's, the newest first. [state]
 * is how one's own last message stands (private chats), [seen] how one's own last was seen in a committee.
 */
data class ChatEntry(
    val id: String,
    val name: String,
    val group: Boolean,
    val lastAt: Date?,
    val lastBy: String,
    val lastByName: String,
    val last: String,
    val newCount: Int,
    /** Online now, or when last seen (private chats, when known). */
    val online: Boolean = false,
    val lastSeen: Date? = null,
    val state: MessageState? = null
)

/**
 * Messages: one list of private and committee chats, the newest first, as Telegram (owner, 2026-12-28). Each row says
 * the name, online or last seen, how many new, and the last message with who said it and when, and how one's own
 * stands. "New chat" starts one with a person or opens a committee's.
 */
@Composable
internal fun MessagesListPage(entries: List<ChatEntry>?, me: String, canStart: Boolean, managesOrg: Boolean, notice: Notice?, returnTo: String?,
                              onOpen: (ChatEntry) -> Unit, onNew: () -> Unit, onSettings: () -> Unit, onBack: () -> Unit) {
    val open = stringResource(R.string.messages_open)
    ClassicPage(top = { MessagesHeading(stringResource(R.string.messages_heading)) }, rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), error = it.isError, live = true)) }
        if (canStart) add(ClassicRow.Action(NEW, stringResource(R.string.messages_new_chat), ClassicRow.FILLED, onClick = onNew))
        when {
            entries == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            entries.isEmpty() -> add(ClassicRow.Line("none", stringResource(if (canStart) R.string.messages_none_write else R.string.messages_none), tone = ClassicRow.EMPTY))
            // A person by their initials, a committee by its sign; how many are new and when at a glance (reviewer,
            // 2026-12-28 and 30). The words said stay the detail's, which already holds them.
            else -> entries.forEach { e -> add(ClassicRow.Item(e.id, e.name, entrySaid(e, me), open,
                if (e.group) R.drawable.ic_tool_groups else R.drawable.ic_tool_messages, if (e.newCount > 0) MESSAGES_COLOUR else 0,
                initials = if (e.group) null else initialsOf(e.name), count = e.newCount, time = e.lastAt?.let { whenSaid(it) }) { onOpen(e) }) }
        }
        if (managesOrg) add(ClassicRow.Action(SETTINGS_ROW, stringResource(R.string.messages_settings), ClassicRow.QUIET, onClick = onSettings))
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), ClassicRow.QUIET, onClick = onBack))
    }, focusId = returnTo)
}

/** "Aminath Ali" → "AA"; one name → its first letter; Thaana names as written (their first letters). */
internal fun initialsOf(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { w ->
        when (w.size) { 0 -> "?"; 1 -> w[0].take(1); else -> w.first().take(1) + w.last().take(1) }
    }

/** "Last seen 9:25. 1 new message. Hello, how are you? Received 9:25", or one's own: "You: Thanks. Sent 9:30, seen". */
@Composable
internal fun entrySaid(e: ChatEntry, me: String): String = listOfNotNull(
    if (e.group) null else if (e.online) stringResource(R.string.access_online) else e.lastSeen?.let { stringResource(R.string.access_last_seen, whenSaid(it)) },
    e.newCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.messages_new_count, it, it) },
    when {
        e.last.isEmpty() -> stringResource(if (e.group) R.string.messages_group_chat_detail else R.string.messages_chat_empty)
        e.lastBy == me -> stringResource(R.string.messages_you_said, e.last)
        e.group -> stringResource(R.string.inventory_holder_line, e.lastByName, e.last)
        else -> e.last
    },
    e.lastAt?.let { at ->
        // "Sent 09:57, Delivered"; only sent, it is said once (owner's recording, build 305: "Sent 09:57, Sent").
        if (e.lastBy == me) listOfNotNull(stringResource(R.string.messages_sent_at, whenSaid(at)),
            e.state?.takeIf { it != MessageState.SENT }?.let { stateSaid(it) }).joinToString(", ")
        else stringResource(R.string.messages_received_at, whenSaid(at))
    }
).let(::sentences)

/**
 * Parts said one after another, each ended once: "Where are you?" is not followed by another dot (screen readers say
 * every mark).
 */
internal fun sentences(parts: List<String>): String = parts.filter { it.isNotBlank() }.fold("") { said, part ->
    when {
        said.isEmpty() -> part.trim()
        said.last() in ".?!؟" -> "$said ${part.trim()}"
        else -> "$said. ${part.trim()}"
    }
}

@Composable
internal fun stateSaid(s: MessageState): String = stringResource(when (s) {
    MessageState.SENDING -> R.string.messages_state_sending
    MessageState.SENT -> R.string.messages_state_sent
    MessageState.DELIVERED -> R.string.messages_state_delivered
    MessageState.SEEN -> R.string.messages_state_seen
})

/** A new chat: one's committees' chats first, then everyone one may write to, by name. */
@Composable
internal fun NewChatPage(groups: List<Pair<String, String>>, people: List<Pair<String, String>>, onGroup: (String) -> Unit,
                         onPerson: (Pair<String, String>) -> Unit, onBack: () -> Unit,
                         /** Online or last seen, when known (as the chats list shows it). */
                         statusOf: @Composable (String) -> String? = { null }) {
    val open = stringResource(R.string.messages_open)
    ClassicPage(top = { MessagesHeading(stringResource(R.string.messages_new_chat)) }, rows = buildList {
        if (groups.isNotEmpty()) {
            add(ClassicRow.Heading("h-groups", stringResource(R.string.messages_new_chat_groups)))
            groups.forEach { (id, name) -> add(ClassicRow.Item("g-$id", name, null, open, R.drawable.ic_tool_groups, MESSAGES_COLOUR) { onGroup(id) }) }
        }
        if (people.isNotEmpty()) {
            add(ClassicRow.Heading("h-people", stringResource(R.string.messages_new_chat_people)))
            people.forEach { p -> add(ClassicRow.Item("p-${p.first}", p.second, statusOf(p.first), stringResource(R.string.messages_write_to), R.drawable.ic_nav_me, initials = initialsOf(p.second)) { onPerson(p) }) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.messages_back), ClassicRow.QUIET, onClick = onBack))
    })
}

/**
 * A chat, as a messaging app (owner, 2026-12-28): one's own on the right in colour, others' on the left with their
 * name in a committee chat, each a bubble with its time and, one's own, how it stands. Each message is one stop for a
 * screen reader; a tap opens its options (Reply, Copy, Call or Open what it holds, who has seen it). A reply shows
 * what it answers. [subtitle]: online or last seen, or how many people.
 */
@Composable
internal fun ChatPage(
    title: String, subtitle: String?, messages: List<ChatMessage>, me: String, group: Boolean, busy: Boolean, notice: Notice?,
    stateOf: (ChatMessage) -> MessageState?, seenBy: (ChatMessage) -> List<ChatRead>?,
    onSend: (String, ChatMessage?, () -> Unit) -> Unit, onBack: () -> Unit,
    /** When this person had last read the chat before opening it: the messages after it are marked new. */
    readBefore: Date? = null
) {
    var text by rememberSaveable { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var chosen by remember { mutableStateOf<ChatMessage?>(null) }
    var backTo by remember { mutableStateOf<String?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    val youWord = stringResource(R.string.messages_you)
    // After choosing Reply, the box gets the focus, ready to write the answer.
    val boxFocus = remember { mv.mns.ngo.ui.InputFocus() }
    LaunchedEffect(backTo, turn) { if (backTo == "box") boxFocus.request() }
    // A message arriving while the chat is open is said at once, as in any messaging app; one's own is not.
    val view = LocalView.current
    var count by remember { mutableStateOf<Int?>(null) }
    val arrived = stringResource(R.string.messages_arrived)
    LaunchedEffect(messages.size) {
        val before = count
        if (before != null && messages.size > before) messages.drop(before).filter { it.by != me }.forEach { m ->
            view.announceForAccessibility(arrived.format(m.byName.ifBlank { m.by }, m.text))
        }
        count = messages.size
    }
    chosen?.let { m ->
        MessageOptionsPage(m, m.by == me, if (m.by == me) stateOf(m) else null, seenBy(m),
            onReply = { replyTo = m; chosen = null; backTo = "box"; turn++ },
            onBack = { chosen = null; backTo = m.id; turn++ })
        return
    }
    val today = stringResource(R.string.messages_today)
    val yesterday = stringResource(R.string.messages_yesterday)
    // As messaging apps are laid out (reviewer, 2026-12-29 and 30): the way back at the top, as on the chats list, then
    // whose chat it is; the messages scrolling on their own, newest at the bottom; the box with its round send button
    // kept at the bottom of the screen (right above the keyboard when it is open), never partway up under the messages.
    val top: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(horizontal = 4.dp)) {
            TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_action_back), contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.messages_back), style = MaterialTheme.typography.titleMedium)
            }
            Text(title, style = MaterialTheme.typography.headlineMedium.forWords(title), modifier = Modifier.semantics { heading() })
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    // The first message that came since this person last read the chat, decided once when it opens (reviewer: unread
    // indicators), marked "New messages" and where the chat opens, as messaging apps do; none: it opens at the newest.
    var firstNew by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf(false) }
    val rows = chatRows(messages, if (opened) firstNew else null, notice != null)
    // Opened at the first new message or the newest; a message arriving moves the list to it only when the newest was
    // already in view, so reading back through older messages is never interrupted.
    LaunchedEffect(messages.size) {
        if (messages.isEmpty()) return@LaunchedEffect
        if (!opened) {
            firstNew = messages.firstOrNull { m -> m.by != me && readBefore != null && m.at?.after(readBefore) == true }?.id
            opened = true
            val at = firstNew?.let { id -> chatRows(messages, id, notice != null).indexOfFirst { it == "new-line" } }
            if (at != null && at >= 0) { list.scrollToItem(at); backTo = firstNew; turn++ }
            else list.scrollToItem(rows.size - 1)
            return@LaunchedEffect
        }
        val lastShown = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        val total = list.layoutInfo.totalItemsCount
        if (total == 0 || lastShown >= total - 3) list.scrollToItem(maxOf(0, list.layoutInfo.totalItemsCount - 1))
    }
    mv.mns.ngo.ui.PageFrame(top) { modifier ->
        Column(modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth(), state = list,
                verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)) {
                val byId = messages.associateBy { it.id }
                rows.forEach { key ->
                    when {
                        key == "notice" -> notice?.let { n -> item(key) { StatusText(n.spoken(), n.isError) } }
                        key == "empty" -> item(key) {
                            Text(stringResource(R.string.messages_chat_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                        // Each day marked once, as chats do: Today, Yesterday, or its date.
                        key.startsWith("day-") -> item(key) {
                            val first = messages.first { "day-" + dayOf(it.at) == key }
                            Text(daySaid(first.at, today, yesterday), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), textAlign = TextAlign.Center)
                        }
                        key == "new-line" -> item(key) { NewMessagesLine(messages.count { m -> m.by != me && readBefore != null && m.at?.after(readBefore) == true }) }
                        else -> byId[key]?.let { m ->
                            item(m.id) {
                                Bubble(m, m.by == me, if (m.by == me) youWord else m.byName.ifBlank { m.by }, group,
                                    if (m.by == me) stateOf(m) else null, if (m.by == me) seenBy(m)?.size else null,
                                    focus = backTo == m.id, turn = turn) { chosen = m }
                            }
                        }
                    }
                }
            }
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                replyTo?.let { r ->
                    // What the next message answers, said before the box; and a way to leave it.
                    Text(stringResource(R.string.messages_replying, r.byName.ifBlank { r.by }, r.text), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                    TextButton(onClick = { replyTo = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.messages_cancel_reply)) }
                }
                val send = { val t = text.trim(); if (t.isNotEmpty()) onSend(t, replyTo) { text = ""; replyTo = null } }
                // A message that could not go stays in the box, said so beside it with a way to send it again (reviewer,
                // 2026-12-28: a failed send and a predictable retry).
                if (notice?.isError == true && text.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { StatusText(stringResource(R.string.messages_not_sent), isError = true) }
                    TextButton(onClick = send, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.messages_send_again)) }
                }
                // Near the most a message holds, how much is left (nothing is cut off unsaid).
                val left = MessageRules.MOST_TEXT - text.length
                if (left <= CHARACTERS_WARNED) Text(pluralStringResource(R.plurals.messages_characters_left, left, left),
                    style = MaterialTheme.typography.labelLarge, color = if (left == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // A long message grows the box up to a few lines, then scrolls inside it, so the list keeps its room.
                    Box(Modifier.weight(1f).heightIn(max = 220.dp)) {
                        TextInput(text, { text = it.take(MessageRules.MOST_TEXT) }, stringResource(R.string.messages_box), kind = InputKind.Lines, focus = boxFocus)
                    }
                    // Round, beside the box, as messaging apps have it; named "Send" for screen readers, greyed until there is text.
                    FilledIconButton(onClick = send, enabled = !busy && text.isNotBlank(), modifier = Modifier.padding(bottom = 4.dp).size(56.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.messages_send))
                    }
                }
            }
        }
    }
}

/**
 * The order of a chat's rows, as keys: the notice, the empty line, each day's mark, "new-line" before [firstNew], and
 * each message by its id. One list for drawing and for finding where the chat opens.
 */
internal fun chatRows(messages: List<ChatMessage>, firstNew: String?, withNotice: Boolean): List<String> = buildList {
    if (withNotice) add("notice")
    if (messages.isEmpty()) add("empty")
    var lastDay = ""
    messages.forEach { m ->
        val day = dayOf(m.at)
        if (day.isNotEmpty() && day != lastDay) { lastDay = day; add("day-$day") }
        if (m.id == firstNew) add("new-line")
        add(m.id)
    }
}

/** "3 new messages", across the chat between those read and those not, as messaging apps mark them. */
@Composable
private fun NewMessagesLine(count: Int) {
    val colours = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).heightIn(min = 1.dp, max = 1.dp).background(colours.primary))
        Text(pluralStringResource(R.plurals.messages_new_count, count, count), style = MaterialTheme.typography.labelLarge,
            color = colours.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp))
        Box(Modifier.weight(1f).heightIn(min = 1.dp, max = 1.dp).background(colours.primary))
    }
}

/**
 * One message as a bubble, read in one swipe: "You: Thanks. 11:04. Seen", with what it answers first. Double tap opens
 * its options.
 */
@Composable
private fun Bubble(m: ChatMessage, mine: Boolean, who: String, group: Boolean, state: MessageState?, seen: Int?, focus: Boolean, turn: Int, onOptions: () -> Unit) {
    val reply = if (m.replyTo.isNotEmpty()) stringResource(R.string.messages_reply_said, m.replyName, m.replyText) else null
    val standing = state?.let { stateSaid(it) } ?: seen?.takeIf { group }?.let { pluralStringResource(R.plurals.messages_seen_by, it, it) }
    val said = sentences(listOfNotNull(reply, stringResource(R.string.inventory_holder_line, who, m.text), whenSaidFully(m.at), standing))
    val optionsWord = stringResource(R.string.messages_options)
    val colours = MaterialTheme.colorScheme
    val focuser = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(focus, turn) { if (focus) runCatching { focuser.requestFocus() } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 320.dp)
                .padding(start = if (mine) 40.dp else 0.dp, end = if (mine) 0.dp else 40.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp))
                .background(if (mine) colours.primaryContainer else colours.surfaceContainerHigh)
                .focusRequester(focuser)
                .clickable(onClickLabel = optionsWord, onClick = onOptions)
                .clearAndSetSemantics { contentDescription = said; onClick(optionsWord) { onOptions(); true } }
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (group && !mine) Text(who, style = MaterialTheme.typography.labelLarge.inOwnDirection(), color = colours.primary, fontWeight = FontWeight.SemiBold)
            if (m.replyTo.isNotEmpty()) Row(Modifier.padding(vertical = 4.dp)) {
                Box(Modifier.width(3.dp).heightIn(min = 36.dp).background(colours.primary))
                Column(Modifier.padding(start = 8.dp)) {
                    Text(m.replyName, style = MaterialTheme.typography.labelMedium.inOwnDirection(), color = colours.primary)
                    Text(m.replyText, style = MaterialTheme.typography.bodySmall.inOwnDirection(), maxLines = 2, overflow = TextOverflow.Ellipsis, color = colours.onSurfaceVariant)
                }
            }
            Text(m.text, style = MaterialTheme.typography.bodyLarge.inOwnDirection(), color = if (mine) colours.onPrimaryContainer else colours.onSurface)
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                // The clock time: the day is marked above the day's first message, as messaging apps show it.
                Text(clockOf(m.at), style = MaterialTheme.typography.labelSmall, color = colours.onSurfaceVariant)
                standing?.let { Text("  " + ticks(state, seen), style = MaterialTheme.typography.labelSmall, color = if (state == MessageState.SEEN) TICK_SEEN else colours.onSurfaceVariant) }
            }
        }
    }
}

/** The small marks after one's own message's time, as messaging apps show them (screen readers hear the words). */
private fun ticks(state: MessageState?, seen: Int?): String = when (state) {
    MessageState.SENDING -> "⏱"
    MessageState.SENT -> "✓"
    MessageState.DELIVERED, MessageState.SEEN -> "✓✓"
    null -> if ((seen ?: 0) > 0) "✓✓ $seen" else "✓"
}

/**
 * A message's options: the message itself, Reply, Copy, Call or copy each phone number, Open or copy each link, and
 * how it stands (private) or who has seen it (committee), each a row of its own.
 */
@Composable
internal fun MessageOptionsPage(m: ChatMessage, mine: Boolean, state: MessageState?, seenBy: List<ChatRead>?, onReply: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf<String?>(null) }
    val copiedWord = stringResource(R.string.messages_copied)
    fun copy(text: String) { copyText(context, text); copied = copiedWord }
    ClassicPage(top = { MessagesHeading(stringResource(R.string.messages_options)) }, rows = buildList {
        add(ClassicRow.Action(mv.mns.ngo.ui.BACK, stringResource(R.string.messages_back_to_chat), onClick = onBack))
        copied?.let { add(ClassicRow.Line("copied", it, live = true)) }
        add(ClassicRow.Line("text", sentences(listOf(stringResource(R.string.inventory_holder_line, if (mine) stringResource(R.string.messages_you) else m.byName.ifBlank { m.by }, m.text), whenSaid(m.at)))))
        add(ClassicRow.Action("reply", stringResource(R.string.messages_reply), ClassicRow.FILLED, onClick = onReply))
        add(ClassicRow.Action("copy", stringResource(R.string.messages_copy), ClassicRow.OUTLINED) { copy(m.text) })
        MessageParts.phones(m.text).forEach { p ->
            add(ClassicRow.Action("call-$p", stringResource(R.string.messages_call, p), ClassicRow.OUTLINED) {
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + p.filter { it.isDigit() || it == '+' }))) }
            })
            add(ClassicRow.Action("copy-$p", stringResource(R.string.messages_copy_number, p), ClassicRow.QUIET) { copy(p) })
        }
        MessageParts.links(m.text).forEach { l ->
            add(ClassicRow.Action("open-$l", stringResource(R.string.messages_open_link, l), ClassicRow.OUTLINED) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(if (l.startsWith("www.", true)) "https://$l" else l))) }
            })
            add(ClassicRow.Action("copy-$l", stringResource(R.string.messages_copy_link, l), ClassicRow.QUIET) { copy(l) })
        }
        state?.let { add(ClassicRow.Line("state", stateSaid(it))) }
        // What the small marks beside one's messages mean (reviewer, 2026-12-30), said where one looks at how a message stands.
        if (mine) add(ClassicRow.Line("ticks", stringResource(R.string.messages_ticks_meaning)))
        seenBy?.let { readers ->
            add(ClassicRow.Heading("h-seen", if (readers.isEmpty()) stringResource(R.string.messages_seen_by_none)
                else pluralStringResource(R.plurals.messages_seen_by, readers.size, readers.size)))
            readers.forEach { r -> add(ClassicRow.Line("seen-${r.email}", stringResource(R.string.inventory_holder_line, r.name.ifBlank { r.email }, whenSaid(r.at)))) }
        }
    })
}

private fun copyText(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText("message", text))
}

private const val NEW = "new"
/** How near the most a message holds the box starts saying how much is left. */
private const val CHARACTERS_WARNED = 200
private const val SETTINGS_ROW = "settings"
private val TICK_SEEN = Color(0xFF1E88E5)
