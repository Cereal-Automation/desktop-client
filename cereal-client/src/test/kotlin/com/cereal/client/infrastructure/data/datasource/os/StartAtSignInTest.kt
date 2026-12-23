package com.cereal.client.infrastructure.data.datasource.os

import com.cereal.client.domain.model.app.StartAtSignIn
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.UUID

class StartAtSignInTest {
    @Test
    fun `linux writes an autostart entry for the AppImage and removes it again`(
        @TempDir config: File,
    ) = runTest {
        val directory = File(config, "autostart")
        val provider = LinuxStartAtSignIn("Cereal Acc", { "/home/me/Cereal.AppImage" }, directory)
        assertEquals(StartAtSignIn.Disabled, provider.status())

        assertEquals(StartAtSignIn.Enabled, provider.setEnabled(true))

        val entry = File(directory, "cereal-acc.desktop")
        assertTrue("Exec=\"/home/me/Cereal.AppImage\" --minimized" in entry.readLines())
        assertEquals("[Desktop Entry]", entry.readLines().first())
        assertEquals(StartAtSignIn.Disabled, provider.setEnabled(false))
        assertFalse(entry.exists())
    }

    @Test
    fun `linux reports an entry the desktop turned off, and ignores one for a moved AppImage`(
        @TempDir directory: File,
    ) = runTest {
        var path = "/a/Cereal.AppImage"
        val provider = LinuxStartAtSignIn("Cereal", { path }, directory)
        provider.setEnabled(true)
        val entry = File(directory, "cereal.desktop")

        entry.writeText(entry.readText().replace("enabled=true", "enabled=false"))
        assertEquals(StartAtSignIn.DisabledBySystem, provider.status())

        path = "/b/Cereal.AppImage"
        assertEquals(StartAtSignIn.Disabled, provider.status())
        assertEquals(StartAtSignIn.Enabled, provider.setEnabled(true))
    }

    @Test
    fun `linux escapes characters the desktop entry format reserves`() {
        assertEquals("\"/a b/100%%/\\\\\$x\" --minimized", LinuxStartAtSignIn.execLine("/a b/100%/\$x"))
    }

    @Test
    fun `windows writes the Run value and respects Task Manager's switch`() =
        runTest {
            val registry = FakeRegistry()
            val provider = WindowsStartAtSignIn("Cereal", { "C:\\Apps\\Cereal\\Cereal.exe" }, registry)
            assertEquals(StartAtSignIn.Disabled, provider.status())

            assertEquals(StartAtSignIn.Enabled, provider.setEnabled(true))
            assertEquals("\"C:\\Apps\\Cereal\\Cereal.exe\" --minimized", registry.strings[WindowsStartAtSignIn.RUN_KEY to "Cereal"])

            registry.binaries[WindowsStartAtSignIn.APPROVED_KEY to "Cereal"] = byteArrayOf(3, 0, 0, 0)
            assertEquals(StartAtSignIn.DisabledBySystem, provider.status())
            registry.binaries[WindowsStartAtSignIn.APPROVED_KEY to "Cereal"] = byteArrayOf(2, 0, 0, 0)
            assertEquals(StartAtSignIn.Enabled, provider.status())

            assertEquals(StartAtSignIn.Disabled, provider.setEnabled(false))
        }

    @Test
    fun `macOS maps the login item's status`() =
        runTest {
            val item = FakeLoginItem(0)
            val provider = MacStartAtSignIn({ "/Applications/Cereal.app" }, item)
            assertEquals(StartAtSignIn.Disabled, provider.status())
            assertEquals(StartAtSignIn.Enabled, provider.setEnabled(true))
            item.status = 2
            assertEquals(StartAtSignIn.DisabledBySystem, provider.status())
            item.status = 3
            assertEquals(StartAtSignIn.Disabled, provider.status())
            item.status = null
            assertEquals(StartAtSignIn.Unavailable, provider.status())
        }

    @Test
    fun `it is unavailable when Cereal isn't installed`(
        @TempDir directory: File,
    ) = runTest {
        assertEquals(StartAtSignIn.Unavailable, LinuxStartAtSignIn("Cereal", { null }, directory).setEnabled(true))
        assertEquals(StartAtSignIn.Unavailable, WindowsStartAtSignIn("Cereal", { null }, FakeRegistry()).setEnabled(true))
        assertEquals(StartAtSignIn.Unavailable, MacStartAtSignIn({ null }, FakeLoginItem(0)).setEnabled(true))
    }

    @Test
    fun `the store build maps the startup task's state`() {
        val states = (0..4).map(StoreStartAtSignIn::statusOf)
        assertEquals(
            listOf(StartAtSignIn.Disabled, StartAtSignIn.DisabledBySystem, StartAtSignIn.Enabled, StartAtSignIn.DisabledBySystem, StartAtSignIn.Enabled),
            states,
        )
    }

    @Test
    fun `the store package declares the startup task`() {
        val action = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, ".github/actions/create-msix/action.yml") }.first { it.isFile }
        assertTrue("TaskId=\"${StoreStartAtSignIn.TASK_ID}\"" in action.readText())
    }

    @Test
    fun `a GUID is laid out as Windows expects`() {
        val bytes = WinRt.guidBytes(UUID.fromString("00112233-4455-6677-8899-aabbccddeeff"))
        assertEquals("33221100554477668899aabbccddeeff", bytes.joinToString("") { "%02x".format(it) })
    }

    private class FakeRegistry : WindowsRegistry {
        val strings = mutableMapOf<Pair<String, String>, String>()
        val binaries = mutableMapOf<Pair<String, String>, ByteArray>()

        override fun readString(
            key: String,
            name: String,
        ) = strings[key to name]

        override fun readBinary(
            key: String,
            name: String,
        ) = binaries[key to name]

        override fun writeString(
            key: String,
            name: String,
            value: String,
        ) {
            strings[key to name] = value
        }

        override fun delete(
            key: String,
            name: String,
        ) {
            strings -= key to name
        }
    }

    private class FakeLoginItem(
        var status: Long?,
    ) : MacLoginItem {
        override fun status() = status

        override fun setRegistered(registered: Boolean) {
            status = if (registered) 1 else 0
        }
    }
}
