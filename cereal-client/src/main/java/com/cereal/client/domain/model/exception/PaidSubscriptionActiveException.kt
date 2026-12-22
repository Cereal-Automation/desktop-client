package com.cereal.client.domain.model.exception

import com.cereal.client.application.exception.CerealException

/**
 * Raised when an operation cannot proceed because the script has an active paid subscription that
 * must be managed on the marketplace website (e.g. attempting to remove it locally).
 */
class PaidSubscriptionActiveException :
    CerealException(
        "You have a paid subscription to this script. Cancel it on the marketplace website first, then uninstall the script.",
    )
