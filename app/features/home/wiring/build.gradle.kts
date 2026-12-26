plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.home.api)
                implementation(projects.features.home.impl)
                implementation(projects.features.otto.api)
                implementation(projects.features.people.api)
                implementation(projects.features.sessions.api)
                implementation(projects.features.asks.api)
                implementation(projects.features.commands.api)
                implementation(projects.core.storage.api)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
            }
        }
    }
}
