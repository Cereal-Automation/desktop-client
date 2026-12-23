package com.cereal.client.infrastructure.bootstrap

import com.cereal.client.infrastructure.data.datasource.os.StoreStartAtSignIn
import com.cereal_automation.cereal_client.BuildConfig
import org.slf4j.LoggerFactory
import java.io.IOException
import java.time.Duration
import java.time.Instant

/** Whether the operating system started this process at sign-in, so its window opens minimized. */
object SignInLaunch {
    private val logger = LoggerFactory.getLogger(SignInLaunch::class.java)

    /** How soon after the desktop appeared macOS opens login items. */
    private val macLoginItemWindow = Duration.ofSeconds(60)

    fun detect(arguments: List<String>): Boolean =
        when {
            LaunchArguments.MINIMIZED in arguments -> true
            BuildConfig.IS_STORE_BUILD -> startedByStoreTask()
            BuildConfig.OPERATING_SYSTEM == "macos" -> startedSoonAfterMacSignIn()
            else -> false
        }

    private fun startedByStoreTask(): Boolean =
        try {
            StoreStartAtSignIn.startedCereal()
        } catch (e: IOException) {
            logger.warn("Could not tell what started Cereal; opening its window", e)
            false
        } catch (e: LinkageError) {
            logger.warn("Could not tell what started Cereal; opening its window", e)
            false
        }

    /**
     * macOS starts a login item like any other app, without arguments. The Dock starts with the desktop, so an app
     * starting right after it was almost certainly a login item (or reopened by macOS, which means the same to the user).
     */
    private fun startedSoonAfterMacSignIn(): Boolean {
        val dockStart =
            ProcessHandle
                .allProcesses()
                .filter {
                    it
                        .info()
                        .command()
                        .orElse("")
                        .endsWith("/Dock.app/Contents/MacOS/Dock")
                }.map { it.info().startInstant() }
                .filter { it.isPresent }
                .map { it.get() }
                .max(Comparator.naturalOrder<Instant>())
                .orElse(null) ?: return false
        val ownStart =
            ProcessHandle
                .current()
                .info()
                .startInstant()
                .orElse(Instant.now())
        return isSoonAfter(ownStart, dockStart)
    }

    internal fun isSoonAfter(
        start: Instant,
        signIn: Instant,
    ): Boolean = Duration.between(signIn, start) <= macLoginItemWindow
}
