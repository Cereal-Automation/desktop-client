package com.cereal.client.application.exception

/**
 * The password was accepted, but the account has two-factor authentication on: the login has to be
 * repeated with a [com.cereal.client.domain.model.auth.TwoFactorCode]. Also thrown when the code sent
 * was wrong, with the server's message.
 */
class TwoFactorRequiredException(
    message: String,
    cause: Throwable? = null,
) : CerealException(message, cause)
