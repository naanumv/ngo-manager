package mv.mns.ngo

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every text with its numbers and names filled in, in Dhivehi, the way the app makes them while running (reviewer,
 * 2026-12-21: a translation existing is not the same as it working). Each plural for 1 and for 5; each fill-in with a
 * sample of its kind. A text that fails to fill, or a plural with no Dhivehi letters, is listed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "dv")
class DhivehiRuntimeTextsTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val thaana = Regex("[\\u0780-\\u07BF]")

    /** Sample values for a text's fill-ins: a number for %d, a name for %s, in order. */
    private fun samples(english: String): Array<Any> {
        val marks = Regex("%(\\d)\\$([sd])|%([sd])").findAll(english).map { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            n to (m.groupValues[2].ifEmpty { m.groupValues[3] })
        }.distinct().sortedBy { it.first }.toList()
        return marks.map { (_, kind) -> if (kind == "d") 5 else "BVISM" }.toTypedArray()
    }

    private fun english(id: Int, plural: Boolean): String {
        val en = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.ENGLISH) })
        return if (plural) en.resources.getQuantityString(id, 5) else en.getString(id)
    }

    @Test
    fun everyTextAndPluralFillsInDhivehi() {
        val problems = mutableListOf<String>()
        R.string::class.java.fields.forEach { f ->
            val id = f.getInt(null)
            val en = english(id, false)
            // A text without fill-ins is shown as it is (a lone "%" in "Share needed (%)" is not a fill-in).
            val fill = samples(en)
            runCatching { if (fill.isEmpty()) context.getString(id) else context.getString(id, *fill) }.onFailure { problems += "${f.name}: ${it.message}" }
        }
        R.plurals::class.java.fields.forEach { f ->
            val id = f.getInt(null)
            val en = english(id, true)
            listOf(1, 5).forEach { n ->
                runCatching { context.resources.getQuantityString(id, n, *samples(en).map { if (it is Int) n else it }.toTypedArray()) }
                    .onSuccess { if (!thaana.containsMatchIn(it)) problems += "${f.name} ($n): no Thaana: $it" }
                    .onFailure { problems += "${f.name} ($n): ${it.message}" }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** The example shown in Quizzes must itself be a document the app can read, in both languages. */
    @Test
    fun theQuizDocumentExampleCanBeBroughtIn() {
        val en = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.ENGLISH) })
        for (c in listOf(context, en)) {
            val r = mv.mns.ngo.data.QuizImport.read(c.getString(R.string.quiz_import_example)) { java.util.UUID.randomUUID().toString() }
            org.junit.Assert.assertEquals(emptyList<Any>(), r.problems)
            org.junit.Assert.assertEquals(listOf(mv.mns.ngo.data.QuizQuestion.ONE, mv.mns.ngo.data.QuizQuestion.MANY, mv.mns.ngo.data.QuizQuestion.WRITTEN), r.questions.map { it.kind })
            org.junit.Assert.assertEquals(2, r.questions[0].points)
        }
    }

    /** The sorting list example, in both languages, is a list the app reads: its groups, with "Leave out" leaving out. */
    @Test
    fun theSortingListExampleCanBeBroughtIn() {
        val en = context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.ENGLISH) })
        val year = listOf("2026-03-05" to "Arabic class", "2026-07-31" to "Awareness camp 1", "2026-10-10" to "Awareness camp 2", "2026-01-04" to "Test entry")
            .mapIndexed { i, (d, t) -> mv.mns.ngo.data.Activity("a$i", d, "Other", mv.mns.ngo.data.Activity.HELD, title = t) }
        for (c in listOf(context, en)) {
            val r = mv.mns.ngo.data.SortingList.read(c.getString(R.string.choose_sorting_list_example, "2026"), year)
            org.junit.Assert.assertEquals(emptyList<String>(), r.notFound)
            org.junit.Assert.assertEquals(listOf(false, false, true), r.groups.map { it.leaveOut })
            org.junit.Assert.assertEquals(4, r.placed)
        }
    }
}
