package com.cereal.client.application.interactor.app

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.app.WindowPlacement
import com.cereal.client.domain.repository.WindowPlacementRepository

class SetMainWindowPlacementInteractor(
    private val windowPlacementRepository: WindowPlacementRepository,
) : Interactor<Unit, SetMainWindowPlacementInteractor.Params>() {
    override suspend fun run(params: Params) {
        windowPlacementRepository.setMainWindowPlacement(params.placement)
    }

    data class Params(
        val placement: WindowPlacement,
    )
}
