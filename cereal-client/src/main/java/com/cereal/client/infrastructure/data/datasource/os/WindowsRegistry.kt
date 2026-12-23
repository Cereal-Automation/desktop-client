package com.cereal.client.infrastructure.data.datasource.os

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import java.io.IOException

/** The values under `HKEY_CURRENT_USER` that start at sign-in needs. */
interface WindowsRegistry {
    fun readString(
        key: String,
        name: String,
    ): String?

    fun readBinary(
        key: String,
        name: String,
    ): ByteArray?

    fun writeString(
        key: String,
        name: String,
        value: String,
    )

    fun delete(
        key: String,
        name: String,
    )
}

/** [WindowsRegistry] through `advapi32`; a native edge only a real Windows computer can exercise. */
internal class NativeWindowsRegistry : WindowsRegistry {
    // Mirrors the native symbol names, which JNA resolves the functions by.
    @Suppress("FunctionNaming", "ktlint:standard:function-naming", "LongParameterList")
    private interface Advapi32 : Library {
        fun RegGetValueW(
            root: Pointer,
            key: WString,
            name: WString,
            flags: Int,
            type: IntByReference?,
            data: Pointer?,
            size: IntByReference,
        ): Int

        fun RegSetKeyValueW(
            root: Pointer,
            key: WString,
            name: WString,
            type: Int,
            data: Pointer,
            size: Int,
        ): Int

        fun RegDeleteKeyValueW(
            root: Pointer,
            key: WString,
            name: WString,
        ): Int
    }

    private val advapi32 by lazy { Native.load("advapi32", Advapi32::class.java) }

    override fun readString(
        key: String,
        name: String,
    ): String? = read(key, name, RRF_RT_REG_SZ)?.getWideString(0)

    override fun readBinary(
        key: String,
        name: String,
    ): ByteArray? = read(key, name, RRF_RT_REG_BINARY)?.let { it.getByteArray(0, it.size().toInt()) }

    /** The value's bytes; null when it doesn't exist, is empty or has another type. */
    private fun read(
        key: String,
        name: String,
        type: Int,
    ): Memory? {
        val size = IntByReference()
        if (advapi32.RegGetValueW(HKEY_CURRENT_USER, WString(key), WString(name), type, null, null, size) != 0 || size.value <= 0) return null
        val data = Memory(size.value.toLong())
        return data.takeIf { advapi32.RegGetValueW(HKEY_CURRENT_USER, WString(key), WString(name), type, null, data, size) == 0 }
    }

    override fun writeString(
        key: String,
        name: String,
        value: String,
    ) {
        val size = (value.length + 1) * Native.WCHAR_SIZE
        val data = Memory(size.toLong()).apply { setWideString(0, value) }
        val error = advapi32.RegSetKeyValueW(HKEY_CURRENT_USER, WString(key), WString(name), REG_SZ, data, size)
        if (error != 0) throw IOException("Could not write $key\\$name to the registry: error $error")
    }

    override fun delete(
        key: String,
        name: String,
    ) {
        val error = advapi32.RegDeleteKeyValueW(HKEY_CURRENT_USER, WString(key), WString(name))
        if (error != 0 && error != ERROR_FILE_NOT_FOUND) throw IOException("Could not delete $key\\$name from the registry: error $error")
    }

    private companion object {
        private const val REG_SZ = 1
        private const val RRF_RT_REG_SZ = 0x2
        private const val RRF_RT_REG_BINARY = 0x8
        private const val ERROR_FILE_NOT_FOUND = 2

        /** `(HKEY)(ULONG_PTR)((LONG)0x80000001)`: sign-extended on 64-bit Windows. */
        private val HKEY_CURRENT_USER = Pointer(0x80000001.toInt().toLong())
    }
}
