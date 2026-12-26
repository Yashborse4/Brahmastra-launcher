import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}

fun releaseSigningProp(propKey: String, envKey: String): String? =
    keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val releaseStoreFilePath = releaseSigningProp("storeFile", "RELEASE_STORE_FILE")
val releaseStorePassword = releaseSigningProp("storePassword", "RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSigningProp("keyAlias", "RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSigningProp("keyPassword", "RELEASE_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFilePath.isNullOrBlank()
    && !releaseStorePassword.isNullOrBlank()
    && !releaseKeyAlias.isNullOrBlank()
    && !releaseKeyPassword.isNullOrBlank()
    && rootProject.file(releaseStoreFilePath).exists()

android {
    namespace = "com.example.brahmastra"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.brahmastra"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "edition"
    productFlavors {
        create("mobile") {
            dimension = "edition"
            applicationIdSuffix = ".mobile"
            resValue("string", "app_name", "Brahmastra")
            buildConfigField("boolean", "KIOSK_ENABLED", "false")
            buildConfigField("boolean", "REQUIRE_LOGIN", "false")
            buildConfigField("boolean", "RADIO_LOCK_ENABLED", "false")
        }
        create("military") {
            dimension = "edition"
            applicationIdSuffix = ".military"
            resValue("string", "app_name", "Brahmastra Military")
            buildConfigField("boolean", "KIOSK_ENABLED", "true")
            buildConfigField("boolean", "REQUIRE_LOGIN", "true")
            buildConfigField("boolean", "RADIO_LOCK_ENABLED", "true")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFilePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    
    packaging {
        // Exclude duplicate files that might cause conflicts
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/license.txt"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
            excludes += "META-INF/notice.txt"
            excludes += "META-INF/*.kotlin_module"
        }
    }
    
    lint {
        baseline = file("lint-baseline.xml")
        checkReleaseBuilds = true
        abortOnError = System.getProperty("lint.baselines.continue", "false").toBoolean().not()
        // Disable specific lint checks that are intentionally deferred
        disable += setOf(
            "MissingPermission",
            "ObsoleteSdkInt",
            "Deprecated",
            "MissingSuperCall"
        )
    }

}

dependencies {

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.core.ktx)
    implementation(libs.recyclerview)
    implementation(libs.viewpager2)
    implementation(libs.palette)
    implementation(libs.dynamicanimation)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
