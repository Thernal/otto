plugins {
    alias(libs.plugins.otto.compose)
    alias(libs.plugins.otto.kmp.desktop)
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(projects.core.designsystem.foundation)
                implementation(projects.core.designsystem.overlay.api)
                implementation(libs.compose.material3)
                implementation(libs.kotlinx.collections.immutable)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.markdown.renderer)
                // The state glyphs and chevrons are drawn with it; a component takes its own icon as a value.
                implementation(libs.icons.lucide)
            }
        }
        jvmTest {
            dependencies {
                implementation(projects.core.designsystem.testing)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
