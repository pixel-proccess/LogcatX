package logcatx

import kotlin.test.*

internal val testLog = LogEntry(0, "10:00:00.000", "1-2", "OkHttp", "com.stride.run", Level.DEBUG, "request")
private val entries = listOf(
    testLog, testLog, testLog,
    testLog.copy(tag = "SyncWorker", level = Level.ERROR, message = "timeout", stack = "SyncWorker.kt:86"),
    testLog.copy(tag = "SyncWorker", level = Level.WARN, message = "retry"),
    testLog.copy(tag = "UI", app = "com.android.systemui"),
    testLog.copy(tag = "UI", app = "com.android.systemui"),
)

class LogsTest {
    @Test
    fun filterByFieldsAndExclusion() {
        val result =
            filterLogs(entries, null, Level.INFO, "tag:syncworker -message:retry level:WARN")
        assertEquals("timeout", result.single().message)
        assertTrue(result.single().detail.contains("SyncWorker.kt:86"))
    }

    @Test
    fun scopeByApplication() {
        assertEquals(2, filterLogs(entries, "com.android.systemui", Level.VERBOSE, "").size)
        assertTrue(
            filterLogs(entries, "com.stride.run", Level.VERBOSE, "package:systemui").isEmpty()
        )
    }

    @Test
    fun tabIsolation() {
        val w = Workspace()
        w.select(AdbDevice("test", "Android", "device", "1"))
        w.append(w.generation, entries)
        w.search("tag:OkHttp")
        val first = w.current
        w.current = LogTab(2)
        w.search("level:ERROR")
        assertEquals(1, w.visible.size)
        w.current = first
        assertEquals(3, w.visible.size)
    }
}
