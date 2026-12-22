package io.thernal.otto.buildlogic.libraries

import io.thernal.otto.buildlogic.KOTLIN_JVM_PLUGIN
import io.thernal.otto.buildlogic.configureKotlinCompiler
import io.thernal.otto.buildlogic.intVersion
import io.thernal.otto.buildlogic.libs
import io.thernal.otto.buildlogic.library
import io.thernal.otto.buildlogic.quality.QualityConventionPlugin
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/**
 * A plain Kotlin/JVM module — build tooling, code generators, anything no platform ever runs. Shared
 * application code belongs in a multiplatform module ([KmpLibraryConventionPlugin]) instead.
 */
class KotlinLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(KOTLIN_JVM_PLUGIN)
        QualityConventionPlugin().apply(target)
        configureKotlinCompiler()

        val catalog = libs
        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(catalog.intVersion("jvm"))
        }
        dependencies {
            add("testImplementation", catalog.library("kotlin-test"))
        }
    }
}
