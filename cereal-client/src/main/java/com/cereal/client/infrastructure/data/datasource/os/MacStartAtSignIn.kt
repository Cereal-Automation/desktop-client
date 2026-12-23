package com.cereal.client.infrastructure.data.datasource.os

import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import org.slf4j.LoggerFactory

/** The app's own login item (`SMAppService.mainApp`, macOS 13+), which System Settings > General > Login Items lists. */
class MacStartAtSignIn(
    private val bundlePath: () -> String?,
    private val loginItem: MacLoginItem,
) : StartAtSignInProvider {
    override suspend fun status(): StartAtSignIn =
        when (if (bundlePath() == null) null else loginItem.status()) {
            null -> StartAtSignIn.Unavailable

            ENABLED -> StartAtSignIn.Enabled

            REQUIRES_APPROVAL -> StartAtSignIn.DisabledBySystem

            // Not registered, or not found, which is what macOS reports before the first registration.
            else -> StartAtSignIn.Disabled
        }

    override suspend fun setEnabled(enabled: Boolean): StartAtSignIn {
        if (status() != StartAtSignIn.Unavailable) loginItem.setRegistered(enabled)
        return status()
    }

    companion object {
        const val ENABLED = 1L
        const val REQUIRES_APPROVAL = 2L
    }
}

/** `SMAppService.mainApp`. */
interface MacLoginItem {
    /** The raw `SMAppServiceStatus`; null when this macOS has no `SMAppService`. */
    fun status(): Long?

    fun setRegistered(registered: Boolean)
}

/** [MacLoginItem] through the Objective-C runtime; a native edge only a real Mac can exercise. */
internal class NativeMacLoginItem : MacLoginItem {
    private val logger = LoggerFactory.getLogger(NativeMacLoginItem::class.java)

    // Mirrors the native symbol names, which JNA resolves the functions by. Not varargs: arm64 passes those differently.
    @Suppress("FunctionNaming", "ktlint:standard:function-naming")
    private interface ObjectiveC : Library {
        fun objc_getClass(name: String): Pointer?

        fun sel_registerName(name: String): Pointer

        fun objc_msgSend(
            receiver: Pointer,
            selector: Pointer,
        ): Long

        fun objc_msgSend(
            receiver: Pointer,
            selector: Pointer,
            error: PointerByReference,
        ): Byte
    }

    private val runtime by lazy {
        // Only loading the framework makes its classes known to the runtime.
        NativeLibrary.getInstance("/System/Library/Frameworks/ServiceManagement.framework/ServiceManagement")
        Native.load("/usr/lib/libobjc.A.dylib", ObjectiveC::class.java)
    }

    override fun status(): Long? =
        try {
            service()?.let { runtime.objc_msgSend(it, runtime.sel_registerName("status")) }
        } catch (e: LinkageError) {
            logger.error("Could not load ServiceManagement", e)
            null
        }

    override fun setRegistered(registered: Boolean) {
        val selector = if (registered) "registerAndReturnError:" else "unregisterAndReturnError:"
        val succeeded = runtime.objc_msgSend(service() ?: return, runtime.sel_registerName(selector), PointerByReference())
        // The status read afterwards tells the user what happened.
        if (succeeded == 0.toByte()) logger.warn("SMAppService refused $selector")
    }

    private fun service(): Pointer? = runtime.objc_getClass("SMAppService")?.let { Pointer(runtime.objc_msgSend(it, runtime.sel_registerName("mainAppService"))) }
}
