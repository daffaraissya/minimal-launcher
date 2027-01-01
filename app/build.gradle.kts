plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.minimallauncher"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.daffaraissya.minimallauncher"
        minSdk = 26
        targetSdk = 36
        versionCode = build
        versionName = "1.0.$build"
    }
    // The real key lives in a GitHub secret, never in this repo. Without it, a throwaway key is used.
    val key = System.getenv("SIGNING_KEY_FILE")?.let(::file)?.takeIf { it.length() > 0 }
    if (key != null) signingConfigs.create("personal") {
        storeFile = key
        storePassword = "android"
        keyAlias = "launcher"
        keyPassword = "android"
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName(if (key != null) "personal" else "debug") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    testImplementation("junit:junit:4.13.2")
}
