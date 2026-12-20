package com.cereal.client.infrastructure.provider

import com.cereal.client.domain.model.affiliate.AffiliateConfig
import com.cereal.client.domain.model.affiliate.AffiliateDomain
import com.cereal.client.domain.model.affiliate.AffiliateProgram
import com.cereal.client.domain.model.affiliate.KnownAffiliateTags
import com.cereal.client.domain.provider.AffiliateConfigProvider
import com.cereal.client.infrastructure.data.datasource.database.KeyValueDataSource
import com.cereal.client.infrastructure.data.datasource.network.MarketplaceDataSource
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import kotlin.coroutines.cancellation.CancellationException

/**
 * Keeps the raw signed affiliate config body under [CACHE_KEY]: replaced on each successful fetch, never expired.
 * There is no bundled fallback, so without a cached copy that parses there is no config and nothing is rewritten.
 */
class AffiliateConfigProviderImpl(
    private val marketplaceDataSource: MarketplaceDataSource,
    private val keyValueDataSource: KeyValueDataSource,
) : AffiliateConfigProvider {
    private val logger = LoggerFactory.getLogger(AffiliateConfigProviderImpl::class.java)

    override suspend fun getConfig(): AffiliateConfig? = keyValueDataSource.getStringByKey(CACHE_KEY).first()?.let(::parse)

    override suspend fun refresh() {
        try {
            val raw = marketplaceDataSource.getAffiliateConfig()
            // A body that doesn't parse would only replace a good copy with "no config", so it counts as a failed fetch.
            if (parse(raw) == null) return logger.warn("Keeping the cached affiliate config: the fetched one doesn't parse")
            keyValueDataSource.setStringByKey(CACHE_KEY, raw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Keeping the cached affiliate config: fetch failed: ${e.message}")
        }
    }

    private fun parse(raw: String): AffiliateConfig? =
        try {
            json.decodeFromString<ConfigBody>(raw).toDomain()
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException.
            logger.warn("Affiliate config doesn't parse: ${e.message}")
            null
        }

    @Serializable
    private data class ConfigBody(
        val programs: List<ProgramBody>,
        val knownTags: KnownTagsBody,
    ) {
        fun toDomain() =
            AffiliateConfig(
                programs =
                    programs
                        .filter { it.usesOnlyKnownPlaceholders() }
                        .map { program -> AffiliateProgram(program.domains.map { AffiliateDomain(it.domain, it.pathPrefixes) }, program.template) },
                knownTags = KnownAffiliateTags(knownTags.params, knownTags.clickHosts),
            )
    }

    @Serializable
    private data class ProgramBody(
        val domains: List<DomainBody>,
        val template: String,
    ) {
        fun usesOnlyKnownPlaceholders() = PLACEHOLDER.findAll(template).all { it.value in setOf(AffiliateProgram.URL_PLACEHOLDER, AffiliateProgram.SUBID_PLACEHOLDER) }
    }

    @Serializable
    private data class DomainBody(
        val domain: String,
        val pathPrefixes: List<String> = emptyList(),
    )

    @Serializable
    private data class KnownTagsBody(
        val params: List<String>,
        val clickHosts: List<String>,
    )

    companion object {
        const val CACHE_KEY = "affiliate_config"
        private val PLACEHOLDER = Regex("\\{[^}]*\\}")
        private val json = Json { ignoreUnknownKeys = true }
    }
}
