package mv.mns.ngo.ui.reports

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import mv.mns.ngo.ui.Dates
import java.util.Locale

/*
 * The annual report's own language (owner, 2026-12-28: "even if the app is in English, I should be able to write the
 * report in Dhivehi; and an English NGO in English with the app in Dhivehi"). The report's words (its starting headings,
 * what the app fills in, the Word and PDF words) are written in it; the screens around them stay in the app's language.
 */

/** The languages a report can be written in, each said in its own words. */
internal val REPORT_LANGUAGES = listOf("dv" to "ދިވެހި (Dhivehi)", "en" to "English")

/** A new format's language until the organisation chooses: Dhivehi, the ministry's language. */
internal const val REPORT_LANGUAGE_FIRST = "dv"

/** The language of the report or format being worked on, for [inReportLanguage]; "" is the app's language. */
internal val LocalReportLanguage = staticCompositionLocalOf { "" }

/** The app's resources in [language] ("" or the app's own: the app's context as it is). */
internal fun Context.inLanguage(language: String): Context {
    if (language.isBlank() || resources.configuration.locales[0]?.language == language) return this
    val config = Configuration(resources.configuration).apply { setLocale(Locale(language)); setLayoutDirection(Locale(language)) }
    return createConfigurationContext(config)
}

/**
 * [content] worked out with the report's words: texts, kinds of activities and dates in the report's language. Only what
 * goes into the report is made here; nothing shown around it.
 */
@Composable
internal fun <T> inReportLanguage(language: String = LocalReportLanguage.current, content: @Composable () -> T): T {
    val base = LocalContext.current
    val context = remember(base, language) { base.inLanguage(language) }
    if (context === base) return content()
    val result = arrayOfNulls<Any?>(1)
    CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides context.resources.configuration) { result[0] = content() }
    @Suppress("UNCHECKED_CAST")
    return result[0] as T
}

/** A date as the words around it are written: the report's language inside [inReportLanguage], else the app's. */
@Composable
internal fun reportDate(value: String): String = Dates.shown(value, LocalConfiguration.current.locales[0]?.language == "dv")

/** The same for words made outside composition, from [context] ([Context.inLanguage]). */
internal fun reportDate(context: Context, value: String): String = Dates.shown(value, context.resources.configuration.locales[0]?.language == "dv")
