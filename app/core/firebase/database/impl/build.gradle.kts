plugins {
    alias(libs.plugins.otto.kmp.library)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.firebase.database.api)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        androidMain {
            dependencies {
                implementation(project.dependencies.platform(libs.firebase.bom))
                implementation(libs.firebase.database)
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
