plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val browserApiToken = providers.gradleProperty("INFOAND_BROWSER_API_TOKEN")
    .orElse(providers.environmentVariable("INFOAND_BROWSER_API_TOKEN"))
    .orNull
    ?.takeIf { it.isNotBlank() }
    ?: error("INFOAND_BROWSER_API_TOKEN ausente. Configure o secret em Settings > Secrets and variables > Actions.")
val escapedBrowserApiToken = browserApiToken.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    buildFeatures { buildConfig = true }
    namespace = "br.com.infoand.browser"
    compileSdk = 35
    defaultConfig {
        applicationId = "br.com.infoand.browser.aosp"
        minSdk = 23
        targetSdk = 28
        versionCode = 2
        versionName = "2.0.0-aosp"
        buildConfigField("String", "INFOAND_BROWSER_API_TOKEN", "\"$escapedBrowserApiToken\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
