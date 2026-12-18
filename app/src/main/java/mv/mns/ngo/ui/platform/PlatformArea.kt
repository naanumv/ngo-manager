package mv.mns.ngo.ui.platform

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.HistorySource
import mv.mns.ngo.data.OrgRequest
import mv.mns.ngo.data.OrgRequestsSource
import mv.mns.ngo.data.PlatformSource
import mv.mns.ngo.data.SignInList
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.history.HistoryList
import mv.mns.ngo.ui.history.HistoryScreen

/** Loads the organisations and runs the platform actions, each with a spoken result. */
@Composable
fun PlatformArea(
    source: PlatformSource,
    actor: Actor,
    onBack: () -> Unit,
    history: HistorySource = HistorySource(),
    signInList: SignInList = SignInList(),
    requestsSource: OrgRequestsSource = OrgRequestsSource()
) {
    var organisations by remember { mutableStateOf<PlatformList>(PlatformList.Loading) }
    // The platform page keeps which of its pages was open while another page (features, admins, history) is shown.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var busy by remember { mutableStateOf(false) }
    // Each result is shown next to what it is about: registering, or the list of organisations.
    var registerNotice by remember { mutableStateOf<Notice?>(null) }
    var listNotice by remember { mutableStateOf<Notice?>(null) }
    var requestNotice by remember { mutableStateOf<Notice?>(null) }
    var requests by remember { mutableStateOf<List<OrgRequest>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        source.watchOrganisations().collect { answer ->
            organisations = answer.fold(
                onSuccess = { PlatformList.Loaded(it) },
                onFailure = { PlatformList.Problem(messageForDatabaseError(it)) }
            )
        }
    }

    LaunchedEffect(reload) {
        requestsSource.watchWaiting().collect { answer -> answer.fold({ requests = it }, { requestNotice = Notice(messageForDatabaseError(it)) }) }
    }

    fun run(success: Int, show: (Notice?) -> Unit, action: suspend () -> ActionResult, onDone: () -> Unit = {}) {
        busy = true
        registerNotice = null
        listNotice = null
        requestNotice = null
        scope.launch {
            show(when (val result = action()) {
                ActionResult.Done -> { onDone(); Notice(success, isError = false) }
                is ActionResult.Problem -> Notice(result.message)
            })
            busy = false
        }
    }

    // The platform admins page and the platform history, each opened from the platform page.
    var adminsOpen by rememberSaveable { mutableStateOf(false) }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var backFrom by remember { mutableStateOf<String?>(null) }
    var admins by remember { mutableStateOf<List<String>?>(null) }
    var adminsNotice by remember { mutableStateOf<Notice?>(null) }
    var refusing by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(reload) { signInList.watchRefusing().collect { a -> a.getOrNull()?.let { refusing = it } } }
    // Once per phone: the platform admins are in the sign-in list too (those added in the console first).
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("sign_in_list", android.content.Context.MODE_PRIVATE)
        if (!prefs.getBoolean("platform", false)) {
            runCatching { source.listAdminsForSignIn(source.watchAdmins().first().getOrThrow()) }
                .onSuccess { prefs.edit().putBoolean("platform", true).apply() }
        }
    }
    LaunchedEffect(adminsOpen, reload) {
        if (adminsOpen) source.watchAdmins().collect { answer ->
            answer.fold({ admins = it }, { adminsNotice = Notice(messageForDatabaseError(it)) })
        }
    }
    if (adminsOpen) {
        val close = { adminsOpen = false; adminsNotice = null; backFrom = ADMINS }
        BackHandler(enabled = !busy, onBack = close)
        PlatformAdminsScreen(admins, actor.email, busy, adminsNotice,
            onAdd = { email, onDone -> run(R.string.platform_admin_added, { adminsNotice = it }, { source.addAdmin(email, actor) }, onDone) },
            onRemove = { email -> run(R.string.platform_admin_removed, { adminsNotice = it }, { source.removeAdmin(email, actor) }) },
            onBack = close)
        return
    }
    if (historyOpen) {
        var state by remember { mutableStateOf<HistoryList>(HistoryList.Loading) }
        LaunchedEffect(reload) {
            history.watchPlatform().collect { answer ->
                state = answer.fold({ HistoryList.Loaded(it) }, { HistoryList.Problem(messageForDatabaseError(it)) })
            }
        }
        val close = { historyOpen = false; backFrom = HISTORY }
        BackHandler(onBack = close)
        HistoryScreen(state, onReload = { reload++ }, onBack = close, platform = true)
        return
    }

    // The platform's own questions on the request to register an organisation (owner, 2026-12-18), live; the one open.
    var requestForm by remember { mutableStateOf(mv.mns.ngo.data.MemberForm(emptyList())) }
    LaunchedEffect(reload) { source.watchRequestForm().collect { a -> a.getOrNull()?.let { requestForm = it } } }
    var question by remember { mutableStateOf<mv.mns.ngo.data.FormField?>(null) }
    var questionOpen by rememberSaveable { mutableStateOf(false) }
    if (questionOpen) {
        val close = { questionOpen = false; backFrom = question?.let { "q-${it.id}" } }
        BackHandler(enabled = !busy, onBack = close)
        mv.mns.ngo.ui.members.FieldEditScreen(form = requestForm, existing = question, canMoveAnswers = false, busy = busy, notice = listNotice,
            onSave = { field ->
                val after = requestForm.copy(fields = requestForm.withField(field).fields)
                run(R.string.access_saved, { listNotice = it }, { source.saveRequestForm(requestForm, after, actor) }) {
                    questionOpen = false; backFrom = "q-${field.id}"
                }
            }, onCancel = close, forMembers = false)
        return
    }
    pages.SaveableStateProvider("platform") { PlatformScreen(
        organisations = organisations,
        busy = busy,
        registerNotice = registerNotice,
        listNotice = listNotice,
        onRegister = { name, owner, onDone ->
            run(R.string.org_registered, { registerNotice = it }, { source.register(name, owner, actor) }, onDone)
        },
        onSetPaused = { org, paused ->
            run(if (paused) R.string.org_paused_done else R.string.org_resumed_done, { listNotice = it },
                { source.setPaused(org, paused, actor) })
        },
        onReload = { organisations = PlatformList.Loading; reload++ },
        requests = requests,
        requestNotice = requestNotice,
        onApprove = { r -> run(R.string.org_request_approved, { requestNotice = it }, { source.register(r.name, r.email, actor, request = r) }) },
        onDecline = { r, reason -> run(R.string.org_request_declined, { requestNotice = it }, { source.decline(r, reason, actor) }) },
        onBack = onBack,
        // Each tick saved at once (owner, 2026-12-18: live).
        onFeature = { org, feature, on -> run(R.string.platform_features_saved, { listNotice = it }, { source.setFeature(org, feature, on, actor) }) },
        requestForm = requestForm,
        onQuestion = { listNotice = null; question = it; questionOpen = true },
        onAdmins = { listNotice = null; adminsOpen = true },
        onHistory = { historyOpen = true },
        // Back from the admins page or the history: focus returns to the button that opened it.
        backFrom = backFrom,
        refusing = refusing,
        onRefusing = { on ->
            run(if (on) R.string.platform_sign_in_on else R.string.platform_sign_in_off, { listNotice = it },
                { runCatching { signInList.setRefusing(on) }.fold({ ActionResult.Done }, { ActionResult.Problem(messageForDatabaseError(it)) }) }) {
                refusing = on
            }
        }
    ) }
}

internal const val ADMINS = "admins"
internal const val HISTORY = "history"
