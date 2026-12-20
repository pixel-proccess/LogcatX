package logcatx

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.*

internal fun quoted(text: String) = "'" + text.replace("'", "'\\''") + "'"

fun validLeaf(name: String) = name.isNotBlank() && name != "." && name != ".." &&
    name.none { it == '/' || it == '\u0000' || it == '\n' || it == '\r' }

data class DeviceDir(val path: String = "/sdcard", val cache: CacheLocation? = null) {
    init {
        require('"' !in path)
        require(path == "/" || (path.startsWith('/') && path.drop(1).split('/').all(::validLeaf)))
        if (cache != null) require(path == cache.path)
    }

    val parent: DeviceDir? get() = when {
        path == "/" -> null
        cache == null -> DeviceDir(path.substringBeforeLast('/').ifEmpty { "/" })
        cache.folders.isEmpty() -> null
        else -> cache.copy(folders = cache.folders.dropLast(1)).let { DeviceDir(it.path, it) }
    }

    fun file(name: String): String {
        require(validLeaf(name))
        return path.trimEnd('/') + "/" + name
    }

    fun child(name: String) = DeviceDir(file(name), cache?.child(name))

    fun command(script: String): String {
        val command = "cd ${quoted(path)} && { $script; }"
        val app = cache?.takeUnless { it.external }?.app ?: return command
        return "run-as ${app.checkedPackage()} --user ${app.userId} sh -c ${quoted(command)}"
    }

    companion object {
        fun cache(app: InstalledApp, external: Boolean) =
            CacheLocation(app, external).let { DeviceDir(it.path, it) }
    }
}

data class DeviceFile(val name: String, val directory: Boolean, val size: Long, val modified: Long,
                      val regular: Boolean = !directory)

internal fun parseDeviceFile(line: String): DeviceFile? {
    val parts = line.split(' ', limit = 4)
    if (parts.size != 4 || !parts[3].startsWith("./")) return null
    val type = (parts[0].toIntOrNull(16) ?: return null) and 0xf000
    val name = parts[3].drop(2)
    if (!validLeaf(name)) return null
    return DeviceFile(name, type == 0x4000, parts[1].toLongOrNull() ?: return null,
        parts[2].toLongOrNull() ?: return null, type == 0x8000)
}

suspend fun AdbClient.listDirectory(serial: String, dir: DeviceDir): List<DeviceFile> {
    // Run stat in batches. Exclude line breaks so a name cannot forge a second listing record.
    val script = "find . -maxdepth 1 -mindepth 1 ! -name '*\n*' ! -name '*\r*' -exec stat -c '%f %s %Y %n' {} +"
    return output("-s",serial,"shell","-T",dir.command(script),timeout=30000)
        .mapNotNull(::parseDeviceFile).sortedWith(compareBy({ !it.directory }, { it.name.lowercase() }))
}

// Windows adb shell treats stdin as text (Ctrl-Z is EOF). Encode private-cache transfers.
internal suspend fun AdbClient.shellFile(
    serial: String, command: String, input: File? = null, output: File? = null,
) = withProcess("-s", serial, "shell", "-T", command) { process ->
    coroutineScope {
        val errors = async { process.errorStream.bufferedReader().readText() }
        if (input != null) java.util.Base64.getEncoder().wrap(process.outputStream).use { encoded ->
            input.inputStream().use { it.copyTo(encoded) }
        }
        if (output != null) output.outputStream().use { dest ->
            java.util.Base64.getMimeDecoder().wrap(process.inputStream).use { it.copyTo(dest) }
        }
        if (process.waitFor() != 0) throw IOException(errors.await().trim().take(240).ifBlank { "Device rejected the transfer" })
    }
}

suspend fun AdbClient.downloadFile(
    serial: String, dir: DeviceDir, entry: DeviceFile, destination: File,
    replace: Boolean = false,
) = withContext(Dispatchers.IO) {
    require(entry.regular && validLeaf(entry.name) && '"' !in entry.name)
    val name = quoted("./" + entry.name)
    val temp = Files.createTempFile(destination.absoluteFile.parentFile.toPath(), ".logcatx-", ".part")
    try {
        val check = "test -f $name && test ! -L $name"
        if (dir.cache?.external == false) {
            shellFile(serial, dir.command("$check && base64 $name"), output = temp.toFile())
        } else {
            output("-s",serial,"shell","-T",dir.command(check))
            output("-s",serial,"pull",dir.file(entry.name),temp.toString(),timeout = 1800000)
        }
        if (Files.size(temp) != entry.size) throw IOException("File size changed. Refresh and try again.")
        ensureActive()
        if (replace) Files.move(temp,destination.toPath(),StandardCopyOption.REPLACE_EXISTING)
        else Files.move(temp,destination.toPath())
        Unit
    } finally {
        Files.deleteIfExists(temp)
    }
}

suspend fun AdbClient.uploadFile(
    serial: String, dir: DeviceDir, source: File, replace: Boolean = false,
) = withContext(Dispatchers.IO) {
    require(source.isFile && validLeaf(source.name) && '"' !in source.name)
    val name = quoted("./" + source.name)
    val temp = ".logcatx-${UUID.randomUUID()}.part"
    val bytes = source.length()
    suspend fun run(script: String) = output("-s",serial,"shell","-T",dir.command(script))
    try {
        if (dir.cache?.external == false) {
            shellFile(serial, dir.command("set -C; base64 -d > $temp"), input = source)
        } else {
            output("-s",serial,"push",source.absolutePath,dir.file(temp),timeout = 1800000)
        }
        ensureActive()
        val flag = if (replace) "-fT" else "-nT"
        val verify = "test \$(stat -c %s $temp) = '$bytes' && test ! -L $name && test ! -d $name"
        run("$verify && mv $flag $temp $name && test ! -e $temp || { echo 'Upload failed. Check the file name, permissions and free space.' >&2; exit 1; }")
        Unit
    } finally {
        withContext(NonCancellable) {
            try { run("rm -f $temp") } catch (_: IOException) { /* device disconnected */ }
        }
    }
}
