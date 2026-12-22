plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.crash.api)
                implementation(projects.core.firebase.crash.impl)
            }
        }
    }
}
