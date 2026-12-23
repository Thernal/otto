plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        jvmMain {
            dependencies {
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.core.designsystem.overlay.impl)
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
