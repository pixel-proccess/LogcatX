package logcatx

import kotlin.test.*
import kotlinx.coroutines.*

class AdbTest {
    @Test
    fun classifyByPackageInsteadOfNamePrefix() {
        val index = PackageIndex(
            listOf("package:vendor.preload", "package:android"),
            listOf("package:com.android.lookalike", "package:com.example"),
        )
        assertEquals(AppKind.SYSTEM, index.classify("vendor.preload:sync"))
        assertEquals(AppKind.USER, index.classify("com.android.lookalike"))
        assertEquals(AppKind.USER, index.classify("com.example:worker"))
        assertEquals(AppKind.OTHER, index.classify("com.example.extra"))
        assertEquals(AppKind.SERVICE, index.classify("system_server"))
    }

    @Test
    fun maximizeRespectsMonitorOriginAndTaskbar() {
        val monitor = java.awt.Rectangle(-1536, 0, 1536, 864)
        assertEquals(java.awt.Rectangle(-1536, 0, 1536, 816),
            workArea(monitor, java.awt.Insets(0, 0, 48, 0)))
        assertEquals(java.awt.Rectangle(-1496, 0, 1496, 864),
            workArea(monitor, java.awt.Insets(0, 40, 0, 0)))
    }

    private val devices =
        parseDevices(
            listOf(
                "List of devices attached",
                "usb1  device product:x model:Pixel_8 transport_id:3",
                "usb2  device model:A transport_id:4",
                "wifi:5555 offline",
                "usb3 unauthorized",
                "",
            )
        )
    private val log =
        parseLog("12-20 11:22:33.444  234  891 E My Tag : 中文: message", mapOf("234" to "app"))!!

    @Test
    fun discoveryAndParsing() {
        assertEquals(4, devices.size)
        assertEquals("Pixel 8", devices.first().model)
        assertEquals(2, devices.count { it.online })
        assertEquals("234-891", log.pidTid)
        assertEquals("My Tag", log.tag)
        assertEquals("中文: message", log.message)
        assertEquals(Level.ERROR, log.level)
        assertEquals("app", log.app)
        assertNull(parseLog("--------- beginning of main", emptyMap()))
    }

    @Test
    fun isolateDevicesAndReconnect() {
        val w = Workspace()
        w.updateDevices(devices)
        val old = w.generation
        w.append(old, listOf(log))
        w.updateDevices(devices.drop(1))
        assertFalse(w.active!!.online)
        assertEquals("usb1", w.active!!.serial)
        assertEquals(1, w.visible.size)
        w.updateDevices(devices)
        assertTrue(w.active!!.online)
        w.select(devices[1])
        w.append(old, listOf(log))
        assertTrue(w.visible.isEmpty())
        w.append(w.generation, listOf(log))
        assertEquals(1, w.visible.size)
        w.select(null)
        assertTrue(w.visible.isEmpty())
        assertTrue(w.favorites.isEmpty())
        w.updateDevices(devices)
        assertEquals("usb1", w.active?.serial)
    }

    @Test
    fun pauseClearAndBoundMemory() {
        val w = Workspace()
        w.updateDevices(devices)
        w.append(w.generation, listOf(log))
        w.current.frozen = w.logs
        w.append(w.generation, List(5100) { log })
        assertEquals(1, w.visible.size)
        w.current.frozen = null
        assertEquals(5000, w.visible.size)
        w.current.after = w.lastId
        assertTrue(w.visible.isEmpty())
        w.append(w.generation, listOf(log))
        assertEquals(1, w.visible.size)
    }

    @Test
    fun optionalLiveDevice() {
        val serial = System.getenv("LOGCATX_TEST_SERIAL").orEmpty()
        org.junit.Assume.assumeTrue(serial.isNotBlank())
        runBlocking {
            val client = AdbClient(checkNotNull(findAdb()))
            val target = client.devices().single { it.online && it.serial == serial }
            val index = client.packageIndex(serial, labels = true)
            assertEquals(AppKind.SYSTEM, index.classify("android"))
            assertTrue(index.apps.any { it.uid.isNotEmpty() && it.versionCode.isNotEmpty() })
            val w = Workspace()
            w.select(target)
            var batches = 0
            withTimeout(15000) {
                val job = launch {
                    client.stream(serial, false) {
                        w.append(w.generation, it)
                        batches++
                    }
                }
                while (batches < 3 || w.lastId <= 300) delay(50)
                assertTrue(w.visible.any { it.pidTid.isNotEmpty() })
                assertTrue(w.processes.isNotEmpty())
                job.cancelAndJoin()
            }
        }
    }

    @Test
    fun inventoryJoinsByPackageAndKeepsAppsWithoutLabels() {
        val index = PackageIndex(
            listOf("package:android versionCode:37 uid:1000"),
            listOf("package:org.example versionCode:51 uid:1012345"),
            userId = 10,
            metadata = listOf("LX\torg.example\t5.1\t测试应用"),
        )
        val user = index.apps.single { it.kind == AppKind.USER }
        assertEquals(10, user.userId)
        assertEquals("1012345", user.uid)
        assertEquals("5.1", user.version)
        assertEquals("测试应用", user.label)
        assertEquals("37", index.apps.single { it.kind == AppKind.SYSTEM }.versionCode)
    }
}
