import org.jetbrains.kotlin.gradle.dsl.JvmTarget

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

dependencies {
    dexCompiler("com.android.tools:r8:8.7.18") { isTransitive = false }
    implementation(compose.desktop.currentOs)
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
    }
}
