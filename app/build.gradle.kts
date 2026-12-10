plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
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
val playPrivateKeystore = signingValue("PLAY_SIGNING_KEYSTORE_PATH")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "com.liquidglass.suite"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.liquidglass.suite"
        minSdk = 26
        targetSdk = 35
        versionCode = 82
        versionName = "1.77"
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
        if (playPrivateKeystore != null) {
            create("playRelease") {
                storeFile = playPrivateKeystore
                storePassword = signingValue("PLAY_SIGNING_STORE_PASSWORD")
                keyAlias = signingValue("PLAY_SIGNING_KEY_ALIAS")
                keyPassword = signingValue("PLAY_SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 shrinks and obfuscates the release APK. The keep rules it needs
            // (ML Kit loads its model classes by name, enums are read back from
            // JSON by name) live in proguard-rules.pro. If a release ever
            // misbehaves in a way debug does not, this line is the first thing to
            // flip back while the missing rule is found.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        // Direct GitHub APK distribution for sideloaded users (keeps AppUpdater,
        // SwitchService, WRITE_SECURE_SETTINGS, and all sideload-only features).
        create("direct") {
            dimension = "distribution"
            buildConfigField("boolean", "PLAY_STORE", "false")
        }
        // Google Play Store distribution (strips self-updater, QUERY_ALL_PACKAGES,
        // WRITE_SECURE_SETTINGS, PACKAGE_USAGE_STATS, SwitchService, and
        // Accessibility screenshot capture, adds prominent disclosure + privacy policy).
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "PLAY_STORE", "true")
            if (playPrivateKeystore != null) {
                signingConfig = signingConfigs.getByName("playRelease")
            }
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
    // Versions come from gradle/libs.versions.toml; Dependabot keeps it current.
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    // On-device subject segmentation for the lock screen depth effect. The
    // Play-services build keeps the model out of the APK (it is fetched once).
    implementation(libs.mlkit.subject.segmentation)

    testImplementation(libs.junit)
    // Real org.json for JVM tests (the Android stub only throws).
    testImplementation(libs.org.json)
}
