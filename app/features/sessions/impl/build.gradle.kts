plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.mokkery)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.sessions.api)
                implementation(projects.features.otto.api)
                implementation(projects.features.commands.api)
                implementation(projects.features.asks.api)
                implementation(projects.features.auth.api)
                implementation(projects.core.domain)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.core.permissions.api)
                implementation(projects.core.platform.api)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.storage.api)
                implementation(projects.core.protocol)
                implementation(libs.compose.components.resources)
                implementation(libs.navigation3.runtime)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.okio)
                implementation(libs.kotlinx.datetime)
                implementation(libs.icons.lucide)
            }
        }
        jvmTest {
            dependencies {
                implementation(projects.core.designsystem.testing)
                implementation(compose.desktop.currentOs)
            }
        }
        commonTest {
            dependencies {
                implementation(projects.core.testing)
                implementation(projects.core.firebase.database.testing)
                implementation(projects.core.storage.testing)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

// The Markdown renderer is built for Java 21: a test that draws a chat needs it, as the desktop app does.
tasks.withType<Test>().named { name -> name == "jvmTest" }.configureEach {
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(21) }
}
