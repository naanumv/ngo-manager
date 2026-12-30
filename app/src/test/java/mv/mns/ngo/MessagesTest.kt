package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import mv.mns.ngo.data.ChatMessage
import mv.mns.ngo.data.ChatRead
import mv.mns.ngo.data.MessageParts
import mv.mns.ngo.data.MessageState
import mv.mns.ngo.data.MessageStatus
import mv.mns.ngo.ui.messages.ChatEntry
import mv.mns.ngo.data.Conversation
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupPosition
import mv.mns.ngo.data.MessagePrivacy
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

    private fun showList(entries: List<ChatEntry>) = compose.setContent { NgoTheme {
        MessagesListPage(entries, "b@x.mv", canStart = true, managesOrg = false, notice = null, returnTo = null, onOpen = {}, onNew = {}, onSettings = {}, onBack = {})
    } }

    /** Owner, 2026-12-28 ("like Telegram"): one list, newest first, each with last seen, how many new and the last message. */
    @Test
    fun theListSaysEachChatAsTelegramDoes() {
        val t = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 9); set(java.util.Calendar.MINUTE, 25) }.time
        showList(listOf(
            ChatEntry("g-edu", "Education committee", group = true, lastAt = t, lastBy = "a@x.mv", lastByName = "Aminath", last = "Where are you?", newCount = 2),
            ChatEntry("a__b", "Muhammad", group = false, lastAt = t, lastBy = "a@x.mv", lastByName = "Muhammad", last = "Hello, how are you?", newCount = 1, lastSeen = t),
            ChatEntry("b__c", "Ali", group = false, lastAt = t, lastBy = "b@x.mv", lastByName = "", last = "Thanks", newCount = 0, online = true, state = MessageState.SEEN)))
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.contains("Education committee. 2 new messages. Aminath: Where are you? Received 09:25"))
        assertTrue(rows.toString(), rows.contains("Muhammad. Last seen 09:25. 1 new message. Hello, how are you? Received 09:25"))
        assertTrue(rows.toString(), rows.contains("Ali. Online now. You: Thanks. Sent 09:25, Seen"))
        assertEquals("New chat", rows[0])
    }

    /** Sent, delivered, seen in a private chat; who has seen a message in a committee chat (not its writer). */
    @Test
    fun howAMessageStands() {
        val m = ChatMessage("m1", "b@x.mv", "Ali", "Hi", Date(5_000))
        val c = Conversation("a__b", listOf("a@x.mv", "b@x.mv"))
        assertEquals(MessageState.SENDING, MessageStatus.of(m.copy(at = null), c, "a@x.mv"))
        assertEquals(MessageState.SENT, MessageStatus.of(m, c, "a@x.mv"))
        assertEquals(MessageState.DELIVERED, MessageStatus.of(m, c.copy(delivered = mapOf("a@x.mv" to Date(6_000))), "a@x.mv"))
        assertEquals(MessageState.SEEN, MessageStatus.of(m, c.copy(reads = mapOf("a@x.mv" to Date(5_000))), "a@x.mv"))
        val reads = mapOf("a@x.mv" to ChatRead("a@x.mv", "Aminath", Date(6_000)), "b@x.mv" to ChatRead("b@x.mv", "Ali", Date(9_000)),
            "c@x.mv" to ChatRead("c@x.mv", "Hawwa", Date(1_000)))
        assertEquals(listOf("Aminath"), MessageStatus.seenBy(m, reads).map { it.name })
    }

    /** Owner, 2026-12-28: a number can be called or copied, a link opened or copied. */
    @Test
    fun numbersAndLinksAreFound() {
        val text = "Call 7654321 or +960 765 4321, see https://bvism.org/camp. Year 2026."
        assertEquals(listOf("7654321", "+960 765 4321"), MessageParts.phones(text))
        assertEquals(listOf("https://bvism.org/camp"), MessageParts.links(text))
        assertEquals(emptyList<String>(), MessageParts.phones("Room 12, 2026"))
    }

    /** Owner, 2026-12-28: each message is one stop for a screen reader, with what it answers and how it stands. */
    @Test
    fun eachMessageIsOneItemWithItsReplyAndState() {
        val m = ChatMessage("m2", "b@x.mv", "Ali", "Salaam", Date(), replyTo = "m1", replyName = "Aminath", replyText = "Hello")
        compose.setContent { NgoTheme { ChatPage("Aminath", null, listOf(m), "b@x.mv", group = false, busy = false, notice = null,
            stateOf = { MessageState.DELIVERED }, seenBy = { null }, onSend = { _, _, _ -> }, onBack = {}) } }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("In reply to Aminath: Hello. You: Salaam.", substring = true)).assertExists()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Delivered", substring = true)).assertExists()
        compose.onNodeWithText("Salaam").assertDoesNotExist()
    }

    /** Tapping a message opens its options; Reply comes back to the box with what it answers said. */
    @Test
    fun replyingToAMessage() {
        var sent: Pair<String, ChatMessage?>? = null
        val m = ChatMessage("m1", "a@x.mv", "Aminath", "Meet at 7654321", Date())
        compose.setContent { NgoTheme { ChatPage("Education committee", "5 people", listOf(m), "b@x.mv", group = true, busy = false, notice = null,
            stateOf = { null }, seenBy = { emptyList() }, onSend = { t, r, done -> sent = t to r; done() }, onBack = {}) } }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Aminath: Meet at 7654321.", substring = true)).performClick()
        val options = compose.classicRows()
        assertTrue(options.toString(), options.containsAll(listOf("Reply", "Copy the message", "Call 7654321", "Copy the number 7654321")))
        compose.tapRow("Reply")
        compose.onNodeWithText("Replying to Aminath: Meet at 7654321").assertExists()
        compose.type("Your message", "Coming")
        compose.onNodeWithContentDescription("Send").assertIsDisplayed().performClick()
        assertEquals("Coming" to m, sent)
    }

    @Test
    fun afterSendingTheBoxEmptiesToWriteOn() {
        var sent = ""
        compose.setContent { NgoTheme { ChatPage("Aminath", null, listOf(ChatMessage("m1", "a@x.mv", "Aminath", "Salaam", Date())), "b@x.mv", group = false,
            busy = false, notice = null, stateOf = { null }, seenBy = { null }, onSend = { text, _, done -> sent = text; done() }, onBack = {}) } }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Aminath: Salaam.", substring = true)).assertExists()
        compose.type("Your message", "Wa alaikum salaam")
        compose.onNodeWithContentDescription("Send").assertIsDisplayed().performClick()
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

    /**
     * Owner, 2026-12-28: with "anyone may write", New chat lists everyone with access (a teacher or student in no
     * committee too), and their pages offer "Send a message"; never someone the rules refuse.
     */
    @Test
    fun everyoneWithAccessCanBeFound_whenTheOrganisationAllows() {
        val accounts = listOf(mv.mns.ngo.data.AccessEntry("teacher@x.mv", active = true, owner = false, permissions = emptyList()),
            mv.mns.ngo.data.AccessEntry("student@x.mv", active = true, owner = false, permissions = emptyList()),
            mv.mns.ngo.data.AccessEntry("member@x.mv", active = true, owner = false, permissions = emptyList()),
            mv.mns.ngo.data.AccessEntry("nobody@x.mv", active = true, owner = false, permissions = emptyList()),
            mv.mns.ngo.data.AccessEntry("gone@x.mv", active = false, owner = false, permissions = emptyList()))
        // Members are named from their member record (owner, 2026-12-28: they showed by their email), whatever the capitals
        // their record's email was typed with; others from their group's record or a class; one known by no name is left
        // out, never shown by their sign-in address.
        val directory = mv.mns.ngo.data.ChatNames.wanted(accounts, personLinks = mapOf("teacher@x.mv" to ("t1" to "Aminath Teacher")),
            selfLinks = mapOf(" Member@X.mv" to "m9", "teacher@x.mv" to "m4"), names = mapOf("m9" to "Ali Member", "m4" to "Aminath Ali"),
            known = listOf(mv.mns.ngo.data.ChatNames.Known("Student@x.mv", "Hawwa Student")))
        assertEquals(mapOf("teacher@x.mv" to mv.mns.ngo.data.ChatName("Aminath Ali", "t1", "m4"),
            "member@x.mv" to mv.mns.ngo.data.ChatName("Ali Member", "", "m9"),
            "student@x.mv" to mv.mns.ngo.data.ChatName("Hawwa Student")), directory)
        val names = directory.mapValues { it.value.name }
        // Not allowed beyond committees: nobody from the list.
        assertEquals(emptyList<Pair<String, String>>(), MessageRules.writableTo("me@x.mv", MessageSettings(anyone = false), false, emptyList(), null, emptyMap(), names))
        val open = MessageRules.writableTo("me@x.mv", MessageSettings(anyone = true), false, emptyList(), null, emptyMap(), names)
        assertEquals(listOf("Aminath Ali", "Ali Member", "Hawwa Student").sorted(), open.map { it.second }.sorted())
        // Their own choice still counts: the teacher takes only position holders.
        val limited = MessageRules.writableTo("me@x.mv", MessageSettings(anyone = true), false, emptyList(), null,
            mapOf("teacher@x.mv" to MessagePrivacy.POSITIONS), names)
        // Their page offers a chat by any of their records, or says why not.
        val reach = mv.mns.ngo.ui.messages.ChatReach(mv.mns.ngo.data.ChatNames.reachable(directory, limited), mv.mns.ngo.data.ChatNames.withAccess(directory))
        assertEquals(mv.mns.ngo.ui.messages.ChatReach.Offer.Write("member@x.mv", "Ali Member"), reach.offer(listOf("m9")))
        assertEquals(mv.mns.ngo.ui.messages.ChatReach.Offer.NotAllowed, reach.offer(listOf("t1")))
        assertEquals(mv.mns.ngo.ui.messages.ChatReach.Offer.NotAllowed, reach.offer(listOf("x", "m4")))
        assertEquals(mv.mns.ngo.ui.messages.ChatReach.Offer.NoApp, reach.offer(listOf("m77")))
    }


    /** Owner, 2026-12-28: someone a committee knows by email is found, with their member record, when no link says. */
    @Test
    fun aCommitteeSaysWhoAnEmailIs() {
        val d = mv.mns.ngo.data.ChatNames.wanted(listOf(mv.mns.ngo.data.AccessEntry("ali@x.mv", active = true, owner = false, permissions = emptyList())),
            emptyMap(), emptyMap(), emptyMap(), listOf(mv.mns.ngo.data.ChatNames.Known("ALI@x.mv", "Ali Sameem", member = "m1")))
        assertEquals(mapOf("ali@x.mv" to mv.mns.ngo.data.ChatName("Ali Sameem", "", "m1")), d)
    }

    @Test
    fun aChatMarksWhereItsNewMessagesStart_onceAfterEachDaysMark() {
        val day1 = java.util.GregorianCalendar(2026, 11, 29, 10, 0).time
        val day2 = java.util.GregorianCalendar(2026, 11, 30, 9, 0).time
        val msgs = listOf(ChatMessage("a", "b@x.mv", "Ali", "Hi", day1), ChatMessage("b", "me@x.mv", "Me", "Hello", day1),
            ChatMessage("c", "b@x.mv", "Ali", "News", day2))
        assertEquals(listOf("day-20261229", "a", "b", "day-20261230", "new-line", "c"), mv.mns.ngo.ui.messages.chatRows(msgs, "c", withNotice = false))
        assertEquals(listOf("notice", "day-20261229", "a", "b", "day-20261230", "c"), mv.mns.ngo.ui.messages.chatRows(msgs, null, withNotice = true))
        assertEquals(listOf("empty"), mv.mns.ngo.ui.messages.chatRows(emptyList(), null, withNotice = false))
    }
}
