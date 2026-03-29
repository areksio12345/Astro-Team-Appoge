plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.izgisoft.astrorota"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.izgisoft.astrorota"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        // Kotlin 1.9.0 ile tam uyumlu compiler
        kotlinCompilerExtensionVersion = "1.5.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    // Temel Android ve Kotlin Operasyonları
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")

    // Jetpack Compose Arayüz Bileşenleri
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // YENİ EKLENEN İKON KÜTÜPHANESİ (Pop-up'lardaki X ve uyarı ikonları için)
    implementation("androidx.compose.material:material-icons-extended")

    // Harita Motoru ve AI Rota Kütüphaneleri
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    // Alt bağımlılık çakışmaları engellenmiş harita modülü
    implementation("com.github.MKergall:osmbonuspack:6.9.0") {
        exclude(group = "org.osmdroid")
    }
}