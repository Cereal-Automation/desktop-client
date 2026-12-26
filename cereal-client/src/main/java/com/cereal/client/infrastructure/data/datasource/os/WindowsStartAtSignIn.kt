package com.cereal.client.infrastructure.data.datasource.os

import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider
import com.cereal.client.infrastructure.bootstrap.LaunchArguments

/**
 * The installer build's entry in the user's `Run` key. Task Manager and Settings turn an entry off without removing
 * it, by a value of the same name under `StartupApproved` whose first byte is odd.
 *
 * The Store build can't use it: Windows gives a packaged app its own copy of the registry ([StoreStartAtSignIn]).
 */
class WindowsStartAtSignIn(
    private val appName: String,
    private val appPath: () -> String?,
    private val registry: WindowsRegistry,
) : StartAtSignInProvider {
    override suspend fun status(): StartAtSignIn {
        val command = command() ?: return StartAtSignIn.Unavailable
        return when {
            !registry.readString(RUN_KEY, appName).equals(command, ignoreCase = true) -> StartAtSignIn.Disabled
            registry.readBinary(APPROVED_KEY, appName).isTurnedOff() -> StartAtSignIn.DisabledBySystem
            else -> StartAtSignIn.Enabled
        }
    }

    override suspend fun setEnabled(enabled: Boolean): StartAtSignIn {
        val command = command() ?: return StartAtSignIn.Unavailable
        if (enabled) registry.writeString(RUN_KEY, appName, command) else registry.delete(RUN_KEY, appName)
        return status()
    }

    private fun command(): String? = appPath()?.let { "\"$it\" ${LaunchArguments.MINIMIZED}" }

    private fun ByteArray?.isTurnedOff(): Boolean = this != null && isNotEmpty() && first() % 2 != 0

    companion object {
        const val RUN_KEY = """Software\Microsoft\Windows\CurrentVersion\Run"""
        const val APPROVED_KEY = """Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run"""
    }
}
