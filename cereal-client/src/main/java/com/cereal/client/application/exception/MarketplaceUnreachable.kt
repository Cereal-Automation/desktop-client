package com.cereal.client.application.exception

import java.io.IOException

/** An error response from the server. An interface so the application layer needn't import `ApiException`. */
interface ServerFailure {
    /** The server is down or overloaded, so the same request may succeed later. */
    val isTemporary: Boolean
}

/** No connection, or a server that is temporarily failing: worth retrying, and no verdict on the user's session. */
fun Throwable.isMarketplaceUnreachable(): Boolean =
    when (this) {
        is InvalidSignatureException -> false
        is IOException -> true
        is ServerFailure -> isTemporary
        else -> false
    }
