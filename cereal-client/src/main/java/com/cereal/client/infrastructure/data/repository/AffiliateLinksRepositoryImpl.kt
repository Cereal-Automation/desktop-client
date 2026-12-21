package com.cereal.client.infrastructure.data.repository

import com.cereal.client.domain.repository.AffiliateLinksRepository
import com.cereal.client.infrastructure.bootstrap.BootstrapPreferenceKey
import com.cereal.client.infrastructure.bootstrap.BootstrapPreferences

/** Keeps Affiliate links in the [BootstrapPreferences] store, next to Share diagnostics, so it is per install. */
class AffiliateLinksRepositoryImpl(
    private val preferences: BootstrapPreferences,
) : AffiliateLinksRepository {
    override fun isEnabled(): Boolean = preferences.get(BootstrapPreferenceKey.AffiliateLinksEnabled)

    override fun setEnabled(enabled: Boolean) {
        preferences.set(BootstrapPreferenceKey.AffiliateLinksEnabled, enabled)
    }
}
