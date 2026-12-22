plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.messaging.api)
                implementation(projects.core.firebase.messaging.impl)
            }
        }
    }
}
