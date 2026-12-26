package com.cereal.client.infrastructure.di.modules

import com.cereal.client.domain.model.datasets.DatasetType
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.task.ScriptPackageGroup
import com.cereal.client.presentation.authenticate.components.AuthenticationViewModel
import com.cereal.client.presentation.authenticate.forgotpassword.ForgotPasswordViewModel
import com.cereal.client.presentation.authenticate.login.LoginViewModel
import com.cereal.client.presentation.authenticate.registration.RegistrationViewModel
import com.cereal.client.presentation.bootstrap.BootstrapViewModel
import com.cereal.client.presentation.brand.BrandPaywallViewModel
import com.cereal.client.presentation.customdataset.CustomDatasetViewModel
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.home.AgentInstallViewModel
import com.cereal.client.presentation.home.HomeActivityViewModel
import com.cereal.client.presentation.home.HomeAiProviderViewModel
import com.cereal.client.presentation.home.HomeViewModel
import com.cereal.client.presentation.main.MainViewModel
import com.cereal.client.presentation.main.QuitViewModel
import com.cereal.client.presentation.marketplace.MarketplaceViewModel
import com.cereal.client.presentation.marketplace.ScriptDetailViewModel
import com.cereal.client.presentation.myscripts.MyScriptsViewModel
import com.cereal.client.presentation.navigation.MenuReselectionCoordinator
import com.cereal.client.presentation.notification.NotificationCenterViewModel
import com.cereal.client.presentation.profile.ProfileViewModel
import com.cereal.client.presentation.proxy.ProxyViewModel
import com.cereal.client.presentation.proxy.provider.ProxyProviderViewModel
import com.cereal.client.presentation.proxy.provider.SyncProxiesViewModel
import com.cereal.client.presentation.settings.ApplicationSettingsViewModel
import com.cereal.client.presentation.settings.ai.AiSettingsViewModel
import com.cereal.client.presentation.settings.ai.ModelListLoader
import com.cereal.client.presentation.tasks.TaskInspectorLayoutState
import com.cereal.client.presentation.tasks.TasksActionHandler
import com.cereal.client.presentation.tasks.TasksListObserver
import com.cereal.client.presentation.tasks.TasksViewModel
import com.cereal.client.presentation.tasks.dialog.ImportFromFileViewModel
import com.cereal.client.presentation.tasks.dialog.ViewConfigurationViewModel
import com.cereal.client.presentation.tasks.script.overview.ScriptRequest
import com.cereal.client.presentation.tasks.script.overview.ScriptSelectionViewModel
import com.cereal.client.presentation.tasks.script.overview.configuration.ScriptConfigurationViewModel
import kotlinx.coroutines.CoroutineScope
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

