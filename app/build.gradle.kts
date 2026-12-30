import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// The key that signs the app for Google Play stays outside the project, so it can never be pushed. See docs/GOOGLE_PLAY.md.
val signing = Properties().apply {
    val file = File(System.getProperty("user.home"), ".carangels/signing.properties")
    if (file.exists()) file.inputStream().use(::load)
}

// Google Play splits a bundle itself, and the build tools refuse to do both at once (issuetracker.google.com/402800800).
val buildsBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }

android {
    namespace = "com.carangels.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.carangels.app"
        // 31 is the first version that reports the chip model, which NPU support depends on.
        minSdk = 31
        targetSdk = 36
        versionCode = 10
        versionName = "0.9.0"
        // Every phone this app can run on has this processor type. Only emulators and some Chromebooks need x86_64.
        if (buildsBundle) ndk { abiFilters += "arm64-v8a" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The public key of the app in Play Console. Purchases are checked with it.
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"${signing.getProperty("playLicenseKey", "")}\"")
    }

    signingConfigs {
        if (signing.containsKey("storeFile")) {
            create("release") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // The languages of AppLanguage. Texts of libraries in other languages are left out of the app.
        localeFilters += listOf("en", "fr", "es", "it", "de")
        // Lists them in the phone's settings too (Android 13 and later). See res/resources.properties.
        generateLocaleConfig = true
    }

    // Google Play must deliver every language, because the owner can choose one the phone does not use.
    bundle { language { enableSplit = false } }

    // One APK for phones (with the large Qualcomm NPU libraries) and a light one for the emulator.
    splits {
        abi {
            isEnable = !buildsBundle
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        jniLibs {
            // The NPU driver opens its libraries by file path, so they must be extracted at install.
            useLegacyPackaging = true
            // Hexagon generations older than Snapdragon 8 Gen 2 are too weak for an LLM.
            excludes += listOf(
                "**/libQnnDsp*.so",
                "**/libQnnGpu.so",
                "**/libQnnHtpV68*.so",
                "**/libQnnHtpV69*.so",
            )
        }
    }

    buildTypes {
        debug {
            // The test user is premium: every option in the store is unlocked.
            buildConfigField("boolean", "PREMIUM_TEST_USER", "true")
        }
        release {
            buildConfigField("boolean", "PREMIUM_TEST_USER", "false")
            // Without the key the build still works, but the result is not signed.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Old database versions, for the upgrade tests.
    sourceSets.getByName("androidTest").assets.directories.add("$projectDir/schemas")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.coil.compose)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    // Reads the owner's documents on the phone: text from PDFs, and OCR for scans and photos.
    implementation(libs.pdfbox)
    implementation(libs.mlkit.text)
    // Scans bills with the camera. Google Play services bring the screen for it, so the app needs no camera permission.
    implementation(libs.mlkit.scanner)

    // Reads web pages for web research and website scans.
    implementation(libs.jsoup)

    // Payments. Google takes the money and tells the app what was bought.
    implementation(libs.billing)

    // On-device LLM runtime (CPU and GPU), plus the Qualcomm NPU libraries (arm64 only).
    implementation(libs.litertlm)
    implementation(libs.litert.npu.qualcomm)
    implementation(libs.qualcomm.qnn.runtime)

    testImplementation(libs.junit)
    // Android brings its own copy of this, but not to tests on the computer.
    testImplementation(libs.json)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
    // Tests run with the app's libraries, and Room's migration helper needs a newer one than the app brings.
    implementation(platform(libs.kotlinx.serialization.bom))
}
