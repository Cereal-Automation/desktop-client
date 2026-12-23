package com.cereal.client.application.interactor.settings.restart

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.ApplicationPreferenceRepository

class SetResumeTasksEnabledInteractor(
    private val applicationPreferenceRepository: ApplicationPreferenceRepository,
) : Interactor<Unit, SetResumeTasksEnabledInteractor.Params>() {
    override suspend fun run(params: Params) {
        applicationPreferenceRepository.setResumeTasksEnabled(params.enabled)
    }

    data class Params(
        val enabled: Boolean,
    )
}
