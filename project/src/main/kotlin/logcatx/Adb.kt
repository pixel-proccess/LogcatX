package logcatx

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

data class AdbDevice(
    val serial: String,
    val model: String,
    val state: String,
    val transport: String,
) {
    val online
        get() = state == "device"

    val status
        get() =
            when (state) {
                "device" -> "Connected"
                "unauthorized" -> "Allow USB debugging on your device"
                "offline" -> "Offline"
                "missing" -> "Disconnected. Waiting to reconnect…"
                else -> state
            }

    val name
        get() = if (model == serial) serial else "$model · $serial"
}

private val spaces = Regex("\\s+")

fun parseDevices(lines: List<String>): List<AdbDevice> =
    lines
        .dropWhile { !it.startsWith("List of devices attached") }
        .drop(1)
        .mapNotNull { line ->
            val parts = line.trim().split(spaces)
            if (parts.size < 2 || parts[0] == "*") return@mapNotNull null
            fun field(key: String) =
                parts.firstOrNull { it.startsWith("$key:") }?.substringAfter(':')
            AdbDevice(
                parts[0],
                field("model")?.replace('_', ' ') ?: parts[0],
                parts[1],
                field("transport_id").orEmpty(),
            )
        }

private val threadTime =
    Regex("""^(\d\d-\d\d)\s+(\d\d:\d\d:\d\d\.\d+)\s+(\d+)\s+(\d+)\s+([VDIWEFA])\s+(.*?): (.*)$""")

fun parseLog(line: String, processes: Map<String, String>): LogEntry? {
    if (line.isBlank() || line.startsWith("---------")) return null
    val fields =
        threadTime.matchEntire(line)?.groupValues
            ?: return LogEntry(0, "", "", "logcat", "", Level.INFO, line)
    val level =
        when (fields[5]) {
            "A",
            "F" -> Level.FATAL
            else -> Level.entries.first { it.name.startsWith(fields[5]) }
        }
    return LogEntry(
        0,
        fields[2],
        fields[3] + "-" + fields[4],
        fields[6].trimEnd(),
        processes[fields[3]].orEmpty(),
        level,
        fields[7],
        date = fields[1],
    )
}

fun findAdb(): String? {
    val name = if (System.getProperty("os.name").startsWith("Windows")) "adb.exe" else "adb"
    val home = System.getProperty("user.home")
    val sdkRoots =
        listOfNotNull(
            System.getenv("ANDROID_HOME"),
            System.getenv("ANDROID_SDK_ROOT"),
            "$home/AppData/Local/Android/Sdk",
            "$home/Library/Android/sdk",
            "$home/Android/Sdk",
        )
    val local =
        runCatching {
                val props = java.util.Properties()
                File("local.properties").reader().use { props.load(it) }
                props.getProperty("adb.path")?.let(::File)?.takeIf { it.isAbsolute }
            }
            .getOrNull()
    val candidates =
        listOfNotNull(System.getenv("ADB_PATH")?.let(::File), local) +
            sdkRoots.map { File(it, "platform-tools/$name") } +
            System.getenv("PATH")
                .orEmpty()
                .split(File.pathSeparator)
                .filter { it.isNotBlank() }
                .map { File(it.trim('"'), name) }
    return candidates.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
}

enum class AppKind(val label: String) {
    SYSTEM("System apps"),
    USER("User-installed apps"),
    SERVICE("System services"),
    OTHER("Other processes"),
}

data class InstalledApp(
    val packageName: String,
    val kind: AppKind,
    val userId: Int,
    val uid: String,
    val versionCode: String,
    val version: String,
    val label: String,
    val permissions: List<AppPermission>? = null,
)

class PackageIndex(system: List<String>, user: List<String>, val userId: Int = 0,
    metadata: List<String> = emptyList()) {
    private val details = metadata.map { it.split('\t') }
        .filter { it.size >= 4 && it.first() == "LX" }.associateBy { it[1] }
    val hasLabels = details.isNotEmpty()

    private fun parse(lines: List<String>, kind: AppKind) = lines.mapNotNull { line ->
        if (!line.startsWith("package:")) return@mapNotNull null
        val fields = line.removePrefix("package:").trim().split(spaces)
        val name = fields.first()
        if (name.isEmpty()) return@mapNotNull null
        fun field(key: String) = fields.firstOrNull { it.startsWith("$key:") }?.substringAfter(':').orEmpty()
        val extra = details[name]
        InstalledApp(name, kind, userId, field("uid"), field("versionCode"),
            extra?.get(2).orEmpty(), extra?.get(3).orEmpty(),
            extra?.takeIf { it.getOrNull(4) == "P" }?.drop(5)?.mapNotNull(::parsePermission)
                ?.distinctBy { it.name }?.sortedBy { it.name })
    }

    private val byName = (parse(user, AppKind.USER) + parse(system, AppKind.SYSTEM)).associateBy { it.packageName }
    val apps = byName.values.sortedBy { it.packageName }
    private val byUid = apps.filter { it.uid.isNotEmpty() }.associate { it.uid to it.kind }

    fun classify(process: String, uid: String = ""): AppKind {
        byName[process.substringBefore(':')]?.let { return it.kind }
        // Reserved Android UIDs may be shared by a package and unrelated native daemons.
        val appId = uid.toIntOrNull()?.rem(100000)
        if (process == "system_server" || (appId != null && appId in 0..9999 && process.isNotEmpty()))
            return AppKind.SERVICE
        return byUid[uid] ?: AppKind.OTHER
    }
}

internal data class ProcessInfo(val name: String, val uid: String)

