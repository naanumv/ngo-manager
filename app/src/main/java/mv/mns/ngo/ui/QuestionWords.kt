package mv.mns.ngo.ui

import mv.mns.ngo.Languages
import mv.mns.ngo.data.FormField

/*
 * An organisation's own questions (members, activities, money entries, notice replies) in the
 * language the app is showing. Only what people read goes through these; set-up, exports and
 * stored answers keep the organisation's own words, so nothing recorded changes with the language.
 */

/** The app's language; English where it can't be read (it is only ever needed to pick words). */
private fun shownLanguage(): String = runCatching { Languages.current() }.getOrDefault("en")

/** The question in the language the app is showing, or the organisation's own words. */
val FormField.shown: String get() = labelIn(shownLanguage())

/** A stored choice in the language the app is showing, or as stored. */
fun FormField.shownChoice(choice: String): String = choiceIn(choice, shownLanguage())

/**
 * The app's own words for [id] in every language it offers, so a file written in any of them
 * (column names, "Yes", "No") is read the same whichever language the person has chosen now.
 */
@androidx.compose.runtime.Composable
fun inEveryLanguage(id: Int): Set<String> {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(id) {
        Languages.supported.map { language ->
            val config = android.content.res.Configuration(context.resources.configuration)
            config.setLocale(java.util.Locale.forLanguageTag(language.tag))
            context.createConfigurationContext(config).getString(id)
        }.toSet()
    }
}
