package com.cereal.client.infrastructure.data.datasource.network.marketplace.responses

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ErrorResponse(
    val message: String,
    val errors: List<String>? = null,
    val status: String? = null,
    /** Set on a password login (422) for an account with 2FA: resend with `code` or `recovery_code`. */
    @SerialName("two_factor_required") val twoFactorRequired: Boolean = false,
)
