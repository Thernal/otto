plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.people.api)
            implementation(projects.features.people.impl)
            implementation(projects.features.commands.api)
            implementation(projects.features.sessions.api)
            implementation(projects.core.presentation.api)
            implementation(projects.core.navigation.api)
            implementation(projects.core.firebase.database.api)
            implementation(projects.core.platform.api)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.metrox.viewmodel)
        }
    }
}
