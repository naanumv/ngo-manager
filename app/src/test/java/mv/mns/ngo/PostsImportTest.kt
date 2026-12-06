package mv.mns.ngo

import mv.mns.ngo.data.PostsImport
import org.junit.Assert.assertEquals
import org.junit.Test

/** Posts from another system, read from a sheet, to bring into a group (owner, 2026-12-05). */
class PostsImportTest {
    @Test
    fun theOldAppsExport_isReadAsPostsWithTheirParagraphsWritersAndDays() {
        val table = listOf(
            listOf("Key", "Title", "Body", "Author", "AuthorUID", "Timestamp", "Status", "Visibility"),
            listOf("-Os1", "Meeting moved", "userdata: 0x0 | The meeting is on Saturday. | Bring the budget.", "BVISM", "u1", "2026-05-11 22:19", "published", "internal"),
            listOf("-Os2", "", "", "BVISM", "u1", "2026-05-12 10:00", "published", "public"),
            listOf("-Os3", "Thanks", "Thank you all.", "Sibghathullah Ahmed", "u2", "12/05/2026", "published", "public"))
        val posts = PostsImport.read(table)
        assertEquals(2, posts.size)
        assertEquals(PostsImport.Post(2, "Meeting moved", "The meeting is on Saturday.\nBring the budget.", "BVISM", "2026-05-11"), posts[0])
        assertEquals("2026-05-12", posts[1].date)
        assertEquals(4, posts[1].row)
        // No title nor text column: nothing to bring in.
        assertEquals(emptyList<PostsImport.Post>(), PostsImport.read(listOf(listOf("Name", "Phone"), listOf("Ali", "7771234"))))
    }

    @Test
    fun postsAlreadyInTheGroup_orMaybe_areToldApart() {
        // Owner, 2026-12-06: the same care as the activities import, so nothing is brought in twice.
        val posts = listOf(
            PostsImport.Post(2, "Meeting moved", "The meeting is on Sunday.", "Ali", "2026-05-11"),
            PostsImport.Post(3, "Meeting moved to Sunday", "Different words.", "Ali", "2026-05-12"),
            PostsImport.Post(4, "Picnic", "We go on Friday.", "Ali", "2026-05-20"),
            PostsImport.Post(5, "", "Same text as kept.", "Ali", ""))
        val here = listOf(Triple("meeting  moved", "x", "2026-05-11"), Triple("Meeting moved (corrected)", "y", "2026-05-12"), Triple("Other", "Same text as kept.", ""))
        assertEquals(mapOf(2 to PostsImport.ALREADY, 3 to PostsImport.MAYBE, 5 to PostsImport.ALREADY), PostsImport.alreadyHere(posts, here))
    }
}
