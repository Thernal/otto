plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.storage.api)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.datastore.preferences.core)
                implementation(libs.okio)
            }
        }
        commonTest {
            dependencies {
                implementation(projects.core.storage.testing)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}
