package mv.mns.ngo.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.data.OtherNames

/**
 * A record's name in the app's other languages, under its name box (owner, 2026-12-29): folded until wanted, so a form
 * stays short; once opened (or when any is given), one box per language the app offers, so a language added to the
 * app later appears here with no change to any form.
 */
@Composable
fun OtherNamesInput(names: Map<String, String>, onChange: (Map<String, String>) -> Unit, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(names.values.any { it.isNotBlank() }) }
    if (!open) {
        TextButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.other_names_add))
        }
        return
    }
    mv.mns.ngo.Languages.supported.forEach { language ->
        TextInput(names[language.tag].orEmpty(), { typed -> onChange(names + (language.tag to typed.take(OtherNames.LIMIT))) },
            stringResource(R.string.org_profile_name_in, language.nativeName), kind = InputKind.Words, enabled = enabled)
    }
}
