package com.cereal.client.application.exception

/**
 * What the Interactor base class wraps an unexpected failure in (already reported to Sentry). Its own
 * cause is technical, so the UI shows a generic message for it rather than [message] or the cause's text.
 */
class UnexpectedException(
    cause: Throwable,
) : CerealException("An unexpected error occurred, we are notified about this and will fix it asap.", cause)
