package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityColumns
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One export: with everything it imports back exactly; with fewer columns it is a table (owner, 2026-11-16). */
class ActivityExportTest {
    private val c = ActivityImport.ENGLISH_COLUMNS.map { setOf(it.lowercase()) }
    private val columns = ActivityColumns(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8], c[9],
        ActivityImport.ENGLISH_KINDS, ActivityImport.ENGLISH_INVOLVEMENT)
    private val settings = ActivitySettings()
    private val activities = listOf(
        Activity("1", "2026-02-04", "@event", Activity.ATTENDED, partners = listOf("Ministry of Health, Family and Welfare"),
            place = "Hotel Jen", title = "Launch of NAPDI", notes = "Said, with a comma", series = "NAPDI"),
        Activity("2", "2026-05-08", "@workshop", Activity.TOOK_PART, partners = listOf("Islamic University of Maldives", "Maldives Police Service"),
            guests = listOf("Simaau Abdu Raheem"), title = "Road safety"),
        Activity("3", "2025-12-11", "@meeting", Activity.HELD, title = "Planning"),
        // An audience counted, estimated, by the organisation's groups (owner, 2026-11-16).
        Activity("4", "2026-07-31", "@awareness", Activity.HELD, title = "Awareness Camp 1",
            reached = mv.mns.ngo.data.Reached(220, estimate = true, parts = listOf("Women" to 120, "Men" to 90))),
        Activity("5", "2026-10-10", "@awareness", Activity.HELD, title = "Awareness Camp 2",
            reached = mv.mns.ngo.data.Reached(0, parts = listOf("Children" to 40))))

    private fun reimport(rows: List<List<String>>) =
        ActivityImport.check(settings, rows, emptyList<Person>(), columns)

    @Test
    fun everythingExported_importsBackTheSame() {
        val back = reimport(ActivityImport.exportRows(activities, settings.form, emptyList()))
        assertTrue(back.problems.isEmpty())
        fun same(a: Activity) = listOf(a.date, a.kind, a.involvement, a.partners, a.place, a.guests, a.series, a.title, a.notes, a.reached)
        assertEquals(activities.sortedBy { it.date }.map(::same), back.ready.map { same(it.activity) })
    }

    @Test
    fun onlySomeColumns_inTheFilesOrder_andWithoutTheNeededOnesItCannotImport() {
        val rows = ActivityImport.exportRows(activities, settings.form, listOf("Short title", "Date"))
        assertEquals(listOf("Date", "Short title"), rows.first())
        assertEquals(listOf("2025-12-11", "Planning"), rows[1])
        assertTrue(ActivityImport.NEEDED_COLUMNS.any { it !in rows.first() })
    }
}
