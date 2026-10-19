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

/**
 * Everything after sign-in: finds the person's organisations, opens one straight away when the
 * choice is obvious (fewer steps), otherwise lets them choose.
 */
@Composable
fun SignedInArea(person: SignedInPerson, source: MyOrganisationsSource, onSignOut: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var state by remember { mutableStateOf<MyOrganisations>(MyOrganisations.Loading) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(person.email, attempt) {
        state = MyOrganisations.Loading
        val result = source.load(person.email)
        state = result
        if (opened == null && result is MyOrganisations.Found) {
            opened = MyOrganisations.autoOpen(result.list, prefs.getString(LAST_OPENED, null))
        }
    }

    val list = (state as? MyOrganisations.Found)?.list.orEmpty()
    val current: Membership? = list.firstOrNull { it.orgId == opened && it.status == Membership.Status.Open }
    if (current != null) {
        LaunchedEffect(current.orgId) { prefs.edit().putString(LAST_OPENED, current.orgId).apply() }
        val canSwitch = list.size > 1
        val backToList = { returnTo = current.orgId; opened = null }
        // Back goes to the list only when there is a list to choose from.
        BackHandler(enabled = canSwitch, onBack = backToList)
        OrganisationHomeScreen(person, current, onSwitch = if (canSwitch) backToList else null, onSignOut = onSignOut)
    } else {
        MyOrganisationsScreen(
            person = person,
            state = state,
            returnTo = returnTo,
            onOpen = { opened = it },
            onCheckAgain = { attempt++ },
            onSignOut = onSignOut
        )
    }
}

private const val PREFS = "home"
// Only the organisation's id, so the app reopens it next time; nothing about its members.
private const val LAST_OPENED = "last_opened_org"
