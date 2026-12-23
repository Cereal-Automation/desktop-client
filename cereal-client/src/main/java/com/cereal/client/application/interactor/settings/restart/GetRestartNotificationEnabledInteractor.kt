package com.cereal.client.application.interactor.settings.restart

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.NotificationSettingsRepository

class GetRestartNotificationEnabledInteractor(
    private val notificationSettingsRepository: NotificationSettingsRepository,
) : Interactor<Boolean, Interactor.None>() {
    override suspend fun run(params: None): Boolean = notificationSettingsRepository.isRestartNotificationEnabled()
}
