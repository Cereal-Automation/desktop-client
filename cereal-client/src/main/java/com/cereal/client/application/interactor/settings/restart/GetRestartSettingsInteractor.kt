package com.cereal.client.application.interactor.settings.restart

import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.ApplicationPreferenceRepository
import com.cereal.client.domain.repository.NotificationSettingsRepository

class GetRestartSettingsInteractor(
    private val applicationPreferenceRepository: ApplicationPreferenceRepository,
    private val notificationSettingsRepository: NotificationSettingsRepository,
) : Interactor<GetRestartSettingsInteractor.RestartSettings, Interactor.None>() {
    override suspend fun run(params: None): RestartSettings =
        RestartSettings(
            resumeTasks = applicationPreferenceRepository.isResumeTasksEnabled(),
            notify = notificationSettingsRepository.isRestartNotificationEnabled(),
        )

    data class RestartSettings(
        val resumeTasks: Boolean,
        val notify: Boolean,
    )
}
