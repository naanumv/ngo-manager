package mv.mns.ngo

import mv.mns.ngo.data.ReportCategory
import mv.mns.ngo.data.ReportPresence
import mv.mns.ngo.data.SectionChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Several people working on one annual report section at once (owner, 2026-11-15): each person's sorting is joined
 * to what others saved meanwhile, never written over; and who is working where is known.
 */
class ReportTogetherTest {
    private val education = ReportCategory("edu", "Education")
    private val social = ReportCategory("soc", "Social")
    private val start = SectionChoices(categories = listOf(education, social))

    @Test
    fun twoPeoplePuttingDifferentActivitiesUnderTheSameCategory_bothAreKept() {
        val ali = start.place(listOf("a:1"), "edu")
        val mariyam = start.place(listOf("a:2"), "edu")
        // Ali saved first; Mariyam's phone still had the start when she sorted.
        val saved = SectionChoices.merge(start, mariyam, theirs = ali)
        assertEquals(mapOf("a:1" to "edu", "a:2" to "edu"), saved.placed)
    }

    @Test
    fun twoPeopleUsingDifferentCategories_bothAreKept() {
        val ali = start.place(listOf("a:1"), "edu")
        val mariyam = start.place(listOf("a:2", "a:3"), "soc")
        assertEquals(mapOf("a:1" to "edu", "a:2" to "soc", "a:3" to "soc"), SectionChoices.merge(start, mariyam, theirs = ali).placed)
    }

    @Test
    fun bothMovingTheSameActivity_theLaterMoveStands() {
        val ali = start.place(listOf("a:1"), "edu")
        val mariyam = start.place(listOf("a:1"), "soc")
        assertEquals("soc", SectionChoices.merge(start, mariyam, theirs = ali).placed["a:1"])
    }

    @Test
    fun aCategoryAddedByOne_andOneRenamedByAnother_bothStay() {
        val sports = ReportCategory("spo", "Sports")
        val ali = start.withCategory(sports)
        val mariyam = start.withCategory(education.copy(name = "Education and training"))
        val saved = SectionChoices.merge(start, mariyam, theirs = ali)
        assertEquals(listOf("Education and training", "Social", "Sports"), saved.categories.map { it.name })
    }

    @Test
    fun aCategoryTakenAway_andItsActivitiesSortedAgain_othersChangesStay() {
        val withItems = start.place(listOf("a:1"), "soc").place(listOf("a:2"), "edu")
        val ali = withItems.place(listOf("a:3"), "edu")
        val mariyam = withItems.withoutCategory("soc")
        val saved = SectionChoices.merge(withItems, mariyam, theirs = ali)
        assertEquals(listOf("edu"), saved.categories.map { it.id })
        assertEquals(mapOf("a:2" to "edu", "a:3" to "edu"), saved.placed)
    }

    @Test
    fun anActivityPutUnderACategoryAnotherTookAway_isNotSortedAnyMore() {
        val ali = start.place(listOf("a:5"), "soc")
        val mariyam = start.withoutCategory("soc")
        val saved = SectionChoices.merge(start, mariyam, theirs = ali)
        assertFalse(saved.isSorted("a:5"))
        assertFalse("a:5" in saved.placed)
    }

    @Test
    fun movingCategories_keepsTheNewOrder_andAnotherPersonsNewCategory() {
        val sports = ReportCategory("spo", "Sports")
        val ali = start.withCategory(sports)
        val mariyam = start.moveCategory("soc", -1)
        assertEquals(listOf("soc", "edu", "spo"), SectionChoices.merge(start, mariyam, theirs = ali).categories.map { it.id })
    }

    @Test
    fun leavingOutAndBringingBack_eachPersonsOwnChange() {
        val base = SectionChoices(leftOut = setOf("m1"))
        val ali = base.toggled("m2", false)
        val mariyam = base.toggled("m1", true)
        assertEquals(setOf("m2"), SectionChoices.merge(base, mariyam, theirs = ali).leftOut)
    }

    @Test
    fun nothingChanged_whatIsSavedStays() {
        val ali = start.place(listOf("a:1"), "edu").copy(groupBy = SectionChoices.BY_KIND)
        assertEquals(ali, SectionChoices.merge(start, start, theirs = ali))
    }

    @Test
    fun whoIsWorking_othersOnly_andNotThoseGoneQuiet() {
        val now = 10_000_000L
        val all = listOf(
            ReportPresence("me@b.mv", "Me", "s1", ReportPresence.WRITING, now),
            ReportPresence("ali@b.mv", "Ali", "s1", ReportPresence.SORTING, now - 30_000),
            ReportPresence("old@b.mv", "Old", "s1", ReportPresence.WRITING, now - ReportPresence.FRESH - 1),
            ReportPresence("mar@b.mv", "Mariyam", "s2", ReportPresence.WRITING, now))
        assertEquals(listOf("Ali"), ReportPresence.others(all, "s1", "me@b.mv", now).map { it.name })
        assertTrue(all[1].fresh(now))
        assertFalse(all[2].fresh(now))
    }
}
