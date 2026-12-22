plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.injection)
}

// Non-production builds only: apps/otto/shared takes it with nonProductionImplementation, so neither
// this module nor the console reaches the prod binary. Not a `wiring` module, or the graph would take it
// for every flavor.
kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(libs.console.bundle.ui)
            }
        }
    }
}
