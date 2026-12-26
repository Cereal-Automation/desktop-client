package com.cereal.client.infrastructure.data.datasource.os

import com.cereal.client.infrastructure.bootstrap.LaunchArguments
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.WString
import org.slf4j.LoggerFactory

/**
 * Asks Windows to start Cereal again after a Microsoft Store update closed it. The Store closes a running app to update
 * it, but only reopens one that registered for that. The other builds update themselves and start their new version.
 */
object StoreUpdateRestart {
    // Mirrors the native symbol name, which JNA resolves the function by.
    @Suppress("FunctionNaming", "ktlint:standard:function-naming")
    private interface Kernel32 : Library {
        fun RegisterApplicationRestart(
            arguments: WString,
            flags: Int,
        ): Int
    }

    private val logger = LoggerFactory.getLogger(StoreUpdateRestart::class.java)

    private const val NO_CRASH = 1
    private const val NO_HANG = 2
    private const val NO_REBOOT = 8

    /** Only after an update: whether Cereal starts with the computer is the user's start at sign-in setting. */
    private const val ONLY_AFTER_UPDATE = NO_CRASH or NO_HANG or NO_REBOOT

    /** Holds for as long as this process runs. Windows ignores it during the first minute. */
    fun register() {
        try {
            val result =
                Native
                    .load("kernel32", Kernel32::class.java)
                    .RegisterApplicationRestart(WString(LaunchArguments.RELAUNCHED), ONLY_AFTER_UPDATE)
            if (result != 0) logger.warn("Windows won't restart Cereal after a Store update: 0x{}", Integer.toHexString(result))
        } catch (e: LinkageError) {
            logger.warn("Windows won't restart Cereal after a Store update", e)
        }
    }
}
