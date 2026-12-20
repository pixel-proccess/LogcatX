package logcatx

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.dp
import kotlin.test.*

class PanelTest {
    @Test fun fileContextMenuTargetsClickedFolder() = javax.swing.SwingUtilities.invokeAndWait {
        val w = Workspace()
        val folder = DeviceFile("target", true, 0, 0, access = "rwx")
        val scene = ImageComposeScene(width = 760, height = 360) {
            w.RemoteFileRow("test", w.fileBrowser, folder, "rwx", false, true, {}, {})
        }
        try {
            fun click(y: Float, button: PointerButton) {
                val point = Offset(if (button == PointerButton.Primary) 166f else 115f, y)
                scene.sendPointerEvent(PointerEventType.Move, point)
                scene.sendPointerEvent(PointerEventType.Press, point, button = button)
                scene.sendPointerEvent(PointerEventType.Release, point, button = button)
                scene.render(System.nanoTime()).close()
            }
            scene.render(System.nanoTime()).close()
            click(18f, PointerButton.Secondary)
            assertEquals("/", w.fileBrowser.dir.path)
            repeat(10) { scene.render(System.nanoTime() + it * 25_000_000L).close() }

            click(110f, PointerButton.Primary)
            assertEquals("/target", w.transfer?.dir?.path)
            assertEquals("/", w.fileBrowser.dir.path)
        } finally { scene.close() }
    }

    @Test
    fun filterByIconAndOpenProcessLog() =
        javax.swing.SwingUtilities.invokeAndWait {
            val w = Workspace().apply {
                select(AdbDevice("test", "Android", "device", "1"))
                page = 2
                packages = PackageIndex(
                    listOf("package:android versionCode:37 uid:1000"),
                    listOf("package:com.stride.run versionCode:21 uid:10242"),
                    metadata = listOf("LX\tandroid\t17\tAndroid 系统", "LX\tcom.stride.run\t2.1\tStride"),
                )
                append(generation, listOf("android", "system_server").map {
                    testLog.copy(app = it)
                })
            }
            val scene = ImageComposeScene(width = 800, height = 300) { w.OtherPages() }
            try {
                fun draw() { scene.render(System.nanoTime()).close() }
                fun click(x: Float, y: Float) {
                    val point = Offset(x, y)
                    scene.sendPointerEvent(PointerEventType.Move, point)
                    scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
                    scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
                    draw()
                }
                draw()
                click(90f, 103f)
                click(766f, 142f)
                assertEquals(AppAction.PERMISSIONS, w.appRequest?.action)
                assertEquals("com.stride.run", w.appRequest?.app?.packageName)
                w.appRequest = null
                click(90f, 103f)
                click(735f, 142f)
                assertEquals(1, w.page)
                assertNull(w.appRequest)
                assertEquals("/data/user/0/android/cache", w.fileBrowser.dir.path)
                w.page = 2
                draw()
                click(704f, 142f)
                assertEquals(AppAction.EXPORT, w.appRequest?.action)
                w.appRequest = null
                click(160f, 62f)
                click(674f, 142f)
                assertEquals("com.stride.run", w.processFilter)
                assertTrue(w.packageScope)
                assertTrue(w.visible.isEmpty())
                w.append(w.generation, listOf(testLog.copy(app = "com.stride.run:sync")))
                assertEquals(1, w.visible.size)
                assertEquals(0, w.page)
            } finally {
                scene.close()
            }
        }

    @Test
    fun dragBothDividers() =
        javax.swing.SwingUtilities.invokeAndWait {
            val workspace = Workspace().apply {
                select(AdbDevice("test", "Android", "device", "1"))
                append(generation, listOf(testLog))
                current.selected = logs.first().id
            }
            val scene = ImageComposeScene(width = 1300, height = 700) { workspace.WorkspaceBody {} }
            try {
                fun draw() {
                    scene.render(System.nanoTime()).close()
                }
                fun drag(from: Offset, delta: Offset) {
                    scene.sendPointerEvent(PointerEventType.Move, from)
                    draw()
                    val held = PointerButtons(isPrimaryPressed = true)
                    scene.sendPointerEvent(
                        PointerEventType.Press,
                        from,
                        buttons = held,
                        button = PointerButton.Primary,
                    )
                    draw()
                    for (i in 1..6) {
                        scene.sendPointerEvent(
                            PointerEventType.Move,
                            from + delta * i.toFloat(),
                            buttons = held,
                        )
                        draw()
                    }
                    scene.sendPointerEvent(
                        PointerEventType.Release,
                        from + delta * 6f,
                        buttons = PointerButtons(),
                        button = PointerButton.Primary,
                    )
                    draw()
                }
                draw()
                drag(Offset(976f, 320f), Offset(-12f, 0f))
                assertTrue(workspace.paneWidth > 350.dp, "width: ${workspace.paneWidth}")
                drag(Offset(450f, 564f), Offset(0f, -12f))
                assertTrue(workspace.detailHeight > 160.dp, "height: ${workspace.detailHeight}")
            } finally {
                scene.close()
            }
        }
}
