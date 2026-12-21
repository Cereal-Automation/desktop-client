package com.cereal.client.infrastructure.provider.inmemory

import com.cereal.client.domain.model.affiliate.AffiliateConfig
import com.cereal.client.domain.provider.AffiliateConfigProvider

/**
 * Serves [config] from memory, for the sandboxed `mock` flavor and tests. `null` is "no config".
 * [refresh] only counts its calls in [refreshCount].
 */
class InMemoryAffiliateConfigProvider(
    var config: AffiliateConfig? = null,
) : AffiliateConfigProvider {
    @Volatile
    var refreshCount = 0
        private set

    override suspend fun getConfig(): AffiliateConfig? = config

    override suspend fun refresh() {
        refreshCount++
    }
}
