package logcatx

import java.io.*
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.random.Random
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ReceiveChannel

private const val version = "5.1"

private fun Socket.connectLocal(port: Int) {
    tcpNoDelay = true
    connect(InetSocketAddress("127.0.0.1", port), 1000)
}

// ADB accepts the TCP connection even while the device socket is not ready.
// Only the first (video) socket receives the handshake byte.
private suspend fun openVideo(port: Int, server: Process): Socket {
    repeat(80) {
        currentCoroutineContext().ensureActive()
        if (!server.isAlive) throw IOException("Screen server exited")
        val socket = Socket()
        try {
            socket.connectLocal(port)
            socket.soTimeout = 8000
            if (socket.getInputStream().read() == 0) return socket
        } catch (_: IOException) {
            // Retry until the server has bound its localabstract socket.
        }
        socket.close()
        delay(75)
    }
    throw IOException("Screen server did not respond")
}

internal suspend fun AdbClient.streamScreen(
    serial: String,
    inputs: ReceiveChannel<ScreenInput>,
    onInputDenied: () -> Unit = {},
    publish: (VideoFrame) -> Unit,
) = withContext(Dispatchers.IO) {
    // Give each session its own device socket, JAR and ephemeral ADB forward.
    // Reconnecting must never remove a newer session's resources.
    val id = Random.nextInt(Int.MAX_VALUE).toString(16).padStart(8, '0')
    val remote = "/data/local/tmp/logcatx-screen-$id.jar"
    val jar = File.createTempFile("logcatx-screen-", ".jar")
    var port: Int? = null
    suspend fun adb(vararg args: String) = output("-s", serial, *args)
    try {
        checkNotNull(AdbClient::class.java.getResourceAsStream("/scrcpy/scrcpy-server-v$version"))
            .use { source -> jar.outputStream().use { source.copyTo(it) } }
        adb("push", jar.absolutePath, remote)
        adb("shell", "chmod", "444", remote)
        val local = withContext(NonCancellable) {
            adb("forward", "tcp:0", "localabstract:scrcpy_$id").single().trim().toInt().also { port = it }
        }
        val command = "CLASSPATH=$remote app_process / com.genymobile.scrcpy.Server $version " +
            "scid=$id tunnel_forward=true audio=false video_codec=h264 max_size=1280 " +
            "max_fps=60 video_bit_rate=6000000 send_device_meta=false clipboard_autosync=false " +
            "power_on=false log_level=warn"
        withProcess("-s", serial, "shell", command) { server ->
            coroutineScope {
                for (pipe in listOf(server.inputStream, server.errorStream)) launch {
                    try {
                        pipe.bufferedReader().useLines { lines ->
                            for (line in lines) if ("INJECT_EVENTS permission" in line) onInputDenied()
                        }
                    } catch (e: IOException) {
                        ensureActive()
                        if (server.isAlive) throw e
                    }
                }
                try {
                    openVideo(local, server).use { video ->
                        Socket().use { control ->
                            control.connectLocal(local)
                            play(video, control, inputs, publish)
                        }
                    }
                } finally {
                    server.destroyForcibly()
                }
            }
        }
    } finally {
        jar.delete()
        withContext(NonCancellable) {
            try { port?.let { adb("forward", "--remove", "tcp:$it") } } catch (_: IOException) {}
            try { adb("shell", "rm", "-f", remote) } catch (_: IOException) {}
        }
    }
}

private suspend fun play(
    video: Socket, control: Socket, inputs: ReceiveChannel<ScreenInput>, publish: (VideoFrame) -> Unit,
) = coroutineScope {
    // Closing the sockets interrupts blocking reads and writes on cancellation.
    suspend fun socketIO(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw e
        }
    }
    val writer = launch {
        socketIO {
            val output = DataOutputStream(control.getOutputStream().buffered())
            for (input in inputs) {
                output.writeInput(input)
                output.flush()
            }
        }
    }
    val reader = async {
        socketIO {
            VideoDecoder().use { decoder ->
                val stream = DataInputStream(video.getInputStream().buffered())
                var waitingForFirstFrame = true
                stream.readVideo { packet ->
                    decoder.decode(packet) {
                        // After startup a static screen can legitimately stop sending frames.
                        if (waitingForFirstFrame) {
                            video.soTimeout = 0
                            waitingForFirstFrame = false
                        }
                        publish(it)
                    }
                }
            }
        }
    }
    try {
        reader.await()
    } finally {
        writer.cancel()
        control.close()
        video.close()
    }
}
