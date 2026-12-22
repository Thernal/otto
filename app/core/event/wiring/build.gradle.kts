plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.event.api)
                implementation(projects.core.event.impl)
            }
        }
    }
}
