package mv.mns.ngo

import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.Note
import mv.mns.ngo.ui.notices.PostsOrder
import org.junit.Assert.assertEquals
import org.junit.Test

/** A group's notices and quiet posts are one list in the order they were posted (owner, 2026-12-16). */
class PostsOrderTest {
    @Test
    fun quietAndNotifiedPostsAreOneListNewestFirst_pinnedFirst() {
        val guide5 = BoardNotice("n5", "Guide 5", "x", postedOn = "2026-12-16", postedAt = 5_000L)
        val guide4 = BoardNotice("n4", "Guide 4", "x", postedOn = "2026-12-16", postedAt = 4_000L)
        val guide6 = Note("q6", "Guide 6", "x", groupId = "g1", writtenOn = "2026-12-16", writtenAt = 6_000L)
        val old = Note("q0", "Finance reference note", "x", groupId = "g1", writtenOn = "2026-11-10", changedOn = "2026-12-16")
        val pinned = BoardNotice("p", "Rules", "x", postedOn = "2026-01-01", pinned = true)
        val titles = PostsOrder.merged(listOf(guide4, pinned, guide5), listOf(old, guide6)).map { (it as? BoardNotice)?.title ?: (it as Note).title }
        // A quiet post changed today stays where it was posted, not on top.
        assertEquals(listOf("Rules", "Guide 6", "Guide 5", "Guide 4", "Finance reference note"), titles)
    }
}
