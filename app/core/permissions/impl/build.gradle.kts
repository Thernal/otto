plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.permissions.api)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.lifecycle.common)
                implementation(libs.lifecycle.runtime.compose)
            }
        }
        androidMain {
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core)
            }
        }
    }
}
