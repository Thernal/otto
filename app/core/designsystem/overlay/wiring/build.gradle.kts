plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.core.designsystem.overlay.impl)
            }
        }
    }
}
