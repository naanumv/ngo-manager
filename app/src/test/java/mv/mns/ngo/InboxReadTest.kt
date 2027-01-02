package mv.mns.ngo

import androidx.test.core.app.ApplicationProvider
import mv.mns.ngo.data.InboxRead
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The Inbox's badge counts what came since it was last opened, and each item is unread until opened (reviewer, build
 * 306: the badge stayed on things already seen, as in no mainstream app).
 */
@RunWith(RobolectricTestRunner::class)
class InboxReadTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun theBadgeCountsOnlyWhatCameSinceTheInboxWasOpened() {
        val approve = InboxRead.mark("approve", "2 to approve")
        val notice = InboxRead.mark("notice_1", "AGM on Saturday")
        assertEquals(2, InboxRead.unseen(listOf(approve, notice), InboxRead.seen(context, "org", "ali@x.mv")))
        InboxRead.sawAll(context, "org", "Ali@x.mv", setOf(approve, notice))
        assertEquals(0, InboxRead.unseen(listOf(approve, notice), InboxRead.seen(context, "org", "ali@x.mv")))
        // A count that changes is news again; someone else on the same phone has their own.
        val more = InboxRead.mark("approve", "3 to approve")
        assertEquals(1, InboxRead.unseen(listOf(more, notice), InboxRead.seen(context, "org", "ali@x.mv")))
        assertEquals(2, InboxRead.unseen(listOf(approve, notice), InboxRead.seen(context, "org", "aisha@x.mv")))
    }

    @Test
    fun anItemIsUnreadUntilOpened_andOnlyWhatIsThereIsKept() {
        val a = InboxRead.mark("a", "one")
        val b = InboxRead.mark("b", "two")
        InboxRead.open(context, "org", "ali@x.mv", a, setOf(a, b))
        assertEquals(setOf(a), InboxRead.opened(context, "org", "ali@x.mv"))
        // Gone from the Inbox, it is forgotten, so the list never grows.
        InboxRead.open(context, "org", "ali@x.mv", b, setOf(b))
        assertEquals(setOf(b), InboxRead.opened(context, "org", "ali@x.mv"))
        InboxRead.openAll(context, "org", "ali@x.mv", setOf(a, b))
        assertEquals(setOf(a, b), InboxRead.opened(context, "org", "ali@x.mv"))
    }
}
