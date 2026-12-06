package mv.mns.ngo

import mv.mns.ngo.data.CalendarDraft
import mv.mns.ngo.data.CalendarDraft.State
import mv.mns.ngo.data.CalendarEntry
import org.junit.Assert.assertEquals
import org.junit.Test

/** The academic calendar planned in a draft, then published (owner, 2026-12-06: "just like the policies"). */
class CalendarDraftTest {
    private val day = CalendarEntry("a", "National Day", "2026-12-10", kind = CalendarEntry.NO_CLASSES)
    private val camp = CalendarEntry("b", "Camp", "2026-12-20", kind = CalendarEntry.EVENT)

    @Test
    fun theDraftShowsTheCalendarAsItWillBe_andSaysWhatChanges() {
        val exams = CalendarEntry("c", "Final exams", "2026-12-10", "2026-12-13", CalendarEntry.EXAMS)
        val draft = mapOf("a" to day.copy(title = "National Day holiday"), "b" to null, "c" to exams)
        val published = listOf(day, camp)
        assertEquals(listOf("National Day holiday", "Final exams"), CalendarDraft.merged(published, draft).map { it.title })
        assertEquals(State.CHANGED, CalendarDraft.stateOf("a", published, draft))
        assertEquals(State.REMOVED, CalendarDraft.stateOf("b", published, draft))
        assertEquals(State.NEW, CalendarDraft.stateOf("c", published, draft))
        assertEquals(listOf("b"), CalendarDraft.removed(published, draft).map { it.id })
        assertEquals(3, CalendarDraft.count(published, draft))
        // Changed back to as published: nothing waits for it.
        assertEquals(null, CalendarDraft.stateOf("a", published, mapOf("a" to day)))
        assertEquals(0, CalendarDraft.count(published, mapOf("a" to day)))
    }
}
