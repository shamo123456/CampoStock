import groovy.json.JsonOutput
import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktlint)
}

val supabaseUrl = providers.environmentVariable("CAMPOSTOCK_SUPABASE_URL").orElse("").get().trim()
val supabasePublishableKey =
    providers.environmentVariable("CAMPOSTOCK_SUPABASE_PUBLISHABLE_KEY").orElse("").get().trim()
val supabaseCertificatePins =
    providers.environmentVariable("CAMPOSTOCK_SUPABASE_CERTIFICATE_PINS").orElse("").get().trim()

require(
    supabasePublishableKey.isEmpty() ||
        supabasePublishableKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))
) {
    "CAMPOSTOCK_SUPABASE_PUBLISHABLE_KEY debe contener una clave publishable de Supabase."
}
if (supabaseUrl.isNotEmpty()) {
    val endpoint = runCatching { URI(supabaseUrl) }.getOrNull()
    require(
        endpoint != null &&
            endpoint.scheme == "https" &&
            endpoint.host != null &&
            endpoint.rawUserInfo == null &&
            endpoint.rawQuery == null &&
            endpoint.rawFragment == null &&
            endpoint.rawPath in listOf("", "/")
    ) {
        "CAMPOSTOCK_SUPABASE_URL debe contener la URL HTTPS raíz del proyecto."
    }
}
require(
    supabaseCertificatePins.isEmpty() ||
        supabaseCertificatePins.split(',').all {
            it.trim().matches(Regex("sha256/[A-Za-z0-9+/]{43}="))
        }
) {
    "CAMPOSTOCK_SUPABASE_CERTIFICATE_PINS debe contener huellas SHA-256 SPKI."
}

android {
    namespace = "com.campostock.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.campostock.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_URL", JsonOutput.toJson(supabaseUrl))
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            JsonOutput.toJson(supabasePublishableKey)
        )
        buildConfigField(
            "String",
            "SUPABASE_CERTIFICATE_PINS",
            JsonOutput.toJson(supabaseCertificatePins)
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

val releaseStoreFile = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasReleaseSigning =
    listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
        .all { !it.isNullOrBlank() }

android {
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        getByName("release") {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
}

dependencies {

    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":core:ui"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:catalog"))
    implementation(project(":feature:orders"))

    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.work.ktx)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.kotlinx.serialization.core)
    coreLibraryDesugaring(libs.android.desugar)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