internal fun parseProcessTable(lines: List<String>, withUid: Boolean): Map<String, ProcessInfo> =
    buildMap {
        val count = if (withUid) 3 else 2
        for (line in lines) {
            val fields = line.trim().split(spaces, limit = count)
            if (fields.size != count || fields[0].toIntOrNull() == null) continue
            put(fields[0], ProcessInfo(fields.last(), if (withUid) fields[1] else ""))
        }
    }

private fun LogEntry.resolve(table: Map<String, ProcessInfo>): LogEntry {
    val info = table[pidTid.substringBefore('-')] ?: return this
    return copy(app = info.name, uid = info.uid)
}

class AdbClient(val executable: String) {

    // Read both pipes while waiting. A full pipe must never block cancellation or device switching.
    internal suspend fun <T> withProcess(vararg args: String, read: suspend (Process) -> T): T =
        withContext(Dispatchers.IO) {
            val process = ProcessBuilder(executable, *args).start()
            try {
                val reader = async { read(process) }
                reader.await()
            } finally {
                process.destroyForcibly()
                process.waitFor(1, TimeUnit.SECONDS)
            }
        }

    internal suspend fun output(vararg args: String, timeout: Long = 6000): List<String> =
        withTimeoutOrNull(timeout) {
            withProcess(*args) { process ->
                coroutineScope {
                    val errors = async { process.errorStream.bufferedReader().readText() }
                    val lines = process.inputStream.bufferedReader().readLines()
                    if (process.waitFor() != 0) throw IOException(errors.await().trim().take(160))
                    lines
                }
            }
        } ?: throw IOException("ADB timed out")

    suspend fun devices() = parseDevices(output("devices", "-l"))

    suspend fun packageIndex(serial: String, labels: Boolean = false): PackageIndex {
        val user = output("-s", serial, "shell", "am", "get-current-user")
            .firstNotNullOfOrNull { it.trim().toIntOrNull() } ?: throw IOException("Could not read the current user")
        suspend fun packages(flag: String) =
            output("-s", serial, "shell", "pm", "list", "packages", flag,
                "-U", "--show-versioncode", "--user", user.toString())
        val system = packages("-s")
        val installed = packages("-3")
        if (system.none { it.startsWith("package:") }) throw IOException("Could not list system apps")
        val extra = if (!labels) emptyList() else try {
            readLabels(serial, user)
        } catch (_: IOException) {
            emptyList()
        }
        return PackageIndex(system, installed, user, extra)
    }

    private suspend fun readLabels(serial: String, user: Int): List<String> = withContext(Dispatchers.IO) {
        val jar = File.createTempFile("logcatx-", ".jar")
        val remote = "/data/local/tmp/logcatx-${java.util.UUID.randomUUID()}.jar"
        try {
            val stream = javaClass.getResourceAsStream("/logcatx-labels.jar") ?: throw IOException("App label helper missing")
            stream.use { input -> jar.outputStream().use { input.copyTo(it) } }
            output("-s", serial, "push", jar.absolutePath, remote)
            // Only the generated path and numeric user ID enter the Android shell.
            output("-s", serial, "shell", "chmod 444 $remote && CLASSPATH=$remote app_process /system/bin AppLabels $user")
        } finally {
            jar.delete()
            withContext(NonCancellable) {
                try {
                    output("-s", serial, "shell", "rm", "-f", remote)
                } catch (_: IOException) {
                    // A disconnected device may be unreachable during cleanup.
                }
            }
        }
    }

    private suspend fun processes(serial: String): Map<String, ProcessInfo> {
        suspend fun ps(fields: String) = output("-s", serial, "shell", "ps", "-A", "-o", fields)
        val table = try {
            parseProcessTable(ps("PID,UID,NAME"), withUid = true)
        } catch (_: IOException) {
            emptyMap()
        }
        return table.ifEmpty { parseProcessTable(ps("PID,NAME"), withUid = false) }
    }

    // One logcat process per selected device, shared by all tabs. Publish on the caller's
    // dispatcher.
    suspend fun stream(serial: String, resume: Boolean, publish: (List<LogEntry>) -> Unit) =
        coroutineScope {
            val names = AtomicReference<Map<String, ProcessInfo>>(emptyMap())
            val queue = Channel<LogEntry>(2048)
            val lookup = launch {
                while (isActive) {
                    try {
                        names.set(processes(serial))
                    } catch (_: IOException) {
                        names.set(emptyMap())
                    }
                    delay(5000)
                }
            }
            val reader = launch {
                try {
                    withProcess(
                        "-s",
                        serial,
                        "logcat",
                        "-v",
                        "threadtime",
                        "-T",
                        if (resume) "1" else "300",
                    ) { p ->
                        coroutineScope {
                            val errors = async { p.errorStream.bufferedReader().readText() }
                            p.inputStream.bufferedReader().use { input ->
                                while (isActive) {
                                    val line = input.readLine() ?: break
                                    parseLog(line, emptyMap())?.let { queue.send(it.resolve(names.get())) }
                                }
                            }
                            if (p.waitFor() != 0) throw IOException(errors.await().trim().take(160))
                        }
                    }
                } finally {
                    queue.close()
                }
            }
            try {
                while (isActive) {
                    val first = queue.receiveCatching().getOrNull() ?: break
                    delay(90)
                    val batch = arrayListOf(first)
                    while (batch.size < 2048) batch.add(queue.tryReceive().getOrNull() ?: break)
                    val map = names.get()
                    publish(
                        batch.map {
                            if (it.app.isEmpty()) it.resolve(map) else it
                        }
                    )
                }
            } finally {
                reader.cancel()
                lookup.cancel()
            }
        }
}
