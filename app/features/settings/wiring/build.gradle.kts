plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.settings.api)
            implementation(projects.features.settings.impl)
            implementation(projects.features.auth.api)
            implementation(projects.features.commands.api)
            implementation(projects.features.otto.api)
            implementation(projects.features.people.api)
            implementation(projects.core.presentation.api)
            implementation(projects.core.navigation.api)
            implementation(projects.core.firebase.database.api)
            implementation(projects.core.storage.api)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.metrox.viewmodel)
        }
    }
}
