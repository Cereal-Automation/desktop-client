package com.cereal.client.presentation.marketplace

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import com.cereal.client.domain.model.marketplace.MarketplaceDirection
import com.cereal.client.domain.model.marketplace.MarketplaceScript
import com.cereal.client.domain.model.marketplace.MarketplaceSort
import com.cereal.client.domain.model.marketplace.PaginatedResult
import com.cereal.client.domain.provider.MarketplaceProvider
import com.cereal.client.infrastructure.provider.inmemory.InMemoryMarketplaceProvider
import org.koin.dsl.module
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test

/**
 * Renders [MarketplaceScreen] on the in-memory marketplace repository, which the harness seeds with
 * `SandboxSampleData.marketplaceCatalog`. Asserts the toolbar title plus a catalog script the
 * `InMemoryMarketplaceProvider` returns once the asynchronous first page resolves.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class MarketplaceScreenTest {
    @Test
    fun rendersMarketplaceTitleAndCatalogScripts() =
        runScreenTest {
            setScreenContent { MarketplaceScreen() }

            // The header is static; the grid is populated asynchronously after the first page loads.
            onNodeWithText("Marketplace").assertIsDisplayed()

            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasText("Instagram Follower Bot")).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Instagram Follower Bot").assertIsDisplayed()
        }

    @Test
    fun keepsLoadingPagesUntilTheWindowIsFull() {
        val catalog = (1..3).map { MarketplaceScript(id = "$it", publicIdentifier = "pkg.$it", title = "Script $it", isFree = true) }
        val inMemory = InMemoryMarketplaceProvider(catalog)
        val onePerPage =
            object : MarketplaceProvider by inMemory {
                override suspend fun getMarketplaceScripts(
                    search: String?,
                    sort: MarketplaceSort,
                    direction: MarketplaceDirection,
                    community: Boolean?,
                    isFree: Boolean?,
                    page: Int,
                    perPage: Int,
                ): PaginatedResult<MarketplaceScript> = inMemory.getMarketplaceScripts(search, sort, direction, community, isFree, page, perPage = 1)
            }
        runScreenTest(overrides = listOf(module { single<MarketplaceProvider> { onePerPage } })) {
            setScreenContent { MarketplaceScreen() }

            // Every page fits on screen, so there is nothing to scroll that could ask for the next one.
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasText("Script 3")).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
