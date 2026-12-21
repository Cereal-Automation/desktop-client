package com.cereal.client.application.interactor.customdataset

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.datasets.CustomDatasetGroup
import com.cereal.client.domain.model.datasets.CustomDatasetItem
import com.cereal.client.domain.repository.CustomDatasetRepository

/** Puts a just-deleted dataset record back into its group (the "Undo" of a single-row delete). */
class RestoreDatasetItemInteractor(
    private val datasetRepository: CustomDatasetRepository,
) : Interactor<Unit, RestoreDatasetItemInteractor.Params>() {
    override suspend fun run(params: Params) {
        datasetRepository.createOrUpdateDataset(params.item, params.group)
    }

    data class Params(
        val item: CustomDatasetItem,
        val group: CustomDatasetGroup,
    )
}
