plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.navigation.api)
                implementation(libs.navigation3.runtime)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
