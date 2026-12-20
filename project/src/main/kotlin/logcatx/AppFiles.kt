package logcatx

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*

data class AppPermission(val name: String, val granted: Boolean?)

fun parsePermission(field: String): AppPermission? {
    if (field.length < 2) return null
    val granted = when (field.first()) {
        '+' -> true
        '-' -> false
        else -> null
    }
    return AppPermission(field.drop(1), granted)
}

internal fun InstalledApp.checkedPackage(): String {
    require(packageName.matches(Regex("[a-zA-Z0-9_][a-zA-Z0-9_.]*")) && userId >= 0)
    return packageName
}

// Older devices may not support the label helper. Avoid guessing grants from another profile.
suspend fun AdbClient.declaredPermissions(serial: String, app: InstalledApp): List<AppPermission> {
    val lines = output("-s", serial, "shell", "dumpsys", "package", app.checkedPackage())
    val start = lines.indexOfFirst { it.trim() == "requested permissions:" }
    if (start < 0) throw IOException("The device did not return a permission list")
    val indent = lines[start].takeWhile { it.isWhitespace() }.length
    return lines.drop(start + 1).takeWhile { it.takeWhile(Char::isWhitespace).length > indent }
        .map { AppPermission(it.trim().substringBefore(':'), null) }.distinct().sortedBy { it.name }
}

suspend fun AdbClient.apkPaths(serial: String, app: InstalledApp): List<String> {
    val paths = output("-s", serial, "shell", "pm", "path", "--user", app.userId.toString(), app.checkedPackage())
        .filter { it.startsWith("package:/") }.map { it.removePrefix("package:").trim() }.distinct()
    if (paths.isEmpty() || paths.any { !it.endsWith(".apk") }) throw IOException("No APK available to export")
    return paths
}

suspend fun AdbClient.exportApks(serial: String, paths: List<String>, target: File) =
    withContext(Dispatchers.IO) {
        require(paths.isNotEmpty())
        val parent = target.absoluteFile.parentFile.toPath()
        val staged = Files.createTempFile(parent, ".logcatx-", ".part")
        try {
            suspend fun pull(remote: String, local: File) {
                output("-s", serial, "pull", remote, local.absolutePath, timeout = 300000)
                ZipFile(local).use {
                    if (it.getEntry("AndroidManifest.xml") == null) throw IOException("Incomplete APK")
                }
            }
            if (paths.size == 1) {
                pull(paths.single(), staged.toFile())
            } else {
                val temp = Files.createTempFile(parent, ".logcatx-", ".apk")
                try {
                    ZipOutputStream(staged.toFile().outputStream().buffered()).use { zip ->
                        zip.setLevel(0)
                        for (path in paths) {
                            val name = path.substringAfterLast('/')
                            if (name.contains('\\') || name.contains(':')) throw IOException("Invalid split APK name")
                            pull(path, temp.toFile())
                            zip.putNextEntry(ZipEntry(name))
                            temp.toFile().inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                } finally {
                    Files.deleteIfExists(temp)
                }
            }
            ensureActive()
            Files.move(staged, target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            Unit
        } finally {
            Files.deleteIfExists(staged)
        }
    }

data class CacheLocation(
    val app: InstalledApp,
    val external: Boolean = false,
    val folders: List<String> = emptyList(),
) {
    val path: String get() {
        val root = if (external) "/storage/emulated/${app.userId}/Android/data" else "/data/user/${app.userId}"
        return (listOf(root, app.checkedPackage(), "cache") + folders).joinToString("/")
    }
    fun child(name: String): CacheLocation {
        require(name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\n' !in name)
        return copy(folders = folders + name)
    }
}


