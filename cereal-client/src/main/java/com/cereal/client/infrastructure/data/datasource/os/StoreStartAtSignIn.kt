package com.cereal.client.infrastructure.data.datasource.os

import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider
import org.slf4j.LoggerFactory
import java.io.IOException
import java.util.UUID

/**
 * The Microsoft Store build's startup task, which its package manifest declares, turned off, as [TASK_ID]
 * (`.github/actions/create-msix/action.yml`). Windows starts it without arguments; [startedCereal] tells it apart.
 *
 * Interface ids and method positions come from the Windows SDK's `windows.applicationmodel.idl`. Only a real package
 * on Windows can exercise this.
 */
internal class StoreStartAtSignIn : StartAtSignInProvider {
    private val logger = LoggerFactory.getLogger(StoreStartAtSignIn::class.java)

    override suspend fun status(): StartAtSignIn =
        try {
            withTask { statusOf(it.callForInt(TASK_STATE)) }
        } catch (e: IOException) {
            logger.error("Could not read the startup task", e)
            StartAtSignIn.Unavailable
        } catch (e: LinkageError) {
            logger.error("Could not read the startup task", e)
            StartAtSignIn.Unavailable
        }

    override suspend fun setEnabled(enabled: Boolean): StartAtSignIn =
        withTask { task ->
            if (enabled) {
                statusOf(task.callForObject(TASK_REQUEST_ENABLE)!!.use { it.await().resultInt() })
            } else {
                task.call(TASK_DISABLE)
                statusOf(task.callForInt(TASK_STATE))
            }
        }

    private fun <T> withTask(block: (WinRt.WinRtObject) -> T): T =
        WinRt.use {
            WinRt.statics("Windows.ApplicationModel.StartupTask", startupTaskStatics).use { statics ->
                val operation = WinRt.withString(TASK_ID) { statics.callForObject(STATICS_GET, it) }
                operation!!.use { it.await().result()!!.use(block) }
            }
        }

    companion object {
        const val TASK_ID = "CerealStartup"

        private val startupTaskStatics = UUID.fromString("ee5b60bd-a148-41a7-b26e-e8b88a1e62f8")
        private const val STATICS_GET = 7
        private const val TASK_REQUEST_ENABLE = 6
        private const val TASK_DISABLE = 7
        private const val TASK_STATE = 8

        private const val DISABLED = 0
        private const val ENABLED = 2
        private const val ENABLED_BY_POLICY = 4

        private val appInstanceStatics = UUID.fromString("9d11e77f-9ea6-47af-a6ec-46784c5ba254")
        private const val GET_ACTIVATED_EVENT_ARGS = 7
        private const val ACTIVATION_KIND = 6
        private const val STARTUP_TASK_ACTIVATION = 1020

        /** The other states are the user's own "off" in Task Manager or Settings, and an administrator's. */
        internal fun statusOf(state: Int): StartAtSignIn =
            when (state) {
                DISABLED -> StartAtSignIn.Disabled
                ENABLED, ENABLED_BY_POLICY -> StartAtSignIn.Enabled
                else -> StartAtSignIn.DisabledBySystem
            }

        /** Whether the startup task opened this process, rather than the user. */
        fun startedCereal(): Boolean =
            WinRt.use {
                WinRt.statics("Windows.ApplicationModel.AppInstance", appInstanceStatics).use { statics ->
                    statics.callForObject(GET_ACTIVATED_EVENT_ARGS)?.use { it.callForInt(ACTIVATION_KIND) } == STARTUP_TASK_ACTIVATION
                }
            }
    }
}
