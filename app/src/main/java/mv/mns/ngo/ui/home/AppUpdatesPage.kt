package mv.mns.ngo.ui.home

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import mv.mns.ngo.AppUpdates
import mv.mns.ngo.R
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow

/**
 * Updating the app (owner, 2026-12-07: as MNS TTS does, so APKs need not be shared by hand). [full]: Settings, App
 * updates, with the version this phone has, Check for updates and Get it in Telegram; otherwise Home's few lines, only
 * while a newer version waits. Updating opens the MNS Technologies bot, which sends the published version; opened
 * there, Android's own installer updates the app (owner, 2026-12-07: the app never installs anything itself).
 */
@Composable
internal fun appUpdateRows(full: Boolean): List<ClassicRow> {
    val context = LocalContext.current
    val info by AppUpdates.available.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val noConnection = stringResource(R.string.update_no_connection)
    val found = stringResource(R.string.update_found)
    val noTelegram = stringResource(R.string.update_no_telegram)
    fun openTelegram() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdates.TELEGRAM_LINK)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { said = noTelegram }
    }
    val waiting = info
    return buildList {
        if (!full && waiting == null) return@buildList
        if (full) add(ClassicRow.Line("u-have", stringResource(R.string.update_you_have, AppUpdates.installedName(context))))
        if (waiting != null) {
            add(ClassicRow.Heading("u-ready", stringResource(if (waiting.important) R.string.update_title_important else R.string.update_title)))
            val size = if (waiting.size > 0) stringResource(R.string.update_size, (waiting.size + 524_288) / 1_048_576) else ""
            add(ClassicRow.Line("u-version", listOf(stringResource(R.string.update_ready, waiting.versionName), size).filter { it.isNotBlank() }.joinToString(" ")))
            if (waiting.notes.isNotBlank()) add(ClassicRow.Line("u-notes", stringResource(R.string.update_whats_new, waiting.notes)))
        } else if (checked) add(ClassicRow.Line("u-newest", stringResource(R.string.update_newest)))
        said?.let { add(ClassicRow.Line("u-said", it, live = true)) }
        if (waiting != null) {
            add(ClassicRow.Action("u-update", stringResource(R.string.update_now), ClassicRow.FILLED) { said = null; openTelegram() })
            add(ClassicRow.Line("u-how", stringResource(R.string.update_how)))
        }
        if (full) {
            add(ClassicRow.Action("u-check", stringResource(R.string.update_check), enabled = !busy) {
                busy = true; said = null
                scope.launch {
                    val ok = AppUpdates.check(context)
                    checked = ok
                    said = if (!ok) noConnection else if (AppUpdates.available.value != null) found else null
                    busy = false
                }
            })
            // The published version again (a phone changed, say), when no newer one waits.
            if (waiting == null) add(ClassicRow.Action("u-telegram", stringResource(R.string.update_telegram)) { said = null; openTelegram() })
            add(ClassicRow.Line("u-kept", stringResource(R.string.update_kept)))
        }
    }
}

/** Settings, App updates. */
@Composable
internal fun AppUpdatesPage(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val rows = appUpdateRows(full = true) + ClassicRow.Action("u-back", stringResource(R.string.settings_back), onClick = onBack)
    ClassicPage(top = { PageHeading(stringResource(R.string.update_heading)) }, rows = rows)
}
