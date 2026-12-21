package com.cereal.client.presentation.bootstrap

import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.app.DownloadLatestAppVersionInteractor
import com.cereal.client.application.interactor.app.InstallUpdateInteractor
import com.cereal.client.application.interactor.bootstrap.BootstrapInteractor
import com.cereal.client.application.interactor.bootstrap.BootstrapState
import com.cereal.client.application.interactor.bootstrap.UserAction
import com.cereal.client.application.interactor.settings.OpenUrlInteractor
import com.cereal.client.domain.model.app.DownloadStatus
import com.cereal.client.domain.model.app.UpdateInstallResult
import com.cereal.client.domain.provider.AppUpdateProvider
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.error.handleFailureOrElse
import com.cereal.client.presentation.error.toUserMessage
import com.cereal.client.presentation.util.InteractorRunner
import com.cereal.client.presentation.view.UiText
import com.cereal_automation.cereal_client.BuildConfig
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_booting
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_checking_files
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_checking_updates
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_discord
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_download_complete
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_downloading_update
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_finishing
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_loading_script_configuration
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_ready
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_restore_user
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_restoring_tasks
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_updating_scripts
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_updating_scripts_count
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_validating_directories
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_status_waiting
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class BootstrapViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val bootstrapInteractor: BootstrapInteractor,
    private val downloadLatestAppVersionInteractor: DownloadLatestAppVersionInteractor,
    private val errorResolver: ErrorResolver,
    private val installUpdateInteractor: InstallUpdateInteractor,
    private val openUrlInteractor: OpenUrlInteractor,
    private val appUpdateProvider: AppUpdateProvider,
) {
    val windowClosed = mutableStateOf(false)
    val progress = mutableStateOf(0f)
    val progressStatus = mutableStateOf<UiText>(UiText.Raw(""))
    val openInstaller = mutableStateOf<File?>(null)

    /**
     * Set when the installer could not be launched automatically. The screen shows a "your download
     * is here" message pointing at this file so the user can install it manually.
     */
    val installerLocation = mutableStateOf<File?>(null)

    /**
     * Expected SHA-256 of the downloaded installer (from the release metadata), kept alongside
     * [openInstaller] so [installUpdate] can have it re-verified right before launch.
     */
    private var pendingInstallerSha256: String? = null
    val showUserAction = mutableStateOf<UserAction?>(null)
    val showLoadingIndicator = mutableStateOf(false)
    val shouldExitApp = mutableStateOf(false)

    /** Message of a failure that stopped bootstrap; the screen offers Retry or Quit while it is set. */
    val fatalError = mutableStateOf<UiText?>(null)
    private var retryAfterFatalError: () -> Unit = {}

    // startup() starts schedulers and the tray icon, so a retry must not run it twice.
    private var startupCompleted = false
    val errorAction = errorResolver.errorAction
    var bootstrapJob: Job? = null
    private var loadingIndicatorJob: Job? = null
    private var installJob: Job? = null
    private var currentInterruptedState: BootstrapState.Interrupted? = null
    private val interactorRunner = InteractorRunner(scope, dispatcherProvider, errorResolver)

    init {
        bootstrap()
    }

    private fun onUpdateApp() {
        showUserAction.value = null

        scope.launch(dispatcherProvider.io) {
            // For store builds, open the store URL instead of downloading
            if (BuildConfig.IS_STORE_BUILD) {
                val storeUrl =
                    try {
                        appUpdateProvider.getLatestAvailableAppVersion().storeUrl
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        withContext(dispatcherProvider.main) { failFatally(e, ::onUpdateApp) }
                        return@launch
                    }
                if (storeUrl != null) {
                    openUrlInteractor(OpenUrlInteractor.Params(storeUrl)) { _ -> }
                }
                // Either way bootstrap can't continue past a required update; quit rather than hang.
                shouldExitApp.value = true
                return@launch
            }

            downloadLatestAppVersionInteractor(Interactor.None()).collectLatest {
                withContext(dispatcherProvider.main) {
                    if (it is SuspendableResult.Failure) {
                        failFatally(it.error, ::onUpdateApp)
                        return@withContext
                    }
                    it.handleFailureOrElse(errorResolver) {
                        when (it) {
                            is DownloadStatus.Downloading -> {
                                progress.value = it.progress.toFloat() / PERCENT_MAX
                                progressStatus.value = UiText.Resource(Res.string.ux_bootstrap_status_downloading_update)
                                resetLoadingIndicatorTimer()
                            }

                            is DownloadStatus.Finished -> {
                                progress.value = 1f
                                progressStatus.value = UiText.Resource(Res.string.ux_bootstrap_status_download_complete)
                                pendingInstallerSha256 = it.sha256
                                openInstaller.value = it.file
                                cancelLoadingIndicatorTimer()
                            }
                        }
                    }
                }
            }
        }
    }

    fun onConfirmUserAction() {
        showUserAction.value = null
        currentInterruptedState = null
        onUpdateApp()
    }

    fun onDismissUserAction() {
        val state = currentInterruptedState ?: return
        showUserAction.value = null
        currentInterruptedState = null
        bootstrap(state.continueAt)
    }

    fun onRetryAfterFatalError() {
        fatalError.value = null
        retryAfterFatalError()
    }

    fun onQuit() {
        shouldExitApp.value = true
    }

    private fun bootstrap(startAt: BootstrapInteractor.BootstrapSequenceIdentifier? = null) {
        bootstrapJob?.cancel()
        resetLoadingIndicatorTimer()
        bootstrapJob =
            scope.launch(dispatcherProvider.io) {
                bootstrapInteractor(BootstrapInteractor.Params(startAt)).collectLatest {
                    withContext(dispatcherProvider.main) {
                        if (it is SuspendableResult.Failure) {
                            failFatally(it.error, ::retryBootstrap)
                            return@withContext
                        }
                        it.handleFailureOrElse(errorResolver) {
                            if (it.state == BootstrapState.CheckingApplicationFiles) startupCompleted = true
                            progress.value = it.progress
                            progressStatus.value = it.state.toText()
                            resetLoadingIndicatorTimer()

                            if (it.state == BootstrapState.Finished) {
                                windowClosed.value = true
                                cancelLoadingIndicatorTimer()
                            } else if (it.state is BootstrapState.Interrupted) {
                                handleInterruptedState(it.state)
                            }
                        }
                    }
                }
            }
    }

    private fun retryBootstrap() {
        bootstrap(if (startupCompleted) BootstrapInteractor.BootstrapSequenceIdentifier.CheckingAppFiles else null)
    }

    /**
     * The bootstrap window is undecorated with no other way out, so a failure that stops bootstrap
     * is shown with Retry and Quit instead of leaving a frozen splash.
     */
    private fun failFatally(
        error: Exception,
        retry: () -> Unit,
    ) {
        cancelLoadingIndicatorTimer()
        retryAfterFatalError = retry
        fatalError.value = error.toUserMessage()
    }

    private fun handleInterruptedState(state: BootstrapState.Interrupted) {
        currentInterruptedState = state
        showUserAction.value = state.action
    }

    private fun resetLoadingIndicatorTimer() {
        loadingIndicatorJob?.cancel()
        showLoadingIndicator.value = false

        loadingIndicatorJob =
            scope.launch(dispatcherProvider.main) {
                delay(LOADING_INDICATOR_DELAY)
                showLoadingIndicator.value = true
            }
    }

    private fun cancelLoadingIndicatorTimer() {
        loadingIndicatorJob?.cancel()
        showLoadingIndicator.value = false
    }

    fun installUpdate(file: File) {
        // The countdown and the Update button can both fire; never launch the installer twice.
        if (installJob?.isActive == true) return
        val params = InstallUpdateInteractor.Params(file, pendingInstallerSha256)
        installJob =
            interactorRunner.launch(installUpdateInteractor, params) { installResult ->
                when (installResult) {
                    // Linux AppImage self-installed and relaunched, or the OS installer
                    // launched: quit (via shouldExitApp) so the new build takes over.
                    UpdateInstallResult.Relaunching,
                    UpdateInstallResult.Opened,
                    -> {
                        shouldExitApp.value = true
                    }

                    // Could not launch it; keep the app open and tell the user where the
                    // download is so they can install it manually.
                    UpdateInstallResult.Revealed,
                    UpdateInstallResult.Failed,
                    -> {
                        openInstaller.value = null
                        installerLocation.value = file
                    }
                }
            }
    }

    private fun BootstrapState.toText(): UiText =
        when (this) {
            BootstrapState.BootingUp -> Res.string.ux_bootstrap_status_booting
            BootstrapState.CheckingApplicationFiles -> Res.string.ux_bootstrap_status_checking_files
            BootstrapState.LoadingScriptConfigurationFiles -> Res.string.ux_bootstrap_status_loading_script_configuration
            BootstrapState.InitializeDiscord -> Res.string.ux_bootstrap_status_discord
            BootstrapState.ValidatingDirectories -> Res.string.ux_bootstrap_status_validating_directories
            BootstrapState.Finishing -> Res.string.ux_bootstrap_status_finishing
            BootstrapState.Finished -> Res.string.ux_bootstrap_status_ready
            BootstrapState.RestoringTasks -> Res.string.ux_bootstrap_status_restoring_tasks
            BootstrapState.RestoreUser -> Res.string.ux_bootstrap_status_restore_user
            is BootstrapState.SynchronizeScripts -> return countText()
            BootstrapState.CheckingForUpdates -> Res.string.ux_bootstrap_status_checking_updates
            is BootstrapState.Interrupted -> Res.string.ux_bootstrap_status_waiting
        }.let { UiText.Resource(it) }

    private fun BootstrapState.SynchronizeScripts.countText(): UiText =
        if (total > 0) {
            UiText.Resource(Res.string.ux_bootstrap_status_updating_scripts_count, listOf(completed, total))
        } else {
            UiText.Resource(Res.string.ux_bootstrap_status_updating_scripts)
        }

    companion object {
        const val LOADING_INDICATOR_DELAY: Long = 2500
        private const val PERCENT_MAX = 100f
    }
}
