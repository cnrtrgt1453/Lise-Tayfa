import java.io.FileInputStream
import java.util.Properties

val keyPropertiesFile = rootProject.file("key.properties")
val keyProperties = Properties()
if (keyPropertiesFile.exists()) {
    keyProperties.load(FileInputStream(keyPropertiesFile))
}

// Test bildirim sunucusunun adresi (push-worker/README.md). Depoya girmeyen local.properties'ten okunur.
val localProperties = Properties()
rootProject.file("local.properties").takeIf { it.exists() }?.let { f -> FileInputStream(f).use { localProperties.load(it) } }
val testPushRelayUrl = localProperties.getProperty("push.relay.test.url", "").trim().trimEnd('/')

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.cotx.app"
    compileSdk = 36

    signingConfigs {
        create("release") {
            keyAlias = keyProperties["keyAlias"] as String?
            keyPassword = keyProperties["keyPassword"] as String?
            storeFile = keyProperties["storeFile"]?.let { file(it) }
            storePassword = keyProperties["storePassword"] as String?
        }
    }

    defaultConfig {
        applicationId = "com.cotx.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 36
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Boş = anlık bildirim sunucusu kapalı. Yalnızca test projesine bağlı debug derlemesi doldurur.
        buildConfigField("String", "PUSH_RELAY_URL", "\"\"")
    }

    buildTypes {
        // TEST ORTAMI: app/src/debug/google-services.json (test Firebase projesi) varsa debug derlemesi
        // ayrı bir uygulama olur (com.cotx.app.debug, adı "cotx TEST") ve canlı veritabanına değil test
        // projesine bağlanır. Böylece Play'deki canlı uygulamayla aynı telefonda yan yana durur.
        // Dosya yoksa debug derlemesi eskisi gibi canlı projeye bağlanır.
        debug {
            if (file("src/debug/google-services.json").exists()) {
                applicationIdSuffix = ".debug"
                versionNameSuffix = "-test"
                resValue("string", "app_label", "cotx TEST")
                buildConfigField("String", "PUSH_RELAY_URL", "\"$testPushRelayUrl\"")
            } else {
                resValue("string", "app_label", "cotx")
            }
        }
        release {
            resValue("string", "app_label", "cotx")
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = false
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
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Android Core & Compose
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation & ViewModel
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")

    // Firebase (BOM)
    implementation(platform("com.google.firebase:firebase-bom:32.7.4"))
    implementation("com.google.firebase:firebase-analytics-ktx")
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-storage-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")

    // App Check: Firebase'e yalnızca resmi uygulamadan erişilebilmesi için
    // (release: Play Integrity, debug: debug token).
    implementation("com.google.firebase:firebase-appcheck-ktx")
    releaseImplementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")

    // Credential Manager - "Sign in with Google" (modern API, GoogleSignIn yerine)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Coil & Exif for Image Loading & Processing
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.02.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
