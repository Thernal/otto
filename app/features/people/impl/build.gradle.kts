plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.mokkery)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.people.api)
                implementation(projects.features.commands.api)
                implementation(projects.features.home.api)
                implementation(projects.features.sessions.api)
                implementation(projects.core.domain)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.protocol)
                implementation(projects.core.platform.api)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(libs.compose.components.resources)
                implementation(libs.navigation3.runtime)
                implementation(libs.navigation3.ui)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
                implementation(libs.icons.lucide)
                implementation(libs.okio)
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
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}
