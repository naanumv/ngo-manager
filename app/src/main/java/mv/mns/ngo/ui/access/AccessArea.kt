package mv.mns.ngo.ui.access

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
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice

/** "People with access": loads the list, opens one person or the add form, saves with a spoken result. */
@Composable
fun AccessArea(source: AccessSource, membership: Membership, actor: Actor, onBack: () -> Unit) {
    var state by remember { mutableStateOf<AccessList>(AccessList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    // null: the list; Editing(null): adding someone; Editing(entry): changing that person.
    var editing by remember { mutableStateOf<Editing?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        state = source.list(membership.orgId).fold(
            onSuccess = { AccessList.Loaded(it) },
            onFailure = { AccessList.Problem(messageForDatabaseError(it)) }
        )
    }

    val everyone = (state as? AccessList.Loaded)?.list.orEmpty()
    val current = editing
    if (current == null) {
        BackHandler(onBack = onBack)
        AccessListScreen(
            orgName = membership.name.orEmpty(),
            myEmail = actor.email,
            state = state,
            notice = notice,
            returnTo = returnTo,
            onAdd = { notice = null; editing = Editing(null) },
            onOpen = { notice = null; editing = Editing(it) },
            onReload = { state = AccessList.Loading; reload++ },
            onBack = onBack
        )
    } else {
        val close = { returnTo = current.entry?.email; editing = null }
        BackHandler(enabled = !busy, onBack = close)
        AccessEditScreen(
            existing = current.entry,
            everyone = everyone,
            iAmOwner = membership.owner,
            busy = busy,
            notice = notice,
            onSave = { entry ->
                busy = true
                notice = null
                scope.launch {
                    when (val result = source.save(membership.orgId, entry, isNew = current.entry == null, actor)) {
                        ActionResult.Done -> {
                            // Back to the list, which says what happened and puts focus on that person.
                            notice = Notice(if (current.entry == null) R.string.access_added else R.string.access_saved, isError = false)
                            returnTo = entry.email
                            editing = null
                            state = AccessList.Loading
                            reload++
                        }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onCancel = close
        )
    }
}

private class Editing(val entry: AccessEntry?)
