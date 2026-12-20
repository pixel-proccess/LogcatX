package logcatx

import kotlin.test.*

class AppSortTest {
    private val first = InstalledApp("a", AppKind.SYSTEM, 10, "10000", "101", "1.10", "Clock")
    private val second = InstalledApp("b", AppKind.USER, 2, "999", "90", "1.9", "Android")

    @Test fun toggleEveryColumn() {
        val rows = listOf(first, second)
        for (column in AppColumn.entries) {
            val order = AppOrder(column)
            val expected = if (column == AppColumn.PACKAGE) rows else rows.reversed()
            assertEquals(expected, order.sorted(rows))
            assertEquals(expected.reversed(), order.click(column).sorted(rows))
            assertEquals(order, order.click(column).click(column))
        }
        assertTrue(AppOrder().click(AppColumn.UID).ascending)
    }

    @Test fun fallbackVersionAndStableTies() {
        val apps = listOf(first.copy(version = "", versionCode = "10"), second.copy(version = "2"))
        assertEquals("b", AppOrder(AppColumn.VERSION).sorted(apps).first().packageName)
        val sameUser = listOf(second.copy(userId = 10), first)
        assertEquals("a", AppOrder(AppColumn.USER, false).sorted(sameUser).first().packageName)
    }
}
