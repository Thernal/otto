plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.navigation.api)
                implementation(projects.core.navigation.impl)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.navigation3.runtime)
            }
        }
    }
}
