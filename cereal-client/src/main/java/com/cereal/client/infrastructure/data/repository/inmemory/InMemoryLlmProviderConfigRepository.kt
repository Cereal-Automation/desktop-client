package com.cereal.client.infrastructure.data.repository.inmemory

import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.repository.LlmProviderConfigRepository

/** In-memory [LlmProviderConfigRepository] for the `mock` flavor and tests. Starts unconfigured unless seeded. */
class InMemoryLlmProviderConfigRepository(
    initial: LlmConnection? = null,
) : LlmProviderConfigRepository {
    @Volatile
    private var config: LlmConnection? = initial

    override suspend fun get(): LlmConnection? = config

    override suspend fun save(config: LlmConnection) {
        this.config = config
    }

    override suspend fun clear() {
        config = null
    }
}
