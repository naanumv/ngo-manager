package mv.mns.ngo.ui

import mv.mns.ngo.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

// Shared building blocks, so every screen behaves the same for TalkBack and large text.
// Nothing here has a fixed height: rows grow with the phone's font and display size.

/**
 * A full screen: one scrolling column, clear of the status bar, navigation bar and keyboard, and
 * capped in width on tablets. Scrolling as one column means very large text or display size never
 * cuts anything off.
 */
/**
 * Closes the keyboard when a page is shown (owner, 2026-12-06: after entering a mark and Done, the list of students
 * came back with the keyboard still open and no field to type in). A field the page itself focuses opens it again.
 */
@Composable
internal fun CloseKeyboardOnShow() {
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(Unit) {
        view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
    }
}

@Composable
fun Page(
    /**
     * Kept in place above the scrolling part: the page's heading and its main action (like Add),
     * reachable at once from anywhere on the page, as in Gmail or Telegram.
     */
    top: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    CloseKeyboardOnShow()
    PageFrame(top) { modifier ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = if (top != null) 16.dp else 24.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                content = content
            )
        }
    }
}

/**
 * Every page's frame: the page's colours, clear of the status bar, navigation bar and keyboard, the part kept in place
 * at the top ([top]: the heading and the main action), and the page's [body] under it, given the modifier that fills
 * the rest of the screen.
 *
 * The top part never takes more than [TOP_SHARE] of the screen; longer, it scrolls on its own (owner, 2026-12-12: a
 * notice with a long Dhivehi title filled the whole screen, leaving no room for its text and its buttons, which could
 * not be reached).
 */
@Composable
internal fun PageFrame(top: (@Composable ColumnScope.() -> Unit)?,
                       /**
                        * Kept in view right above the body, never scrolled away with [top] (reviewer, 2026-12-21: with the
                        * keyboard open, the room for the top shrank and the search box ended up below its visible part,
                        * under the list). For what is typed into while the list below changes: a page's search.
                        */
                       pinned: (@Composable ColumnScope.() -> Unit)? = null,
                       body: @Composable ColumnScope.(Modifier) -> Unit) {
    // A plain coloured background, not Material's Surface: Surface marks a reading group, and
    // screen readers other than TalkBack (Jieshuo) then read its parts out of order.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val topMost = maxHeight * TOP_SHARE
                Column(Modifier.fillMaxSize()) {
                    if (top != null) {
                        // Scrolls only when it is longer than its room: otherwise it is not a scrolling part at all.
                        val topScroll = rememberScrollState()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().heightIn(max = topMost)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .verticalScroll(topScroll, enabled = topScroll.maxValue in 1 until Int.MAX_VALUE)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                                content = top
                            )
                        }
                    }
                    if (pinned != null) Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 16.dp).padding(bottom = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(), content = pinned)
                    }
                    body(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

/** The most of the screen the part kept at the top may take. */
private const val TOP_SHARE = 0.4f

/**
 * Takes the phone's notifications about [topic] (see [mv.mns.ngo.Notifications.topicOf]) away when this is shown: what
 * they are about is seen now, so they and the app's badge do not stay behind (owner, 2026-12-12).
 */
@Composable
fun SeenHere(topic: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(topic) { mv.mns.ngo.Notifications.seen(context, topic) }
}

/** A short status for the person: an error (shown in the error colour) or plain news. */
data class Notice(val text: Int, val isError: Boolean = true, val args: List<String> = emptyList(), val field: String? = null)

/** The notice's words, with any names or values filled in. */
@Composable
fun Notice.spoken(): String = stringResource(text, *args.toTypedArray())

/**
 * A status line TalkBack reads automatically when it appears or changes. An error sits on a soft red card with its sign
 * (2026-12-12 design pass), as the lists show problems; its words say what it is.
 */
@Composable
fun StatusText(text: String, isError: Boolean, modifier: Modifier = Modifier,
               /** False for words that change while someone types, which would talk over their typing (2026-11-17 review). */
               live: Boolean = true) {
    val spoken = if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
    if (!isError) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.then(spoken))
        return
    }
    val c = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.errorContainer)
            .border(if (mv.mns.ngo.ui.Display.highContrast) 2.dp else 1.dp, c.onErrorContainer, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_tone_error), contentDescription = null, tint = c.onErrorContainer,
            modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = c.onErrorContainer, modifier = Modifier.weight(1f).then(spoken))
    }
}

/** A section title. A real heading, so TalkBack's heading navigation jumps between sections. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/** A rounded group of rows. */
@Composable
fun Section(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Panel(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier,
        content = content
    )
}

/**
 * A coloured, rounded area that looks like a Material card but is not a reading group. Material's
 * Card and Surface mark a reading group, and Jieshuo then read the last line of the group first
 * and again at the end (tested 2026-10-19). Use this, never Card or Surface, for containers.
 */
@Composable
fun Panel(
    color: Color,
    contentColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(modifier.fillMaxWidth().clip(shape).background(color, shape), content = content)
    }
}

/**
 * Lines shown together (for example an email and what that person can do) that every screen reader
 * reads as one item. Merging the lines as a group is not enough: Jieshuo then reads the group and
 * each line again (tested 2026-10-20). Here the lines are replaced by one description with no parts.
 * Not for buttons: a clickable row is already read as one item.
 */
fun Modifier.readAsOne(vararg lines: String?): Modifier =
    clearAndSetSemantics { contentDescription = lines.filterNot { it.isNullOrBlank() }.joinToString(". ") }

/** A row with a decorative icon and text: the icon is silent, so only the text is read. */
@Composable
fun InfoRow(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/**
 * A choice that can be ticked: a real checkbox for screen readers ("Manage access, checkbox, not
 * checked"), with the whole row as the tap target and an optional explanation read with it.
 */
@Composable
fun CheckRow(title: String, description: String?, checked: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier,
             onChange: (Boolean) -> Unit) {
    // Said as its own state: when it changes, screen readers say only "Checked" or "Not checked" at once, instead of
    // reading the whole row again first (owner, 2026-11-08). Still read with the row when moving onto it.
    val state = stringResource(if (checked) R.string.state_checked else R.string.state_not_checked)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .semantics { stateDescription = state }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * A question asked before something that cannot be undone, in Android's own dialog, as the app's lists use (independent
 * review, 2026-11-17: Material's dialog grouped its words differently for screen readers). Shown while composed.
 */
@Composable
fun ConfirmDialog(title: String, body: String, yes: String, no: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val yesNow = androidx.compose.runtime.rememberUpdatedState(onYes)
    val dismissNow = androidx.compose.runtime.rememberUpdatedState(onDismiss)
    androidx.compose.runtime.DisposableEffect(title, body) {
        val dialog = Dialogs.builder(context)
            .setTitle(title)
            .setMessage(body)
            .setPositiveButton(yes) { _, _ -> yesNow.value() }
            .setNegativeButton(no) { _, _ -> dismissNow.value() }
            .setOnCancelListener { dismissNow.value() }
            .show()
        onDispose { dialog.dismiss() }
    }
}
