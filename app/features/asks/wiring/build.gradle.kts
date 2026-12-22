plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.asks.impl)
            implementation(projects.features.asks.api)
            implementation(projects.features.commands.api)
            implementation(projects.features.sessions.api)
            implementation(projects.core.firebase.database.api)
        }
        androidMain.dependencies {
            implementation(projects.core.firebase.messaging.api)
            implementation(projects.core.platform.api)
        }
    }
}
