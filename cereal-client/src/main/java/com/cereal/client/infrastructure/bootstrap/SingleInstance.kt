package com.cereal.client.infrastructure.bootstrap

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import kotlin.concurrent.thread

/**
 * Keeps Cereal to one process per data directory: a second one would run every resumed task twice. The first holds a
 * file lock, which the operating system releases however the process ends, and listens on a local port; a second launch
 * asks it to show its window and exits.
 */
class SingleInstance(
    private val directory: File,
    private val timeoutMillis: Long = TIMEOUT_MILLIS,
) {
    private val logger = LoggerFactory.getLogger(SingleInstance::class.java)
    private val portFile = File(directory, "instance.port")

    // Never closed: closing the file would release the lock.
    private var lock: FileLock? = null
    private var server: ServerSocket? = null

    private val _showRequests = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Emits when another launch asks for this instance's window. */
    val showRequests: Flow<Unit> = _showRequests

    /**
     * Whether this process may run. When another one already does, asks it to show its window ([show] false leaves it
     * alone) and returns false. One that is closing doesn't answer, so this waits for it to end; [waitForPrevious]
     * skips asking, for a self-update that starts the new version before the old one begins to close.
     */
    fun acquire(
        show: Boolean,
        waitForPrevious: Boolean,
    ): Boolean {
        val deadline = System.nanoTime() + timeoutMillis * NANOS_PER_MILLI
        while (true) {
            try {
                if (tryLock()) {
                    listen()
                    return true
                }
            } catch (e: IOException) {
                // Better two instances than none, such as on a file system without locks.
                logger.warn("Could not check for a running instance", e)
                return true
            }
            if (!waitForPrevious && ask(if (show) SHOW else PING)) return false
            if (System.nanoTime() > deadline) {
                logger.warn("Another instance is running but doesn't answer")
                return false
            }
            Thread.sleep(RETRY_MILLIS)
        }
    }

    /** Called when this instance starts closing: a launch from now on waits for it to end instead of showing it. */
    fun stopAnswering() {
        server?.close()
    }

    private fun tryLock(): Boolean {
        directory.mkdirs()
        val file = RandomAccessFile(File(directory, "instance.lock"), "rw")
        lock =
            try {
                file.channel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            }
        if (lock == null) file.close()
        return lock != null
    }

    private fun listen() {
        val socket = ServerSocket(0, BACKLOG, InetAddress.getLoopbackAddress())
        server = socket
        portFile.writeText(socket.localPort.toString())
        thread(isDaemon = true, name = "single-instance") {
            while (!socket.isClosed) {
                try {
                    socket.accept().use(::answer)
                } catch (e: IOException) {
                    if (!socket.isClosed) logger.debug("Could not answer another launch", e)
                }
            }
        }
    }

    private fun answer(client: Socket) {
        client.soTimeout = SOCKET_TIMEOUT_MILLIS
        val message = client.getInputStream().bufferedReader().readLine()
        if (message != SHOW && message != PING) return
        client.getOutputStream().write("$OK\n".toByteArray())
        if (message == SHOW) _showRequests.tryEmit(Unit)
    }

    /** Whether the running instance answered [message]. */
    private fun ask(message: String): Boolean =
        try {
            val port = portFile.readText().trim().toIntOrNull() ?: 0
            Socket().use { socket ->
                socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), SOCKET_TIMEOUT_MILLIS)
                socket.soTimeout = SOCKET_TIMEOUT_MILLIS
                socket.getOutputStream().write("$message\n".toByteArray())
                socket.getInputStream().bufferedReader().readLine() == OK
            }
        } catch (e: IOException) {
            logger.debug("The running instance didn't answer", e)
            false
        }

    companion object {
        private const val SHOW = "show"
        private const val PING = "ping"
        private const val OK = "ok"
        private const val BACKLOG = 8
        private const val SOCKET_TIMEOUT_MILLIS = 2_000
        private const val RETRY_MILLIS = 200L
        private const val NANOS_PER_MILLI = 1_000_000L

        /** Longer than a closing instance needs to stop its tasks. */
        private const val TIMEOUT_MILLIS = 30_000L
    }
}
