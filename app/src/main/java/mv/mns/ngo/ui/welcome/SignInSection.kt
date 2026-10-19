package mv.mns.ngo.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.Section

/**
 * Sign in or create an account: Google first (one tap), email and password below, each under its
 * own heading.
 * Typing mistakes are explained under the field and focus moves to the first one, so TalkBack
 * reads it at once. [notice] is the result from the server (wrong password, email sent...).
 */
@Composable
fun SignInSection(
    busy: Boolean,
    notice: Notice?,
    onGoogle: () -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onCreateAccount: (email: String, password: String) -> Unit,
    onForgotPassword: (email: String) -> Unit
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    // The password is never saved with the screen state, so it cannot outlive the screen.
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var passwordError by remember { mutableStateOf<Int?>(null) }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }

    fun submit() {
        emailError = SignInInput.emailProblem(email)
        passwordError = if (creating) SignInInput.newPasswordProblem(password) else SignInInput.passwordProblem(password)
        when {
            emailError != null -> emailFocus.requestFocus()
            passwordError != null -> passwordFocus.requestFocus()
            creating -> onCreateAccount(email, password)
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
                stringResource(if (creating) R.string.email_heading_create else R.string.email_heading_sign_in),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )

            val emailErrorText = emailError?.let { stringResource(it) }
            OutlinedTextField(
                value = email,
                onValueChange = { email = it; emailError = null },
                label = { Text(stringResource(R.string.email_label)) },
                isError = emailErrorText != null,
                supportingText = emailErrorText?.let { { Text(it) } },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(emailFocus)
                    .semantics { if (emailErrorText != null) error(emailErrorText) }
            )

            val passwordErrorText = passwordError?.let { stringResource(it) }
            val showText = stringResource(R.string.show_password)
            val hideText = stringResource(R.string.hide_password)
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; passwordError = null },
                label = {
                    Text(stringResource(if (creating) R.string.new_password_label else R.string.password_label))
                },
                isError = passwordErrorText != null,
                supportingText = passwordErrorText?.let { { Text(it) } },
                singleLine = true,
                enabled = !busy,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }) {
                        Text(if (showPassword) hideText else showText)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(passwordFocus)
                    .semantics { if (passwordErrorText != null) error(passwordErrorText) }
            )

            Button(
                onClick = { submit() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Text(stringResource(if (creating) R.string.create_account_button else R.string.sign_in_button))
            }

            val status = when {
                busy -> stringResource(R.string.working)
                notice != null -> stringResource(notice.text)
                else -> null
            }
            if (status != null) StatusText(status, isError = notice?.isError == true && !busy)

            if (!creating) {
                TextButton(
                    onClick = {
                        emailError = SignInInput.emailProblem(email)
                        if (emailError != null) emailFocus.requestFocus() else onForgotPassword(email)
                    },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.forgot_password)) }
            }
            OutlinedButton(
                onClick = { creating = !creating; passwordError = null },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) {
                Text(stringResource(if (creating) R.string.switch_to_sign_in else R.string.switch_to_create))
            }
        }
    }
}
