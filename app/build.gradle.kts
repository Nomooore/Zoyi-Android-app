plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val appVersionCode = providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 16
val appVersionName = providers.gradleProperty("appVersionName").orNull ?: "0.1.0-alpha"
val alphaKeystoreFile = file("alpha-debug.jks")

android {
    namespace = "com.zoyi.openosc"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zoyi.openosc"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (alphaKeystoreFile.exists()) {
            create("alpha") {
                storeFile = alphaKeystoreFile
                storePassword = "android"
                keyAlias = "alpha"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            if (alphaKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("alpha")
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.kotlinx.coroutines-android)
    implementation(libs.okhttp)
    implementation(libs.usb.serial.android)
    debugImplementation(libs.androidx.ui.tooling)
}
