package mv.mns.ngo.ui

import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import mv.mns.ngo.R

/**
 * Android's own dialogs (questions, lists to choose from), in the app's look (2026-12-12 design pass): its colours,
 * rounded, light or dark as the app is (chosen in Settings, not only as the phone is), and high contrast when chosen.
 * Android's dialog is kept for how screen readers read it; only its colours and shape change. Every dialog is made here.
 */
object Dialogs {
    fun builder(context: Context): AlertDialog.Builder = AlertDialog.Builder(ContextThemeWrapper(context, theme(context)))

    /** The dialog theme for the app's look now. */
    fun theme(context: Context): Int {
        val dark = when (Display.theme) {
            Display.LIGHT -> false
            Display.DARK -> true
            else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        return when {
            Display.highContrast && dark -> R.style.NgoDialog_DarkHighContrast
            Display.highContrast -> R.style.NgoDialog_LightHighContrast
            dark -> R.style.NgoDialog_Dark
            else -> R.style.NgoDialog_Light
        }
    }
}
