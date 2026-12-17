package com.cereal.client.infrastructure.data.datasource.network.marketplace.request

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequestBody(
    val email: String,
    val password: String,
    @SerialName("device_name") val deviceName: String,
    /** 6-digit TOTP for an account with two-factor authentication. Omitted from the JSON when null. */
    val code: String? = null,
    /** Single-use recovery code, sent instead of [code]. Omitted from the JSON when null. */
    @SerialName("recovery_code") val recoveryCode: String? = null,
)
