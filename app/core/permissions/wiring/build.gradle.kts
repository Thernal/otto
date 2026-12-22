plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.permissions.api)
                implementation(projects.core.permissions.impl)
            }
        }
    }
}
