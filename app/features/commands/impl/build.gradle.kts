plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.mokkery)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.commands.api)
                implementation(projects.features.sessions.api)
                implementation(projects.features.auth.api)
                implementation(projects.core.domain)
                implementation(projects.core.platform.api)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.protocol)
                implementation(libs.compose.components.resources)
                implementation(libs.navigation3.runtime)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.icons.lucide)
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
