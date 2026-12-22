import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
    alias(libs.plugins.mokkery)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.features.otto.api)
                implementation(projects.features.auth.api)
                implementation(projects.features.asks.api)
                implementation(projects.features.commands.api)
                implementation(projects.features.home.api)
                implementation(projects.features.sessions.api)
                implementation(projects.core.domain)
                implementation(projects.core.platform.api)
                implementation(projects.core.permissions.api)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.core.firebase.database.api)
                implementation(projects.core.storage.api)
                implementation(projects.core.protocol)
                implementation(libs.compose.components.resources)
                implementation(libs.navigation3.runtime)
                implementation(libs.navigationevent.compose)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)
                implementation(libs.room.runtime)
                implementation(libs.sqlite.bundled)
                implementation(libs.okio)
                implementation(libs.icons.lucide)
            }
        }
        androidMain {
            dependencies {
                implementation(libs.androidx.core)
                implementation(libs.androidx.activity.compose)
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
                implementation(projects.core.storage.testing)
                implementation(projects.core.firebase.database.testing)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

// The protocol's fixtures, as core/protocol keeps them: the digest of each card is checked against them.
val protocolFixtures: File = rootDir.resolve("../docs/protocol/fixtures").normalize()

tasks.withType<Test>().configureEach {
    inputs.dir(protocolFixtures).withPropertyName("protocolFixtures")
    systemProperty("protocol.fixtures", protocolFixtures.path)
}

// Room's schemas, for the migration tests: the desktop's reads a property, the simulator's a variable — simctl hands a
// test the ones prefixed SIMCTL_CHILD_.
val roomSchemas: File = projectDir.resolve("schemas")

tasks.withType<Test>().named { name -> name == "jvmTest" }.configureEach {
    inputs.dir(roomSchemas).withPropertyName("roomSchemas")
    systemProperty("otto.schemas", roomSchemas.path)
}

tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    inputs.dir(roomSchemas).withPropertyName("roomSchemas")
    environment("SIMCTL_CHILD_OTTO_SCHEMAS", roomSchemas.path)
}

// Room's compiler, once per target: KSP has no common pass that writes the `actual` constructors.
dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
}

room {
    schemaDirectory("$projectDir/schemas")
}

// The Markdown renderer is built for Java 21: a test that draws the chat needs it, as the desktop app does.
tasks.withType<Test>().named { name -> name == "jvmTest" }.configureEach {
    javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(21) }
}
