package logcatx

import java.text.Collator
import java.util.Locale

enum class AppColumn(val title: String) {
    PACKAGE("Package"), NAME("App name"), VERSION("Version"), USER("User"), UID("UID"),
}

val InstalledApp.displayVersion get() = version.ifBlank { versionCode }

data class AppOrder(val column: AppColumn = AppColumn.PACKAGE, val ascending: Boolean = true) {
    fun click(next: AppColumn) = AppOrder(next, next != column || !ascending)

    fun sorted(rows: List<InstalledApp>): List<InstalledApp> {
        val names = Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.SECONDARY }
        val comparator = Comparator<InstalledApp> { a, b ->
            when (column) {
                AppColumn.PACKAGE -> a.packageName.compareTo(b.packageName, ignoreCase = true)
                AppColumn.NAME -> names.compare(a.label, b.label)
                AppColumn.VERSION -> compareVersions(a.displayVersion, b.displayVersion)
                AppColumn.USER -> a.userId.compareTo(b.userId)
                AppColumn.UID -> compareValues(a.uid.toLongOrNull(), b.uid.toLongOrNull())
            }
        }
        val ordered = if (ascending) comparator else comparator.reversed()
        return rows.sortedWith(ordered.thenBy { it.packageName })
    }
}

// Compare digit runs by magnitude without overflowing on long build numbers.
private val versionParts = Regex("[0-9]+|[^0-9]+")
private fun compareVersions(left: String, right: String): Int {
    val a = versionParts.findAll(left).iterator()
    val b = versionParts.findAll(right).iterator()
    while (a.hasNext() && b.hasNext()) {
        val x = a.next().value
        val y = b.next().value
        val cmp = if (x.first() in '0'..'9' && y.first() in '0'..'9') {
            val m = x.trimStart('0')
            val n = y.trimStart('0')
            if (m.length == n.length) m.compareTo(n) else m.length.compareTo(n.length)
        } else x.compareTo(y, ignoreCase = true)
        if (cmp != 0) return cmp
    }
    return a.hasNext().compareTo(b.hasNext())
}
