// The Otto daemon on this computer, over its local socket (`protocol/local.md`): what a desktop reads where a phone
// reads Firebase. Only the desktop's source set has code — no phone reaches a daemon's socket.
plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        jvmMain {
            dependencies {
                implementation(projects.core.protocol)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}
