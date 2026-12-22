package com.cereal.client.presentation.proxy.provider

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.proxy.CheckProxiesInGroupInteractor
import com.cereal.client.application.interactor.proxy.GetProxyGroupsInteractor
import com.cereal.client.application.interactor.proxy.provider.GetConnectedProxyProviderInteractor
import com.cereal.client.application.interactor.proxy.provider.SyncProxiesInteractor
import com.cereal.client.domain.model.proxy.ProxyGeoCatalogue
import com.cereal.client.domain.model.proxy.ProxyGroup
import com.cereal.client.domain.model.proxy.ProxySession
import com.cereal.client.domain.model.proxy.ProxySyncConfig
import com.cereal.client.domain.model.proxy.ProxyVendor
import com.cereal.client.domain.model.proxy.SyncTarget
import com.cereal.client.presentation.error.ErrorResolver
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Drives the "Sync new proxies" wizard (Configure → Syncing → Done, plus an inline failure), kept
 * separate from [ProxyProviderViewModel] so neither grows unfocused.
 *
 * The wizard is opened against the currently-connected provider: [onSyncClicked] reads the connector
 * to pre-fill the zero-traffic warning and loads the existing proxy groups as sync targets.
 */
class SyncProxiesViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val syncProxiesInteractor: SyncProxiesInteractor,
    private val getProxyGroupsInteractor: GetProxyGroupsInteractor,
    private val getConnectedProxyProviderInteractor: GetConnectedProxyProviderInteractor,
    private val checkProxiesInGroupInteractor: CheckProxiesInGroupInteractor,
    private val errorResolver: ErrorResolver,
    // Outlives the screen: a sync the user left "running in background" must not be cut off halfway
    // through its writes when they navigate away.
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob()),
) {
    private val _state = mutableStateOf<SyncWizardState>(SyncWizardState.Closed)
    val state: State<SyncWizardState> = _state

    val errorAction = errorResolver.errorAction

    /** Opens the wizard for [provider], pre-loading existing groups and the zero-traffic warning. */
    fun onSyncClicked(provider: ProxyVendor = ProxyVendor.MARSPROXIES) {
        open(provider, targetMode = SyncTargetMode.NEW, selectedGroupId = null)
    }

    /**
     * Re-sync: opens the wizard pre-targeted to the existing provider-synced group [groupId], so a sync
     * appends fresh endpoints into it. [loadContext] preserves the pre-selected group.
     */
    fun onResyncClicked(
        groupId: String,
        provider: ProxyVendor = ProxyVendor.MARSPROXIES,
    ) {
        open(provider, targetMode = SyncTargetMode.EXISTING, selectedGroupId = groupId)
    }

    // Bumped on every open so results of a sync left running in the background can't land on a new wizard.
    private var session = 0

    private fun open(
        provider: ProxyVendor,
        targetMode: SyncTargetMode,
        selectedGroupId: String?,
    ) {
        session++
        val defaultCountry = ProxyGeoCatalogue.countries.firstOrNull()?.code ?: ProxyGeoCatalogue.UNITED_STATES_CODE
        _state.value =
            SyncWizardState.Open(
                step = SyncWizardStep.CONFIGURE,
                country = defaultCountry,
                state = null,
                city = null,
                session = ProxySession.STICKY,
                count = ProxySyncConfig.DEFAULT_COUNT,
                targetMode = targetMode,
                newGroupName = "",
                selectedGroupId = selectedGroupId,
                existingGroups = emptyList(),
                zeroTraffic = false,
                failed = false,
                done = null,
            )
        loadContext(provider)
    }

    private fun loadContext(provider: ProxyVendor) {
        val startedIn = session
        scope.launch(dispatcherProvider.io) {
            val groupsResult = getProxyGroupsInteractor(Interactor.None()).first()
            val groups =
                when (groupsResult) {
                    is SuspendableResult.Success -> {
                        groupsResult.value.map { SyncTargetGroupUiModel(id = it.id, name = it.name, proxyCount = it.numberOfItems.toLong()) }
                    }

                    is SuspendableResult.Failure -> {
                        emptyList()
                    }
                }
            // The API is the source of truth for traffic; null connector (or a failed read) → no warning.
            val connectorResult = getConnectedProxyProviderInteractor(GetConnectedProxyProviderInteractor.Params(provider)).first()
            val zeroTraffic =
                when (connectorResult) {
                    is SuspendableResult.Success -> connectorResult.value?.let { it.availableTrafficGb <= 0.0 } ?: false
                    is SuspendableResult.Failure -> false
                }
            withContext(dispatcherProvider.main) {
                if (session != startedIn) return@withContext
                if (groupsResult is SuspendableResult.Failure) errorResolver.setError(groupsResult.error)
                update { current ->
                    current.copy(
                        existingGroups = groups,
                        // Default the existing-group picker to the first group so the form is valid the
                        // moment the user switches to it.
                        selectedGroupId = current.selectedGroupId ?: groups.firstOrNull()?.id,
                        zeroTraffic = zeroTraffic,
                    )
                }
            }
        }
    }

    fun onCountryChanged(code: String) {
        // States only apply to the US; clear any stale state when the country changes.
        update { it.copy(country = code, state = null) }
    }

    fun onStateChanged(state: String?) {
        update { it.copy(state = state) }
    }

    fun onCityChanged(city: String) {
        update { it.copy(city = city.ifBlank { null }) }
    }

    fun onSessionChanged(session: ProxySession) {
        update { it.copy(session = session) }
    }

    fun onCountChanged(count: Int) {
        val clamped = count.coerceIn(ProxySyncConfig.MIN_COUNT, ProxySyncConfig.MAX_COUNT)
        update { it.copy(count = clamped) }
    }

    fun onTargetModeChanged(mode: SyncTargetMode) {
        update { it.copy(targetMode = mode) }
    }

    fun onNewGroupNameChanged(name: String) {
        update { it.copy(newGroupName = name) }
    }

    fun onExistingGroupSelected(groupId: String) {
        update { it.copy(selectedGroupId = groupId) }
    }

    /** Runs the configured sync: transitions to Syncing, then Done (or surfaces an inline failure). */
    fun onStartSync(provider: ProxyVendor = ProxyVendor.MARSPROXIES) {
        val current = _state.value as? SyncWizardState.Open ?: return
        if (!current.canSync || current.step == SyncWizardStep.SYNCING) return

        val target =
            when (current.targetMode) {
                SyncTargetMode.NEW -> SyncTarget.NewGroup(current.newGroupName.trim())
                SyncTargetMode.EXISTING -> SyncTarget.ExistingGroup(current.selectedGroupId ?: return)
            }
        val config =
            ProxySyncConfig(
                country = current.country,
                state = current.state?.takeIf { it.isNotBlank() },
                city = current.city?.trim()?.takeIf { it.isNotEmpty() },
                session = current.session,
                count = current.count,
                target = target,
            )

        update { it.copy(step = SyncWizardStep.SYNCING, failed = false) }
        val startedIn = session

        backgroundScope.launch(dispatcherProvider.io) {
            syncProxiesInteractor(SyncProxiesInteractor.Params(provider, config)) { result ->
                withContext(dispatcherProvider.main) {
                    // False once the wizard was dismissed, or dismissed and opened again.
                    val stillShowing = session == startedIn && _state.value is SyncWizardState.Open
                    when (result) {
                        is SuspendableResult.Success -> {
                            if (stillShowing) {
                                update {
                                    it.copy(
                                        step = SyncWizardStep.DONE,
                                        failed = false,
                                        done =
                                            SyncDoneUiModel(
                                                syncedCount = result.value.syncedCount,
                                                groupId = result.value.groupId,
                                                groupName = result.value.groupName,
                                                newGroup = current.targetMode == SyncTargetMode.NEW,
                                                healthCheckRunning = true,
                                            ),
                                    )
                                }
                            }
                            // Kick off a background health check on the synced group so health fills in
                            // on the rows. Fire-and-forget: the Done step is already shown and isn't blocked.
                            launchHealthCheck(result.value.groupId, result.value.groupName)
                        }

                        // Show an inline retry on the Configure step, or an error dialog when the sync
                        // was left running in the background and the wizard is gone.
                        is SuspendableResult.Failure -> {
                            if (stillShowing) {
                                update {
                                    it.copy(step = SyncWizardStep.CONFIGURE, failed = true, failureMessage = result.error.localizedMessage)
                                }
                            } else {
                                errorResolver.setError(result.error)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Launches the existing group health check in the background against the just-synced group. Runs on
     * its own coroutine (not awaited by the sync flow) so the Done step is never blocked; per-proxy
     * results are persisted by the interactor and stream onto the rows via the proxy flows. Only
     * [ProxyGroup.id] is read by the checker, so a lightweight group reference is sufficient.
     */
    private fun launchHealthCheck(
        groupId: String,
        groupName: String,
    ) {
        val groupRef = ProxyGroup(id = groupId, name = groupName, numberOfItems = 0, items = emptySequence())
        backgroundScope.launch(dispatcherProvider.io) {
            try {
                checkProxiesInGroupInteractor.run(CheckProxiesInGroupInteractor.Params(groupRef)).collect { }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(dispatcherProvider.main) { errorResolver.setError(e) }
            }
        }
    }

    /** "Run in background" simply dismisses the modal; writes complete on the launched coroutine. */
    fun onRunInBackground() {
        _state.value = SyncWizardState.Closed
    }

    /** From the Done step: go back to Configure to sync another batch. */
    fun onSyncMore(provider: ProxyVendor = ProxyVendor.MARSPROXIES) {
        update { it.copy(step = SyncWizardStep.CONFIGURE, failed = false, done = null) }
        // The previous sync may have created a group; list it as a target.
        loadContext(provider)
    }

    fun onClose() {
        _state.value = SyncWizardState.Closed
    }

    private inline fun update(transform: (SyncWizardState.Open) -> SyncWizardState.Open) {
        val current = _state.value as? SyncWizardState.Open ?: return
        _state.value = transform(current)
    }
}
