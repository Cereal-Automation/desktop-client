package com.cereal.client.presentation.marketplace

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cereal.client.domain.model.marketplace.MarketplaceDirection
import com.cereal.client.domain.model.marketplace.MarketplaceScript
import com.cereal.client.domain.model.marketplace.MarketplaceSort
import com.cereal.client.domain.model.marketplace.PaginatedResult
import com.cereal.client.domain.provider.MarketplaceProvider
import com.cereal.client.infrastructure.provider.inmemory.InMemoryMarketplaceProvider
import org.koin.dsl.module
import testutil.runScreenTest
import testutil.setScreenContent
import java.io.IOException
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
    fun appendFailureKeepsTheGridAndShowsAnInlineRetry() {
        val provider = SecondPageFailsProvider()
        runScreenTest(overrides = listOf(module { single<MarketplaceProvider> { provider } })) {
            setScreenContent { MarketplaceScreen() }

            // Page one has a single card, so the grid is already "near the end" and requests page two.
            waitForText("Couldn't load more scripts")
            onNodeWithText("First Page Script").assertIsDisplayed()

            provider.failPageTwo = false
            onNodeWithText("Try again").performClick()

            waitForText("Second Page Script")
            onAllNodesWithText("Couldn't load more scripts").assertCountEquals(0)
        }
    }

    private class SecondPageFailsProvider : MarketplaceProvider by InMemoryMarketplaceProvider() {
        @Volatile var failPageTwo = true

        override suspend fun getMarketplaceScripts(
            search: String?,
            sort: MarketplaceSort,
            direction: MarketplaceDirection,
            community: Boolean?,
            isFree: Boolean?,
            page: Int,
            perPage: Int,
        ): PaginatedResult<MarketplaceScript> {
            if (page > 1 && failPageTwo) throw IOException("Connection reset")
            val script = if (page == 1) MarketplaceScript(id = "1", publicIdentifier = "com.example.first", title = "First Page Script") else MarketplaceScript(id = "2", publicIdentifier = "com.example.second", title = "Second Page Script")
            return PaginatedResult(items = listOf(script), currentPage = page, lastPage = 2, total = 2, perPage = perPage)
        }
    }

    private fun ComposeUiTest.waitForText(text: String) = waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
}
