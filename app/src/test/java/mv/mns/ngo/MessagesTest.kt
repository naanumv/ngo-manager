package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.ChatMessage
import mv.mns.ngo.data.Conversation
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupPosition
import mv.mns.ngo.data.MessageRules
import mv.mns.ngo.data.MessageSettings
import mv.mns.ngo.ui.messages.ChatPage
import mv.mns.ngo.ui.messages.MessagesListPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date

/** Messages (owner, 2026-12-28): who may write to whom, new chats said first, and writing on after sending. */
@RunWith(RobolectricTestRunner::class)
class MessagesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val chair = GroupPosition("gp1", "Chair")
    private fun edu(messaging: String, messagers: List<String> = emptyList()) = Group("edu", "Education committee", positions = listOf(chair),
        people = listOf(GroupPerson("a", "Aminath", email = "a@x.mv", position = "gp1"), GroupPerson("b", "Ali", email = "b@x.mv")),
        messaging = messaging, messagers = messagers)

    @Test
    fun whoMayWriteToWhom() {
        val none = MessageSettings()
        // Nothing allows it: nobody writes, even in the same committee.
        assertNull(MessageRules.mayWrite("b@x.mv", "a@x.mv", none, false, listOf(edu(Group.MESSAGES_OFF)), null))
        // The committee lets everyone in it: through the committee.
        assertEquals("edu", MessageRules.mayWrite("b@x.mv", "a@x.mv", none, false, listOf(edu(Group.MESSAGES_EVERYONE)), null))
        // Only its chair: the chair writes, the other does not.
        val chairOnly = listOf(edu(Group.MESSAGES_PLACES, listOf("gp1")))
        assertEquals("edu", MessageRules.mayWrite("a@x.mv", "b@x.mv", none, false, chairOnly, null))
        assertNull(MessageRules.mayWrite("b@x.mv", "a@x.mv", none, false, chairOnly, null))
        // The organisation's setting, or the right to write to anyone: anywhere.
        assertEquals("", MessageRules.mayWrite("b@x.mv", "z@x.mv", MessageSettings(anyone = true), false, emptyList(), null))
        assertEquals("", MessageRules.mayWrite("b@x.mv", "z@x.mv", none, true, emptyList(), null))
        assertNull(MessageRules.mayWrite("b@x.mv", "b@x.mv", none, true, emptyList(), null))
        assertEquals(listOf("b@x.mv" to "Ali"), MessageRules.writableTo("a@x.mv", none, false, chairOnly, null))
        assertEquals(MessageRules.conversationId("b@x.mv", "A@x.mv"), MessageRules.conversationId("a@x.mv", "b@x.mv"))
    }

    @Test
    fun aChatWithSomethingNewIsSaidFirst() {
        val old = Date(1_000); val newer = Date(5_000)
        val c = Conversation("a__b", listOf("a@x.mv", "b@x.mv"), mapOf("a@x.mv" to "Aminath", "b@x.mv" to "Ali"), last = "Meeting at 8?",
            lastAt = newer, lastBy = "a@x.mv", reads = mapOf("b@x.mv" to old))
        assertTrue(c.unread("b@x.mv"))
        compose.setContent { NgoTheme { MessagesListPage(listOf(c), emptyList(), "b@x.mv", canWrite = true, managesOrg = false, notice = null, returnTo = null,
            onChat = {}, onGroup = {}, onWrite = {}, onSettings = {}, onBack = {}) } }
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("New from Aminath. Meeting at 8?") })
    }

    /** Owner, 2026-12-28: a committee chat says its last message, who and when, as any chat does. */
    @Test
    fun aCommitteeChatSaysItsLastMessage() {
        val g = mv.mns.ngo.data.Group("edu", "Education committee", chatOn = true)
        compose.setContent { NgoTheme { MessagesListPage(emptyList(), listOf(g), "b@x.mv", canWrite = false, managesOrg = false, notice = null, returnTo = null,
            onChat = {}, onGroup = {}, onWrite = {}, onSettings = {}, onBack = {},
            groupLast = mapOf("edu" to ChatMessage("m1", "a@x.mv", "Aminath", "Camp on Friday", Date()))) } }
        assertTrue(compose.classicRows().toString(), compose.classicRows().any { it.startsWith("Education committee. Aminath: Camp on Friday.") })
    }

    /** Owner, 2026-12-28: each message is one stop for a screen reader, not who, what and when one by one. */
    @Test
    fun eachMessageIsOneItem() {
        compose.setContent { NgoTheme { ChatPage("Aminath", listOf(ChatMessage("m1", "b@x.mv", "Ali", "Salaam", Date())), "b@x.mv", busy = false, notice = null,
            onSend = { _, _ -> }, onBack = {}) } }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("You: Salaam.", substring = true)).assertExists()
        compose.onNodeWithText("Salaam").assertDoesNotExist()
    }

    @Test
    fun afterSendingTheBoxEmptiesToWriteOn() {
        var sent = ""
        compose.setContent { NgoTheme { ChatPage("Aminath", listOf(ChatMessage("m1", "a@x.mv", "Aminath", "Salaam", Date())), "b@x.mv", busy = false, notice = null,
            onSend = { text, done -> sent = text; done() }, onBack = {}) } }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Aminath: Salaam.", substring = true)).assertExists()
        compose.type("Your message", "Wa alaikum salaam")
        compose.onNodeWithText("Send").performScrollTo().performClick()
        assertEquals("Wa alaikum salaam", sent)
        compose.waitForIdle()
        assertEquals("", compose.field("Your message").text.toString())
    }

    @Test
    fun daysAreMarkedTodayYesterdayOrTheirDate() {
        val now = Date(1_800_000_000_000L)
        assertEquals("Today", mv.mns.ngo.ui.messages.daySaid(now, "Today", "Yesterday", now))
        assertEquals("Yesterday", mv.mns.ngo.ui.messages.daySaid(Date(now.time - 86_400_000L), "Today", "Yesterday", now))
        assertTrue(mv.mns.ngo.ui.messages.daySaid(Date(now.time - 5 * 86_400_000L), "Today", "Yesterday", now).isNotBlank())
    }
}
