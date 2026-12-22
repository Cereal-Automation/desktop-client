package com.cereal.client.application.interactor.app

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.app.ScreenArea
import com.cereal.client.domain.model.app.WindowPlacement
import com.cereal.client.domain.repository.WindowPlacementRepository

/** The main window's saved placement, unless there is none or it no longer fits the attached [Params.screens]. */
class GetMainWindowPlacementInteractor(
    private val windowPlacementRepository: WindowPlacementRepository,
) : Interactor<GetMainWindowPlacementInteractor.Result, GetMainWindowPlacementInteractor.Params>() {
    override suspend fun run(params: Params): Result {
        val placement = windowPlacementRepository.getMainWindowPlacement()
        return if (placement != null && placement.fitsOn(params.screens)) Result.Restore(placement) else Result.UseDefault
    }

    data class Params(
        val screens: List<ScreenArea>,
    )

    sealed interface Result {
        data class Restore(
            val placement: WindowPlacement,
        ) : Result

        data object UseDefault : Result
    }
}
