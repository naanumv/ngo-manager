package mv.mns.ngo.ui.home

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.MyOrganisations
import mv.mns.ngo.data.MyOrganisationsSource
import mv.mns.ngo.data.AccessSource
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Permission
import mv.mns.ngo.ui.access.AccessArea
import mv.mns.ngo.data.PlatformSource
import mv.mns.ngo.ui.platform.PlatformArea
import java.util.Locale

/**
 * Everything after sign-in: finds the person's organisations, opens one straight away when the
 * choice is obvious (fewer steps), otherwise lets them choose.
 */
@Composable
fun SignedInArea(
    person: SignedInPerson,
    source: MyOrganisationsSource,
    platform: PlatformSource,
    access: AccessSource,
    onSignOut: () -> Unit
) {
    val prefs = LocalContext.current.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var state by remember { mutableStateOf<MyOrganisations>(MyOrganisations.Loading) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var inPlatform by rememberSaveable { mutableStateOf(false) }
    var inAccess by rememberSaveable { mutableStateOf(false) }
    var backFromAccess by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    // Opening an organisation without asking happens once, right after sign-in; after that the
    // person is where they chose to be (for example the list, after "Switch organisation").
    var autoOpenDone by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(person.email, attempt) {
        state = MyOrganisations.Loading
        val result = source.load(person.email)
        state = result
        if (!autoOpenDone && result is MyOrganisations.Found) {
            opened = MyOrganisations.autoOpen(result.list, prefs.getString(LAST_OPENED, null))
            autoOpenDone = true
        }
    }

    val found = state as? MyOrganisations.Found
    val list = found?.list.orEmpty()
    val current: Membership? = list.firstOrNull { it.orgId == opened && it.status == Membership.Status.Open }
    // Email in lower case, as the access lists and the history use it.
    val actor = Actor(person.uid, person.email.trim().lowercase(Locale.ROOT))
    if (inAccess && current != null && current.can(Permission.ManageAccess.id)) {
        AccessArea(access, current, actor, onBack = { inAccess = false; backFromAccess = true })
    } else if (inPlatform && found?.platformAdmin == true) {
        PlatformArea(platform, actor, onBack = {
            inPlatform = false
            returnTo = PLATFORM
            attempt++ // a newly registered organisation may include this person
        })
    } else if (current != null) {
        LaunchedEffect(current.orgId) { prefs.edit().putString(LAST_OPENED, current.orgId).apply() }
        // The list also leads to the Platform area, so platform admins can always get back to it.
        val canSwitch = list.size > 1 || found?.platformAdmin == true
        val backToList = { returnTo = current.orgId; opened = null }
        // Back goes to the list only when there is a list to choose from.
        BackHandler(enabled = canSwitch, onBack = backToList)
        OrganisationHomeScreen(
            person, current,
            onSwitch = if (canSwitch) backToList else null,
            onSignOut = onSignOut,
            onAccess = if (current.can(Permission.ManageAccess.id)) ({ backFromAccess = false; inAccess = true }) else null,
            focusAccess = backFromAccess
        )
    } else {
        MyOrganisationsScreen(
            person = person,
            state = state,
            returnTo = returnTo,
            onOpen = { opened = it },
            onPlatform = { inPlatform = true },
            onCheckAgain = { attempt++ },
            onSignOut = onSignOut
        )
    }
}

private const val PREFS = "home"
// Only the organisation's id, so the app reopens it next time; nothing about its members.
private const val LAST_OPENED = "last_opened_org"
