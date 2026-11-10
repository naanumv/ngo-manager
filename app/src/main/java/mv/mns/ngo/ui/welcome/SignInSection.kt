package mv.mns.ngo.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.spoken
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.TextInput

/**
 * Sign in: Google first (one tap), email and password below, each under its own heading. Nothing is
 * registered here (an organisation adds the email first): the first time with an email, and a forgotten
 * password, are one link to choose a password ([onPasswordLink], owner, 2026-11-10).
 * Typing mistakes are explained under the field and focus moves to the first one, so TalkBack
 * reads it at once. [notice] is the result from the server (wrong password, link sent...).
 */
@Composable
fun SignInSection(
    busy: Boolean,
    notice: Notice?,
    onGoogle: () -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onPasswordLink: (email: String) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    // The password is never saved with the screen state, so it cannot outlive the screen.
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var passwordError by remember { mutableStateOf<Int?>(null) }
    val emailFocus = remember { InputFocus() }
    val passwordFocus = remember { InputFocus() }

    fun submit() {
        emailError = SignInInput.emailProblem(email)
        passwordError = SignInInput.passwordProblem(password)
        when {
            emailError != null -> emailFocus.request()
            passwordError != null -> passwordFocus.request()
            else -> onSignIn(email, password)
        }
    }

    Section {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Each part starts with a real heading and says what it is, so it makes sense when
            // TalkBack reads it alone (no "or ..." that only works if you saw the part before).
            Text(
                stringResource(R.string.sign_in_heading),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            Text(stringResource(R.string.sign_in_intro), style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = onGoogle,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.continue_with_google)) }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stringResource(R.string.email_heading_sign_in),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )

            TextInput(
                value = email,
                onValueChange = { email = it; emailError = null },
                label = stringResource(R.string.email_label),
                kind = InputKind.Email,
                error = emailError?.let { stringResource(it) },
                enabled = !busy,
                focus = emailFocus,
                onNext = { passwordFocus.request(showKeyboard = true) }
            )

            val showText = stringResource(R.string.show_password)
            val hideText = stringResource(R.string.hide_password)
            TextInput(
                value = password,
                onValueChange = { password = it; passwordError = null },
                label = stringResource(R.string.password_label),
                kind = InputKind.Password,
                error = passwordError?.let { stringResource(it) },
                enabled = !busy,
                showSecret = showPassword,
                focus = passwordFocus,
                onDone = { submit() },
                below = {
                    TextButton(onClick = { showPassword = !showPassword }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (showPassword) hideText else showText)
                    }
                }
            )

            Button(
                onClick = { submit() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Text(stringResource(R.string.sign_in_button))
            }

            val status = when {
                busy -> stringResource(R.string.working)
                notice != null -> notice.spoken()
                else -> null
            }
            if (status != null) StatusText(status, isError = notice?.isError == true && !busy)

            // Only the email is needed for the link: a typed password is not checked or sent.
            OutlinedButton(
                onClick = {
                    emailError = SignInInput.emailProblem(email)
                    passwordError = null
                    if (emailError != null) emailFocus.request() else onPasswordLink(email)
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(stringResource(R.string.password_link)) }
        }
    }
}
