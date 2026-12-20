package logcatx

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import javax.swing.SwingUtilities
import kotlin.test.*

class ProcessPickerTest {
    private val device = AdbDevice("demo", "Android", "device", "1")
    private fun workspace() = Workspace().apply {
        select(this@ProcessPickerTest.device)
        packages = PackageIndex(listOf("package:android uid:1000"), listOf("package:com.example uid:10121"))
        append(generation, listOf(
            demoLogs[0].copy(app = "android", uid = "1000"),
            demoLogs[0].copy(app = "com.example:worker", uid = "10121"),
            demoLogs[0].copy(app = "system_server", uid = "1000"),
            demoLogs[0].copy(app = "surfaceflinger", uid = "1000"),
            demoLogs[0].copy(app = "unknown", uid = "19999"),
        ))
    }

    @Test fun uidAndDeviceIsolation() {
        val table = parseProcessTable(listOf(" PID UID NAME", " 123 10121 isolated name"), true)
        assertEquals(ProcessInfo("isolated name", "10121"), table["123"])
        assertEquals(ProcessInfo("old phone", ""), parseProcessTable(listOf("23 old phone"), false)["23"])
        val w = workspace()
        w.toggleProcessKind(AppKind.USER)
        assertEquals(1, w.visible.size)
        w.append(w.generation, listOf(demoLogs[0].copy(app = "custom", uid = "10121")))
        assertEquals(2, w.visible.size)
        w.toggleProcessKind(AppKind.SERVICE)
        assertEquals(4, w.visible.size)
        w.current.query = "level:ERROR"
        assertTrue(w.visible.isEmpty())
        w.select(device.copy(serial = "second"))
        assertTrue(w.processKinds.isEmpty())
    }

    @Test fun selectMultipleAndRemoveFromTop() = SwingUtilities.invokeAndWait {
        val w = workspace()
        var closed = false
        val scene = ImageComposeScene(width = 352, height = 470) { 
            androidx.compose.foundation.layout.Column { w.ProcessOptions { closed = true } }
        }
        try {
            fun draw() { scene.render(System.nanoTime()).close() }
            fun click(y: Float) {
                val p = Offset(91f, y)
                scene.sendPointerEvent(PointerEventType.Move, p)
                scene.sendPointerEvent(PointerEventType.Press, p, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, p, button = PointerButton.Primary)
                draw()
            }
            draw()
            click(56f)
            click(92f)
            assertFalse(closed)
            assertEquals(setOf(AppKind.USER, AppKind.SYSTEM), w.processKinds)
            assertEquals(2, w.visible.size)
            click(236f)
            assertEquals("com.example:worker", w.visible.single().app)
            click(236f)
            assertEquals(setOf("android","com.example:worker"), w.selectedProcesses)
            assertEquals(2, w.visible.size)
            assertFalse(closed)
            click(200f)
            assertEquals("android", w.visible.single().app)
            click(18f)
            assertTrue(closed)
            assertTrue(w.selectedProcesses.isEmpty())
            assertTrue(w.processKinds.isEmpty())
            assertEquals(5, w.visible.size)
        } finally { scene.close() }
    }

    @Test fun groupsScrollOutWithProcesses() = SwingUtilities.invokeAndWait {
        val w = workspace()
        w.append(w.generation, List(60) { demoLogs[0].copy(app = "test.$it") })
        val scene = ImageComposeScene(width = 352, height = 436) { w.ProcessOptions {} }
        try {
            val start = System.nanoTime()
            scene.render(start).close()
            val point = Offset(105f, 56f)
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Scroll, point, scrollDelta = Offset(0f, 16f))
            repeat(24) { scene.render(start + (it + 1) * 30000000L).close() }
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            assertTrue(w.processKinds.isEmpty())
            assertEquals(1, w.selectedProcesses.size)
        } finally { scene.close() }
    }
}
