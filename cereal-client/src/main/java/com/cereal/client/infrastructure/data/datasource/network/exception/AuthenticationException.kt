package com.cereal.client.infrastructure.data.datasource.network.exception

import com.cereal.client.application.exception.CerealException

/** No token, or the server rejected it with a 401: the user must sign in. Expected, so never reported to Sentry. */
class AuthenticationException : CerealException("User is not authenticated, please login.")
