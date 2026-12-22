plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.commands.impl)
            implementation(projects.features.commands.api)
            implementation(projects.features.auth.api)
            implementation(projects.core.firebase.database.api)
            implementation(projects.core.platform.api)
        }
    }
}
