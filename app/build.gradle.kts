plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * Release signing. By default every build (local and CI) uses the release key
 * committed in signing/release.p12, so each APK installs over the previous one
 * without anyone setting up secrets. The repository is public, which makes
 * this key public too: anyone could sign an APK that Android accepts as an
 * update. To switch to a private key, set the four SIGNING_* values as CI
 * secrets or in ~/.gradle/gradle.properties (see README → Signing); they take
 * priority over the committed key.
 */
fun signingValue(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val privateKeystore = signingValue("SIGNING_KEYSTORE_PATH")?.let { file(it) }?.takeIf { it.exists() }
val releaseKeystore = privateKeystore ?: rootProject.file("signing/release.p12")

android {
    namespace = "com.liquidglass.suite"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.liquidglass.suite"
        minSdk = 26
        targetSdk = 35
        versionCode = 25
        versionName = "1.22.1"
    }

    signingConfigs {
        create("release") {
            storeFile = releaseKeystore
            if (privateKeystore != null) {
                storePassword = signingValue("SIGNING_STORE_PASSWORD")
                keyAlias = signingValue("SIGNING_KEY_ALIAS")
                keyPassword = signingValue("SIGNING_KEY_PASSWORD")
            } else {
                // Public on purpose; see the comment at the top of this file.
                storePassword = "VQlrUj8fsT896TbKoDYLd3Vb"
                keyAlias = "island"
                keyPassword = "VQlrUj8fsT896TbKoDYLd3Vb"
            }
        }
    }

    buildTypes {
        release {
            // R8 stays off until a minified build has been tested on a device.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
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
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        checkDependencies = false
        textReport = true
        textOutput = file("stdout")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // On-device subject segmentation for the lock screen depth effect. The
    // Play-services build keeps the model out of the APK (it is fetched once).
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM tests (the Android stub only throws).
    testImplementation("org.json:json:20240303")
}
