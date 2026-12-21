package com.cereal.client.infrastructure.data.repository.inmemory

import com.cereal.client.domain.repository.AffiliateLinksRepository
import com.cereal.client.infrastructure.bootstrap.BootstrapPreferenceKey

class InMemoryAffiliateLinksRepository(
    @Volatile private var enabled: Boolean = BootstrapPreferenceKey.AffiliateLinksEnabled.defaultValue,
) : AffiliateLinksRepository {
    override fun isEnabled(): Boolean = enabled

    override fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }
}
