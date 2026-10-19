package mv.mns.ngo.auth

import mv.mns.ngo.R

/**
 * Checks what was typed before anything is sent, so mistakes are explained at once in plain words.
 * Returns the message to show (a text resource), or null when the input is fine.
 */
object SignInInput {

    const val MIN_PASSWORD_LENGTH = 8

    // Deliberately simple: something@something.something, no spaces. Firebase does the real check.
    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun cleanEmail(email: String): String = email.trim()

    fun emailProblem(email: String): Int? = when {
        cleanEmail(email).isEmpty() -> R.string.error_email_missing
        !EMAIL.matches(cleanEmail(email)) -> R.string.error_email_invalid
        else -> null
    }

    /** For signing in: any password the account already has is accepted. */
    fun passwordProblem(password: String): Int? =
        if (password.isEmpty()) R.string.error_password_missing else null

    /** For a new account: long enough to be safe. */
    fun newPasswordProblem(password: String): Int? = when {
        password.isEmpty() -> R.string.error_password_missing
        password.length < MIN_PASSWORD_LENGTH -> R.string.error_password_short
        else -> null
    }
}
