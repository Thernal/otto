import io.thernal.otto.buildlogic.flavor.nonProductionImplementation
import io.thernal.otto.buildlogic.flavor.productionImplementation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.graph)
}

kotlin {
    // The one framework Xcode links. A module Swift must see (a bridge contract) is added with
    // `export(...)` here and `api(...)` in iosMain.
    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            binaryOption("bundleId", "io.thernal.otto.composeapp")
            // firebase-kit: the Swift bridges implement its protocols.
            export(projects.core.firebase.bridge)
        }
    }

    sourceSets {
        commonMain {
            dependencies {
                // What this module's own code names; every wiring module joins the graph by itself
                // (build-kit's graph plugin).
                implementation(projects.core.platform.api)
                implementation(projects.core.storage.api)
                implementation(projects.core.domain)
                implementation(projects.core.presentation.api)
                implementation(projects.core.navigation.api)
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.components)
                implementation(projects.core.designsystem.overlay.api)
                implementation(projects.features.home.api)
                implementation(libs.navigation3.runtime)
                implementation(libs.lifecycle.viewmodel)
                implementation(libs.metrox.viewmodel)
                implementation(libs.metrox.viewmodel.compose)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.collections.immutable)
                // The debug console (Thernal/console) and core/console's observers outside production; in
                // production only its no-op ConsoleProvider, so the prod binary carries neither.
                nonProductionImplementation(libs.console.bundle.ui)
                nonProductionImplementation(projects.core.console)
                productionImplementation(libs.console.ui.noop)
            }
        }
        iosMain {
            dependencies {
                api(projects.core.firebase.bridge)
            }
        }
    }
}
