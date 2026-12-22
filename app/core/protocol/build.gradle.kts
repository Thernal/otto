plugins {
    alias(libs.plugins.otto.kmp.library)
    // The desktop app decodes the same nodes.
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}

// The contract with the daemon, which its own tests read too.
val protocolFixtures: File = rootDir.resolve("../docs/protocol/fixtures").normalize()

tasks.withType<Test>().configureEach {
    inputs.dir(protocolFixtures).withPropertyName("protocolFixtures")
    systemProperty("protocol.fixtures", protocolFixtures.path)
}
