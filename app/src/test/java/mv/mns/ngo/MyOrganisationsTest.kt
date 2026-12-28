package mv.mns.ngo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.firebase.firestore.FirebaseFirestoreException
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Membership.Status.AccessOff
import mv.mns.ngo.data.Membership.Status.Open
import mv.mns.ngo.data.Membership.Status.Paused
import mv.mns.ngo.data.MyOrganisations
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.home.MyOrganisationsScreen
import mv.mns.ngo.ui.home.OrganisationHomeScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Your organisations": what the person hears and can do after signing in. */
@RunWith(RobolectricTestRunner::class)
class MyOrganisationsTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val person = SignedInPerson("aminath@bvism.mv", "Aminath Ali", emailConfirmed = true)
    private val calls = mutableListOf<String>()

    private val bvism = Membership("org_bvism", "BVISM", owner = true, status = Open)
    private val club = Membership("org_club", "Reading Club", owner = false, status = Open)
    private val paused = Membership("org_paused", "Old Group", owner = false, status = Paused)
    private val off = Membership("org_off", "Sports Team", owner = false, status = AccessOff)

    private fun showList(state: MyOrganisations, waiting: Int = 0) {
        compose.setContent {
            NgoTheme {
                MyOrganisationsScreen(person, state, returnTo = null,
                    onOpen = { calls += "open:$it" }, onPlatform = { calls += "platform" },
                    onCheckAgain = { calls += "again" }, onMenu = { calls += "menu" }, onSettings = { calls += "settings" }, platformWaiting = waiting)
            }
        }
    }

    @Test
    fun theOnlyOpenOrganisationOpensWithoutAsking() {
        assertEquals("org_bvism", MyOrganisations.autoOpen(listOf(bvism, paused, off), lastOpened = null))
    }

    @Test
    fun withSeveralTheLastOpenedOneOpens_otherwiseThePersonChooses() {
        assertEquals("org_club", MyOrganisations.autoOpen(listOf(bvism, club), lastOpened = "org_club"))
        assertNull(MyOrganisations.autoOpen(listOf(bvism, club), lastOpened = null))
        // A paused organisation is never opened automatically, even if it was opened last time.
        assertNull(MyOrganisations.autoOpen(listOf(bvism, club, paused), lastOpened = "org_paused"))
    }

    @Test
    fun openableOrganisationsComeFirst() {
        val sorted = MyOrganisations.sorted(listOf(off, paused, club, bvism))
        assertEquals(listOf("BVISM", "Reading Club", "Sports Team", "Old Group"), sorted.map { it.name })
    }

    @Test
    fun beingOfflineIsNotMistakenForNotRegistered() {
        val offline = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
        assertEquals(R.string.error_no_internet, messageForDatabaseError(offline))
        assertEquals(R.string.error_something_went_wrong, messageForDatabaseError(IllegalStateException("x")))
    }

    @Test
    fun anAccountNoOrganisationAddedIsSignedOut_butNotAPlatformAdmin() {
        assertTrue(MyOrganisations.notRegistered(MyOrganisations.Found(emptyList())))
        assertFalse(MyOrganisations.notRegistered(MyOrganisations.Found(emptyList(), platformAdmin = true)))
        assertFalse(MyOrganisations.notRegistered(MyOrganisations.Found(listOf(off))))
        // Not knowing yet (or being offline) is never taken as not registered.
        assertFalse(MyOrganisations.notRegistered(MyOrganisations.Loading))
        assertFalse(MyOrganisations.notRegistered(MyOrganisations.Problem(R.string.error_no_internet)))
    }

    @Test
    fun openableOrganisationsAreButtons_othersExplainWhy() {
        showList(MyOrganisations.Found(listOf(bvism, off, paused)))
        compose.tapRow("BVISM")
        assertEquals(listOf("open:org_bvism"), calls)
        // Not openable: said why, and tapping does nothing.
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Old Group. This organisation is paused for now.") })
        compose.tapRow("Old Group")
        assertEquals(listOf("open:org_bvism"), calls)
        // What the Menu held: Settings and the account, under You.
        assertTrue(rows.toString(), rows.indexOf("You") < rows.indexOfFirst { it.startsWith("Your account") })
        compose.tapRow("Your account")
        compose.tapRow("Settings")
        assertEquals(listOf("open:org_bvism", "menu", "settings"), calls)
    }

    @Test
    fun onlyPlatformAdminsSeeThePlatform() {
        showList(MyOrganisations.Found(listOf(bvism), platformAdmin = true), waiting = 2)
        // First, saying what waits there.
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("Platform. 2 requests") })
        compose.tapRow("Platform")
        assertEquals(listOf("platform"), calls)
    }

    @Test
    fun membersDoNotSeeThePlatform() {
        showList(MyOrganisations.Found(listOf(bvism)))
        assertFalse(compose.classicRows().any { it.startsWith("Platform") })
    }

    @Test
    fun problemsAreExplainedWithAWayToRetry() {
        showList(MyOrganisations.Problem(R.string.error_no_internet))
        assertTrue(compose.classicRows().contains("No internet connection. Please try again when you are online."))
        compose.tapRow("Check again")
        assertEquals(listOf("again"), calls)
    }

    @Test
    fun organisationHomeIsHeadedByItsName() {
        compose.setContent { NgoTheme { OrganisationHomeScreen(person, bvism) } }
        compose.onNode(hasText("BVISM") and isHeading).assertExists()
        // Who you are, at the top: with no position or groups, the role (redesign, 2026-12-20).
        assertEquals(true, compose.classicRows().any { it.contains("Owner") })
    }

    @Test
    fun switchingOrganisationIsInMe_onlyWhenThereIsSomewhereToGo() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MePage(person, bvism, mv.mns.ngo.ui.home.MeActions(onSwitch = { calls += "switch" })) } }
        compose.tapRow("Switch organisation")
        assertEquals(listOf("switch"), calls)
    }

    @Test
    fun withOneOrganisationThereIsNothingToSwitchTo() {
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.MePage(person, bvism, mv.mns.ngo.ui.home.MeActions()) } }
        assertEquals(false, "Switch organisation" in compose.classicRows())
    }

    @Test
    fun aFeatureThePlatformHasNotGivenTakesItsToolsAway_evenFromOwners() {
        val owner = Membership("org", "BVISM", owner = true, status = Membership.Status.Open, features = listOf("people"))
        assertEquals(true, owner.can("people.edit"))
        assertEquals(false, owner.can("activities.view"))
        // Always there: people with access, history, the organisation's settings.
        assertEquals(true, owner.can("access.manage"))
        // No list (the platform has not chosen yet): the first features; those added later wait to be given (owner, 2026-11-14).
        val unchosen = owner.copy(features = null)
        assertEquals(true, unchosen.can("activities.view"))
        assertEquals(true, unchosen.has(mv.mns.ngo.data.Feature.Finance))
        assertEquals(false, unchosen.can("notices.post"))
        assertEquals(false, unchosen.has(mv.mns.ngo.data.Feature.Notices))
        assertEquals(false, unchosen.has(mv.mns.ngo.data.Feature.Policies))
        assertEquals(false, unchosen.has(mv.mns.ngo.data.Feature.Notes))
    }
}
