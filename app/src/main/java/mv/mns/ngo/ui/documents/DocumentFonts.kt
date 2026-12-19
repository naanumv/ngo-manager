package mv.mns.ngo.ui.documents

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build

/**
 * The fonts documents are written in (owner, 2026-12-19: the same official look on every phone): Noto Sans or Noto
 * Serif for Latin letters, Noto Sans Thaana for Dhivehi, each regular and bold, kept in the app (SIL Open Font
 * Licence, assets/fonts/OFL.txt; the Latin ones keep only the letters documents use). A language added later adds its
 * font here, after Thaana. Without them (Android before 10, or before [init]) the phone's own fonts are used.
 */
object DocumentFonts {
    private var assets: AssetManager? = null
    private val made = HashMap<Pair<Boolean, Boolean>, Typeface>()

    /** Once, when the app starts. */
    fun init(context: Context) {
        assets = context.applicationContext.assets
    }

    /** The document typeface: serif or sans for Latin letters, bold or regular, with Thaana (and the phone's own fonts) after it. */
    fun typeface(serif: Boolean, bold: Boolean): Typeface {
        val fallback = Typeface.create(if (serif) Typeface.SERIF else Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        val assets = assets ?: return fallback
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return fallback
        return synchronized(made) {
            made.getOrPut(serif to bold) {
                runCatching {
                    val weight = if (bold) "Bold" else "Regular"
                    fun family(file: String) = FontFamily.Builder(Font.Builder(assets, "fonts/$file").build()).build()
                    Typeface.CustomFallbackBuilder(family(if (serif) "NotoSerif-$weight.ttf" else "NotoSans-$weight.ttf"))
                        .addCustomFallback(family("NotoSansThaana-$weight.ttf"))
                        .setSystemFallback(if (serif) "serif" else "sans-serif")
                        .build()
                }.getOrDefault(fallback)
            }
        }
    }
}
