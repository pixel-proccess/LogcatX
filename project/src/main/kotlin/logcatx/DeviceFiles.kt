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

data class DeviceDir(val path: String = "/", val cache: CacheLocation? = null) {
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
                      val regular: Boolean = !directory, val access: String = "---",
                      val link: Boolean = false, val identity: String = "") {
    val editable get() = !link && (directory || regular) && '"' !in name
}

data class DirectoryListing(val access: String, val entries: List<DeviceFile>)

internal fun parseDeviceFile(line: String): DeviceFile? {
    val parts = line.split(' ', limit = 4)
    if (parts.size != 4 || !parts[3].startsWith("./")) return null
    val type = (parts[0].toIntOrNull(16) ?: return null) and 0xf000
    val name = parts[3].drop(2)
    if (!validLeaf(name)) return null
    return DeviceFile(name, type == 0x4000, parts[1].toLongOrNull() ?: return null,
        parts[2].toLongOrNull() ?: return null, type == 0x8000, link = type == 0xa000)
}

// Android's shell tests access as the current user (including run-as). Batch stat calls
// and keep readable siblings when SELinux prevents stat on individual root entries.
private val listingScript = $$"""
    test -r . && test -x . || { echo 'Permission denied' >&2; exit 1; }
    set --
    for f in . ./* ./.[!.]* ./..?*; do
        case "$f" in *$'\n'*|*$'\r'*) continue;; esac
        test -e "$f" || test -L "$f" || continue
        r=-; w=-; x=-; d=-
        test -r "$f" && r=r
        test -w "$f" && w=w
        test -x "$f" && x=x
        test -d "$f" && d=d
        print -r -- "A$r$w$x$d $f"
        test "$f" = . && continue
        set -- "$@" "$f"
        if test $# -ge 96; then
            stat -c 'M%d:%i %f %s %Y %n' "$@" 2>/dev/null
            set --
        fi
    done
    if test $# -gt 0; then stat -c 'M%d:%i %f %s %Y %n' "$@" 2>/dev/null; fi
    true
""".trimIndent().let {
    // Windows process argument parsing can strip the shell's double quotes around filenames.
    "echo ${java.util.Base64.getEncoder().encodeToString(it.toByteArray())} | base64 -d | sh"
}

internal fun parseListing(lines: List<String>): DirectoryListing {
    val access = lines.filter { it.startsWith("A") && it.length >= 7 }
        .associate { it.substring(6) to it.substring(1, 5) }
    val current = access["."] ?: throw IOException("Cannot read folder permissions")
    val files = lines.filter { it.startsWith("M") }.mapNotNull { line ->
        val file = parseDeviceFile(line.substringAfter(' ')) ?: return@mapNotNull null
        val flags = access["./" + file.name] ?: return@mapNotNull null
        file.copy(access = flags.take(3), directory = file.directory || (file.link && flags.last() == 'd'),
            identity = line.substringBefore(' ').drop(1))
    }
    return DirectoryListing(current.take(3), files.sortedWith(compareBy({ !it.directory }, { it.name.lowercase() })))
}

suspend fun AdbClient.readDirectory(serial: String, dir: DeviceDir): DirectoryListing =
    withContext(Dispatchers.IO) {
        parseListing(output("-s", serial, "shell", "-T", dir.command(listingScript), timeout = 30000))
    }

suspend fun AdbClient.listDirectory(serial: String, dir: DeviceDir) = readDirectory(serial, dir).entries

internal suspend fun AdbClient.changeEntry(serial: String, dir: DeviceDir, entry: DeviceFile, newName: String?) {
    require(entry.editable && validLeaf(entry.name) && entry.identity.matches(Regex("[0-9]+:[0-9]+")))
    val source = quoted("./" + entry.name)
    val kind = if (entry.directory) "-d" else "-f"
    // A dialog can outlive a directory listing. Recheck the device and inode before
    // changing a name that may now belong to a different item.
    val verify = "test ! -L $source && test $kind $source && test \$(stat -c '%d:%i' $source) = '${entry.identity}'" +
        " || { echo 'Item changed. Refresh and try again.' >&2; exit 1; }"
    val action = if (newName == null) {
        if (entry.directory) "rm -r $source" else "rm $source"
    } else {
        require(validLeaf(newName) && '"' !in newName && newName != entry.name)
        val dest = quoted("./" + newName)
        "test ! -e $dest && test ! -L $dest || { echo 'Name already exists' >&2; exit 1; }; " +
            "mv -nT $source $dest && test ! -e $source"
    }
    output("-s", serial, "shell", "-T", dir.command("$verify; $action"), timeout = 120000)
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
