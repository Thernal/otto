plugins {
    alias(libs.plugins.otto.kmp.library)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.crash.api)
            }
        }
        androidMain {
            dependencies {
                implementation(project.dependencies.platform(libs.firebase.bom))
                implementation(libs.firebase.crashlytics)
            }
        }
        iosMain {
            dependencies {
                implementation(projects.core.firebase.bridge)
            }
        }
    }
}
