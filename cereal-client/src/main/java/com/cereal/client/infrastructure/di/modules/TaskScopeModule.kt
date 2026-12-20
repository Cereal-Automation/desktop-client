package com.cereal.client.infrastructure.di.modules

import com.cereal.client.application.interactor.llm.CompleteLlmRequestInteractor
import com.cereal.client.application.interactor.notification.SendNotificationFromScriptInstanceInteractor
import com.cereal.client.domain.model.notification.NotificationResolver
import com.cereal.client.domain.model.script.getScriptPackageInstance
import com.cereal.client.domain.model.task.Task
import com.cereal.client.infrastructure.sdkcomponent.ArtifactComponentImpl
import com.cereal.client.infrastructure.sdkcomponent.ComponentProviderImpl
import com.cereal.client.infrastructure.sdkcomponent.LlmComponentImpl
import com.cereal.client.infrastructure.sdkcomponent.LoggerComponentImpl
import com.cereal.client.infrastructure.sdkcomponent.NotificationComponentImpl
import com.cereal.client.infrastructure.sdkcomponent.UserInteractionComponentImpl
import com.cereal.sdk.component.ComponentProvider
import com.cereal.sdk.component.artifact.ArtifactComponent
import com.cereal.sdk.component.llm.LlmComponent
import com.cereal.sdk.component.logger.LoggerComponent
import com.cereal.sdk.component.notification.NotificationComponent
import com.cereal.sdk.component.userinteraction.UserInteractionComponent
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

object TaskScopeModule {
    val modules =
        module {
            scope<Task> {
                scoped<LoggerComponent> {
                    val task = getSource<Task>() ?: throw RuntimeException("Task is required")
                    LoggerComponentImpl(task.id, get())
                }
                scoped { SendNotificationFromScriptInstanceInteractor(get(), get(), get(), NotificationResolver(), get(), get()) }
                scoped<NotificationComponent> {
                    val task = getSource<Task>() ?: throw RuntimeException("Task is required")
                    val packageInstance = task.scriptInstance.getScriptPackageInstance()
                    NotificationComponentImpl(get(), packageInstance, task.id)
                }
                scoped<ComponentProvider> {
                    val task = getSource<Task>() ?: throw RuntimeException("Task is required")
                    val manifest =
                        task.scriptInstance
                            .getScriptPackageInstance()
                            .definition.manifest
                    ComponentProviderImpl(
                        get { parametersOf(manifest.name) },
                        get(),
                        get(),
                        get { (parametersOf(manifest)) },
                        get(),
                        get(),
                        get(),
                        get(),
                        manifest.features,
                    )
                }
                scoped<UserInteractionComponent> {
                    val task = getSource<Task>() ?: throw RuntimeException("Task is required")
                    UserInteractionComponentImpl(
                        get(),
                        task.id,
                        get(),
                        get(),
                        task.scriptInstance.getScriptPackageInstance(),
                        get(),
                        get(),
                        get(),
                    )
                }
                scoped<ArtifactComponent> {
                    val task = getSource<Task>() ?: throw RuntimeException("Task is required")
                    ArtifactComponentImpl(get(), get(), task.id)
                }
                scoped<LlmComponent> {
                    val task = getSource<Task>() ?: throw RuntimeException("Task is required")
                    // The id, not the instance: the scope outlives an Edit, so the model is read fresh per call.
                    LlmComponentImpl(CompleteLlmRequestInteractor(get(), get(), get()), get(), task.scriptInstance.getScriptPackageInstance().id)
                }
            }
        }
}
