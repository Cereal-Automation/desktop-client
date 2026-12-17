package com.cereal.client.domain.model.auth

/** The second factor sent with a password login for an account that has two-factor authentication on. */
sealed interface TwoFactorCode {
    val value: String

    /** The 6-digit code from the user's authenticator app. */
    data class Totp(
        override val value: String,
    ) : TwoFactorCode

    /** One of the user's single-use recovery codes. */
    data class Recovery(
        override val value: String,
    ) : TwoFactorCode
}
