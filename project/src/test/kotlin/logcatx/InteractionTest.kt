package logcatx

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import java.nio.file.Files
import java.util.zip.ZipFile
import javax.swing.SwingUtilities
import kotlin.test.*
import kotlinx.coroutines.runBlocking

class InteractionTest {
    @Test fun openProcessDropdown() = SwingUtilities.invokeAndWait {
        val w = Workspace().apply {
            select(AdbDevice("test", "Android", "device", "1"))
            append(generation, listOf(testLog))
        }
        val scene = ImageComposeScene(width=700, height=570) {
            androidx.compose.foundation.layout.Column { w.ProcessPicker() }
        }
        try {
            val point = Offset(110f, 15f)
            scene.render(System.nanoTime()).close()
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            val start = System.nanoTime()
            repeat(5) { scene.render(start + it * 60000000L).close() }
            val checkbox = Offset(100f, 98f)
            scene.sendPointerEvent(PointerEventType.Move, checkbox)
            scene.sendPointerEvent(PointerEventType.Press, checkbox, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, checkbox, button = PointerButton.Primary)
            assertEquals(setOf(AppKind.USER), w.processKinds)
        } finally {
            scene.close()
        }
    }

    @Test fun followAndHoldViewport() = SwingUtilities.invokeAndWait {
        val w = Workspace()
        w.select(AdbDevice("test", "test", "device", "1"))
        w.append(w.generation, List(100) { testLog })
        val scene = ImageComposeScene(width=1120, height=540) { w.Logs {} }
        try {
            fun draw() = repeat(4) { scene.render(System.nanoTime()).close() }
            fun end() = w.current.scroll.layoutInfo.visibleItemsInfo.last().index
            draw()
            assertEquals(99, end())
            w.setScrollMode(false)
            draw()
            val anchor = w.current.scroll.firstVisibleItemIndex
            w.append(w.generation, List(40) { testLog })
            draw()
            assertEquals(anchor, w.current.scroll.firstVisibleItemIndex)
            assertEquals(140,w.visible.size)
            w.setScrollMode(true)
            draw()
            assertEquals(139, end())
        } finally {
            scene.close()
        }
    }

    @Test fun permissionsAndCachePaths() {
        val index = PackageIndex(emptyList(), listOf("package:org.example"), 10,
            listOf("LX\torg.example\t1\tTest\tP\t+camera\t-location\t?other"))
        val entry = index.apps.single()
        assertEquals(listOf(true,false,null), entry.permissions!!.map { it.granted })
        assertEquals("/data/user/10/org.example/cache",CacheLocation(entry).path)
        assertEquals("/storage/emulated/10/Android/data/org.example/cache/sub",
            CacheLocation(entry,true).child("sub").path)
        assertFailsWith<IllegalArgumentException> { CacheLocation(entry).child("..") }
    }

    @Test fun optionalExportAndPermissions() {
        val serial = System.getenv("LOGCATX_TEST_SERIAL").orEmpty()
        val sample = System.getenv("LOGCATX_TEST_APK").orEmpty()
        org.junit.Assume.assumeTrue(serial.isNotBlank() && sample.isNotBlank())
        runBlocking {
            val adb = AdbClient(checkNotNull(findAdb()))
            val index = adb.packageIndex(serial, labels = true)
            val settings = index.apps.first { it.packageName == "com.android.settings" }
            assertTrue(settings.permissions.orEmpty().any { it.granted == true })
            adb.listDirectory(serial,DeviceDir.cache(settings,true))
            val entry = index.apps.first { it.packageName == sample }
            val files = adb.apkPaths(serial,entry)
            val destination = Files.createTempFile("logcatx-test-", ".tmp")
            try {
                adb.exportApks(serial,files,destination.toFile())
                ZipFile(destination.toFile()).use { zip ->
                    if (files.size == 1) assertNotNull(zip.getEntry("AndroidManifest.xml"))
                    else assertEquals(files.size, zip.size())
                }
            } finally {
                Files.deleteIfExists(destination)
            }
        }
    }
}
