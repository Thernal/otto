import java.util.UUID
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Otto on a computer's desktop (macOS, Linux, Windows): the chat in a window behind a menu-bar or tray icon, over
// the local daemon's socket (on Windows the loopback link into WSL2).
// Self-contained: the app's features are Android and iOS only (Firebase SDKs), the daemon is the computer's Firebase client.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(projects.core.daemon)
    implementation(projects.core.protocol)
    implementation(projects.core.designsystem.foundation)
    implementation(projects.core.designsystem.components)
    implementation(projects.core.designsystem.overlay.api)
    implementation(projects.core.designsystem.overlay.impl)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.icons.lucide)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)
    implementation(libs.jediterm.core)
    implementation(libs.jediterm.ui)
    implementation(libs.pty4j)
    implementation(libs.jna)
    testImplementation(kotlin("test"))
}

val PACKAGING = listOf("Distributable", "package")

// `-Potto.instance=2` packages the app of a second Otto on the same computer (daemon/README.md): "Otto 2", an app of its
// own beside the first, over that one's daemon.
val instance = providers.gradleProperty("otto.instance").orNull?.takeIf(String::isNotEmpty)
val ownIcon = instance?.let { project.file("icons/otto-$it.icns") }?.takeIf(File::exists)

compose.desktop {
    application {
        mainClass = "io.thernal.otto.desktop.MainKt"
        instance?.let { jvmArgs("-Dotto.instance=$it") }
        // Homebrew's JDK cannot be packaged into the app, so packaging takes Temurin's, fetched when the computer has
        // none — and asked for only then.
        if (gradle.startParameter.taskNames.any { task -> PACKAGING.any { it in task } }) {
            val temurin = javaToolchains.launcherFor {
                languageVersion.set(JavaLanguageVersion.of(21))
                vendor.set(JvmVendorSpec.ADOPTIUM)
            }
            javaHome = temurin.get().metadata.installationPath.asFile.absolutePath
        }
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = instance?.let { "Otto $it" } ?: "Otto"
            packageVersion = "1.0.0"
            // The packaged runtime holds only these: the plugin's `suggestRuntimeModules`, and `jdk.crypto.ec` for the
            // desktop's EC key and HTTPS, which JDK 21 loads as a provider no analysis sees.
            modules("java.instrument", "java.net.http", "java.prefs", "jdk.crypto.ec", "jdk.httpserver", "jdk.management", "jdk.unsupported")
            macOS {
                bundleID = instance?.let { "io.thernal.otto-$it.desktop" } ?: "io.thernal.otto.desktop"
                // A regular app: a Dock icon and a Command+Tab entry, the launcher's ">_" mark on Otto's yellow.
                iconFile.set(ownIcon ?: project.file("icons/otto.icns"))
            }
            windows {
                iconFile.set(project.file("icons/otto.ico"))
                menu = true
                perUserInstall = true
                // Fixed for good: a newer Msi replaces the installed app by it.
                upgradeUuid = instance?.let { UUID.nameUUIDFromBytes("otto-$it".toByteArray()).toString() } ?: "6f1c6a52-3f0b-4d8e-9a53-2c7d41b0e9a4"
            }
            linux {
                // A Debian package's name is lower case.
                packageName = instance?.let { "otto-$it" } ?: "otto"
                iconFile.set(project.file("icons/otto.png"))
                shortcut = true
                debMaintainer = "Otto <noreply@thernal.io>"
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    // `OTTO_LIVE=1 ./gradlew :apps:desktop:test` also talks to the daemon running on this Mac.
    environment("OTTO_LIVE", System.getenv("OTTO_LIVE").orEmpty())
}
