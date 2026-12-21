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
}
