package mv.mns.ngo

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguagesTest {

    @Test
    fun appChoiceWinsOverPhoneLanguage() {
        assertEquals("dv", Languages.resolve(appLanguage = "dv", systemLanguage = "en"))
    }

    @Test
    fun phoneLanguageIsUsedWhenNothingChosen() {
        assertEquals("dv", Languages.resolve(appLanguage = null, systemLanguage = "dv"))
    }

    @Test
    fun unsupportedLanguageFallsBackToEnglish() {
        assertEquals("en", Languages.resolve(appLanguage = null, systemLanguage = "fr"))
    }

    @Test
    fun everyLanguageHasANameInItsOwnScript() {
        Languages.supported.forEach { assert(it.nativeName.isNotBlank()) }
    }
}
