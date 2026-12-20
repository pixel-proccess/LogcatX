import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.security.MessageDigest

plugins {
    kotlin("jvm") version "2.3.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0"
    id("org.jetbrains.compose") version "1.10.0"
}

repositories {
    mavenCentral()
    google()
}

val dexCompiler by configurations.creating

val nativePlatform = when {
    System.getProperty("os.name").startsWith("Windows") -> "windows"
    System.getProperty("os.name").startsWith("Mac") -> "macosx"
    else -> "linux"
} + "-" + when (System.getProperty("os.arch")) {
    "aarch64", "arm64" -> "arm64"
    else -> "x86_64"
}

dependencies {
    dexCompiler("com.android.tools:r8:8.7.18") { isTransitive = false }
    implementation(compose.desktop.currentOs)
    implementation("org.bytedeco:ffmpeg:8.1.2-1.5.14")
    runtimeOnly("org.bytedeco:ffmpeg:8.1.2-1.5.14:$nativePlatform")
    runtimeOnly("org.bytedeco:javacpp:1.5.14:$nativePlatform")
    implementation("org.jetbrains.compose.material:material:1.10.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    testImplementation(kotlin("test-junit"))
}

val compileLabels by tasks.registering(JavaCompile::class) {
    source("src/device/java")
    classpath = files()
    destinationDirectory.set(layout.buildDirectory.dir("device/classes"))
    options.release.set(8)
    options.compilerArgs.add("-Xlint:-options")
}

val labelJar = layout.buildDirectory.file("device/logcatx-labels.jar")
val dexLabels by tasks.registering(JavaExec::class) {
    classpath = dexCompiler
    mainClass.set("com.android.tools.r8.D8")
    val helper = compileLabels.flatMap { it.destinationDirectory.file("AppLabels.class") }
    inputs.file(helper)
    outputs.file(labelJar)
    args("--min-api", "23", "--output", labelJar.get().asFile, helper.get().asFile)
}

tasks.processResources {
    from(dexLabels)
    val appVersion = project.version.toString()
    inputs.property("appVersion", appVersion)
    filesMatching("logcatx-version.txt") { expand("appVersion" to appVersion) }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
java { targetCompatibility = JavaVersion.VERSION_21 }
tasks.test {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    if (!System.getenv("LOGCATX_TEST_SERIAL").isNullOrBlank()) outputs.upToDateWhen { false }
}

compose.desktop {
    application {
        mainClass = "logcatx.MainKt"
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "Logcat X"
            packageVersion = project.version.toString()
            vendor = "WOIOIOW"
            description = "Standalone Android log viewer and device debugging tool"
            modules("java.prefs", "jdk.unsupported", "jdk.charsets", "jdk.crypto.ec")
            linux {
                packageName = "logcatx"
                shortcut = true
                debMaintainer = "pixel-proccess@users.noreply.github.com"
            }
            macOS {
                bundleID = "com.github.pixel-proccess.logcatx"
                // jpackage requires a positive major version for macOS bundles.
                // Keep the public version in About and in the release asset name.
                packageVersion = project.version.toString().removePrefix("0.")
            }
            windows {
                iconFile.set(project.file("packaging/logcatx.ico"))
                perUserInstall = true
                menu = true
                shortcut = true
                upgradeUuid = "e7937125-493b-44fc-9162-9c7ba2fd3999"
            }
        }
    }
}

val releaseVersion = project.version.toString()
val exeFolder = layout.buildDirectory.dir("compose/binaries/main/exe")
val releaseFolder = layout.projectDirectory.dir("../tmp/releases/v$releaseVersion")

tasks.register("windowsRelease") {
    group = "distribution"
    description = "Test and stage a Windows x64 installer and SHA-256 checksum for GitHub Releases"
    dependsOn("build", "packageExe")
    doLast {
        check(System.getProperty("os.arch") in setOf("amd64", "x86_64")) { "Use an x64 JDK" }
        val installer = exeFolder.get().file("Logcat X-$releaseVersion.exe").asFile
        val target = releaseFolder.file("LogcatX-$releaseVersion-windows-x64.exe").asFile
        installer.copyTo(target, overwrite = true)
        val digest = MessageDigest.getInstance("SHA-256")
        target.inputStream().buffered().use { stream ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        target.resolveSibling(target.name + ".sha256").writeText("$hash  ${target.name}\n")
        logger.lifecycle("Release files: ${target.parent}")
    }
}
