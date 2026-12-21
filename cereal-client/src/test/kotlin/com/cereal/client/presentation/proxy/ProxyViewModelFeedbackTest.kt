package com.cereal.client.presentation.proxy

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.interactor.files.AddProxiesFromFileToGroupInteractor
import com.cereal.client.application.interactor.proxy.CheckProxiesInGroupInteractor
import com.cereal.client.application.interactor.proxy.CreateProxyGroupInteractor
import com.cereal.client.application.interactor.proxy.DeleteAllProxiesFromGroupInteractor
import com.cereal.client.application.interactor.proxy.DeleteFailedProxiesInGroupInteractor
import com.cereal.client.application.interactor.proxy.DeleteProxyGroupInteractor
import com.cereal.client.application.interactor.proxy.DeleteProxyInteractor
import com.cereal.client.application.interactor.proxy.GetProxiesInteractor
import com.cereal.client.application.interactor.proxy.GetProxyGroupsInteractor
import com.cereal.client.application.interactor.proxy.RestoreProxyInteractor
import com.cereal.client.application.interactor.proxy.UpdateProxyGroupInteractor
import com.cereal.client.domain.model.proxy.Proxy
import com.cereal.client.domain.model.proxy.ProxyGroup
import com.cereal.client.domain.model.proxy.ProxyHealth
import com.cereal.client.domain.model.proxy.ProxyHealthStatus
import com.cereal.client.domain.service.ProxyHealthChecker
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryProxyRepository
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.navigation.MenuReselectionCoordinator
import com.cereal.client.presentation.view.Notice
import com.cereal.client.presentation.view.UiText
import com.cereal.client.presentation.view.group.DetailListViewItem
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.proxies_import_done
import com.cereal_automation.cereal_client.generated.resources.proxies_test_all_done
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.UUID

/** The snackbar feedback ProxyViewModel gives: import summary, "Test all" progress/summary, undo of a delete. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProxyViewModelFeedbackTest {
    private val dispatcher = StandardTestDispatcher()
    private val dispatcherProvider = CoroutinesDispatcherProvider(dispatcher, dispatcher, dispatcher)
    private val group = ProxyGroup(id = "g1", name = "Group 1", numberOfItems = 0, items = emptySequence())
    private val repository = InMemoryProxyRepository(listOf(group))

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(healthChecker: ProxyHealthChecker = FixedHealthChecker(emptyMap())) =
        ProxyViewModel(
            scope = CoroutineScope(dispatcher),
            dispatcherProvider = dispatcherProvider,
            getProxyGroupsInteractor = GetProxyGroupsInteractor(repository),
            createProxyGroupInteractor = CreateProxyGroupInteractor(repository),
            updateProxyGroupInteractor = UpdateProxyGroupInteractor(repository),
            deleteProxyGroupInteractor = DeleteProxyGroupInteractor(repository),
            getProxiesInteractor = GetProxiesInteractor(repository),
            deleteProxyInteractor = DeleteProxyInteractor(repository),
            restoreProxyInteractor = RestoreProxyInteractor(repository),
            deleteAllProxiesFromGroupInteractor = DeleteAllProxiesFromGroupInteractor(repository),
            deleteFailedProxiesInGroupInteractor = DeleteFailedProxiesInGroupInteractor(repository),
            addProxiesFromFileToGroupInteractor = AddProxiesFromFileToGroupInteractor(repository),
            checkProxiesInGroupInteractor = CheckProxiesInGroupInteractor(repository, healthChecker),
            errorResolver = ErrorResolver(),
            menuReselectionCoordinator = MenuReselectionCoordinator(),
        )

    private fun TestScope.collectNotices(vm: ProxyViewModel): List<Notice> {
        val notices = mutableListOf<Notice>()
        // Unconfined: advanceUntilIdle doesn't run background-only work, so the collector must not need a dispatch.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.notices.toList(notices) }
        return notices
    }

    private fun proxy(octet: Int) = Proxy(id = UUID.randomUUID(), address = "10.0.0.$octet", port = 8080, username = null, password = null)

    @Test
    fun `importing a file reports how many proxies were imported`(
        @TempDir dir: File,
    ) = runTest(dispatcher) {
        val file = File(dir, "proxies.txt").apply { writeText("1.1.1.1:8080\n2.2.2.2:8080:user:pass\nhost.example.com") }
        val vm = viewModel()
        val notices = collectNotices(vm)
        advanceUntilIdle()

        vm.onImportFromFile(group)
        vm.onDatasetFileSelected(file)
        advanceUntilIdle()

        assertEquals(listOf(Notice(UiText.Plural(Res.plurals.proxies_import_done, 3))), notices)
        assertEquals(3, repository.getProxiesFromGroup(group.id).size)
    }

    @Test
    fun `test all tracks progress and ends with a healthy and failed summary`() =
        runTest(dispatcher) {
            val healthy1 = proxy(1)
            val healthy2 = proxy(2)
            val broken = proxy(3)
            listOf(healthy1, healthy2, broken).forEach { repository.createOrUpdateProxy(it, group) }
            val checker =
                FixedHealthChecker(
                    mapOf(
                        healthy1.id to ProxyHealthStatus.HEALTHY,
                        healthy2.id to ProxyHealthStatus.HEALTHY,
                        broken.id to ProxyHealthStatus.FAILED,
                    ),
                )
            val vm = viewModel(checker)
            val notices = collectNotices(vm)
            advanceUntilIdle()
            vm.onShowDetails(group)
            advanceUntilIdle()

            vm.onTestAllInGroup()
            assertEquals(TestAllProgress(total = 3), vm.testAllProgress.value)
            advanceUntilIdle()

            assertNull(vm.testAllProgress.value, "progress clears once the run finishes")
            assertEquals(false, vm.isCheckingGroup.value)
            assertEquals(listOf(Notice(UiText.Plural(Res.plurals.proxies_test_all_done, 3, listOf(3, 2, 1)))), notices)
        }

    @Test
    fun `test all progress counts each result`() {
        val progress = TestAllProgress(total = 3) + ProxyHealthStatus.HEALTHY + ProxyHealthStatus.FAILED + ProxyHealthStatus.UNKNOWN

        assertEquals(TestAllProgress(total = 3, tested = 3, healthy = 1, failed = 1), progress)
    }

    @Test
    fun `deleting a proxy offers an undo that puts it back`() =
        runTest(dispatcher) {
            val target = proxy(1)
            repository.createOrUpdateProxy(target, group)
            val vm = viewModel()
            val notices = collectNotices(vm)
            advanceUntilIdle()
            vm.onShowDetails(group)
            advanceUntilIdle()

            vm.onDeleteProxy(DetailListViewItem(id = target, attributes = emptyList()))
            advanceUntilIdle()
            assertEquals(emptyList<Proxy>(), repository.getProxiesFromGroup(group.id))

            val undo = requireNotNull(notices.single().onUndo)
            undo()
            advanceUntilIdle()

            assertEquals(listOf(target.id), repository.getProxiesFromGroup(group.id).map { it.id })
        }

    private class FixedHealthChecker(
        private val statuses: Map<UUID, ProxyHealthStatus>,
    ) : ProxyHealthChecker {
        override suspend fun check(proxy: Proxy): ProxyHealth = ProxyHealth(statuses[proxy.id] ?: ProxyHealthStatus.UNKNOWN, null, null, null)
    }
}
