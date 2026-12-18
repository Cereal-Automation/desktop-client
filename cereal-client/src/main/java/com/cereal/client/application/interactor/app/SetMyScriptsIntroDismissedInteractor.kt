package com.cereal.client.application.interactor.app

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.ApplicationPreferenceRepository

class SetMyScriptsIntroDismissedInteractor(
    private val applicationPreferenceRepository: ApplicationPreferenceRepository,
) : Interactor<Unit, SetMyScriptsIntroDismissedInteractor.Params>() {
    override suspend fun run(params: Params) {
        applicationPreferenceRepository.setMyScriptsIntroDismissed(params.dismissed)
    }

    data class Params(
        val dismissed: Boolean,
    )
}
