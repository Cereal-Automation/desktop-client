package com.cereal.client.infrastructure.data.notification

import com.cereal.client.domain.model.exception.NotificationDeliveryException
import java.io.IOException
import java.io.InterruptedIOException

/** The first network error in [error]'s cause chain as a delivery failure, or null when there is none. */
internal fun networkFailure(error: Throwable): NotificationDeliveryException? {
    val io = generateSequence(error) { it.cause }.filterIsInstance<IOException>().firstOrNull() ?: return null
    // OkHttp's call timeout and socket read/connect timeouts are all InterruptedIOExceptions.
    return if (io is InterruptedIOException) NotificationDeliveryException.TimedOut(io) else NotificationDeliveryException.Unreachable(io)
}
