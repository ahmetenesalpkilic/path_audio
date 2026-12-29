plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.pathaudiotranscriber"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        // Google Play Console'da oluşturulan uygulamanın paket adıyla aynı olmalı.
        applicationId = "com.pathaudio.transcriber"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = file("ANAHTAR_YOLUNU_YAZ.jks")
            storePassword = "SIFREYI_YAZ"
            keyAlias = "key0"
            keyPassword = "SIFREYI_YAZ"
        }
    }

    buildTypes {
        debug {
            // Google test reklamları: geliştirme sırasında gerçek reklamlarla test yapılmaz.
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_UNIT_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"ca-app-pub-8887424844456183/5844386405\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_UNIT_ID", "\"ca-app-pub-8887424844456183/2907497808\"")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        // JVM 21: Java, Kotlin ve KSP aynı hedefte olmalı ("Inconsistent JVM-target" hatasını önler)
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions {
        jvmTarget = "21"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
    }
}

// Kotlin ve KSP derlemesini JVM 21 araç zincirine sabitler
kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // Compose için LocalLifecycleOwner (YouTube oynatıcısı yaşam döngüsü bağlama) - runtime-ktx ile aynı sürüm
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // Mevcut Android Studio varsayılan kütüphaneleri burada kalacak...

    // Google Gemini API Kütüphanesi
    implementation("com.google.ai.client.generativeai:generativeai:0.9.0")

    // Android Media3 (ExoPlayer & Transformer)
    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-transformer:$media3Version")

    // OkHttp for API requests
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Serialization for saving history
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // YouTube Player (IFrame API tabanlı, MavenCentral) - videolu senkron altyazı için
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:12.1.2")

    // Google AdMob + GDPR/EEA gizlilik onayı (UMP)
    // 24.0.0, projenin mevcut Kotlin 2.0 araç zinciriyle uyumludur.
    implementation("com.google.android.gms:play-services-ads:24.0.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    // Kullanıcı girişi: Firebase Authentication + Credential Manager (Google ile giriş).
    // BoM 33.x bilerek seçildi: projedeki Kotlin 2.0.21 ile uyumlu seri.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
}
