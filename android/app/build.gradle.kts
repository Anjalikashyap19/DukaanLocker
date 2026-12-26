import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
}

// Toggle between local and production backend via LOCAL_BACKEND in local.properties
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val localBackend = localProps.getProperty("LOCAL_BACKEND", "false").toBoolean()
val localBaseUrl = "http://10.176.2.52:8081/"
val prodBaseUrl = "https://api.dukaanlocker.iadv.cloud/"
// Retrofit primary base: local when LOCAL_BACKEND=true, otherwise production.
// LOCAL_FAILOVER_ENABLED lets the app retry against production when local is down.
// NOTE: only DEBUG builds honor local.properties. RELEASE always uses production.
val baseUrl = if (localBackend) localBaseUrl else prodBaseUrl

// Release signing credentials — local keystore.properties (NEVER committed to git).
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val releaseStoreFile = keystoreProps.getProperty("storeFile")
val hasReleaseSigning = releaseStoreFile != null
if (!hasReleaseSigning) {
    logger.warn("WARNING: keystore.properties/storeFile not found — release build will be UNSIGNED.")
}

android {
    namespace = "com.iadv.dukaanlocker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.iadv.dukaanlocker"
        minSdk = 24
        targetSdk = 36
        versionCode = 11
        versionName = "1.2.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 16 KB page alignment — only ship the ABIs you actually need
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "BASE_URL", "\"$baseUrl\"")
            buildConfigField("String", "LOCAL_BASE_URL", "\"$localBaseUrl\"")
            buildConfigField("String", "PROD_BASE_URL", "\"$prodBaseUrl\"")
            buildConfigField("boolean", "LOCAL_FAILOVER_ENABLED", localBackend.toString())
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"733563364874-v71tsg3phavb9b12oiu7vjhjnjtv8qg1.apps.googleusercontent.com\"")
            isMinifyEnabled = false
        }
        release {
            // RELEASE IS ALWAYS PRODUCTION: never reads LOCAL_BACKEND from local.properties.
            buildConfigField("String", "BASE_URL", "\"$prodBaseUrl\"")
            buildConfigField("String", "LOCAL_BASE_URL", "\"$localBaseUrl\"")
            buildConfigField("String", "PROD_BASE_URL", "\"$prodBaseUrl\"")
            buildConfigField("boolean", "LOCAL_FAILOVER_ENABLED", "false")
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"733563364874-v71tsg3phavb9b12oiu7vjhjnjtv8qg1.apps.googleusercontent.com\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    bundle {
        language {
            enableSplit = false
        }
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin {
        jvmToolchain(21)
    }

    // JNI libs extracted to disk for backward compatibility (Android 12 and below)
    // On Android 15+ with 16KB page size, Google Play enforces alignment at upload time
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            // Exclude dump_syms native binaries from Firebase Crashlytics buildtools
            // These cause 16KB alignment warnings and are not needed at runtime
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt"
            )
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugar.jdk.libs)

    implementation(platform("com.google.firebase:firebase-bom:34.17.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-messaging")
    
    // Google Sign-In
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    
    // Biometric Authentication
    implementation("androidx.biometric:biometric:1.2.0-alpha05")

    // Splash Screen (system splash for Android 12+ and unified splash on older versions)
    implementation(libs.androidx.core.splashscreen)
    
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    // Build-time only: used for mapping file upload, not needed at runtime
    compileOnly(libs.firebase.crashlytics.buildtools)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)
    implementation(libs.coil.compose)

    // Material Components & AppCompat (Required by Easebuzz SDK AAR layouts)
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.appcompat:appcompat:1.7.0")

    // Encrypted storage for auth tokens
    implementation(libs.androidx.security.crypto)
    // Easebuzz Android SDK v2 (official Maven artifact)
    implementation("in.easebuzz:android-v2:1.0.11")

    // ViewModel + Navigation
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
