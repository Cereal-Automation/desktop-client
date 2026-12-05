package com.cereal.client.domain.model.exception

import com.cereal.client.application.exception.CerealException
import com.cereal.client.domain.model.llm.LlmConnection

/** Raised when Settings → AI input can't form a valid [LlmConnection]; [field] is the input to fix. */
class InvalidLlmProviderConfigException(
    val field: LlmConnection.Field,
    message: String,
) : CerealException(message)
