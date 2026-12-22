plugins {
    alias(libs.plugins.otto.kmp.library)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            // Flow and CoroutineScope appear in these signatures and are not re-exported: a consumer
            // declares coroutines itself.
            dependencies {
                implementation(libs.kotlinx.coroutines.core)
            }
        }
    }
}
