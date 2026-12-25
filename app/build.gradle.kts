plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "pl.karoo.fasuspension"
    compileSdk = 34

    defaultConfig {
        applicationId = "pl.karoo.fasuspension"
        minSdk = 23
        targetSdk = 34
        // Na GitHubie numer kolejnej kompilacji podbija wersję, więc nowa wersja instaluje się na starej
        val build = (System.getenv("BUILD_NUMBER") ?: "1").toInt()
        versionCode = build
        versionName = "1.0.$build"
    }

    // Stały klucz podpisu: każda kolejna wersja musi być podpisana tym samym kluczem,
    // inaczej Android nie zainstaluje aktualizacji. Klucz jest tylko do prywatnego użytku.
    signingConfigs {
        create("personal") {
            storeFile = file("signing/fa-color.jks")
            storePassword = "facolor-karoo"
            keyAlias = "facolor"
            keyPassword = "facolor-karoo"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("personal")
        }
        release {
            signingConfig = signingConfigs.getByName("personal")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.hammerhead.karoo.ext)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.kotlinx.coroutines.android)
}
