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
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.PositionsSource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice

/** Where the person is inside "People with access". */
private sealed interface Place {
    data object List : Place
    data class Edit(val entry: AccessEntry?) : Place
    data object Positions : Place
    data class PositionEdit(val position: Position?) : Place
    data object WhoCan : Place
    data class WhoHas(val permission: Permission) : Place
}

/**
 * "People with access": the list, adding or changing someone, and the organisation's positions.
 * Each save is said aloud and leads back to the list, with focus on what was worked on.
 */
@Composable
fun AccessArea(
    source: AccessSource,
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit,
    positionsSource: PositionsSource = PositionsSource()
) {
    var state by remember { mutableStateOf<AccessList>(AccessList.Loading) }
    var positions by remember { mutableStateOf<List<Position>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf<Place>(Place.List) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    var returnToPosition by remember { mutableStateOf<String?>(null) }
    var returnToPermission by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val canManagePositions = membership.can(Permission.ManageOrganisation.id)
    // People with only "See who has access" get the list without anything to change.
    val canManage = membership.can(Permission.ManageAccess.id)

    // Live (data/Live.kt): a change made by another manager shows here at once.
    LaunchedEffect(reload) { positionsSource.watchList(membership.orgId).collect { answer -> answer.getOrNull()?.let { positions = it } } }
    LaunchedEffect(reload) {
        source.watchList(membership.orgId).collect { answer ->
            state = answer.fold(
                onSuccess = { AccessList.Loaded(it) },
                onFailure = { AccessList.Problem(messageForDatabaseError(it)) }
            )
        }
    }

    val everyone = (state as? AccessList.Loaded)?.list.orEmpty()

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }

    fun go(to: Place) { notice = null; place = to }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            AccessListScreen(
                orgName = membership.name.orEmpty(),
                myEmail = actor.email,
                state = state,
                notice = notice,
                returnTo = returnTo,
                onAdd = if (canManage) ({ go(Place.Edit(null)) }) else null,
                onOpen = { go(Place.Edit(it)) },
                onReload = { state = AccessList.Loading; reload++ },
                onBack = onBack,
                positions = positions,
                onPositions = if (canManagePositions && canManage) ({ returnToPosition = null; go(Place.Positions) }) else null,
                onWhoCan = { returnToPermission = null; go(Place.WhoCan) }
            )
        }
        Place.WhoCan -> {
            BackHandler { go(Place.List) }
            WhoCanScreen(everyone, returnToPermission, onOpen = { go(Place.WhoHas(it)) }, onBack = { go(Place.List) })
        }
        is Place.WhoHas -> {
            val back = { returnToPermission = shown.permission.id; go(Place.WhoCan) }
            BackHandler(enabled = !busy, onBack = back)
            PermissionPeopleScreen(
                permission = shown.permission,
                everyone = everyone,
                positions = positions,
                myEmail = actor.email,
                canChange = canManage,
                busy = busy,
                notice = notice,
                onChange = { entry -> run(R.string.access_saved, { source.save(membership.orgId, entry, isNew = false, actor) }) {} },
                onBack = back
            )
        }
        is Place.Edit -> {
            val close = { returnTo = shown.entry?.email; go(Place.List) }
            BackHandler(enabled = !busy, onBack = close)
            // Someone else changed this person's access meanwhile: said, and what was chosen here is kept.
            val stored = shown.entry?.let { e -> everyone.firstOrNull { it.email == e.email } }
            val atStart = remember(shown) { stored }
            val changedElsewhere = !busy && shown.entry != null && stored != atStart
            AccessEditScreen(
                existing = shown.entry,
                everyone = everyone,
                iAmOwner = membership.owner,
                busy = busy,
                notice = notice ?: if (changedElsewhere) Notice(R.string.changed_elsewhere, isError = false) else null,
                onSave = { entry ->
                    run(if (shown.entry == null) R.string.access_added else R.string.access_saved,
                        { source.save(membership.orgId, entry, isNew = shown.entry == null, actor) }) {
                        // Back to the list, which says what happened and puts focus on that person.
                        returnTo = entry.email
                        place = Place.List
                    }
                },
                onCancel = close,
                positions = positions
            )
        }
        Place.Positions -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            PositionsScreen(
                positions = positions,
                peopleIn = { position -> everyone.count { it.position == position.id } },
                busy = busy,
                notice = notice,
                returnTo = returnToPosition,
                onAdd = { go(Place.PositionEdit(null)) },
                onOpen = { go(Place.PositionEdit(it)) },
                onBack = { go(Place.List) }
            )
        }
        is Place.PositionEdit -> {
            val close = { returnToPosition = shown.position?.id; go(Place.Positions) }
            BackHandler(enabled = !busy, onBack = close)
            PositionEditScreen(
                existing = shown.position,
                others = positions.filter { it.id != shown.position?.id },
                peopleInIt = everyone.count { shown.position != null && it.position == shown.position.id && !it.owner && it.email != actor.email },
                busy = busy,
                notice = notice,
                onSave = { position ->
                    val after = if (positions.any { it.id == position.id }) positions.map { if (it.id == position.id) position else it }
                        else positions + position
                    run(R.string.access_saved, {
                        positionsSource.save(membership.orgId, positions, after, everyone, actor, position.name)
                    }) {
                        positions = after
                        returnToPosition = position.id
                        place = Place.Positions
                    }
                },
                onRemove = {
                    val position = shown.position ?: return@PositionEditScreen
                    val after = positions.filter { it.id != position.id }
                    run(R.string.position_removed, {
                        positionsSource.save(membership.orgId, positions, after, everyone, actor, position.name, removed = true)
                    }) {
                        positions = after
                        returnToPosition = null
                        place = Place.Positions
                    }
                },
                onCancel = close
            )
        }
    }
}
