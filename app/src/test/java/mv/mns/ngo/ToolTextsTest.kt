package mv.mns.ngo

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every tool and setting says what it is in its own words (reviewer, 2026-12-21: six tools showed one description in
 * the pictures). Each description text ("..._detail") is different from every other, in both languages.
 */
class ToolTextsTest {
    private fun details(path: String): Map<String, List<String>> {
        val file = listOf(File("src/main/res/$path"), File("app/src/main/res/$path")).first { it.exists() }
        return Regex("""<string name="([^"]+_detail)">(.*?)</string>""").findAll(file.readText())
            .groupBy({ it.groupValues[2].trim() }, { it.groupValues[1] })
    }

    @Test
    fun noTwoDescriptionsAreTheSame() {
        listOf("values/strings.xml", "values-dv/strings.xml").forEach { path ->
            val repeated = details(path).filter { it.value.size > 1 }
            assertTrue("$path: $repeated", repeated.isEmpty())
        }
    }
}
