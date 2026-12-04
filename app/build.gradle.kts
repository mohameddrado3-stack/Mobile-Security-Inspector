plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningEnvironment = listOf(
    "MSI_KEYSTORE_PATH",
    "MSI_KEYSTORE_PASSWORD",
    "MSI_KEY_ALIAS",
    "MSI_KEY_PASSWORD"
).associateWith { providers.environmentVariable(it).orNull }

val configuredSigningValues = releaseSigningEnvironment.values.count { !it.isNullOrBlank() }
require(configuredSigningValues == 0 || configuredSigningValues == releaseSigningEnvironment.size) {
    "Release signing is partially configured. Provide all MSI signing environment variables."
}
val hasReleaseSigning = configuredSigningValues == releaseSigningEnvironment.size


android {
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    namespace = "com.msi.inspector"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.msi.inspector"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "1.1.0-dev"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseSigningEnvironment["MSI_KEYSTORE_PATH"]))
                storeType = "PKCS12"
                storePassword = requireNotNull(releaseSigningEnvironment["MSI_KEYSTORE_PASSWORD"])
                keyAlias = requireNotNull(releaseSigningEnvironment["MSI_KEY_ALIAS"])
                keyPassword = requireNotNull(releaseSigningEnvironment["MSI_KEY_PASSWORD"])
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
        }
        release {
            isDebuggable = false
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

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("com.google.zxing:core:3.5.4")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
