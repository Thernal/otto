plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.config.api)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        androidMain {
            dependencies {
                implementation(project.dependencies.platform(libs.firebase.bom))
                implementation(libs.firebase.config)
                implementation(libs.kotlinx.coroutines.play.services)
            }
        }
        iosMain {
            dependencies {
                implementation(projects.core.firebase.bridge)
            }
        }
    }
}
