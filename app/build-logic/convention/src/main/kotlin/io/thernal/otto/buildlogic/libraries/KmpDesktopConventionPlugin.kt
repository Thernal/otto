package io.thernal.otto.buildlogic.libraries

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * The desktop, a JVM target named `jvm` (`jvmMain`, `jvmTest`), on top of `kmp.library`: for a module that a
 * Compose Desktop application runs. A module takes it by name, as it takes Compose, so one with Android or iOS
 * code (an SDK of theirs, an `expect` with only their `actual`s) never breaks the build before it has a
 * desktop `actual` — and an application that has no desktop never compiles one. `commonTest` runs on it too.
 */
class KmpDesktopConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("io.thernal.otto.kmp.library")
        extensions.configure<KotlinMultiplatformExtension> {
            jvm()
        }
    }
}
