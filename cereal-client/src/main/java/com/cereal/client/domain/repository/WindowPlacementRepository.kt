package com.cereal.client.domain.repository

import com.cereal.client.domain.model.app.WindowPlacement

/** Remembers where the main window was left. Device-wide, not per user: the window opens before login. */
interface WindowPlacementRepository {
    suspend fun getMainWindowPlacement(): WindowPlacement?

    suspend fun setMainWindowPlacement(placement: WindowPlacement)
}
