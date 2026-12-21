package com.cereal.client.domain.repository

/** The machine-wide Affiliate links choice (Settings → Privacy). Kept on this install only; no server field, no sync. */
interface AffiliateLinksRepository {
    /** Whether links may get an Affiliate rewrite. `true` unless the user has opted out. */
    fun isEnabled(): Boolean

    fun setEnabled(enabled: Boolean)
}
