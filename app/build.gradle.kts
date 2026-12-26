import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.aevonex.stashio"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aevonex.stashio"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.1.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Google Drive backups need an OAuth client id of type "Android" made in Google Cloud (see docs/DRIVE.md).
        // Pass it with -Pstashio.googleClientId=... or in gradle.properties. Empty leaves the Drive option switched off.
        val googleClientId = (project.findProperty("stashio.googleClientId") as String?)?.trim().orEmpty()
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$googleClientId\"")
        val redirectScheme = if (googleClientId.endsWith(".apps.googleusercontent.com"))
            "com.googleusercontent.apps." + googleClientId.removeSuffix(".apps.googleusercontent.com") else "stashio.drive.off"
        manifestPlaceholders["appAuthRedirectScheme"] = redirectScheme
    }
    // Release signing reads keystore.properties (never committed). Without it the release build stays unsigned,
    // which is what F-Droid and anyone building from source get.
    val signingProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    signingConfigs {
        if (signingProps.isNotEmpty()) create("release") {
            storeFile = file(signingProps.getProperty("storeFile")); storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias"); keyPassword = signingProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (signingProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // No dependency metadata blob in the APK (F-Droid / privacy / reproducibility).
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

// Room writes its schema as JSON so any future change is reviewed as a diff.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(libs.appauth)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.coroutines.android)
    implementation(libs.bouncycastle.bcprov)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)
    implementation(libs.androidx.sqlite)
    testImplementation(libs.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.coroutines.android)
}
