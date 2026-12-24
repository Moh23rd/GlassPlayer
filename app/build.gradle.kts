plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Optional release signing. Set these environment variables (for example from
// GitHub Actions secrets) to sign release builds with your own key:
//   GLASS_PLAYER_KEYSTORE          path to the .jks / .keystore file
//   GLASS_PLAYER_KEYSTORE_PASSWORD store password
//   GLASS_PLAYER_KEY_ALIAS         key alias
//   GLASS_PLAYER_KEY_PASSWORD      key password
// Without them, release builds are signed with the debug key, like Material Glass.
val releaseKeystore: String? = System.getenv("GLASS_PLAYER_KEYSTORE")?.takeIf { it.isNotBlank() }

android {
    namespace = "dev.moh23rd.glassplayer"
    // 37.1: Compose 1.13 (progressive blur) won't compile against less.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "dev.moh23rd.glassplayer"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("GLASS_PLAYER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("GLASS_PLAYER_KEY_ALIAS")
                keyPassword = System.getenv("GLASS_PLAYER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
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
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.material.kolor)
    implementation(libs.androidx.glance.appwidget)

    debugImplementation(libs.androidx.ui.tooling)
    testImplementation(libs.junit)
}
