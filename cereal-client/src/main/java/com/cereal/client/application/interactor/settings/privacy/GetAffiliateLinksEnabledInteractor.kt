package com.cereal.client.application.interactor.settings.privacy

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.AffiliateLinksRepository

class GetAffiliateLinksEnabledInteractor(
    private val affiliateLinksRepository: AffiliateLinksRepository,
) : Interactor<Boolean, Interactor.None>() {
    override suspend fun run(params: None): Boolean = affiliateLinksRepository.isEnabled()
}
