plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.crash.api)
                implementation(projects.core.firebase.config.api)
                implementation(projects.core.firebase.config.impl)
                implementation(projects.core.firebase.messaging.api)
                implementation(projects.core.firebase.auth.api)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
