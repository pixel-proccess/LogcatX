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
