package mv.mns.ngo.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How the app looks for each person, on this phone (Settings -> Accessibility): a text size on top
 * of the phone's own, high contrast, light or dark (as the phone by default), and whether long
 * sections start open. Kept on the phone only; screens follow at once.
 */
object Display {
    /** Normal, Large, Larger, Largest: multiplied with the phone's own text size. */
    val TEXT_SCALES = listOf(1f, 1.15f, 1.3f, 1.5f)

    var textScale by mutableFloatStateOf(1f)
        private set
    var highContrast by mutableStateOf(false)
        private set
    /** Light or dark: [AS_PHONE] (the phone's own setting), [LIGHT] or [DARK]. */
    var theme by mutableStateOf(AS_PHONE)
        private set
    /** Whether long sections (a member's money, activities, attendance) start open; closed unless chosen (owner, 2026-11-11). */
    var sectionsOpen by mutableStateOf(false)
        private set

    /**
     * Whether screen readers say each Home tool's description after its name (reviewer, 2026-12-21: tiles stay compact
     * to the eye; short announcements by default, details for those who choose them).
     */
    var toolDetails by mutableStateOf(false)
        private set

    fun setToolDetails(context: Context, on: Boolean) {
        toolDetails = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("toolDetails", on).apply()
    }

    const val AS_PHONE = ""
    const val LIGHT = "light"
    const val DARK = "dark"

    private const val PREFS = "display"

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        textScale = prefs.getFloat("textScale", 1f).takeIf { it in TEXT_SCALES } ?: 1f
        highContrast = prefs.getBoolean("highContrast", false)
        theme = prefs.getString("theme", AS_PHONE)?.takeIf { it in listOf(AS_PHONE, LIGHT, DARK) } ?: AS_PHONE
        sectionsOpen = prefs.getBoolean("sectionsOpen", false)
        toolDetails = prefs.getBoolean("toolDetails", false)
    }

    fun setSectionsOpen(context: Context, open: Boolean) {
        sectionsOpen = open
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("sectionsOpen", open).apply()
    }

    fun setTheme(context: Context, chosen: String) {
        theme = chosen
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("theme", chosen).apply()
    }

    fun setTextScale(context: Context, scale: Float) {
        textScale = scale
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("textScale", scale).apply()
    }

    fun setHighContrast(context: Context, on: Boolean) {
        highContrast = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("highContrast", on).apply()
    }
}

/**
 * Words people wrote (a message, a reply), in their own direction (reviewer, build 304): each paragraph by its first
 * letter, as messaging apps do, so "Did the canes arrive?" keeps its question mark at the end in the Dhivehi screens
 * too; a paragraph with no letters at all follows the screen. Only for people's own words: the app's texts follow the
 * screen's language, as a Dhivehi sentence may begin with an English name. Android's own text views (lists, text boxes)
 * already work this way; this is for Compose's text, whose paragraphs otherwise all take the screen's direction.
 */
fun androidx.compose.ui.text.TextStyle.inOwnDirection(): androidx.compose.ui.text.TextStyle =
    copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content)

/**
 * [text] kept in its own direction inside a sentence of another language (owner, 2026-12-31: in "4 inside, 2 ވަނަ
 * މާއްދާ to 5 ވަނަ މާއްދާ" the numbers moved and the brackets of (ހ) turned around). Unicode's isolate marks: nothing
 * is shown or read for them; the words around keep their order.
 */
fun isolated(text: String): String = "\u2068$text\u2069"

/**
 * Whether [text] reads the other way from the screen: words wholly in the other direction's letters (an English title
 * on a Dhivehi screen, a Dhivehi name on an English one) read in their own direction; anything holding letters of the
 * screen's own direction (every app text, as each language's texts are written in it) follows the screen. Null: as
 * the screen. Kept apart from Compose so it is tested on its own.
 */
fun otherDirection(text: String, rtlScreen: Boolean): Boolean? {
    var rtl = false
    var ltr = false
    for (c in text) when (Character.getDirectionality(c)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl = true
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr = true
    }
    return when {
        rtlScreen && ltr && !rtl -> false
        !rtlScreen && rtl && !ltr -> true
        else -> null
    }
}

/** A heading or title that may be people's own words ([otherDirection]): shown in their direction when it is the other. */
@androidx.compose.runtime.Composable
fun androidx.compose.ui.text.TextStyle.forWords(text: String): androidx.compose.ui.text.TextStyle {
    val rtlScreen = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    return when (otherDirection(text, rtlScreen)) {
        true -> copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl)
        false -> copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
        null -> this
    }
}
