package com.cereal.client.infrastructure.data.repository

import com.cereal.client.domain.model.app.WindowPlacement
import com.cereal.client.domain.repository.WindowPlacementRepository
import com.cereal.client.infrastructure.data.datasource.database.KeyValueDataSource
import com.cereal.client.infrastructure.data.datasource.preference.ApplicationPreferenceKey
import kotlinx.coroutines.flow.first

/** Stored without a user as "x,y,width,height,maximized"; an unreadable value counts as none. */
class WindowPlacementRepositoryImpl(
    private val keyValueDataSource: KeyValueDataSource,
) : WindowPlacementRepository {
    override suspend fun getMainWindowPlacement(): WindowPlacement? {
        val parts =
            keyValueDataSource
                .getStringByKey(ApplicationPreferenceKey.MainWindowPlacement.key)
                .first()
                ?.split(",")
                ?.takeIf { it.size == FIELD_COUNT } ?: return null
        val bounds = parts.dropLast(1).map { it.toIntOrNull() }
        val maximized = parts.last().toBooleanStrictOrNull()
        if (bounds.any { it == null } || maximized == null) return null
        return WindowPlacement(bounds[0]!!, bounds[1]!!, bounds[2]!!, bounds.last()!!, maximized = maximized)
    }

    override suspend fun setMainWindowPlacement(placement: WindowPlacement) {
        val value = with(placement) { "$x,$y,$width,$height,$maximized" }
        keyValueDataSource.setStringByKey(ApplicationPreferenceKey.MainWindowPlacement.key, value)
    }

    private companion object {
        const val FIELD_COUNT = 5
    }
}
