plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.injection)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.config.api)
                implementation(projects.core.firebase.config.impl)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
