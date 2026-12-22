package com.cereal.client.presentation.brand

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.ApplicationConfig
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.auth.LogoutInteractor
import com.cereal.client.application.interactor.brand.BrandGateStatus
import com.cereal.client.application.interactor.brand.GetBrandGateStatusInteractor
import com.cereal.client.application.interactor.brand.SyncBrandScriptsInteractor
import com.cereal.client.application.interactor.settings.OpenUrlInteractor
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Drives the branded gate (see docs/adr/0004): resolves whether to show the app, the subscription
 * paywall, or a "scripts unavailable" retry. Stock Cereal resolves to
 * [BrandEntitlementViewState.Entitled] immediately, so the gate is transparent there.
 */
class BrandPaywallViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val applicationConfig: ApplicationConfig,
    private val getBrandGateStatusInteractor: GetBrandGateStatusInteractor,
    private val syncBrandScriptsInteractor: SyncBrandScriptsInteractor,
    private val logoutInteractor: LogoutInteractor,
    private val openUrlInteractor: OpenUrlInteractor,
) {
    val brandName: String = applicationConfig.name
    val hasPurchaseUrl: Boolean = !applicationConfig.paywallUrl.isNullOrBlank()

    // Stock builds start (and stay) Entitled — no loading flash, no interactor call.
    private val _state = mutableStateOf(initialState())
    val state: State<BrandEntitlementViewState> = _state

    private var evaluationJob: Job? = null

    /** Re-evaluate the gate. Called when it is shown and after the user refreshes. */
    fun check() {
        if (!applicationConfig.isBranded) {
            _state.value = BrandEntitlementViewState.Entitled
            return
        }
        evaluate(downloadScripts = false)
    }

    /**
     * Download the Brand scripts (when they are missing, or may just have been purchased), then
     * re-evaluate the gate.
     */
    fun retryDownload() = evaluate(downloadScripts = true)

    /**
     * Drop the current verdict. Called when the gate leaves the screen: this view model outlives a
     * logout, and one user's verdict must never admit the next one.
     */
    fun reset() {
        evaluationJob?.cancel()
        _state.value = initialState()
    }

    private fun evaluate(downloadScripts: Boolean) {
        // A double-click must not start a second, concurrent download.
        if (evaluationJob?.isActive == true) return
        _state.value = BrandEntitlementViewState.Loading
        evaluationJob =
            scope.launch(dispatcherProvider.io) {
                if (downloadScripts) syncBrandScriptsInteractor(Interactor.None())
                getBrandGateStatusInteractor(Interactor.None()) { result ->
                    withContext(dispatcherProvider.main) {
                        _state.value = result.toViewState()
                    }
                }
            }
    }

    private fun initialState(): BrandEntitlementViewState = if (applicationConfig.isBranded) BrandEntitlementViewState.Loading else BrandEntitlementViewState.Entitled

    fun openPurchasePage() {
        val url = applicationConfig.paywallUrl?.takeIf { it.isNotBlank() } ?: return
        scope.launch(dispatcherProvider.io) {
            openUrlInteractor(OpenUrlInteractor.Params(url)) { _ -> }
        }
    }

    fun logout() {
        scope.launch(dispatcherProvider.io) {
            logoutInteractor(Interactor.None())
        }
    }

    private fun SuspendableResult<BrandGateStatus, Exception>.toViewState(): BrandEntitlementViewState =
        when (this) {
            is SuspendableResult.Success -> {
                when (value) {
                    BrandGateStatus.Ready -> BrandEntitlementViewState.Entitled
                    BrandGateStatus.NeedsSubscription -> BrandEntitlementViewState.Locked
                    BrandGateStatus.ScriptsUnavailable -> BrandEntitlementViewState.Unavailable
                }
            }

            // Couldn't evaluate (e.g. transient network failure). Distinct from Locked so the
            // screen offers a retry rather than telling a subscriber they must buy.
            is SuspendableResult.Failure -> {
                BrandEntitlementViewState.Error
            }
        }
}

sealed class BrandEntitlementViewState {
    /** The gate is being evaluated. */
    data object Loading : BrandEntitlementViewState()

    /** Entitled and ready — render the app. */
    data object Entitled : BrandEntitlementViewState()

    /** A required subscription is missing — show the paywall. */
    data object Locked : BrandEntitlementViewState()

    /** Entitled, but the Brand scripts are not installed — offer a download retry. */
    data object Unavailable : BrandEntitlementViewState()

    /** The gate could not be evaluated — show a retry. */
    data object Error : BrandEntitlementViewState()
}
