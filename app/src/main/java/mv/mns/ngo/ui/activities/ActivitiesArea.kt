package mv.mns.ngo.ui.activities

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
import mv.mns.ngo.data.ActivitiesSource
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityRules
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.Notice
import java.util.Calendar
import mv.mns.ngo.ui.Dates

/** Where the person is inside Activities. */
private sealed interface Place {
    data object List : Place
    data class Details(val activity: Activity) : Place
    data class Edit(val start: Activity?) : Place
    data object Kinds : Place
    data object Report : Place
}

/**
 * The activity log: the list, one activity, recording or changing one, and the organisation's
 * kinds. Members are loaded too (when this person may see the members list) so the people who
 * took part are chosen from the register.
 */
@Composable
fun ActivitiesArea(
    source: ActivitiesSource,
    people: PeopleSource,
    membership: Membership,
    actor: Actor,
    onBack: () -> Unit
) {
    val orgId = membership.orgId
    val canEdit = membership.can(Permission.EditActivities.id)
    val canSetUp = membership.can(Permission.SetUpActivities.id)
    val canListMembers = listOf(Permission.ListPeople, Permission.ViewPeople, Permission.EditPeople).any { membership.can(it.id) }
    var state by remember { mutableStateOf<ActivitiesList>(ActivitiesList.Loading) }
    var settings by remember { mutableStateOf(ActivitySettings()) }
    var members by remember { mutableStateOf<List<Person>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var place by remember { mutableStateOf<Place>(Place.List) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var returnTo by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reload) {
        source.settings(orgId).getOrNull()?.let { settings = it }
        if (canListMembers) members = people.list(orgId).getOrNull()
        state = source.list(orgId).fold(
            onSuccess = { ActivitiesList.Loaded(it) },
            onFailure = { ActivitiesList.Problem(messageForDatabaseError(it)) }
        )
        // An activity open on screen shows what was just saved.
        (place as? Place.Details)?.let { open ->
            (state as? ActivitiesList.Loaded)?.list?.firstOrNull { it.id == open.activity.id }?.let { place = Place.Details(it) }
        }
    }

    val all = (state as? ActivitiesList.Loaded)?.list.orEmpty()

    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then(); reload++ }
                is ActionResult.Problem -> notice = Notice(result.message)
            }
            busy = false
        }
    }

    fun go(to: Place) { notice = null; place = to }

    when (val shown = place) {
        Place.List -> {
            BackHandler(onBack = onBack)
            ActivitiesListScreen(
                state = state, canEdit = canEdit, canSetUp = canSetUp, notice = notice, returnTo = returnTo,
                onAdd = { go(Place.Edit(null)) },
                onOpen = { returnTo = it.id; go(Place.Details(it)) },
                onKinds = { go(Place.Kinds) },
                onReload = { state = ActivitiesList.Loading; reload++ },
                onBack = onBack,
                onReport = if (membership.can(Permission.ReportActivities.id)) ({ go(Place.Report) }) else null
            )
        }
        is Place.Details -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            ActivityDetailsScreen(
                activity = shown.activity, canEdit = canEdit, busy = busy, notice = notice,
                onEdit = { go(Place.Edit(shown.activity)) },
                onRepeat = {
                    val now = Calendar.getInstance()
                    go(Place.Edit(ActivityRules.repeat(shown.activity, Dates.toStored(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)))))
                },
                onDelete = { run(R.string.activity_deleted, { source.delete(orgId, shown.activity, actor) }) { returnTo = null; place = Place.List } },
                onBack = { go(Place.List) }
            )
        }
        is Place.Edit -> {
            val existing = shown.start?.takeIf { it.id.isNotEmpty() }
            val back = { if (existing != null) go(Place.Details(existing)) else go(Place.List) }
            BackHandler(enabled = !busy, onBack = back)
            ActivityEditScreen(
                start = shown.start, all = all, settings = settings, members = members, busy = busy, notice = notice,
                onSave = { activity ->
                    run(if (existing == null) R.string.activity_added else R.string.access_saved, { source.save(orgId, activity, settings, actor) }) {
                        settings = settings.remembering(activity)
                        place = if (existing != null) Place.Details(activity) else Place.List
                    }
                },
                onCancel = back
            )
        }
        Place.Report -> {
            BackHandler { go(Place.List) }
            ReportScreen(all, settings.allKinds, membership.name.orEmpty(), onBack = { go(Place.List) })
        }
        Place.Kinds -> {
            BackHandler(enabled = !busy) { go(Place.List) }
            ActivityKindsScreen(settings, busy, notice,
                onSave = { kinds -> run(R.string.access_saved, { source.saveKinds(orgId, settings, kinds, actor) }) { settings = settings.copy(kinds = kinds) } },
                onBack = { go(Place.List) })
        }
    }
}
