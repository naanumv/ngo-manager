package mv.mns.ngo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every Dhivehi text keeps exactly the marks of its English one (owner, 2026-12-06: translators once added a %2$d
 * the app never fills, which would stop the screen showing it). A mark added, lost or changed fails the build, and
 * so does a text missing from either language.
 */
class TranslationsTest {
    private fun res(path: String): File =
        listOf(File("src/main/res/$path"), File("app/src/main/res/$path")).first { it.exists() }

    /** Each text by name (a plural as name.quantity) with its marks, sorted: %1$s, %d, a new line. */
    private fun marks(path: String): Map<String, List<String>> {
        val xml = res(path).readText()
        val out = mutableMapOf<String, List<String>>()
        val mark = Regex("""%(\d+\$)?[sdf]|\\n""")
        Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
            out[m.groupValues[1]] = mark.findAll(m.groupValues[2]).map { it.value }.sorted().toList()
        }
        Regex("""<plurals name="([^"]+)">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { p ->
            Regex("""<item quantity="(\w+)">(.*?)</item>""", RegexOption.DOT_MATCHES_ALL).findAll(p.groupValues[2]).forEach { i ->
                out[p.groupValues[1] + "." + i.groupValues[1]] = mark.findAll(i.groupValues[2]).map { it.value }.sorted().toList()
            }
        }
        return out
    }

    @Test
    fun everyDhivehiTextKeepsTheMarksOfItsEnglishText() {
        val english = marks("values/strings.xml")
        val dhivehi = marks("values-dv/strings.xml")
        val wrong = english.filter { (name, m) -> dhivehi[name] != null && dhivehi[name] != m }.keys
        assertTrue("Dhivehi texts with other marks than the English: $wrong", wrong.isEmpty())
    }

    @Test
    fun everyTextIsInBothLanguages() {
        // A text and a plural may share a name (activity_people_count): each is counted as its own (2026-12-21: the
        // Dhivehi plural was missing and not noticed).
        fun names(path: String) = marks(path).keys.map { if ('.' in it) "plural " + it.substringBefore('.') else it }.toSet()
        val english = names("values/strings.xml")
        val dhivehi = names("values-dv/strings.xml")
        assertEquals("Only in English: ${english - dhivehi}; only in Dhivehi: ${dhivehi - english}", english, dhivehi)
    }
}
