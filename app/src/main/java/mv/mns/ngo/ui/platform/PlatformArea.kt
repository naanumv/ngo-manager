package mv.mns.ngo.ui.platform

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.PlatformSource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice

/** Loads the organisations and runs the platform actions, each with a spoken result. */
@Composable
fun PlatformArea(source: PlatformSource, actor: Actor, onBack: () -> Unit) {
    var organisations by remember { mutableStateOf<PlatformList>(PlatformList.Loading) }
    var busy by remember { mutableStateOf(false) }
    // Each result is shown next to what it is about: registering, or the list of organisations.
    var registerNotice by remember { mutableStateOf<Notice?>(null) }
    var listNotice by remember { mutableStateOf<Notice?>(null) }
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

    fun run(success: Int, show: (Notice?) -> Unit, action: suspend () -> ActionResult, onDone: () -> Unit = {}) {
        busy = true
        registerNotice = null
        listNotice = null
        scope.launch {
            show(when (val result = action()) {
                ActionResult.Done -> { onDone(); Notice(success, isError = false) }
                is ActionResult.Problem -> Notice(result.message)
            })
            busy = false
        }
    }

    // The organisation whose features are being chosen, if any.
    var featuresOf by remember { mutableStateOf<String?>(null) }
    val featuresOrg = (organisations as? PlatformList.Loaded)?.list?.firstOrNull { it.id == featuresOf }
    if (featuresOrg != null) {
        BackHandler(enabled = !busy) { featuresOf = null }
        OrganisationFeaturesScreen(featuresOrg, busy, listNotice,
            onSave = { features -> run(R.string.platform_features_saved, { listNotice = it }, { source.setFeatures(featuresOrg, features, actor) }) },
            onBack = { featuresOf = null; listNotice = null })
        return
    }
    BackHandler(onBack = onBack)
    PlatformScreen(
        organisations = organisations,
        busy = busy,
        registerNotice = registerNotice,
        listNotice = listNotice,
        onRegister = { name, owner, onDone ->
            run(R.string.org_registered, { registerNotice = it }, { source.register(name, owner, actor) }, onDone)
        },
        onSetPaused = { org, paused ->
            run(if (paused) R.string.org_paused_done else R.string.org_resumed_done, { listNotice = it },
                { source.setPaused(org.id, paused, actor) })
        },
        onReload = { organisations = PlatformList.Loading; reload++ },
        onBack = onBack,
        onFeatures = { listNotice = null; featuresOf = it.id }
    )
}
