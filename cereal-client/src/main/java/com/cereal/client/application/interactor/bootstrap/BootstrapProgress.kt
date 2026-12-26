package com.cereal.client.application.interactor.bootstrap

data class BootstrapProgress(
    val state: BootstrapState,
    val progress: Float,
)

sealed class BootstrapState {
    object CheckingForUpdates : BootstrapState()

    object BootingUp : BootstrapState()

    object CheckingApplicationFiles : BootstrapState()

    object LoadingScriptConfigurationFiles : BootstrapState()

    object InitializeDiscord : BootstrapState()

    object RestoringTasks : BootstrapState()

    object RestoreUser : BootstrapState()

    /** The marketplace can't be reached; bootstrap keeps retrying by itself. */
    object WaitingForConnection : BootstrapState()

    /**
     * Subscribed scripts are being installed or updated. [total] is the number of scripts in the sync
     * list (0 until the list has been resolved); [completed] advances to [total].
     */
    data class SynchronizeScripts(
        val completed: Int = 0,
        val total: Int = 0,
    ) : BootstrapState()

    object ValidatingDirectories : BootstrapState()

    object Finishing : BootstrapState()

    object Finished : BootstrapState()

    /**
     * A user action is needed before boot process can continue.
     */
    data class Interrupted(
        val action: UserAction,
        val continueAt: BootstrapInteractor.BootstrapSequenceIdentifier,
    ) : BootstrapState()
}

sealed class UserAction {
    object AppUpdateRequired : UserAction()

    object AppUpdateAdvised : UserAction()
}
