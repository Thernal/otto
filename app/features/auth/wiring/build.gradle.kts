plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.auth.api)
            implementation(projects.features.auth.impl)
            implementation(projects.core.platform.api)
            implementation(projects.core.presentation.api)
            implementation(projects.core.navigation.api)
            implementation(projects.core.storage.api)
            implementation(projects.core.firebase.database.api)
            implementation(projects.core.firebase.auth.api)
            implementation(projects.core.firebase.messaging.api)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.metrox.viewmodel)
        }
    }
}
