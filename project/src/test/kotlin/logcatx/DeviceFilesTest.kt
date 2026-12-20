package logcatx

import java.nio.file.Files
import java.util.UUID
import kotlin.test.*
import kotlinx.coroutines.*

class DeviceFilesTest {
    @Test fun pathsAndMetadata() {
        assertEquals("/", DeviceDir().path)
        assertNull(DeviceDir().parent)
        assertEquals(DeviceFile("a b",true,123,456,false), parseDeviceFile("41ff 123 456 ./a b"))
        assertFalse(parseDeviceFile("a1ff 123 456 ./link")!!.regular)
        assertFails { DeviceDir("/sdcard/../secret") }
        assertFails { DeviceDir().child("/etc") }
        assertEquals(DeviceDir(), DeviceDir().child("子目录").parent)
    }

    @Test fun optionalRoundTrip() {
        val serial = System.getenv("LOGCATX_TEST_SERIAL") ?: return
        runBlocking {
            withTimeout(45000) {
                val adb = AdbClient(requireNotNull(findAdb()))
                val root = adb.readDirectory(serial, DeviceDir())
                assertTrue(root.entries.any { it.name == "system" && it.directory })
                assertTrue(root.entries.any { it.name == "sdcard" && it.directory })
                val dir = DeviceDir("/sdcard/Download/LogcatX-test-${UUID.randomUUID()}")
                val local = Files.createTempDirectory("logcatx-transfer-").toFile()
                val source = local.resolve("中文 ' test &.bin")
                val copy = local.resolve("copy.bin")
                val bytes = ByteArray(262145) { it.toByte() }
                try {
                    source.writeBytes(bytes)
                    adb.output("-s",serial,"shell","mkdir ${dir.path}")
                    try {
                        val name = quoted("./" + source.name)
                        adb.shellFile(serial,dir.command("set -C; base64 -d > $name"),input = source)
                        adb.shellFile(serial,dir.command("base64 $name"),output = copy)
                        assertTrue(bytes.contentEquals(copy.readBytes()))
                        copy.delete()
                        adb.output("-s",serial,"shell",dir.command("rm -f $name"))
                        adb.uploadFile(serial,dir,source)
                        val item = adb.listDirectory(serial,dir).single()
                        assertTrue(item.access.startsWith("rw"))
                        assertEquals(source.name,item.name)
                        assertEquals(bytes.size.toLong(), item.size)
                        source.writeText("updated")
                        assertFails { adb.uploadFile(serial,dir,source) }
                        adb.downloadFile(serial,dir,item,copy)
                        assertTrue(bytes.contentEquals(copy.readBytes()))
                        adb.uploadFile(serial,dir,source,replace = true)
                        val updated = adb.listDirectory(serial,dir).single()
                        assertFails { adb.downloadFile(serial,dir,updated,copy) }
                        assertTrue(bytes.contentEquals(copy.readBytes()))
                        adb.downloadFile(serial,dir,updated,copy,replace = true)
                        assertEquals("updated",copy.readText())
                        adb.changeEntry(serial, dir, updated, "renamed ' &.bin")
                        val renamed = adb.listDirectory(serial,dir).single()
                        assertEquals("renamed ' &.bin", renamed.name)
                        adb.changeEntry(serial, dir, renamed, null)
                        assertTrue(adb.listDirectory(serial,dir).isEmpty())
                        adb.output("-s",serial,"shell",dir.command("mkdir child other"))
                        val child = adb.listDirectory(serial,dir).first { it.name == "child" }
                        assertFails { adb.changeEntry(serial, dir, child, "other") }
                        adb.changeEntry(serial, dir, child, "nested")
                        val nested = adb.listDirectory(serial,dir).first { it.name == "nested" }
                        adb.uploadFile(serial,dir.child(nested.name),source)
                        adb.changeEntry(serial,dir,nested,null)
                        assertEquals("other", adb.listDirectory(serial, dir).single().name)
                    } finally {
                        withContext(NonCancellable) {
                            adb.output("-s",serial,"shell","rm -rf ${quoted(dir.path)}")
                        }
                    }
                } finally {
                    source.delete()
                    copy.delete()
                    local.delete()
                }
            }
        }
    }
}
