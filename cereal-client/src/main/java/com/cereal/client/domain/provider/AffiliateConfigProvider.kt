package com.cereal.client.domain.provider

import com.cereal.client.domain.model.affiliate.AffiliateConfig

/** The affiliate config served by our Web app, with a local cached copy that never expires. */
interface AffiliateConfigProvider {
    /** The cached config, or `null` for "no config" (none cached, or it doesn't parse): rewrite nothing. Never fetches. */
    suspend fun getConfig(): AffiliateConfig?

    /** Fetches the config and replaces the cached copy. A failure keeps the cached copy, is logged, and never throws. */
    suspend fun refresh()
}
