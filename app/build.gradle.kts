plugins { id("com.android.application") }

android {
    namespace = "com.pla.manajermandiri"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.pla.manajermandiri"
        minSdk = 24
        targetSdk = 34
        val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = 1000 + (runNumber ?: 0)
        versionName = if (runNumber != null) "1.0.$runNumber" else "1.0.0"
    }
    flavorDimensions += "bit"
    productFlavors {
        create("g64") { dimension = "bit"; ndk { abiFilters += "arm64-v8a" } }
        create("g32") { dimension = "bit"; ndk { abiFilters += "armeabi-v7a" } }
    }
    signingConfigs {
        create("plaRelease") {
            val keystorePath = System.getenv("PLA_KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PLA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PLA_KEY_ALIAS")
                keyPassword = System.getenv("PLA_KEY_PASSWORD")
                    ?: System.getenv("PLA_KEYSTORE_PASSWORD")
            }
            enableV1Signing = true; enableV2Signing = true
            enableV3Signing = true; enableV4Signing = true
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (System.getenv("PLA_KEYSTORE_FILE").isNullOrBlank())
                signingConfigs.getByName("debug") else signingConfigs.getByName("plaRelease")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
// TANPA dependencies sama sekali: nol pustaka orang lain.
