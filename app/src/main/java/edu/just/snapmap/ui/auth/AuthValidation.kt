package edu.just.snapmap.ui.auth

import androidx.annotation.StringRes
import edu.just.snapmap.R

object AuthValidation {
    const val MIN_PASSWORD = 8
    const val MAX_DISPLAY_NAME = 40

    private val emailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    @StringRes
    fun emailError(email: String): Int? = when {
        email.isBlank() -> R.string.auth_error_email_required
        !emailPattern.matches(email.trim()) -> R.string.auth_error_email_invalid
        else -> null
    }

    @StringRes
    fun passwordError(password: String): Int? = when {
        password.isEmpty() -> R.string.auth_error_password_required
        password.length < MIN_PASSWORD -> R.string.auth_error_password_short
        else -> null
    }

    @StringRes
    fun confirmError(password: String, confirm: String): Int? =
        if (confirm != password) R.string.auth_error_password_mismatch else null

    @StringRes
    fun displayNameError(name: String): Int? = when {
        name.isBlank() -> R.string.auth_error_name_required
        name.trim().length > MAX_DISPLAY_NAME -> R.string.auth_error_name_long
        else -> null
    }
}
