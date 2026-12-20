package logcatx

import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.*
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

internal enum class AdbPlatform(val folder: String, val binary: String) {
    WINDOWS("windows", "adb.exe"), LINUX("linux", "adb"), MACOS("macos", "adb");

    companion object {
        fun current(os: String = System.getProperty("os.name"), arch: String = System.getProperty("os.arch")) = when {
            os.startsWith("Windows") -> WINDOWS
            os.startsWith("Mac") -> MACOS
            os.startsWith("Linux") && arch in setOf("amd64", "x86_64") -> LINUX
            else -> null
        }
    }
}

private fun AdbPlatform.cacheRoot(): File {
    val home = File(System.getProperty("user.home"))
    val base = when (this) {
        AdbPlatform.WINDOWS -> System.getenv("LOCALAPPDATA")?.let(::File) ?: home.resolve("AppData/Local")
        AdbPlatform.MACOS -> home.resolve("Library/Caches")
        AdbPlatform.LINUX -> System.getenv("XDG_CACHE_HOME")?.let(::File)?.takeIf { it.isAbsolute }
            ?: home.resolve(".cache")
    }
    return base.resolve("LogcatX/adb")
}

private fun File.matchesHash(expected: String): Boolean {
    if (!Files.isRegularFile(toPath(), NOFOLLOW_LINKS)) return false
    val digest = MessageDigest.getInstance("SHA-256")
    DigestInputStream(inputStream(), digest).use { it.transferTo(OutputStream.nullOutputStream()) }
    return digest.digest().toHexString() == expected
}

private fun resource(name: String) = AdbPlatform::class.java.getResourceAsStream("/adb/$name")
    ?: throw IOException("Missing bundled ADB resource: $name")

// Validate on first use in each process. Publish complete files only, with the executable last.
@Synchronized
internal fun AdbPlatform.install(root: File = cacheRoot()): File {
    val hashes = resource("SHA256SUMS").bufferedReader().useLines { lines ->
        lines.map { it.split("  ", limit = 2) }.filter { it[1].startsWith("$folder/") }
            .associate { it[1].substringAfter('/') to it[0] }
    }
    val dir = root.resolve("37.0.3/$folder")
    val executable = dir.resolve(binary)
    val expected = hashes.keys.map { dir.resolve(it) }
    if (binary !in hashes || hashes.keys.any { !it.matches(Regex("[a-zA-Z0-9_.]+")) || it == ".." })
        throw IOException("Invalid bundled ADB manifest")
    Files.createDirectories(dir.toPath())
    val missing = expected.filterNot { it.matchesHash(hashes.getValue(it.name)) }.toMutableSet()
    if (missing.isNotEmpty()) ZipInputStream(resource("$folder.zip").buffered()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            val target = missing.firstOrNull { it.name == entry.name } ?: continue
            val temp = Files.createTempFile(dir.toPath(), ".adb-", ".part")
            try {
                Files.newOutputStream(temp).use { zip.copyTo(it) }
                if (!temp.toFile().matchesHash(hashes.getValue(entry.name))) throw IOException("Invalid ADB checksum")
                Files.move(temp, target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                missing.remove(target)
            } finally {
                Files.deleteIfExists(temp)
            }
        }
    }
    if (missing.isNotEmpty()) throw IOException("Incomplete ADB bundle")
    if (!executable.canExecute() && !executable.setExecutable(true, true))
        throw IOException("Cannot enable ADB execution")
    return executable
}

// Cache only the verified fallback. A newly configured external ADB still takes
// precedence the next time the connection monitor resolves its executable.
private var installed: File? = null

@Synchronized
internal fun resolveAdb(candidates: List<File>, fallback: () -> File? = {
    installed?.takeIf { it.isFile && it.canExecute() } ?: AdbPlatform.current()?.install()?.also { installed = it }
}): String? {
    val external = candidates.firstOrNull { it.isFile && it.canExecute() }
    return (external ?: fallback())?.absolutePath
}
