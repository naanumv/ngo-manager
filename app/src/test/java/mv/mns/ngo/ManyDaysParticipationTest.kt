package mv.mns.ngo

import mv.mns.ngo.data.ClassSession
import mv.mns.ngo.data.ManyDaysParticipation
import org.junit.Assert.assertEquals
import org.junit.Test

class ManyDaysParticipationTest {
    private val days = listOf(
        ClassSession("s1", "2026-11-01", present = setOf("rashid", "sara"), participation = mapOf("sara" to 3)),
        ClassSession("s2", "2026-11-03", present = setOf("rashid"), excused = setOf("sara")),
        ClassSession("s3", "2026-11-05", present = setOf("sara")))

    @Test
    fun eachStudentTheirOwnMark_onlyOnDaysTheyWerePresent_anyDayChanged() {
        // Owner, 2026-12-06: "Muhammad Rashid 5 marks, given to every day he was present, not absent or excused days".
        val own = mapOf("rashid" to 5, "sara" to 4)
        val changed = ManyDaysParticipation.give(days, setOf("rashid", "sara"), "2026-11-01", "2026-11-05", keepGiven = true,
            markOf = { own.getValue(it) }, dayMarks = mapOf(ManyDaysParticipation.dayKey("2026-11-03", "rashid") to 2))
        assertEquals(mapOf("s1" to mapOf("sara" to 3, "rashid" to 5), "s2" to mapOf("rashid" to 2), "s3" to mapOf("sara" to 4)),
            changed.associate { it.id to it.participation })
        // Not keeping marks given: Sara's 3 becomes her own mark too.
        val all = ManyDaysParticipation.give(days, setOf("rashid", "sara"), "2026-11-01", "2026-11-05", keepGiven = false, markOf = { own.getValue(it) })
        assertEquals(4, all.first { it.id == "s1" }.participation["sara"])
    }

    @Test
    fun eachStartsFromTheirAverageSoFar() {
        assertEquals(3, ManyDaysParticipation.average("sara", days))
        assertEquals(null, ManyDaysParticipation.average("rashid", days))
    }
}
