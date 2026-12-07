plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.groupalarm.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.groupalarm.app"
        minSdk = 27
        targetSdk = 34
        // Номер сборки на GitHub, чтобы каждая новая версия была «новее» предыдущей
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.$build"
    }

    // Постоянная подпись: ключ и пароль приходят из секретов GitHub
    // (KEYSTORE_B64, KEYSTORE_PASSWORD) и в репозитории не хранятся.
    // С одним ключом новая версия ставится поверх старой, будильники сохраняются.
    val keystore = file("budilniki.keystore")
    val keystorePassword = System.getenv("KEYSTORE_PASSWORD")
    val hasKey = keystore.exists() && !keystorePassword.isNullOrEmpty()
    if (hasKey) {
        signingConfigs {
            create("shared") {
                storeFile = keystore
                storePassword = keystorePassword
                keyAlias = "budilniki"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasKey) signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            if (hasKey) signingConfig = signingConfigs.getByName("shared")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("com.google.android.material:material:1.12.0")
}
