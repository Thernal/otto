plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                // The contracts are not re-exported: an app that injects them depends on `api` itself.
                implementation(projects.core.navigation.api)
                implementation(projects.core.navigation.impl)
            }
        }
    }
}
