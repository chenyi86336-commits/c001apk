import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val wearVersionName = "1.1.0"
val wearVersionCode = 2026122603

val wearKeystoreProps = Properties().apply {
    val file = rootProject.file("wear-key.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val wearStoreFilePath = System.getenv("WEAR_KEYSTORE")?.takeIf { it.isNotBlank() }
    ?: wearKeystoreProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
    ?: "wear-release.jks"
val wearStoreFile = file(wearStoreFilePath)
val wearStorePassword = System.getenv("WEAR_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: wearKeystoreProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
    ?: "c001apkwear"
val wearKeyAlias = System.getenv("WEAR_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    ?: wearKeystoreProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
    ?: "c001apk-wear"
val wearKeyPassword = System.getenv("WEAR_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: wearKeystoreProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
    ?: "c001apkwear"
val hasWearSigning = wearStoreFile.isFile && wearStorePassword.isNotEmpty() && wearKeyAlias.isNotEmpty() && wearKeyPassword.isNotEmpty()

android {
    namespace = "com.zailinn.c001apk.wear"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.zailinn.c001apk.wear"
        minSdk = 30
        targetSdk = 36
        versionCode = wearVersionCode
        versionName = wearVersionName

        ndk {
            abiFilters.add("armeabi-v7a")
        }
    }

    signingConfigs {
        if (hasWearSigning) {
            create("wearRelease") {
                storeFile = wearStoreFile
                storePassword = wearStorePassword
                keyAlias = wearKeyAlias
                keyPassword = wearKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // Keep R8 shrinking enabled with explicit keep rules for GeckoView and serialization
            // so the Wear APK stays lean in DEX/resources (especially material-icons-extended).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasWearSigning) signingConfigs.getByName("wearRelease") else signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // Compress large native GeckoView libs inside APK for much faster Wi-Fi ADB sideloading on Galaxy Watch 7.
        jniLibs.useLegacyPackaging = true
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.wear.compose.foundation.ExperimentalWearFoundationApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jsoup)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons)
    implementation("androidx.compose.animation:animation")

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.gif)

    // Bundled 32-bit ARMv7 GeckoView engine for standalone on-watch Yidun CAPTCHA
    // (Samsung Galaxy Watch 7 / Wear OS 5 does not ship Android System WebView).
    implementation(libs.geckoview.armv7)
}
