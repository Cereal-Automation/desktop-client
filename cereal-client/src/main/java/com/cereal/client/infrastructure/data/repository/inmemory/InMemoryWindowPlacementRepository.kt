package com.cereal.client.infrastructure.data.repository.inmemory

import com.cereal.client.domain.model.app.WindowPlacement
import com.cereal.client.domain.repository.WindowPlacementRepository

class InMemoryWindowPlacementRepository : WindowPlacementRepository {
    private var placement: WindowPlacement? = null

    override suspend fun getMainWindowPlacement(): WindowPlacement? = placement

    override suspend fun setMainWindowPlacement(placement: WindowPlacement) {
        this.placement = placement
    }
}
