plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.asks.api)
                implementation(projects.features.otto.api)
                implementation(projects.features.sessions.api)
                implementation(projects.features.commands.api)
                implementation(projects.core.domain)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.firebase.messaging.api)
                implementation(projects.core.protocol)
                implementation(libs.compose.components.resources)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        androidMain {
            dependencies {
                implementation(libs.androidx.core)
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
