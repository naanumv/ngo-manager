package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.Membership
import mv.mns.ngo.ui.home.SharePlace
import mv.mns.ngo.ui.home.SharePlacePage
import mv.mns.ngo.ui.home.SharedContent
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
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
        compose.onAllNodesWithText("Hingaa committee").assertCountEquals(0)
        compose.onNodeWithText("My notes, seen only by me").assertExists()
        compose.onNodeWithText("A post in one of my groups").performClick()
        compose.onNodeWithText("Hingaa committee").performClick()
        compose.onNodeWithText("With a notification to everyone it reaches").performClick()
        assertEquals(SharePlace.Note("g1", loud = true), placed)
    }

    @Test
    fun aDocumentBecomesAPolicyOnlyForThoseWhoManagePolicies() {
        show(Membership("org", "BVISM", owner = false, status = Membership.Status.Open, features = listOf("notes", "policies")))
        compose.onAllNodesWithText("A new policy").assertCountEquals(0)
    }

    @Test
    fun aDocumentCanStartANewPolicy() {
        var placed: SharePlace? = null
        show(Membership("org", "BVISM", owner = false, status = Membership.Status.Open, features = listOf("notes", "policies"),
            permissions = listOf("policies.manage"))) { placed = it }
        compose.onNodeWithText("A new policy").performClick()
        assertEquals(SharePlace.NewPolicy, placed)
    }
}
