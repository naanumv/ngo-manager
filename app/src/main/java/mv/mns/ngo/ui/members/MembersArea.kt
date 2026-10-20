package mv.mns.ngo.ui.members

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
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice

/** The members register: the list, one member, adding and saving with a spoken result. */
@Composable
fun MembersArea(source: PeopleSource, membership: Membership, actor: Actor, onBack: () -> Unit) {
    val canEdit = membership.can(Permission.EditPeople.id)
    var state by remember { mutableStateOf<MembersList>(MembersList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    // null: the list; Opened(null): adding a member; Opened(person): that member.
    var opened by remember { mutableStateOf<Opened?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        state = source.list(membership.orgId).fold(
            onSuccess = { MembersList.Loaded(it) },
            onFailure = { MembersList.Problem(messageForDatabaseError(it)) }
        )
    }

    val current = opened
    if (current == null) {
        BackHandler(onBack = onBack)
        MembersListScreen(
            state = state,
            canEdit = canEdit,
            notice = notice,
            returnTo = returnTo,
            onAdd = { notice = null; opened = Opened(null) },
            onOpen = { notice = null; opened = Opened(it) },
            onReload = { state = MembersList.Loading; reload++ },
            onBack = onBack
        )
    } else {
        val close = { returnTo = current.person?.id; opened = null }
        BackHandler(enabled = !busy, onBack = close)
        MemberScreen(
            existing = current.person,
            canEdit = canEdit,
            busy = busy,
            notice = notice,
            onSave = { person ->
                busy = true
                notice = null
                scope.launch {
                    when (val result = source.save(membership.orgId, person, actor)) {
                        ActionResult.Done -> {
                            notice = Notice(if (current.person == null) R.string.member_added else R.string.access_saved, isError = false)
                            returnTo = current.person?.id
                            opened = null
                            state = MembersList.Loading
                            reload++
                        }
                        is ActionResult.Problem -> notice = Notice(result.message)
                    }
                    busy = false
                }
            },
            onBack = close
        )
    }
}

private class Opened(val person: Person?)
