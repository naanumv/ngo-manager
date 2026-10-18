package mv.mns.ngo

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * The languages the app offers. Adding a language = one new strings.xml folder plus one line here.
 * Names are written in their own language, so everyone can find theirs.
 */
object Languages {

    data class Language(val tag: String, val nativeName: String)

    val supported = listOf(
        Language("en", "English"),
        Language("dv", "ދިވެހި")
    )

    /** The language the app is showing now. */
    fun current(): String = resolve(
        appLanguage = AppCompatDelegate.getApplicationLocales()[0]?.language,
        systemLanguage = Locale.getDefault().language
    )

    /** The app's own choice wins, then the phone's language, then English. */
    fun resolve(appLanguage: String?, systemLanguage: String?): String =
        listOf(appLanguage, systemLanguage).firstOrNull { tag -> supported.any { it.tag == tag } } ?: "en"

    /** Android saves the choice and reopens the screen in the new language. */
    fun select(tag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }
}
