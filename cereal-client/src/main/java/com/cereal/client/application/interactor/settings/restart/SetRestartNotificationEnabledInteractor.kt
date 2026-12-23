package com.cereal.client.application.interactor.settings.restart

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.NotificationSettingsRepository

class SetRestartNotificationEnabledInteractor(
    private val notificationSettingsRepository: NotificationSettingsRepository,
) : Interactor<Unit, SetRestartNotificationEnabledInteractor.Params>() {
    override suspend fun run(params: Params) {
        notificationSettingsRepository.setRestartNotificationEnabled(params.enabled)
    }

    data class Params(
        val enabled: Boolean,
    )
}
