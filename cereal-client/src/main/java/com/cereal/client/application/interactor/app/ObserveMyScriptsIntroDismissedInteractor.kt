package com.cereal.client.application.interactor.app

import com.cereal.client.application.FlowInteractor
import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.ApplicationPreferenceRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow

/** Whether the user has hidden the "how Cereal works" intro on My scripts. */
@OptIn(FlowPreview::class)
class ObserveMyScriptsIntroDismissedInteractor(
    private val applicationPreferenceRepository: ApplicationPreferenceRepository,
) : FlowInteractor<Boolean, Interactor.None>() {
    override suspend fun run(params: Interactor.None): Flow<Boolean> = applicationPreferenceRepository.isMyScriptsIntroDismissed()
}
