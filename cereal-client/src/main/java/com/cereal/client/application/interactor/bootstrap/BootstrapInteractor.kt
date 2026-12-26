package com.cereal.client.application.interactor.bootstrap

import com.cereal.client.application.ApplicationConfig
import com.cereal.client.application.FlowInteractor
import com.cereal.client.application.agent.FailureReporter
import com.cereal.client.application.app.UpdateCheckResult
import com.cereal.client.application.app.VersionCheckService
import com.cereal.client.application.auth.UserAuthManager
import com.cereal.client.application.auth.UserAuthenticatingState
import com.cereal.client.application.exception.CrashReporter
import com.cereal.client.application.exception.isMarketplaceUnreachable
import com.cereal.client.application.proxy.ProxyHealthSweepScheduler
import com.cereal.client.application.script.PeriodicScriptSyncer
import com.cereal.client.domain.provider.AffiliateConfigProvider
import com.cereal.client.domain.provider.SystemProvider
import com.cereal.client.domain.repository.NotificationHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import kotlin.time.Duration.Companion.seconds

@OptIn(FlowPreview::class)
@Suppress("LongParameterList")
class BootstrapInteractor(
    private val config: ApplicationConfig,
    private val systemRepository: SystemProvider,
    private val userAuthManager: UserAuthManager,
    private val periodicScriptSyncer: PeriodicScriptSyncer,
    private val versionCheckService: VersionCheckService,
    private val proxyHealthSweepScheduler: ProxyHealthSweepScheduler,
    private val notificationHistoryRepository: NotificationHistoryRepository,
    private val failureReporter: FailureReporter,
    private val affiliateConfigProvider: AffiliateConfigProvider,
    private val backgroundScope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
) : FlowInteractor<BootstrapProgress, BootstrapInteractor.Params>() {
    private val logger = LoggerFactory.getLogger(BootstrapInteractor::class.java)

    enum class BootstrapSequenceIdentifier {
        CheckUpdate,
        BootingUp,
        CheckingAppFiles,
        CheckingForUpdates,
        Finishing,
    }

    private val bootstrapSequence =
        mapOf(
            BootstrapSequenceIdentifier.CheckUpdate to
                flow {
                    emit(BootstrapProgress(BootstrapState.CheckingForUpdates, 0.0f))
                    checkForClientUpdates()?.let {
                        emit(
                            BootstrapProgress(
                                state = BootstrapState.Interrupted(it, BootstrapSequenceIdentifier.BootingUp),
                                0.0f,
                            ),
                        )
                    }
                },
            BootstrapSequenceIdentifier.BootingUp to
                flow {
                    emit(BootstrapProgress(BootstrapState.BootingUp, 0.05f))
                    startup()
                },
            BootstrapSequenceIdentifier.CheckingAppFiles to
                flow {
                    emit(BootstrapProgress(BootstrapState.CheckingApplicationFiles, 0.1f))
                    createApplicationHomeFolder()
                },
            BootstrapSequenceIdentifier.CheckingForUpdates to
                flow {
                    emit(BootstrapProgress(BootstrapState.CheckingForUpdates, RESTORE_PROGRESS))
                    emitAll(restoreUserWhenReachable())
                },
            BootstrapSequenceIdentifier.Finishing to
                flow {
                    emit(BootstrapProgress(BootstrapState.Finishing, 0.99f))
                    finalize()
                    emit(BootstrapProgress(BootstrapState.Finished, 1.0f))
                },
        )

    override suspend fun run(params: Params): Flow<BootstrapProgress> =
        flow {
            bootstrapSequence
                .asIterable()
                .dropWhile { params.startAt != null && params.startAt != it.key }
                .forEach { step ->
                    emitAll(step.value)
                }
        }.transformWhile {
            emit(it)
            it.state !is BootstrapState.Interrupted
        }

    /**
     * @param startAt if provided will start/continue the bootstrap process after the given [BootstrapSequenceIdentifier].
     * This is useful when somewhere in the process the users interaction is required to be able to continue the
     * bootstrap.
     */
    data class Params(
        val startAt: BootstrapSequenceIdentifier? = null,
    )

    /**
     * Spreads the script sync over the progress bar between [SYNC_PROGRESS_START] and
     * [SYNC_PROGRESS_END], so the bar moves along with each synced script.
     */
    private fun syncProgress(
        completed: Int,
        total: Int,
    ): Float {
        if (total <= 0) return SYNC_PROGRESS_START
        val fraction = completed.coerceIn(0, total).toFloat() / total
        return SYNC_PROGRESS_START + (SYNC_PROGRESS_END - SYNC_PROGRESS_START) * fraction
    }

    private suspend fun startup() {
        logger.info("Booting up application.")
        systemRepository.createTrayIcon()
        periodicScriptSyncer.start()
        proxyHealthSweepScheduler.start()
        failureReporter.start(userAuthManager.getAuthenticatedUserFlow())
        fetchAffiliateConfigOnceSignedIn()
    }

    /** Once per app start, as soon as a user or guest token exists; startup and sign-in never wait on it. */
    private fun fetchAffiliateConfigOnceSignedIn() {
        backgroundScope.launch {
            userAuthManager.getAuthenticatedUserFlow().filterNotNull().first()
            affiliateConfigProvider.refresh()
        }
    }

    private fun createApplicationHomeFolder() {
        logger.info("Checking application files.")

        val homeDirectory = config.homeDirectory
        if (!homeDirectory.exists()) {
            homeDirectory.mkdirs()
        }
    }

    /**
     * Restores the session and its tasks, retrying for as long as the marketplace can't be reached: a computer that
     * restarted by itself often runs Cereal before its network is up.
     */
    private fun restoreUserWhenReachable(): Flow<BootstrapProgress> =
        flow {
            userAuthManager.initialize()?.let { states -> emitAll(states.map { it.toProgress() }) }
        }.retryWhen { cause, attempt ->
            if (!cause.isMarketplaceUnreachable()) return@retryWhen false
            logger.warn("Can't reach the marketplace, retrying.", cause)
            emit(BootstrapProgress(BootstrapState.WaitingForConnection, RESTORE_PROGRESS))
            delay(RETRY_DELAYS[attempt.coerceAtMost(RETRY_DELAYS.lastIndex.toLong()).toInt()])
            true
        }

    private fun UserAuthenticatingState.toProgress(): BootstrapProgress =
        when (this) {
            UserAuthenticatingState.InitializingDiscord -> {
                BootstrapProgress(state = BootstrapState.InitializeDiscord, progress = 0.60f)
            }

            is UserAuthenticatingState.SyncScripts -> {
                BootstrapProgress(
                    state = BootstrapState.SynchronizeScripts(completed, total),
                    progress = syncProgress(completed, total),
                )
            }

            UserAuthenticatingState.RestoreTasks -> {
                BootstrapProgress(state = BootstrapState.RestoringTasks, progress = 0.95f)
            }
        }

    private suspend fun checkForClientUpdates(): UserAction? =
        try {
            when (versionCheckService.checkForUpdates()) {
                is UpdateCheckResult.UpdateRequired -> UserAction.AppUpdateRequired
                is UpdateCheckResult.UpdateAvailable -> null
                is UpdateCheckResult.UpToDate -> null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logger.error("Failed to check for updates.", e)
            CrashReporter.report(e)
            null
        }

    private suspend fun finalize() {
        logger.info("Finished bootstrap.")
        pruneOldNotificationHistory()
        // Simulate a delay so user also sees this state
        delay(FINISH_STATE_VISIBILITY_DELAY_MILLIS)
    }

    private suspend fun pruneOldNotificationHistory() {
        try {
            val cutoff = System.currentTimeMillis() - NOTIFICATION_HISTORY_RETENTION_MILLIS
            notificationHistoryRepository.pruneOlderThan(cutoff)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logger.error("Failed to prune notification history during bootstrap.", e)
            CrashReporter.report(e)
        }
    }

    companion object {
        private const val FINISH_STATE_VISIBILITY_DELAY_MILLIS = 250L
        private const val NOTIFICATION_HISTORY_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
        private const val RESTORE_PROGRESS = 0.2f
        private const val SYNC_PROGRESS_START = 0.70f
        private const val SYNC_PROGRESS_END = 0.95f

        /** Waits between attempts to reach the marketplace; the last one repeats. */
        private val RETRY_DELAYS = listOf(5.seconds, 10.seconds, 20.seconds, 40.seconds, 60.seconds)
    }
}
