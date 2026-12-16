package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Membership
import mv.mns.ngo.ui.home.SharePlace
import mv.mns.ngo.ui.home.SharePlacePage
import mv.mns.ngo.ui.home.SharedContent
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Where something shared into the app goes (owner, 2026-12-16): a few kinds of place first, never a button for every group;
 * then the group; then with a notification or quietly. Only what this person may do is offered.
 */
@RunWith(RobolectricTestRunner::class)
class SharePlaceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val hingaa = Group("g1", "Hingaa committee")
    private val events = Group("g2", "Event committee")

    private fun show(m: Membership, shared: SharedContent.Shared = SharedContent.read("Day 6", "Day 6: the camp"), onPlace: (SharePlace) -> Unit = {}) =
        compose.setContent { NgoTheme { SharePlacePage(m, Actor("u", "me@x.mv"), shared, listOf(hingaa, events), listOf(hingaa, events), onPlace, {}) } }

    @Test
    fun aGroupIsChosenAfterTheKindOfPlace_thenHowItIsPosted() {
        var placed: SharePlace? = null
        show(Membership("org", "BVISM", owner = false, status = Membership.Status.Open, features = listOf("notes", "notices"))) { placed = it }
        compose.waitForIdle()
        assertFalse(compose.classicRows().any { it.contains("Hingaa committee") })
        assertTrue("My notes, seen only by me" in compose.classicRows())
        compose.tapRow("A post in one of my groups")
        compose.tapRow("Hingaa committee")
        compose.tapRow("With a notification to everyone it reaches")
        assertEquals(SharePlace.Note("g1", loud = true), placed)
    }

    @Test
    fun aDocumentBecomesAPolicyOnlyForThoseWhoManagePolicies() {
        show(Membership("org", "BVISM", owner = false, status = Membership.Status.Open, features = listOf("notes", "policies")))
        compose.waitForIdle()
        assertFalse("A new policy" in compose.classicRows())
    }

    @Test
    fun aDocumentCanStartANewPolicy() {
        var placed: SharePlace? = null
        show(Membership("org", "BVISM", owner = false, status = Membership.Status.Open, features = listOf("notes", "policies"),
            permissions = listOf("policies.manage"))) { placed = it }
        compose.waitForIdle()
        compose.tapRow("A new policy")
        assertEquals(SharePlace.NewPolicy, placed)
    }
}
