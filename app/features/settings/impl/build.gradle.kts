plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.mokkery)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.settings.api)
                implementation(projects.features.auth.api)
                implementation(projects.features.commands.api)
                implementation(projects.features.otto.api)
                implementation(projects.features.people.api)
                implementation(projects.core.domain)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.protocol)
                implementation(projects.core.storage.api)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(libs.compose.components.resources)
                implementation(libs.navigation3.runtime)
                implementation(libs.navigation3.ui)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.serialization.json)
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
