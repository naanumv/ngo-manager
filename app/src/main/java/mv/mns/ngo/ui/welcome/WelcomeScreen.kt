package mv.mns.ngo.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import mv.mns.ngo.Languages
import mv.mns.ngo.R
import mv.mns.ngo.ui.InfoRow
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle

/**
 * First screen: what the app is, signing in, and the language choice.
 * [signIn] is the sign-in area, passed in so this screen stays free of sign-in logic (and testable).
 */
@Composable
fun WelcomeScreen(
    versionName: String,
    selectedLanguage: String = Languages.current(),
    onSelectLanguage: (String) -> Unit = Languages::select,
    signIn: @Composable () -> Unit = {}
) {
    Page {
        Hero()
        signIn()
        SectionTitle(stringResource(R.string.language_heading))
        LanguageChoice(selectedLanguage, onSelectLanguage)
        SectionTitle(stringResource(R.string.welcome_highlights))
        Section {
            InfoRow(Icons.Filled.Person, stringResource(R.string.highlight_people))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(Icons.Filled.DateRange, stringResource(R.string.highlight_work))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(Icons.AutoMirrored.Filled.List, stringResource(R.string.highlight_finance))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(Icons.Filled.Lock, stringResource(R.string.highlight_safe))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(Icons.Filled.Face, stringResource(R.string.highlight_access))
        }
        Text(
            stringResource(R.string.version_label, versionName),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun Hero() {
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp)
            )
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(stringResource(R.string.welcome_tagline), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/**
 * Language options as real radio buttons in one group ("English, selected, radio button, 1 of 2").
 * Each name is marked with its own language so TalkBack reads it with the right voice.
 * After a change Android reopens the screen; focus goes back to the chosen language, not the top.
 */
@Composable
private fun LanguageChoice(selected: String, onSelect: (String) -> Unit) {
    var justChanged by rememberSaveable { mutableStateOf(false) }
    val selectedFocus = remember { FocusRequester() }
    Section(Modifier.selectableGroup()) {
        Languages.supported.forEachIndexed { index, language ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val isSelected = language.tag == selected
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .then(if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = {
                            if (!isSelected) {
                                justChanged = true
                                onSelect(language.tag)
                            }
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                RadioButton(selected = isSelected, onClick = null)
                Spacer(Modifier.width(16.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(localeList = LocaleList(language.tag))) { append(language.nativeName) }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    LaunchedEffect(justChanged) {
        if (justChanged) {
            runCatching { selectedFocus.requestFocus() }
            justChanged = false
        }
    }
}
