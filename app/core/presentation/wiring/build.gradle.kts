plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.domain)
                implementation(projects.core.presentation.api)
                implementation(projects.core.presentation.impl)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
            }
        }
    }
}
