plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // Reads app/google-services.json (the Firebase project's public settings).
    id("com.google.gms.google-services")
}

// Permanent signing: the key is in signing/, locked by a password that only exists as the GitHub
// secret NGO_KEYSTORE_PASSWORD. Without it (or before the key exists) only debug builds are made.
val releasePassword: String? = System.getenv("NGO_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKey = rootProject.file("signing/ngo-release.jks")

// Each GitHub build gets a higher number, so a newer build always installs over an older one.
val buildNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "mv.mns.ngo"
    compileSdk = 36

    defaultConfig {
        // Permanent: Android identifies the app by this. Never change it.
        applicationId = "mv.mns.ngo"
        minSdk = 24
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
    }

    signingConfigs {
        if (releasePassword != null && releaseKey.exists()) {
            create("release") {
                storeFile = releaseKey
                storeType = "PKCS12"
                storePassword = releasePassword
                keyAlias = "ngo"
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        release {
            // R8 shrinks and obfuscates the code, which also makes reverse engineering harder.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Lets Android 13+ list the app's languages in the phone's own language settings.
    androidResources {
        generateLocaleConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.00")
    implementation(composeBom)
    testImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    // Which way up a photo was taken (members' photos, 2026-12-18): camera pictures are often stored sideways.
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // AppCompat provides in-app language switching on Android versions older than 13.
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    // Firebase: sign-in, the database and notifications (Cloud Messaging).
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    // Notifications are handed to Android's background work, which keeps going after the app closes and tries again.
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // Reading receipts on the phone (owner, 2026-11-10): Google's text recognition from Google Play services, so the
    // app grows by a few hundred KB instead of the 4 MB of a built-in model; it works offline once on the phone.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    // Google's current way to sign in with a Google account (the account picker sheet).
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Gives screen tests an empty activity to host each screen.
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
}

// A failing test says what it expected and what it found in the build's log, so a failure on GitHub is understood there.
tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
