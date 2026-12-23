plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Imzo kaliti repoga yozilmaydi: GitHub Actions uni Secret'dan (yoki bir martalik) android/release.jks ga qo'yadi.
val ksFile = rootProject.file("release.jks")
val vCode = (project.findProperty("vCode") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "uz.fiagents.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.fiagents.app"
        minSdk = 26
        targetSdk = 35
        versionCode = vCode
        versionName = "1.0.$vCode"
    }

    signingConfigs {
        create("release") {
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = System.getenv("KS_PASS")
                keyAlias = "fi"
                keyPassword = System.getenv("KS_PASS")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = if (ksFile.exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    // Faqat bitta kichik kutubxona: FI ilovasini Chrome Custom Tab'da ochish
    implementation("androidx.browser:browser:1.8.0")
}
