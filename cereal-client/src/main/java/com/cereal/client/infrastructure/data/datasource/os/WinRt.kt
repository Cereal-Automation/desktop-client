package com.cereal.client.infrastructure.data.datasource.os

import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Just enough of the Windows Runtime, through its COM interface tables, to call the few classes the Store build needs. */
internal object WinRt {
    // Mirrors the native symbol names, which JNA resolves the functions by.
    @Suppress("FunctionNaming", "ktlint:standard:function-naming")
    private interface Combase : Library {
        fun RoInitialize(type: Int): Int

        fun RoUninitialize()

        fun WindowsCreateString(
            source: WString,
            length: Int,
            string: PointerByReference,
        ): Int

        fun WindowsDeleteString(string: Pointer): Int

        fun RoGetActivationFactory(
            className: Pointer,
            interfaceId: Pointer,
            factory: PointerByReference,
        ): Int
    }

    private const val MULTI_THREADED = 1
    private const val RPC_E_CHANGED_MODE = 0x80010106.toInt()

    private const val QUERY_INTERFACE = 0
    private const val RELEASE = 2

    private val asyncInfoId = UUID.fromString("00000036-0000-0000-C000-000000000046")
    private const val ASYNC_INFO_STATUS = 7
    private const val ASYNC_OPERATION_GET_RESULTS = 8
    private const val ASYNC_STARTED = 0
    private const val ASYNC_COMPLETED = 1
    private const val ASYNC_TIMEOUT_MILLIS = 10_000L
    private const val ASYNC_POLL_MILLIS = 10L

    private const val GUID_SIZE = 16L

    private val combase by lazy { Native.load("combase", Combase::class.java) }

    /** Runs [block] with the Windows Runtime ready on this thread. */
    fun <T> use(block: () -> T): T {
        val result = combase.RoInitialize(MULTI_THREADED)
        // A thread already set up the other way works as well, but isn't ours to undo.
        if (result != RPC_E_CHANGED_MODE) check(result)
        try {
            return block()
        } finally {
            if (result != RPC_E_CHANGED_MODE) combase.RoUninitialize()
        }
    }

    /** The static methods of [className] in the interface [interfaceId]. */
    fun statics(
        className: String,
        interfaceId: UUID,
    ): WinRtObject =
        withString(className) { name ->
            val factory = PointerByReference()
            check(combase.RoGetActivationFactory(name, guid(interfaceId), factory))
            WinRtObject(factory.value)
        }

    /** Runs [block] with [text] as an `HSTRING`. */
    fun <T> withString(
        text: String,
        block: (Pointer) -> T,
    ): T {
        val string = PointerByReference()
        check(combase.WindowsCreateString(WString(text), text.length, string))
        try {
            return block(string.value)
        } finally {
            combase.WindowsDeleteString(string.value)
        }
    }

    private fun check(result: Int) {
        if (result < 0) throw IOException("Windows Runtime call failed: 0x%08X".format(result))
    }

    /** The in-memory layout of a GUID: its first three parts little-endian, the rest as written. */
    internal fun guidBytes(id: UUID): ByteArray =
        ByteBuffer
            .allocate(GUID_SIZE.toInt())
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt((id.mostSignificantBits ushr Int.SIZE_BITS).toInt())
            .putShort((id.mostSignificantBits ushr Short.SIZE_BITS).toShort())
            .putShort(id.mostSignificantBits.toShort())
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(id.leastSignificantBits)
            .array()

    private fun guid(id: UUID): Memory = Memory(GUID_SIZE).apply { write(0, guidBytes(id), 0, GUID_SIZE.toInt()) }

    /** A reference to a Windows Runtime object; methods are called by their position in its interface's table. */
    class WinRtObject(
        private val pointer: Pointer,
    ) : AutoCloseable {
        fun call(
            method: Int,
            vararg arguments: Any,
        ) = check(invoke(method, *arguments))

        /** Calls a method that returns an object, or null. */
        fun callForObject(
            method: Int,
            vararg arguments: Any,
        ): WinRtObject? {
            val result = PointerByReference()
            call(method, *arguments, result)
            return result.value?.let(::WinRtObject)
        }

        fun callForInt(
            method: Int,
            vararg arguments: Any,
        ): Int {
            val result = IntByReference()
            call(method, *arguments, result)
            return result.value
        }

        /** Waits until this asynchronous operation completes and returns itself, ready for [result] or [resultInt]. */
        fun await(): WinRtObject {
            val info = callForObject(QUERY_INTERFACE, guid(asyncInfoId)) ?: throw IOException("Not an asynchronous operation")
            info.use {
                val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ASYNC_TIMEOUT_MILLIS)
                while (it.callForInt(ASYNC_INFO_STATUS) == ASYNC_STARTED && System.nanoTime() < deadline) Thread.sleep(ASYNC_POLL_MILLIS)
                val status = it.callForInt(ASYNC_INFO_STATUS)
                if (status != ASYNC_COMPLETED) throw IOException("Windows Runtime operation ended with status $status")
            }
            return this
        }

        fun result(): WinRtObject? = callForObject(ASYNC_OPERATION_GET_RESULTS)

        fun resultInt(): Int = callForInt(ASYNC_OPERATION_GET_RESULTS)

        override fun close() {
            invoke(RELEASE)
        }

        private fun invoke(
            method: Int,
            vararg arguments: Any,
        ): Int =
            Function
                .getFunction(pointer.getPointer(0).getPointer(method.toLong() * Native.POINTER_SIZE))
                .invokeInt(arrayOf(pointer, *arguments))
    }
}
