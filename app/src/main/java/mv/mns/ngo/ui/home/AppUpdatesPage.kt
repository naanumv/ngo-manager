package mv.mns.ngo.ui.home

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import mv.mns.ngo.AppUpdates
import mv.mns.ngo.Languages
import mv.mns.ngo.R
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow

/**
 * Updating the app (owner, 2026-12-07: as MNS TTS does, so APKs need not be shared by hand). [full]: Settings, App
 * updates, with the version this phone has, Check for updates and Get it in Telegram; otherwise Home's few lines, only
 * while a newer version waits. Update now downloads and installs in the app (owner, 2026-12-20; see [AppUpdates]):
 * the first time, Android's own screen asks to allow it, and updating goes on by itself when the person comes back
 * allowed. Telegram stays as another way.
 */
@Composable
internal fun appUpdateRows(full: Boolean): List<ClassicRow> {
    val context = LocalContext.current
    val info by AppUpdates.available.collectAsState()
    val step by AppUpdates.step.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    // Sent to Android's "Install unknown apps" screen; updating starts when the person comes back having allowed it.
    var askedToAllow by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val noConnection = stringResource(R.string.update_no_connection)
    val found = stringResource(R.string.update_found)
    val noTelegram = stringResource(R.string.update_no_telegram)
    fun openTelegram() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdates.TELEGRAM_LINK)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { said = noTelegram }
    }
    // Android's installer, opened from this page; its answer comes back here (closed without installing, or
    // nothing, because Android closes the app once the update is installed).
    val installer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { AppUpdates.installerClosed() }
    fun openInstaller(file: java.io.File) {
        AppUpdates.installerOpened()
        runCatching { installer.launch(AppUpdates.installerFor(context, file)) }.onFailure { AppUpdates.installerMissing() }
    }
    fun updateNow() {
        val waiting = info ?: return
        said = null
        // Downloaded already: Android's installer again, without downloading again.
        (step as? AppUpdates.Step.Ready)?.let { openInstaller(it.file); return }
        AppUpdates.clearStep()
        if (AppUpdates.canInstall(context)) { askedToAllow = false; AppUpdates.update(context, waiting); return }
        askedToAllow = true
        runCatching {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (askedToAllow && AppUpdates.canInstall(context)) info?.let { askedToAllow = false; AppUpdates.update(context, it) }
        }
    }
    // Android's installer opens from this page, which the person is looking at, as soon as the file is ready.
    val ready = step as? AppUpdates.Step.Ready
    LaunchedEffect(ready?.file) { if (ready != null && !ready.closed) openInstaller(ready.file) }
    val waiting = info
    // Only while downloading: once downloaded, "Update now" opens Android's installer again, so the person is never
    // left with a button that cannot be used.
    val underWay = step is AppUpdates.Step.Downloading
    return buildList {
        if (!full && waiting == null) return@buildList
        if (full) add(ClassicRow.Line("u-have", stringResource(R.string.update_you_have, AppUpdates.installedName(context))))
        if (waiting != null) {
            add(ClassicRow.Heading("u-ready", stringResource(if (waiting.important) R.string.update_title_important else R.string.update_title)))
            val size = if (waiting.size > 0) stringResource(R.string.update_size, (waiting.size + 524_288) / 1_048_576) else ""
            add(ClassicRow.Line("u-version", listOf(stringResource(R.string.update_ready, waiting.versionName), size).filter { it.isNotBlank() }.joinToString(" ")))
            val notes = waiting.notesIn(Languages.current())
            if (notes.isNotBlank()) add(ClassicRow.Line("u-notes", stringResource(R.string.update_whats_new, notes)))
        } else if (checked) add(ClassicRow.Line("u-newest", stringResource(R.string.update_newest)))
        said?.let { add(ClassicRow.Line("u-said", it, live = true)) }
        if (waiting != null) {
            // One line, said as it changes: how far the download is, what Android asks now, or what went wrong.
            when (val now = step) {
                // While downloading, how far it is is said on the button itself.
                is AppUpdates.Step.Downloading -> null
                is AppUpdates.Step.Ready -> stringResource(if (now.closed) R.string.update_failed_installer else R.string.update_confirm)
                is AppUpdates.Step.Failed -> stringResource(when (now.problem) {
                    AppUpdates.Problem.NETWORK -> R.string.update_failed_network
                    AppUpdates.Problem.DAMAGED -> R.string.update_failed_damaged
                    AppUpdates.Problem.NOT_GENUINE -> R.string.update_failed_genuine
                    AppUpdates.Problem.INSTALLER -> R.string.update_failed_installer
                })
                AppUpdates.Step.Idle -> if (askedToAllow && !AppUpdates.canInstall(context)) stringResource(R.string.update_allow) else null
            }?.let { add(ClassicRow.Line("u-step", it, error = step is AppUpdates.Step.Failed || (step as? AppUpdates.Step.Ready)?.closed == true, live = true)) }
            // The button says what is happening: "Update now", or how far the download is (owner, 2026-12-21: while
            // downloading it should not say Update).
            val downloading = step as? AppUpdates.Step.Downloading
            add(ClassicRow.Action("u-update", if (downloading != null) stringResource(R.string.update_downloading, downloading.percent)
                else stringResource(R.string.update_install), ClassicRow.FILLED, enabled = !underWay) { updateNow() })
            add(ClassicRow.Line("u-how", stringResource(R.string.update_install_how)))
            add(ClassicRow.Action("u-telegram", stringResource(R.string.update_telegram)) { said = null; openTelegram() })
        }
        if (full) {
            add(ClassicRow.Action("u-check", stringResource(R.string.update_check), enabled = !busy && !underWay) {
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
