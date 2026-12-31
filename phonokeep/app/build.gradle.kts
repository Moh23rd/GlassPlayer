plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Signing. Debug and release builds share the project's own key
// (keystore/phonokeep-release.jks) unless the optional environment variables below
// are set (for example from GitHub Actions secrets), which sign release builds
// with your own key instead:
//   PHONOKEEP_KEYSTORE          path to the .jks / .keystore file
//   PHONOKEEP_KEYSTORE_PASSWORD store password
//   PHONOKEEP_KEY_ALIAS         key alias
//   PHONOKEEP_KEY_PASSWORD      key password
//
// The project key is public and is kept in the repository on purpose: every
// build has the same signature, so a new build installs over the old one as an
// update. Debug and release builds use the same key for that reason.
val releaseKeystore: String? = System.getenv("PHONOKEEP_KEYSTORE")?.takeIf { it.isNotBlank() }

// The app's public name, from app.name in gradle.properties (the one place to change it).
// resValue makes it the app_name string resource (launcher label, shortcuts) and
// buildConfigField exposes it to the code as BuildConfig.APP_NAME (Brand.NAME).
val appName: String = providers.gradleProperty("app.name").get()
val appNameLiteral: String = appName.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "app.phonokeep.player"
    // 37.1: Compose 1.13 won't compile against less.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "app.phonokeep.player"
        minSdk = 34
        targetSdk = 37
        versionCode = 4
        versionName = "1.3"
        resValue("string", "app_name", appName)
        buildConfigField("String", "APP_NAME", "\"$appNameLiteral\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Two APKs from the same code, with the same applicationId and signature:
    // "modern" is the main build for Android 14 and newer; "compat" is the
    // second APK for phones on Android 11 to 13 (Android 12 and older read
    // songs from MediaStore with the storage permission), with the same behaviour.
    flavorDimensions += "android"
    productFlavors {
        create("modern") {
            dimension = "android"
        }
        create("compat") {
            dimension = "android"
            minSdk = 30
        }
    }

    // One APK per phone CPU type for each flavour: arm64-v8a (most phones) and
    // armeabi-v7a (older 32-bit phones). Flavours and splits combine, so a
    // release has four APKs with the same package and signature.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    signingConfigs {
        create("phonokeep") {
            storeFile = rootProject.file("keystore/phonokeep-release.jks")
            storePassword = "phonokeep-release"
            keyAlias = "phonokeep"
            keyPassword = "phonokeep-release"
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("PHONOKEEP_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PHONOKEEP_KEY_ALIAS")
                keyPassword = System.getenv("PHONOKEEP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // The same project key as release, so a debug build can replace a release
            // build (and the other way round) without uninstalling first.
            signingConfig = signingConfigs.getByName("phonokeep")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("phonokeep")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions {
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        // resValue("string", "app_name", ...) in defaultConfig needs this.
        resValues = true
    }
    bundle {
        // The app has its own language picker, so every language must stay in the base APK
        // (app bundles must not split by language).
        language {
            enableSplit = false
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.animation)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)

    // Compose UI tests that run on a device or emulator (connectedDebugAndroidTest).
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.androidx.ui.test.manifest)
}
