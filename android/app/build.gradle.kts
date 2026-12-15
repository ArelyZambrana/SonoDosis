plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

// Room exporta el esquema de la base para poder escribir migraciones cuando cambie.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.arely.dosisruido"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.arely.dosisruido"
        minSdk = 26 // Android 8 (RNF06 del informe)
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // El emulador ve el computador anfitrión en 10.0.2.2.
            buildConfigField("String", "DEFAULT_SERVER_URL", "\"http://10.0.2.2:8000\"")
        }
        release {
            buildConfigField("String", "DEFAULT_SERVER_URL", "\"\"") // en producción se escribe la dirección real (HTTPS)
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity)
    implementation(libs.material)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    // org.json real para leer los vectores compartidos en la JVM (el del SDK viene sin implementar).
    testImplementation("org.json:json:20231013")
}
