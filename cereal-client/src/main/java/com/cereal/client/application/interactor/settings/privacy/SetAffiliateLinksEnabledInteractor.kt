package com.cereal.client.application.interactor.settings.privacy

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.AffiliateLinksRepository

class SetAffiliateLinksEnabledInteractor(
    private val affiliateLinksRepository: AffiliateLinksRepository,
) : Interactor<Unit, SetAffiliateLinksEnabledInteractor.Params>() {
    override suspend fun run(params: Params) {
        affiliateLinksRepository.setEnabled(params.enabled)
    }

    data class Params(
        val enabled: Boolean,
    )
}
