plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.mokkery)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.auth.api)
                implementation(projects.features.home.api)
                implementation(projects.core.domain)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.core.permissions.api)
                implementation(projects.core.storage.api)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.protocol)
                implementation(projects.core.firebase.auth.api)
                implementation(projects.core.firebase.messaging.api)
                implementation(libs.compose.components.resources)
                implementation(libs.navigation3.runtime)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.okio)
                implementation(libs.icons.lucide)
            }
        }
        jvmTest {
            dependencies {
                implementation(projects.core.designsystem.testing)
                implementation(compose.desktop.currentOs)
            }
        }
        commonTest {
            dependencies {
                implementation(projects.core.testing)
                implementation(projects.core.navigation.impl)
                implementation(projects.core.firebase.database.testing)
                implementation(projects.core.firebase.testing)
                implementation(projects.core.storage.testing)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
        androidMain {
            dependencies {
                implementation(project.dependencies.platform(libs.firebase.bom))
                implementation(libs.firebase.auth)
                implementation(libs.androidx.core)
                implementation(libs.androidx.camera.camera2)
                implementation(libs.androidx.camera.view)
                implementation(libs.androidx.camera.mlkit.vision)
                implementation(libs.google.mlkit.barcode.scanning)
                implementation(libs.lifecycle.runtime.compose)
            }
        }
    }
}

// The protocol's fixtures: the key id of each Mac's keys is checked against them.
val protocolFixtures: File = rootDir.resolve("../docs/protocol/fixtures").normalize()

tasks.withType<Test>().configureEach {
    inputs.dir(protocolFixtures).withPropertyName("protocolFixtures")
    systemProperty("protocol.fixtures", protocolFixtures.path)
}
