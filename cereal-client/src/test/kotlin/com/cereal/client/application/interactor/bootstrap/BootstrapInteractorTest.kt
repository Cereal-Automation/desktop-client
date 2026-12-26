package com.cereal.client.application.interactor.bootstrap

import com.cereal.client.application.ApplicationConfig
import com.cereal.client.application.app.UpdateCheckResult
import com.cereal.client.application.app.VersionCheckService
import com.cereal.client.application.auth.UserAuthManager
import com.cereal.client.application.auth.UserAuthenticatingState
import com.cereal.client.application.proxy.ProxyHealthSweepScheduler
import com.cereal.client.application.script.PeriodicScriptSyncer
import com.cereal.client.domain.model.app.Version
import com.cereal.client.domain.model.user.User
import com.cereal.client.domain.provider.AffiliateConfigProvider
import com.cereal.client.domain.provider.SystemProvider
import com.cereal.client.domain.repository.NotificationHistoryRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryAffiliateConfigProvider
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.swiftzer.semver.SemVer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class BootstrapInteractorTest {
    private lateinit var config: ApplicationConfig
    private lateinit var systemRepository: SystemProvider
    private lateinit var userAuthManager: UserAuthManager
    private lateinit var periodicScriptSyncer: PeriodicScriptSyncer
    private lateinit var versionCheckService: VersionCheckService
    private lateinit var proxyHealthSweepScheduler: ProxyHealthSweepScheduler
    private lateinit var notificationHistoryRepository: NotificationHistoryRepository
    private lateinit var interactor: BootstrapInteractor

    @BeforeEach
    fun setUp() {
        config = mockk(relaxed = true)
        systemRepository = mockk(relaxed = true)
        userAuthManager = mockk(relaxed = true)
        periodicScriptSyncer = mockk(relaxed = true)
        versionCheckService = mockk(relaxed = true)
        proxyHealthSweepScheduler = mockk(relaxed = true)
        notificationHistoryRepository = mockk(relaxed = true)
        interactor = bootstrapInteractor()
    }

    private fun bootstrapInteractor(
        affiliateConfigProvider: AffiliateConfigProvider = InMemoryAffiliateConfigProvider(),
        backgroundScope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    ) = BootstrapInteractor(
        config = config,
        systemRepository = systemRepository,
        userAuthManager = userAuthManager,
        periodicScriptSyncer = periodicScriptSyncer,
        versionCheckService = versionCheckService,
        proxyHealthSweepScheduler = proxyHealthSweepScheduler,
        notificationHistoryRepository = notificationHistoryRepository,
        failureReporter = mockk(relaxed = true),
        affiliateConfigProvider = affiliateConfigProvider,
        backgroundScope = backgroundScope,
    )

    @Test
    fun `bootstrap fetches the affiliate config once, in the background, after a user or guest is signed in`() =
        runTest {
            val signedIn = MutableStateFlow<User?>(null)
            coEvery { userAuthManager.getAuthenticatedUserFlow() } returns signedIn
            val affiliateConfigProvider = InMemoryAffiliateConfigProvider()

            val results =
                bootstrapInteractor(affiliateConfigProvider, backgroundScope)
                    .run(BootstrapInteractor.Params(startAt = BootstrapInteractor.BootstrapSequenceIdentifier.BootingUp))
                    .toList()
            runCurrent()

            // Bootstrap finished without a token, and nothing was fetched without one.
            assertEquals(BootstrapState.Finished, results.last().state)
            assertEquals(0, affiliateConfigProvider.refreshCount)

            signedIn.value = user("guest")
            runCurrent()
            assertEquals(1, affiliateConfigProvider.refreshCount)

            // Signing out and in again is the same app start: no second fetch.
            signedIn.value = null
            runCurrent()
            signedIn.value = user("someone")
            runCurrent()
            assertEquals(1, affiliateConfigProvider.refreshCount)
        }

    private fun user(id: String) = User(id = id, name = id, email = "$id@example.com", encryptionKey = "key", accessToken = "token-$id")

    @Test
    fun `run interrupts the sequence when a client update is required`() =
        runTest {
            val version =
                Version(
                    SemVer(2, 0, 0),
                    SemVer(2, 0, 0),
                    downloadUrl = "https://downloads.example.com/cereal-client-latest.exe",
                )
            coEvery { versionCheckService.checkForUpdates() } returns UpdateCheckResult.UpdateRequired(version)

            val results = interactor.run(BootstrapInteractor.Params()).toList()

            // First the update-check state is emitted, then the interrupt; nothing after it.
            assertEquals(2, results.size)
            assertEquals(BootstrapState.CheckingForUpdates, results.first().state)
            val interrupted = assertInstanceOf(BootstrapState.Interrupted::class.java, results.last().state)
            assertEquals(UserAction.AppUpdateRequired, interrupted.action)
        }

    @Test
    fun `run resumes from a given step and only emits the remaining states`() =
        runTest {
            val results =
                interactor
                    .run(
                        BootstrapInteractor.Params(
                            startAt = BootstrapInteractor.BootstrapSequenceIdentifier.Finishing,
                        ),
                    ).toList()

            assertEquals(
                listOf(BootstrapState.Finishing, BootstrapState.Finished),
                results.map { it.state },
            )
        }

    @Test
    fun `run reports how many scripts have been synced and moves the progress bar along`() =
        runTest {
            coEvery { userAuthManager.initialize() } returns
                flowOf(
                    UserAuthenticatingState.SyncScripts(completed = 0, total = 0),
                    UserAuthenticatingState.SyncScripts(completed = 0, total = 4),
                    UserAuthenticatingState.SyncScripts(completed = 2, total = 4),
                    UserAuthenticatingState.SyncScripts(completed = 4, total = 4),
                )

            val results =
                interactor
                    .run(
                        BootstrapInteractor.Params(
                            startAt = BootstrapInteractor.BootstrapSequenceIdentifier.CheckingForUpdates,
                        ),
                    ).toList()
                    .filter { it.state is BootstrapState.SynchronizeScripts }

            assertEquals(
                listOf(
                    BootstrapState.SynchronizeScripts(0, 0),
                    BootstrapState.SynchronizeScripts(0, 4),
                    BootstrapState.SynchronizeScripts(2, 4),
                    BootstrapState.SynchronizeScripts(4, 4),
                ),
                results.map { it.state },
            )
            listOf(0.70f, 0.70f, 0.825f, 0.95f).zip(results.map { it.progress }).forEach { (expected, actual) ->
                assertEquals(expected, actual, 0.0001f)
            }
        }

    @Test
    fun `run waits for a connection and then restores the session`() =
        runTest {
            coEvery { userAuthManager.initialize() } throws UnknownHostException("offline") andThenThrows UnknownHostException("offline") andThen
                flowOf(UserAuthenticatingState.RestoreTasks)

            val states =
                interactor
                    .run(BootstrapInteractor.Params(startAt = BootstrapInteractor.BootstrapSequenceIdentifier.CheckingForUpdates))
                    .toList()
                    .map { it.state }

            assertEquals(
                listOf(
                    BootstrapState.CheckingForUpdates,
                    BootstrapState.WaitingForConnection,
                    BootstrapState.WaitingForConnection,
                    BootstrapState.RestoringTasks,
                    BootstrapState.Finishing,
                    BootstrapState.Finished,
                ),
                states,
            )
        }

    @Test
    fun `run fails on an error that isn't about the connection`() =
        runTest {
            coEvery { userAuthManager.initialize() } throws IllegalStateException("broken")

            val states = mutableListOf<BootstrapState>()
            val failure =
                runCatching {
                    interactor
                        .run(BootstrapInteractor.Params(startAt = BootstrapInteractor.BootstrapSequenceIdentifier.CheckingForUpdates))
                        .collect { states += it.state }
                }.exceptionOrNull()

            assertEquals("broken", failure?.message)
            assertEquals(listOf<BootstrapState>(BootstrapState.CheckingForUpdates), states)
        }
}
