package logcatx

import kotlin.test.*

class LogsTest {
    @Test
    fun filterByFieldsAndExclusion() {
        val result =
            filterLogs(demoLogs, null, Level.INFO, "tag:syncworker -message:retry level:WARN")
        assertEquals(listOf(15), result.map { it.id })
        assertTrue(result.single().detail.contains("SyncWorker.kt:86"))
    }

    @Test
    fun scopeByApplication() {
        assertEquals(2, filterLogs(demoLogs, "com.android.systemui", Level.VERBOSE, "").size)
        assertTrue(
            filterLogs(demoLogs, "com.stride.run", Level.VERBOSE, "package:systemui").isEmpty()
        )
    }

    @Test
    fun tabIsolation() {
        val w = Workspace()
        w.select(null, 0)
        w.search("tag:OkHttp")
        val first = w.current
        w.current = LogTab(2)
        w.search("level:ERROR")
        assertEquals(1, w.visible.size)
        w.current = first
        assertEquals(3, w.visible.size)
    }
}
