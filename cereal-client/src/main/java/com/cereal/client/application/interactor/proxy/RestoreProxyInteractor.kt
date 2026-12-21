package com.cereal.client.application.interactor.proxy

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.proxy.Proxy
import com.cereal.client.domain.model.proxy.ProxyGroup
import com.cereal.client.domain.repository.ProxyRepository

/** Puts a just-deleted proxy back into its group (the "Undo" of a single-row delete). */
class RestoreProxyInteractor(
    private val proxyRepository: ProxyRepository,
) : Interactor<Unit, RestoreProxyInteractor.Params>() {
    override suspend fun run(params: Params) {
        proxyRepository.createOrUpdateProxy(params.proxy, params.group)
        // Re-inserting a row resets its health columns; keep the last check result.
        proxyRepository.updateProxyHealth(params.proxy.id, params.proxy.health)
    }

    data class Params(
        val proxy: Proxy,
        val group: ProxyGroup,
    )
}
