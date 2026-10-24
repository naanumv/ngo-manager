package mv.mns.ngo.ui

import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.Languages
import mv.mns.ngo.R
import java.util.Locale

/**
 * The language, as a drop-down: "Language: English. Choose" opens the list of languages. Each name
 * is marked with its own language so screen readers read it with the right voice. After a change
 * Android reopens the screen; focus goes back to this button, not the top.
 */
@Composable
fun LanguageChoice(selected: String, onSelect: (String) -> Unit) {
    var justChanged by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    Section {
        DropDownChoice(
            label = stringResource(R.string.language_heading),
            options = Languages.supported.map { language ->
                language.tag to SpannableString(language.nativeName).apply {
                    setSpan(LocaleSpan(Locale.forLanguageTag(language.tag)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            },
            selected = selected,
            modifier = Modifier.focusRequester(focus)
        ) { tag ->
            justChanged = true
            onSelect(tag)
        }
    }
    LaunchedEffect(justChanged) {
        if (justChanged) {
            runCatching { focus.requestFocus() }
            justChanged = false
        }
    }
}
