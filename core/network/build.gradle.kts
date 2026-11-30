plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "com.campostock.network"
    compileSdk = 36

    defaultConfig { minSdk = 24 }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
}

dependencies {
    api(project(":core:domain"))
    api(project(":core:security"))
    api(libs.square.okhttp)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.square.retrofit.core)
    implementation(libs.square.retrofit.gson)
    testImplementation(libs.junit)
    testImplementation(libs.square.mockwebserver)
}
