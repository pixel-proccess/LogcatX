package logcatx

enum class Level {
    VERBOSE,
    DEBUG,
    INFO,
    WARN,
    ERROR,
    FATAL,
}

data class LogEntry(
    val id: Int,
    val time: String,
    val pidTid: String,
    val tag: String,
    val app: String,
    val level: Level,
    val message: String,
    val stack: String = "",
    val date: String = "",
    val uid: String = "",
) {
    val line
        get() = "$date $time $pidTid $tag $app ${level.name.first()} $message".trimStart()

    val detail
        get() = stack.ifBlank { "$message\n$date $time    $app    $pidTid" }
}

fun filterLogs(
    entries: List<LogEntry>,
    app: String?,
    minimum: Level,
    query: String,
    includeChildren: Boolean = false,
): List<LogEntry> {
    if (app == null && minimum == Level.VERBOSE && query.isBlank()) return entries
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return entries.filter { row ->
        (app == null || row.app == app || (includeChildren && row.app.substringBefore(':') == app)) &&
            row.level >= minimum &&
            terms.all { term ->
                val token = term.removePrefix("-")
                val value = token.substringAfter(':')
                val match =
                    when (token.substringBefore(':', "").lowercase()) {
                        "tag" -> row.tag.contains(value, true)
                        "package" -> row.app.contains(value, true)
                        "message" -> row.message.contains(value, true)
                        "level" ->
                            Level.entries
                                .firstOrNull { it.name.startsWith(value, true) }
                                ?.let { row.level >= it } == true
                        else -> row.line.contains(token, true)
                    }
                match != term.startsWith("-")
            }
    }
}

val demoLogs =
    listOf(
            "I ActivityThread Application com.stride.run bound successfully",
            "D StrideApp onCreate() • initializing components",
            "I RunService Foreground service started",
            "D RoomDatabase Opened database stride.db (version 8)",
            "I LocationEngine GPS provider enabled, accuracy = 4.2m",
            "D MapRenderer Style loaded in 124 ms",
            "D SensorManager Step counter registered",
            "I RunService Tracking resumed • session #284",
            "D LocationEngine Updated position  31.2304, 121.4737",
            "D OkHttp --> GET /v1/routes/284",
            "I OkHttp <-- 200 OK (148ms, 2.4 KB)",
            "D MapRenderer Rendered 326 route points",
            "W Choreographer Skipped 32 frames! Main thread busy.",
            "D RunService Distance updated: 5.24 km",
            "D OkHttp --> POST /v1/activities/sync",
            "E SyncWorker Upload failed: java.net.SocketTimeoutException",
            "W SyncWorker Retry scheduled in 30s (attempt 2/3)",
            "I RoomDatabase Activity saved locally • id=284",
            "D LocationEngine Location accuracy changed: 3.8m",
            "D MapRenderer Camera moved to current location",
            "I RunService Elapsed time: 00:28:36, pace: 05:27/km",
            "D SensorManager Step count = 6328",
            "D StrideApp onWindowFocusChanged: true",
            "I LocationEngine Provider status: AVAILABLE",
            "D RunService Heart rate sample: 152 bpm",
            "I MapRenderer Route layer updated",
            "D RunService Notification refreshed",
            "I SystemUI Status bar updated",
            "D SystemUI Battery level: 87%",
        )
        .mapIndexed { id, text ->
            val (priority, tag, message) = text.split(' ', limit = 3)
            val system = tag == "SystemUI"
            LogEntry(
                id,
                "10:24:${12 + id * 78 / 100}.${102 + id * 137 % 895}",
                if (system) "1562-1562" else "8421-${listOf(8421, 8459, 8553, 8641)[id % 4]}",
                tag,
                if (system) "com.android.systemui" else "com.stride.run",
                Level.entries.first { it.name.startsWith(priority) },
                message,
                if (priority == "E")
                    "java.net.SocketTimeoutException: timeout\n" +
                        "    at okhttp3.internal.http2.Http2Stream.takeHeaders(Http2Stream.kt:148)\n" +
                        "    at com.stride.run.data.SyncWorker.upload(SyncWorker.kt:86)"
                else "",
            )
        }
