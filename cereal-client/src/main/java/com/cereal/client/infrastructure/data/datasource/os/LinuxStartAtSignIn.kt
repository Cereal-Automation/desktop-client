package com.cereal.client.infrastructure.data.datasource.os

import com.cereal.client.domain.model.app.StartAtSignIn
import com.cereal.client.domain.provider.StartAtSignInProvider
import com.cereal.client.infrastructure.bootstrap.LaunchArguments
import java.io.File
import java.nio.file.Files

/**
 * An XDG autostart entry (`~/.config/autostart/<name>.desktop`) that opens the running AppImage. The desktop
 * environment's startup settings turn an entry off by editing the same file.
 *
 * An entry for another path (the AppImage was moved or replaced by one with another name) counts as off: it wouldn't
 * start this copy, and turning the setting on rewrites it.
 */
class LinuxStartAtSignIn(
    private val appName: String,
    private val appImagePath: () -> String?,
    private val autostartDirectory: File = defaultAutostartDirectory(),
) : StartAtSignInProvider {
    private val entry get() = File(autostartDirectory, "${appName.lowercase().replace(Regex("[^a-z0-9]+"), "-")}.desktop")

    override suspend fun status(): StartAtSignIn {
        val appImage = appImagePath() ?: return StartAtSignIn.Unavailable
        val lines = if (entry.isFile) entry.readLines().map { it.trim() } else return StartAtSignIn.Disabled
        return when {
            "Exec=${execLine(appImage)}" !in lines -> {
                StartAtSignIn.Disabled
            }

            lines.any { it.equals("Hidden=true", ignoreCase = true) || it.equals("X-GNOME-Autostart-enabled=false", ignoreCase = true) } -> {
                StartAtSignIn.DisabledBySystem
            }

            else -> {
                StartAtSignIn.Enabled
            }
        }
    }

    override suspend fun setEnabled(enabled: Boolean): StartAtSignIn {
        val appImage = appImagePath() ?: return StartAtSignIn.Unavailable
        if (enabled) {
            autostartDirectory.mkdirs()
            entry.writeText(
                """
                [Desktop Entry]
                Type=Application
                Name=$appName
                Exec=${execLine(appImage)}
                Terminal=false
                X-GNOME-Autostart-enabled=true

                """.trimIndent(),
            )
        } else {
            Files.deleteIfExists(entry.toPath())
        }
        return status()
    }

    companion object {
        private fun defaultAutostartDirectory(): File {
            val config = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(System.getProperty("user.home"), ".config")
            return File(config, "autostart")
        }

        /**
         * [appImage] as a quoted `Exec` argument: `"`, `` ` ``, `$` and `\` take a backslash, every backslash is
         * doubled because the value is a string too, and `%` would start a field code.
         */
        internal fun execLine(appImage: String): String {
            val quoted = appImage.replace(Regex("""["`$\\]""")) { "\\${it.value}" }
            return "\"${quoted.replace("\\", "\\\\").replace("%", "%%")}\" ${LaunchArguments.MINIMIZED}"
        }
    }
}
