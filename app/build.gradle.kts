plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.bondreminder"
    compileSdk = 36

    buildFeatures {
        buildConfig = true
    }

    // "sms"   : full app, reads bank SMS (needs Google's SMS permission approval)
    // "nosms" : same app without SMS, for use if Google rejects that approval
    flavorDimensions += "features"
    productFlavors {
        create("sms") {
            dimension = "features"
            isDefault = true
            buildConfigField("boolean", "SMS_ENABLED", "true")
        }
        create("nosms") {
            dimension = "features"
            buildConfigField("boolean", "SMS_ENABLED", "false")
        }
    }

    signingConfigs {
        // Play upload key. Comes from GitHub secrets, never stored in the repository.
        create("upload") {
            val path = System.getenv("UPLOAD_KEYSTORE_PATH")
            if (path != null) {
                storeFile = file(path)
                storePassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = "upload"
                keyPassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
            }
        }
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    defaultConfig {
        applicationId = "com.bondreminder"
        minSdk = 26
        targetSdk = 36
        // always higher than the previously installed build, so Android updates in place
        // and keeps your saved data (never uninstall; same package name + same debug.keystore)
        versionCode = (System.currentTimeMillis() / 60000L).toInt()
        versionName = "6.2"

        // Web address of the privacy policy. Must be the same as the one typed in Play Console.
        buildConfigField(
            "String", "PRIVACY_URL",
            "\"https://saravananece37.github.io/BondReminder/privacy-policy.html\""
        )
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("upload")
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
