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
