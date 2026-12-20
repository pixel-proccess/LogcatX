package logcatx

import java.nio.file.Files
import kotlin.test.*
import kotlinx.coroutines.runBlocking

class DesktopTest {
    @Test fun closingKeepsWindowRecoverable() {
        val saved = mutableListOf<CloseAction>()
        val state = CloseState(hasTray = true) { saved.add(it) }
        var exits = 0
        val minimize = { fail("Should use the tray") }
        val exit: () -> Unit = { exits++ }
        state.request(minimize, exit)
        assertTrue(state.asking && state.visible)
        state.cancel()
        assertTrue(!state.asking && state.visible)
        state.applyChoice(CloseAction.TRAY, true, minimize, exit)
        assertFalse(state.visible)
        state.open()
        assertTrue(state.visible)
        state.request(minimize, exit)
        assertFalse(state.visible || state.asking)
        assertEquals(listOf(CloseAction.TRAY), saved)
        assertEquals(0, exits)
        var minimized = false
        val noTray = CloseState(saved.single())
        noTray.request({ minimized = true }, exit)
        assertTrue(noTray.visible && minimized)
        noTray.applyChoice(CloseAction.EXIT, false, minimize, exit)
        assertEquals(1, exits)
    }

    @Test fun bundledAdbIsVerifiedAndOnlyUsedAsFallback() {
        val root = Files.createTempDirectory("Logcat X adb ").toFile()
        try {
            val missing = root.resolve("absent")
            val current = AdbPlatform.current()
            for (platform in AdbPlatform.entries) {
                val binary = platform.install(root)
                assertTrue(binary.length() > 0)
                assertTrue(binary.parentFile.resolve("NOTICE.txt").isFile)
                if (platform == AdbPlatform.WINDOWS) {
                    assertTrue(binary.parentFile.resolve("AdbWinApi.dll").isFile)
                    assertTrue(binary.parentFile.resolve("AdbWinUsbApi.dll").isFile)
                }
                val length = binary.length()
                binary.writeText("damaged")
                assertEquals(length, platform.install(root).length())
            }
            if (current == null) return
            val path = resolveAdb(listOf(missing)) { current.install(root) }
            val client = AdbClient(assertNotNull(path))
            assertEquals(path, resolveAdb(listOf(missing, java.io.File(path))) { fail("Unnecessary extraction") })
            runBlocking {
                assertTrue(client.output("version").any { it.contains("37.0.3") })
                System.getenv("LOGCATX_TEST_SERIAL")?.let { serial ->
                    assertTrue(client.devices().any { it.serial == serial && it.online })
                }
            }
        } finally {
            root.deleteRecursively()
        }
    }
}
