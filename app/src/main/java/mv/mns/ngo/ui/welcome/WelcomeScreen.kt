package mv.mns.ngo.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.Languages
import mv.mns.ngo.R
import mv.mns.ngo.ui.InfoRow
import mv.mns.ngo.ui.LanguageChoice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Panel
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
    Panel(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(28.dp)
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
