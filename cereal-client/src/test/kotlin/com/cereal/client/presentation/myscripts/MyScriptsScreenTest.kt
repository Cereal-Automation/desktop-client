package com.cereal.client.presentation.myscripts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.cereal.client.application.agent.AI_BROWSER_AGENT_PACKAGE
import com.cereal.client.domain.model.marketplace.MarketplaceScript
import com.cereal.client.domain.model.marketplace.ScriptOwner
import com.cereal.client.domain.model.script.Release
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.provider.MarketplaceProvider
import com.cereal.client.domain.repository.ScriptRepository
import com.cereal.client.domain.repository.TasksRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryMarketplaceProvider
import com.cereal.client.presentation.tasks.script.overview.ScriptRequest
import fixtures.aScriptPackage
import fixtures.aScriptPackageWithVariant
import fixtures.aTask
import fixtures.anAgentPackage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import org.koin.java.KoinJavaComponent
import testutil.runScreenTest
import testutil.setScreenContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Renders [MyScriptsScreen] on in-memory repositories. The shared [InMemoryScriptRepository] starts
 * with no installed scripts, so the empty state is the default rendered state. Tests that need
 * installed scripts seed them, and swap the marketplace provider to control which ones have a listing.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class MyScriptsScreenTest {
    @Test
    fun rendersEmptyState() =
        runScreenTest {
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("No scripts installed yet")
            onNodeWithText("My scripts").assertIsDisplayed()
            onNodeWithText("No scripts installed yet").assertIsDisplayed()
            onNodeWithText("Browse marketplace").assertIsDisplayed()
        }

    @Test
    fun doesNotClaimNothingIsInstalledWhileLoading() {
        val neverLoads =
            object : ScriptRepository by InMemoryScriptRepository() {
                override suspend fun getInstalledScripts(): Flow<List<ScriptPackage>> = MutableSharedFlow()
            }
        runScreenTest(overrides = listOf(module { single<ScriptRepository> { neverLoads } })) {
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            onNodeWithText("My scripts").assertIsDisplayed()
            onAllNodesWithText("No scripts installed yet").assertCountEquals(0)
        }
    }

    @Test
    fun browseMarketplaceClickFiresCallback() =
        runScreenTest {
            var marketplaceOpened = false
            setScreenContent { MyScriptsScreen(onOpenMarketplace = { marketplaceOpened = true }) }

            waitForText("Browse marketplace")
            onNodeWithText("Browse marketplace").performClick()

            assertTrue(marketplaceOpened, "onOpenMarketplace callback should fire when Browse marketplace is clicked")
        }

    @Test
    fun listsTheAiBrowserAgentWithoutVariantsAsItsOwnEntry() =
        runScreenTest {
            seedInstalled(anAgentPackage(), aScriptPackage("com.example.other"))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Uninstall")
            onNodeWithText("Test").assertIsDisplayed()
            onAllNodesWithText("AI Browser Agent").assertCountEquals(1)
        }

    @Test
    fun listsVariantsOfTheAiBrowserAgentWithoutUninstall() =
        runScreenTest(overrides = listOf(marketplaceWith())) {
            val agent =
                anAgentPackage().copy(
                    variants =
                        aScriptPackageWithVariant(
                            AI_BROWSER_AGENT_PACKAGE,
                            "product-checkout",
                            "Product Monitor & Checkout",
                        ).variants,
                )
            seedInstalled(agent, aScriptPackage("com.example.other"))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Uninstall")
            onNodeWithText("Product Monitor & Checkout").assertIsDisplayed()
            onAllNodesWithText("AI Browser Agent").assertCountEquals(0)
            // Only the other script offers Uninstall: removing the agent's jar would remove Home's goal composer too.
            onAllNodesWithText("Uninstall").assertCountEquals(1)
        }

    @Test
    fun unmatchedRowShowsInlineUninstall() =
        runScreenTest(overrides = listOf(marketplaceWith())) {
            seedInstalled(aScriptPackage("com.example.team"))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Uninstall")
            onNodeWithText("Uninstall").assertIsDisplayed()
        }

    @Test
    fun inlineUninstallIsDisabledWhileTheScriptHasRunningTasks() =
        runScreenTest(overrides = listOf(marketplaceWith())) {
            seedInstalled(aScriptPackage("com.example.team"))
            runBlocking {
                KoinJavaComponent
                    .get<TasksRepository>(TasksRepository::class.java)
                    .addTask(aTask("task-1", "com.example.team", running = true))
            }
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Running tasks")
            onNodeWithText("Uninstall").assertIsNotEnabled()
        }

    @Test
    fun clickingAMatchedRowOpensTheScriptDetailDialog() =
        runScreenTest(overrides = listOf(marketplaceWith(listedScript))) {
            seedInstalled(aScriptPackage(listedScript.publicIdentifier))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Listed Script")
            onNodeWithText("@acme").assertIsDisplayed()
            onAllNodesWithText("Uninstall").assertCountEquals(0)

            onNodeWithText("Listed Script").performClick()

            waitForText("The full description.")
        }

    @Test
    fun createTaskOnACardStartsTheNewTaskFlowForThatScript() =
        runScreenTest(overrides = listOf(marketplaceWith(listedScript))) {
            val started = mutableListOf<ScriptRequest>()
            seedInstalled(aScriptPackage(listedScript.publicIdentifier))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}, onStartNewInstance = { started += it }) }

            waitForText("Listed Script")
            onNodeWithText("Create task").performClick()

            assertEquals(listOf(ScriptRequest(listedScript.publicIdentifier)), started)
        }

    @Test
    fun searchHidesScriptsThatDoNotMatch() =
        runScreenTest(overrides = listOf(marketplaceWith(listedScript))) {
            seedInstalled(aScriptPackage(listedScript.publicIdentifier))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Listed Script")
            onNode(hasSetTextAction()).performTextInput("nothing like it")

            waitForText("No installed script matches your search or filter.")
            onAllNodesWithText("Listed Script").assertCountEquals(0)
        }

    @Test
    fun theIntroCanBeHidden() =
        runScreenTest(overrides = listOf(marketplaceWith(listedScript))) {
            seedInstalled(aScriptPackage(listedScript.publicIdentifier))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Pick a script")
            onNodeWithContentDescription("Hide tips").performClick()

            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Pick a script").fetchSemanticsNodes().isEmpty() }
        }

    @Test
    fun updateButtonAsksBeforeStoppingRunningTasks() =
        runScreenTest(
            overrides =
                listOf(
                    marketplaceWith(
                        listedScript.copy(latestRelease = Release(versionName = "2.0.0", versionCode = 2, releaseNotes = "Faster checks.")),
                    ),
                ),
        ) {
            seedInstalled(aScriptPackage("com.example.listed"))
            runBlocking {
                KoinJavaComponent
                    .get<TasksRepository>(TasksRepository::class.java)
                    .addTask(aTask("running", "com.example.listed", running = true))
            }
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Update")
            onNodeWithText("Update").performClick()

            waitForText("Update Listed Script to 2.0.0?")
            onNodeWithText("1 running task stops while the new version installs.").assertIsDisplayed()
            onNodeWithText("Restart these tasks after the update").assertIsDisplayed()
            onNodeWithText("Faster checks.").assertIsDisplayed()
        }

    @Test
    fun cardsInOneRowHaveOneHeight() =
        runScreenTest(
            overrides =
                listOf(
                    marketplaceWith(
                        listedScript.copy(id = "1", publicIdentifier = "com.example.short", title = "Short"),
                        listedScript.copy(
                            id = "2",
                            publicIdentifier = "com.example.long",
                            title = "A script with a name long enough to take two lines",
                            latestRelease = Release(versionName = "2.0.0", versionCode = 2, releaseNotes = null),
                        ),
                    ),
                ),
        ) {
            seedInstalled(aScriptPackage("com.example.short"), aScriptPackage("com.example.long"))
            setScreenContent { MyScriptsScreen(onOpenMarketplace = {}) }

            waitForText("Short")
            val heights = onAllNodesWithTag(SCRIPT_CARD_TEST_TAG).fetchSemanticsNodes().map { it.boundsInRoot.height }
            assertEquals(2, heights.size)
            assertEquals(heights[0], heights[1], "Cards in one row should be equally tall, were $heights")
        }

    private val listedScript =
        MarketplaceScript(
            id = "1",
            publicIdentifier = "com.example.listed",
            title = "Listed Script",
            description = "The full description.",
            shortDescription = "Short blurb.",
            isFree = true,
            developer = ScriptOwner(name = "acme"),
        )

    private fun marketplaceWith(vararg listings: MarketplaceScript) =
        module {
            single<MarketplaceProvider> { InMemoryMarketplaceProvider(listings.toList()) }
        }

    private fun seedInstalled(vararg packages: ScriptPackage) =
        (KoinJavaComponent.get<ScriptRepository>(ScriptRepository::class.java) as InMemoryScriptRepository)
            .seed(packages.toList())

    private fun ComposeUiTest.waitForText(text: String) =
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
}