object ViewModelModule {
    val modules =
        module {
            single { MenuReselectionCoordinator() }
            single { TaskInspectorLayoutState() }
            factory { (scope: CoroutineScope) -> QuitViewModel(scope, get(), get(), get()) }
            factory { MainViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
            factory { (scope: CoroutineScope, onStartNewInstance: Function1<String, Unit>) ->
                MarketplaceViewModel(scope, get(), get(), get(), onStartNewInstance)
            }
            factory { (scope: CoroutineScope, onStartNewInstance: Function1<String, Unit>) ->
                ScriptDetailViewModel(scope, get(), get(), get(), get(), get(), get(), get(), get(), get(), onStartNewInstance)
            }
            factory { (scope: CoroutineScope) ->
                HomeViewModel(
                    scope = scope,
                    dispatcherProvider = get(),
                    getScriptsInteractor = get(),
                    getSdkVersionInteractor = get(),
                    getScriptConfigDefinitionInteractor = get(),
                    prefillGoalRunFormInteractor = get(),
                    startGoalRunInteractor = get(),
                    startAllTasksInScriptPackageInstanceInteractor = get(),
                    errorResolver = get(),
                    listSavedConnectionModelsInteractor = get(),
                    getPreviousRunModelsInteractor = get(),
                )
            }
            factory { (scope: CoroutineScope) -> HomeAiProviderViewModel(scope, get(), get(), get(), get()) }
            factory { (scope: CoroutineScope) -> AgentInstallViewModel(scope, get(), get(), get()) }
            factory { (scope: CoroutineScope) -> HomeActivityViewModel(scope, get(), get()) }
            factory { (scope: CoroutineScope, onStartNewInstance: Function1<ScriptRequest, Unit>) ->
                MyScriptsViewModel(
                    scope = scope,
                    dispatcherProvider = get(),
                    getScriptsInteractor = get(),
                    getSdkVersionInteractor = get(),
                    getRunningTaskCountsInteractor = get(),
                    getReleasesRequiringClientUpdateInteractor = get(),
                    getMarketplaceListingsInteractor = get(),
                    removeMarketplaceScriptInteractor = get(),
                    updateScriptInteractor = get(),
                    observeMyScriptsIntroDismissedInteractor = get(),
                    setMyScriptsIntroDismissedInteractor = get(),
                    errorResolver = get(),
                    onStartNewInstance = onStartNewInstance,
                )
            }
            factory { (scope: CoroutineScope) -> LoginViewModel(scope, get(), get(), get(), get(), get()) }
            factory { RegistrationViewModel(get(), get(), get()) }
            factory { ForgotPasswordViewModel(get(), get()) }
            factory { (scope: CoroutineScope) -> AuthenticationViewModel(scope, get(), get(), get()) }
            factory { (scope: CoroutineScope) ->
                BootstrapViewModel(
                    scope,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (errorResolver: ErrorResolver) ->
                TasksActionHandler(
                    get(),
                    errorResolver,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (errorResolver: ErrorResolver) ->
                TasksListObserver(
                    get(),
                    errorResolver,
                    get(),
                    get(),
                    get(),
                )
            }
            factory {
                // Shared, so failures in the handler and the observer reach the dialog this page shows.
                val errorResolver = get<ErrorResolver>()
                TasksViewModel(
                    get(),
                    get(),
                    get { parametersOf(errorResolver) },
                    get { parametersOf(errorResolver) },
                    errorResolver,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope) ->
                ApplicationSettingsViewModel(
                    scope,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope) ->
                ProxyViewModel(
                    scope,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope) ->
                ProxyProviderViewModel(
                    scope,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope) ->
                SyncProxiesViewModel(
                    scope,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope) ->
                CustomDatasetViewModel(
                    scope,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            // Koin parameter holder unpacks five injected values for this factory.
            @Suppress("DestructuringDeclarationWithTooManyEntries")
            factory { (scope: CoroutineScope, scriptPackageGroup: ScriptPackageGroup, initialScriptPackageInstance: ScriptPackageInstance?, initialRequest: ScriptRequest?, editing: Boolean) ->
                ScriptSelectionViewModel(
                    scope,
                    scriptPackageGroup,
                    initialScriptPackageInstance,
                    initialRequest,
                    editing,
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope, scriptPackageInstance: ScriptPackageInstance) ->
                ViewConfigurationViewModel(
                    scope,
                    scriptPackageInstance,
                    get(),
                    get(),
                    get(),
                )
            }
            factory { (scope: CoroutineScope) -> ProfileViewModel(scope, get(), get(), get(), get(), get()) }
            factory { (scope: CoroutineScope) ->
                NotificationCenterViewModel(
                    scope = scope,
                    dispatcherProvider = get(),
                    observeNotificationCenterInteractor = get(),
                    observeNotificationAttemptsInteractor = get(),
                    getNotificationCenterLastSeenAtInteractor = get(),
                    markNotificationsSeenInteractor = get(),
                    observeTasksInteractor = get(),
                    errorResolver = get(),
                )
            }
            factory { (scope: CoroutineScope) -> BrandPaywallViewModel(scope, get(), get(), get(), get(), get(), get()) }
            factory { ErrorResolver() }
            factory { (scope: CoroutineScope) -> AiSettingsViewModel(scope, get(), get(), get(), get(), get(), get()) }
            factory { params ->
                ScriptConfigurationViewModel(
                    scriptPackage = params.get<ScriptPackage>(1),
                    initialScriptPackageInstance = params.get<ScriptPackageInstance?>(2),
                    variantId = params.get<String?>(3),
                    editing = params.get<Boolean>(4),
                    scope = params.get<CoroutineScope>(0),
                    errorResolver = get(),
                    dispatcherProvider = get(),
                    getScriptConfigDefinitionInteractor = get(),
                    getScriptPackageInstancesByPackageNameInteractor = get(),
                    readCustomDatasetFileInteractor = get(),
                    readProxyFileInteractor = get(),
                    readListFileInteractor = get(),
                    modelList = params.get<ModelListLoader>(5),
                )
            }
            factory { (scope: CoroutineScope, datasetType: DatasetType) ->
                ImportFromFileViewModel(
                    scope,
                    datasetType,
                    get(),
                    get(),
                    get(),
                    get(),
                )
            }
        }
}
