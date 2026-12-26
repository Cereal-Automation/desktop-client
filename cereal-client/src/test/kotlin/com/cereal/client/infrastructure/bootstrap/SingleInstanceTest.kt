package com.cereal.client.infrastructure.bootstrap

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.Instant

class SingleInstanceTest {
    @TempDir
    lateinit var home: File

    @Test
    fun `a second launch asks the first to show its window and stops`() =
        runBlocking {
            val first = SingleInstance(home)
            assertTrue(first.acquire(show = true, waitForPrevious = false))
            val shown = async { first.showRequests.first() }
            yield()

            assertFalse(SingleInstance(home).acquire(show = true, waitForPrevious = false))

            withTimeout(5_000) { shown.await() }
        }

    @Test
    fun `a start at sign-in leaves the running window alone`() =
        runBlocking {
            val first = SingleInstance(home)
            first.acquire(show = true, waitForPrevious = false)
            val shown = async { withTimeoutOrNull(300) { first.showRequests.first() } }
            yield()

            assertFalse(SingleInstance(home).acquire(show = false, waitForPrevious = false))

            assertNull(shown.await())
        }

    @Test
    fun `a closing instance and a self-update are waited for instead of asked`() {
        val first = SingleInstance(home)
        first.acquire(show = true, waitForPrevious = false)

        // Still answers, but the updated version must not hand over to the one it replaces.
        val started = System.nanoTime()
        assertFalse(SingleInstance(home, timeoutMillis = 500).acquire(show = true, waitForPrevious = true))
        assertTrue(System.nanoTime() - started >= 500_000_000)

        first.stopAnswering()
        assertFalse(SingleInstance(home, timeoutMillis = 100).acquire(show = true, waitForPrevious = false))
    }

    @Test
    fun `another process holds the lock until it ends`() {
        // Within one JVM a second lock always fails, so the takeover needs a real process.
        val holder =
            ProcessBuilder(
                File(System.getProperty("java.home"), "bin/java").path,
                "-cp",
                System.getProperty("java.class.path"),
                "com.cereal.client.infrastructure.bootstrap.SingleInstanceHolder",
                home.path,
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        try {
            assertTrue(
                holder.inputStream
                    .bufferedReader()
                    .lineSequence()
                    .any { it == "held" },
            )
            assertFalse(SingleInstance(home).acquire(show = true, waitForPrevious = false))
            holder.destroy()
            assertTrue(SingleInstance(home).acquire(show = true, waitForPrevious = true))
        } finally {
            holder.destroyForcibly()
        }
    }

    @Test
    fun `macOS counts a start shortly after the desktop appeared as a login item`() {
        val signIn = Instant.parse("2026-12-23T08:00:00Z")
        assertTrue(SignInLaunch.isSoonAfter(signIn.plusSeconds(10), signIn))
        assertFalse(SignInLaunch.isSoonAfter(signIn.plusSeconds(600), signIn))
        assertTrue(SignInLaunch.detect(listOf(LaunchArguments.MINIMIZED)))
    }
}

/** A separate process that holds the lock until it is killed. */
object SingleInstanceHolder {
    @JvmStatic
    fun main(args: Array<String>) {
        check(SingleInstance(File(args.single())).acquire(show = true, waitForPrevious = false))
        println("held")
        Thread.sleep(60_000)
    }
}
