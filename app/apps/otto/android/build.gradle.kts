import com.android.build.api.dsl.ApplicationExtension

plugins {
    alias(libs.plugins.otto.android.application)
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}

// Firebase is the builder's own: src/<flavor>/google-services.json, one app per flavor (config/firebase/README.md).
// Without one the app builds, and cannot sign in.
if (fileTree("src") { include("*/google-services.json") }.isEmpty) {
    logger.warn("No src/<flavor>/google-services.json: this build has no Firebase (config/firebase/README.md)")
} else {
    apply(plugin = libs.plugins.google.services.get().pluginId)
    apply(plugin = libs.plugins.firebase.crashlytics.get().pluginId)
}

dependencies {
    implementation(projects.apps.otto.shared)
    implementation(projects.core.platform.api)
    // The window goes by the theme the owner chose.
    implementation(projects.core.storage.api)
    // The activity hands a notification's link to the deep-link ingress.
    implementation(projects.core.navigation.api)
    // OttoGraph's supertype: reading one of its members needs it on the classpath.
    implementation(libs.metrox.viewmodel)
    // PushIntents: notification taps reach PushMessageStream.opened through the activity.
    implementation(projects.core.firebase.messaging.impl)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    // MainActivity is a FragmentActivity: the biometric prompt shows only on one.
    implementation(libs.androidx.fragment)
    implementation(libs.compose.runtime)
}

extensions.configure<ApplicationExtension> {
    defaultConfig {
        applicationId = "io.thernal.otto"
    }
}
