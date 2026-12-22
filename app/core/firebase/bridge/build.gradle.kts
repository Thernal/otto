plugins {
    alias(libs.plugins.otto.kmp.library)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.messaging.api)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
