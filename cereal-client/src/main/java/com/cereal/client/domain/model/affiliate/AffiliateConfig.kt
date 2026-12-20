package com.cereal.client.domain.model.affiliate

/**
 * The server-managed list of **Affiliate programs** plus the known affiliate tags that veto a rewrite.
 * Empty lists are the kill switch: nothing is rewritten. "No config" (none cached, or a cache that
 * doesn't parse) is modelled as a `null` [AffiliateConfig] and also means no rewrite.
 */
data class AffiliateConfig(
    val programs: List<AffiliateProgram>,
    val knownTags: KnownAffiliateTags,
)

/**
 * One **Affiliate program**: the merchant [domains] it covers and the link [template] that builds a
 * rewritten link. The template's only placeholders are [URL_PLACEHOLDER] and [SUBID_PLACEHOLDER].
 */
data class AffiliateProgram(
    val domains: List<AffiliateDomain>,
    val template: String,
) {
    /** False when [template] has any placeholder other than [URL_PLACEHOLDER] and [SUBID_PLACEHOLDER]; such a program is dropped. */
    fun usesOnlyKnownPlaceholders(): Boolean = PLACEHOLDER.findAll(template).all { it.value in KNOWN_PLACEHOLDERS }

    companion object {
        /** The whole original URL, percent-encoded once as a component. */
        const val URL_PLACEHOLDER = "{url}"

        /** The script package ID. */
        const val SUBID_PLACEHOLDER = "{subid}"

        private val KNOWN_PLACEHOLDERS = setOf(URL_PLACEHOLDER, SUBID_PLACEHOLDER)
        private val PLACEHOLDER = Regex("\\{[^}]*\\}")
    }
}

/**
 * A merchant [domain] (matched as the host or any subdomain of it), optionally limited to URLs whose
 * path starts with one of [pathPrefixes]. Empty [pathPrefixes] means every path.
 */
data class AffiliateDomain(
    val domain: String,
    val pathPrefixes: List<String>,
)

/** A link carrying one of these query [params], or on one of these network [clickHosts], is left alone. */
data class KnownAffiliateTags(
    val params: List<String>,
    val clickHosts: List<String>,
)
