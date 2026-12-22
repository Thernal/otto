plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.designsystem.overlay.api)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
