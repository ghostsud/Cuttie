plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ksFile = file("cuttie.jks")

android {
    namespace = "app.cuttiebook"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.cuttiebook.native"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "1.3.0"
        resourceConfigurations += listOf("pt", "en", "es", "fr", "it", "de")
    }

    signingConfigs {
        if (ksFile.exists()) {
            create("cuttie") {
                storeFile = ksFile
                storePassword = "cuttie2026"
                keyAlias = "cuttie"
                keyPassword = "cuttie2026"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("cuttie")
        }
        release {
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("cuttie")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.0")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    // tradução e detecção de idioma no aparelho (grátis, offline depois de baixar o modelo)
    implementation("com.google.mlkit:translate:17.0.2")
    implementation("com.google.mlkit:language-id:17.0.6")

    // login com Google (a sessão do Firebase é trocada por REST, sem google-services.json)
    implementation("com.google.android.gms:play-services-auth:21.2.0")
}
