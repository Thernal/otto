plugins {
    `kotlin-dsl`
}

group = "io.thernal.otto.buildlogic"

kotlin {
    jvmToolchain(libs.versions.jvm.get().toInt())
}

// compileOnly for every plugin the application's root build declares `apply false`: the plugin is
// already on the consuming build's classpath, and these entries only supply the DSL types the
// conventions configure. A second copy here would load the plugin twice.
dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.gradle.plugin)
    compileOnly(libs.compose.compiler.gradle.plugin)
    compileOnly(libs.dependency.analysis.gradle.plugin)
    // implementation, not compileOnly: Detekt is applied by a convention rather than declared in the
    // application's root build, so it has to travel with build-logic.
    implementation(libs.detekt.gradle.plugin)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit4)
}

gradlePlugin {
    plugins {
        register("kmpLibrary") {
            id = "io.thernal.otto.kmp.library"
            implementationClass = "io.thernal.otto.buildlogic.libraries.KmpLibraryConventionPlugin"
        }
        register("kmpDesktop") {
            id = "io.thernal.otto.kmp.desktop"
            implementationClass = "io.thernal.otto.buildlogic.libraries.KmpDesktopConventionPlugin"
        }
        register("compose") {
            id = "io.thernal.otto.compose"
            implementationClass = "io.thernal.otto.buildlogic.compose.ComposeConventionPlugin"
        }
        register("injection") {
            id = "io.thernal.otto.injection"
            implementationClass = "io.thernal.otto.buildlogic.injection.InjectionConventionPlugin"
        }
        register("androidLibrary") {
            id = "io.thernal.otto.android.library"
            implementationClass = "io.thernal.otto.buildlogic.libraries.AndroidLibraryConventionPlugin"
        }
        register("kotlinLibrary") {
            id = "io.thernal.otto.kotlin.library"
            implementationClass = "io.thernal.otto.buildlogic.libraries.KotlinLibraryConventionPlugin"
        }
        register("androidApplication") {
            id = "io.thernal.otto.android.application"
            implementationClass = "io.thernal.otto.buildlogic.application.AndroidApplicationConventionPlugin"
        }
        register("environment") {
            id = "io.thernal.otto.environment"
            implementationClass = "io.thernal.otto.buildlogic.environment.EnvironmentConventionPlugin"
        }
        register("detekt") {
            id = "io.thernal.otto.detekt"
            implementationClass = "io.thernal.otto.buildlogic.quality.DetektPipelinePlugin"
        }
        register("graph") {
            id = "io.thernal.otto.graph"
            implementationClass = "io.thernal.otto.buildlogic.injection.GraphConventionPlugin"
        }
        register("modules") {
            id = "io.thernal.otto.modules"
            implementationClass = "io.thernal.otto.buildlogic.modules.ModulesConventionPlugin"
        }
    }
}
