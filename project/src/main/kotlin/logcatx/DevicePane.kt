package logcatx

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.*
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import logcatx.ScreenInput.Action
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

@Composable
fun Workspace.DevicePane() {
    Column(Modifier.fillMaxWidth().fillMaxHeight().background(Color(0xff1f2127))) {
        Bar(40) {
            Label(if (screenVisible) "Device screen" else "Device info", bold = true)
            Space()
            Tool(if (screenVisible) Icons.Outlined.Info else Icons.Outlined.PhoneAndroid,
                if (screenVisible) "Show device info" else "Show device screen") {
                screenVisible = !screenVisible
            }
            Tool(
                if (paneWidth > 320.dp) Icons.Outlined.FullscreenExit
                else Icons.Outlined.Fullscreen,
                "Resize",
            ) {
                paneWidth = if (paneWidth > 320.dp) 320.dp else 410.dp
            }
            Tool(Icons.Outlined.Close, "Collapse") { mirror = false }
        }
        val adb = client
        val target = active
        if (closing.visible && screenVisible && adb != null && target?.online == true) {
            key(adb, generation) { DeviceScreen(adb, target.serial) }
            return@Column
        }
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Label(title, accent, 16, true)
            Text(connection, color = if (active?.online == true) green else amber, fontSize = 13.sp)
            active?.let { Label("Serial   ${it.serial}", muted) }
            Divider(color = line)
            Label("Logcat", bold = true)
            Label(streamMessage.ifEmpty { "Waiting for device" }, muted)
            Label("Received   $lastId")
            Label("Buffered   ${logs.size} / 5000", muted)
            Label("Processes   ${processes.size}", muted)
        }
    }
}

internal fun VideoFrame.toBitmap(): Bitmap = Bitmap().apply {
    check(installPixels(ImageInfo.makeN32Premul(size.width, size.height), pixels, stride))
    setImmutable()
}

private class Frame(val bitmap: Bitmap) {
    val size = ScreenSize(bitmap.width, bitmap.height)
    val image = bitmap.asComposeImageBitmap()

    fun png(): ByteArray = Image.makeFromBitmap(bitmap).use { image ->
        image.encodeToData()?.use { it.bytes } ?: throw IOException("PNG encoding failed")
    }
}

@Composable
private fun Workspace.DeviceScreen(adb: AdbClient, serial: String) {
    var frame by remember { mutableStateOf<Frame?>(null) }
    var failed by remember { mutableStateOf(false) }
    var decoderUnavailable by remember { mutableStateOf(false) }
    var inputDenied by remember { mutableStateOf(false) }
    var inputs by remember { mutableStateOf<Channel<ScreenInput>?>(null) }
    val scope = rememberCoroutineScope()
    val epoch = generation
    fun send(input: ScreenInput) {
        if (generation == epoch && mirror && screenVisible) inputs?.trySend(input)
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            // Preserve gesture order, including UP and CANCEL. Only decoded pictures
            // may be skipped when Compose cannot keep up with the device.
            val commands = Channel<ScreenInput>(Channel.UNLIMITED)
            val frames = Channel<VideoFrame>(Channel.CONFLATED)
            try {
                coroutineScope {
                    launch {
                        adb.streamScreen(serial, commands, onInputDenied = { inputDenied = true }) {
                            frames.trySend(it)
                        }
                    }
                    for (next in frames) {
                        frame = Frame(next.toBitmap())
                        inputs = commands
                        failed = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: LinkageError) {
                decoderUnavailable = true
                failed = true
                return@LaunchedEffect
            } catch (_: Exception) {
                failed = true
            } finally {
                commands.cancel()
                frames.cancel()
                inputs = null
                frame = null
            }
            delay(2000)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val current = frame
        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Dot(if (failed) amber else green)
            Label(title, mod = Modifier.weight(1f))
            if (current != null) Label("${current.size.width} × ${current.size.height}", muted, 11)
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(bg, round), contentAlignment = Alignment.Center) {
            if (current == null) {
                Text(when {
                    decoderUnavailable -> "H.264 decoder unavailable"
                    failed -> "Screen unavailable. Retrying…"
                    else -> "Connecting to screen…"
                },
                    color = if (failed) amber else muted, fontSize = 13.sp)
            } else {
                ScreenImage(current.image, ::send)
            }
        }
        if (inputDenied) Text("Input denied. Check USB debugging (Security Settings) on the device.",
            color = amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            Tool(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Back") { send(ScreenInput.Key.BACK) }
            Tool(Icons.Outlined.RadioButtonUnchecked, "Home") { send(ScreenInput.Key.HOME) }
            Tool(Icons.Outlined.CropSquare, "Recent apps") { send(ScreenInput.Key.RECENTS) }
            if (current != null) {
                Rule()
                Tool(Icons.Outlined.PhotoCamera, "Save screenshot") {
                    scope.launch {
                        val file = chooseLocal("Save screenshot", "Screen-${System.currentTimeMillis()}.png", ".png")
                            ?: return@launch
                        try {
                            withContext(Dispatchers.IO) { file.writeBytes(current.png()) }
                            notice = "Screenshot saved to ${file.name}"
                        } catch (_: IOException) {
                            notice = "Could not save screenshot"
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ScreenImage(bitmap: ImageBitmap, send: (ScreenInput) -> Unit) {
    val screen = ScreenSize(bitmap.width, bitmap.height)
    val latestSend by rememberUpdatedState(send)
    // Keep the input area exactly on the image. New frames must not cancel an ongoing drag.
    Image(bitmap, "Device screen. Click to tap, hold to long press or drag to swipe.",
        Modifier.aspectRatio(screen.width.toFloat() / screen.height)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(screen) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (currentEvent.button != PointerButton.Primary) return@awaitEachGesture
                    val bounds = size
                    val start = screen.map(down.position.x, down.position.y, bounds.width, bounds.height)
                        ?: return@awaitEachGesture
                    down.consume()
                    var point = start
                    var released = false
                    latestSend(ScreenInput.Touch(Action.DOWN, start, screen))
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed || size != bounds) break
                            change.consume()
                            val next = screen.map(change.position.x, change.position.y, bounds.width, bounds.height)
                                ?: break
                            if (!change.pressed) {
                                latestSend(ScreenInput.Touch(Action.UP, next, screen))
                                released = true
                                break
                            }
                            if (next != point) {
                                point = next
                                latestSend(ScreenInput.Touch(Action.MOVE, point, screen))
                            }
                        }
                    } finally {
                        if (!released) latestSend(ScreenInput.Touch(Action.CANCEL, point, screen))
                    }
                }
            }, contentScale = ContentScale.FillBounds)
}
