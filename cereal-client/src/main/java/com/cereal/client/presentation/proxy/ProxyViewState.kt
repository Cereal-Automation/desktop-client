package com.cereal.client.presentation.proxy

import com.cereal.client.domain.model.proxy.ProxyHealthStatus

sealed class ProxyViewState {
    sealed class DialogState {
        data object Hidden : DialogState()

        data object AddingProxyGroup : DialogState()

        class EditingProxyGroup(
            val initialValue: String,
        ) : DialogState()

        data object ImportFromFile : DialogState()

        /** Confirm bulk-delete of all proxies whose last health check failed. */
        class ConfirmDeleteFailing(
            val failedCount: Int,
        ) : DialogState()
    }
}

/** Live tally of a "Test all" run over [total] proxies. */
data class TestAllProgress(
    val total: Int,
    val tested: Int = 0,
    val healthy: Int = 0,
    val failed: Int = 0,
) {
    operator fun plus(status: ProxyHealthStatus): TestAllProgress =
        copy(
            tested = tested + 1,
            healthy = healthy + if (status == ProxyHealthStatus.HEALTHY) 1 else 0,
            failed = failed + if (status == ProxyHealthStatus.FAILED) 1 else 0,
        )
}
