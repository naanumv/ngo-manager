package mv.mns.ngo

import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * A notification goes from the phone once what it is about is seen in the app (owner, 2026-12-12: as in Telegram,
 * none stays behind in the panel or in the app's badge).
 */
@RunWith(RobolectricTestRunner::class)
class NotificationTopicsTest {

    @Test
    fun eachKindIsAboutWhatItOpens() {
        assertEquals("class|o1|c1", Notifications.topicOf(mapOf("kind" to "class_unmarked", "org" to "o1", "classId" to "c1", "id" to "c1:2026-12-12")))
        assertEquals("class|o1|c1", Notifications.topicOf(mapOf("kind" to "class_work", "org" to "o1", "classId" to "c1", "id" to "w9")))
        assertEquals("group|o1|g1", Notifications.topicOf(mapOf("kind" to "meeting_live", "org" to "o1", "groupId" to "g1", "id" to "m1")))
        assertEquals("entry|o1|e1", Notifications.topicOf(mapOf("kind" to "entry_waiting", "org" to "o1", "id" to "e1")))
        assertEquals("request|o1|r1", Notifications.topicOf(mapOf("kind" to "request_decided", "org" to "o1", "id" to "r1")))
        assertEquals("applications|o1", Notifications.topicOf(mapOf("kind" to "application_waiting", "org" to "o1")))
        assertEquals("notice|o1|n1", Notifications.topicOf(mapOf("kind" to "notice_posted", "org" to "o1", "id" to "n1", "groupId" to "g1")))
        assertEquals("task|o1|t1", Notifications.topicOf(mapOf("kind" to "task_answered", "org" to "o1", "id" to "t1")))
        // Cleared only when tapped.
        assertEquals("", Notifications.topicOf(mapOf("kind" to "change_answered", "org" to "o1")))
        assertEquals("", Notifications.topicOf(mapOf("kind" to "class_work", "classId" to "c1")))
    }

    @Test
    fun seeingAClassTakesOnlyItsNotificationsAway() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        fun shown(kind: String, classId: String, id: String) =
            Notifications.words(context, mapOf("kind" to kind, "org" to "o1", "orgName" to "BVISM", "class" to "Arabic", "classId" to classId,
                "id" to id, "date" to "2026-12-12", "title" to "Lesson 3"))!!
        Notifications.show(context, shown("class_unmarked", "c1", "c1:2026-12-12"))
        Notifications.show(context, shown("class_work", "c1", "w1"))
        Notifications.show(context, shown("class_work", "c2", "w2"))
        val manager = context.getSystemService(NotificationManager::class.java)
        assertEquals(3, shadowOf(manager).allNotifications.size)
        Notifications.seen(context, Notifications.classTopic("o1", "c1"))
        assertEquals(listOf("class|o1|c2"), manager.activeNotifications.map { it.tag })
    }

    @Test
    fun aNoticePostedWithANotificationSaysWhereFromAndWho() {
        // Owner, 2026-12-16: notices posted "with a notification" never reached the phones.
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val shown = Notifications.words(context, mapOf("kind" to "notice_posted", "org" to "o1", "orgName" to "BVISM", "group" to "Hingaa committee",
            "title" to "Day 5", "who" to "Mohamed Nahil", "id" to "n1"))!!
        assertEquals("New notice from Hingaa committee", shown.title)
        assertEquals("Day 5. Posted by Mohamed Nahil.", shown.text)
        assertEquals(Notifications.IMPORTANT, shown.channel)
        assertEquals(mv.mns.ngo.data.NotifyRules.How.LOUD, mv.mns.ngo.data.NotifyRules.how("notice_posted", "", true,
            mv.mns.ngo.data.NotifyRules.Choices(off = mv.mns.ngo.data.NotifyRules.Part.entries.toSet()), "10:00", "2026-12-16"))
    }

    @Test
    fun aTasksNotificationSaysWhoAndWhat_andEachAnswerIsItsOwn() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        fun words(vararg extra: Pair<String, String>) = Notifications.words(context, mapOf("org" to "o1", "orgName" to "BVISM", "id" to "t1",
            "title" to "Camp report", "due" to "2027-01-10") + extra)!!
        val given = words("kind" to "task_given", "who" to "Aishath")
        assertEquals("New task from Aishath", given.title)
        assertEquals("Camp report. Due ${mv.mns.ngo.ui.Dates.shown("2027-01-10")}", given.text)
        val ali = words("kind" to "task_answered", "who" to "Ali", "status" to "more_time")
        val hassan = words("kind" to "task_answered", "who" to "Hassan", "status" to "submitted")
        assertEquals("Ali: More time asked", ali.title)
        assertEquals(true, ali.key != hassan.key)
        // Tasks can be turned off as a part, like the other tools.
        assertEquals(mv.mns.ngo.data.NotifyRules.Part.TASKS, mv.mns.ngo.data.NotifyRules.partOf("task_late"))
    }
}
