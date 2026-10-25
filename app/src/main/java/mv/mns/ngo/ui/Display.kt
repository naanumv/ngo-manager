package mv.mns.ngo.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How the app looks for each person, on this phone (Settings -> Accessibility): a text size on top
 * of the phone's own, and high contrast. Kept on the phone only; screens follow at once.
 */
object Display {
    /** Normal, Large, Larger, Largest: multiplied with the phone's own text size. */
    val TEXT_SCALES = listOf(1f, 1.15f, 1.3f, 1.5f)

    var textScale by mutableFloatStateOf(1f)
        private set
    var highContrast by mutableStateOf(false)
        private set

    private const val PREFS = "display"

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        textScale = prefs.getFloat("textScale", 1f).takeIf { it in TEXT_SCALES } ?: 1f
        highContrast = prefs.getBoolean("highContrast", false)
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
