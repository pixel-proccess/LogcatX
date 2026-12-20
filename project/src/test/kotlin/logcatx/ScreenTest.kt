package logcatx

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.*
import java.io.*
import javax.swing.SwingUtilities
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import logcatx.ScreenInput.Action
import org.jetbrains.skia.Image

class ScreenTest {
    @Test fun boundariesAndWireFormat() {
        val screen = ScreenSize(1080, 2400)
        assertNull(screen.map(-1f, 0f, 270, 600))
        assertNull(screen.map(270f, 0f, 270, 600))
        assertNull(screen.map(0f, 600f, 270, 600))
        assertEquals(ScreenPoint(1079, 2399), screen.map(269.9f, 599.9f, 270, 600))
        val p = ScreenPoint(7, 19)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            writeInput(ScreenInput.Touch(Action.DOWN, p, screen))
            writeInput(ScreenInput.Key.HOME)
        }
        assertEquals(60, bytes.size())
        assertEquals("0200fffffffffffffffe000000070000001304380960ffff0000000000000000" +
            "00000000000300000000000000000001000000030000000000000000", bytes.toByteArray().toHexString())
    }

    @Test fun sessionConfigAndVideoPacket() {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            writeInt(0x68323634)
            writeInt(Int.MIN_VALUE)
            writeInt(600)
            writeInt(1280)
            writeLong(1L shl 62)
            writeInt(2)
            writeShort(0x1234)
            writeLong(1L shl 61)
            writeInt(1)
            writeByte(0x56)
        }
        val packets = mutableListOf<ByteArray>()
        assertFailsWith<EOFException> {
            DataInputStream(bytes.toByteArray().inputStream()).readVideo { packets.add(it) }
        }
        assertContentEquals(byteArrayOf(0x12, 0x34, 0x56), packets.single())
    }
    @Test fun gesturesFollowVisibleImage() = SwingUtilities.invokeAndWait {
        val bitmap = mutableStateOf(ImageBitmap(400, 800))
        val commands = mutableListOf<ScreenInput.Touch>()
        val scene = ImageComposeScene(width = 300, height = 400) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ScreenImage(bitmap.value) { commands.add(it as ScreenInput.Touch) }
            }
        }
        try {
            fun draw() = scene.render(System.nanoTime()).close()
            fun press(x: Float, y: Float, button: PointerButton = PointerButton.Primary) {
                scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
                scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), button = button)
            }
            fun release(x: Float, y: Float, button: PointerButton = PointerButton.Primary) {
                scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), button = button)
                draw()
            }
            draw()
            press(10f, 200f)
            release(10f, 200f)
            press(150f, 200f, PointerButton.Secondary)
            release(150f, 200f, PointerButton.Secondary)
            assertTrue(commands.isEmpty())
            press(100f, 200f)
            release(100f, 200f)
            assertEquals(listOf(Action.DOWN, Action.UP), commands.map { it.action })
            assertEquals(ScreenPoint(100, 400), commands.last().point)
            press(150f, 350f)
            bitmap.value = ImageBitmap(400, 800)
            draw()
            scene.sendPointerEvent(PointerEventType.Move, Offset(150f, 100f),
                buttons = PointerButtons(isPrimaryPressed = true))
            assertEquals(Action.MOVE, commands.last().action)
            release(150f, 50f)
            assertEquals(ScreenPoint(200, 100), commands.last().point)
            press(150f, 200f)
            bitmap.value = ImageBitmap(800, 400)
            draw()
            release(150f, 200f)
            assertEquals(Action.CANCEL, commands.last().action)
            press(150f, 200f)
            release(150f, 200f)
            assertEquals(ScreenPoint(400, 200), commands.last().point)
        } finally { scene.close() }
    }

    @Test fun optionalLiveVideo() {
        val serial = System.getenv("LOGCATX_TEST_SERIAL").orEmpty()
        org.junit.Assume.assumeTrue(serial.isNotBlank())
        runBlocking {
            val adb = AdbClient(checkNotNull(findAdb()))
            val first = CompletableDeferred<ScreenSize>()
            var count = 0
            val job = launch {
                adb.streamScreen(serial, Channel()) { frame ->
                    frame.toBitmap().use { bitmap ->
                        if (count == 0) Image.makeFromBitmap(bitmap).use { image ->
                            checkNotNull(image.encodeToData()).close()
                        }
                    }
                    count++
                    first.complete(frame.size)
                }
            }
            val size = withTimeout(20000) { first.await() }
            delay(5000)
            job.cancelAndJoin()
            println("Decoded $count frames at $size including first frame over 5 seconds")
            assertTrue(count > 0)
        }
    }
}
